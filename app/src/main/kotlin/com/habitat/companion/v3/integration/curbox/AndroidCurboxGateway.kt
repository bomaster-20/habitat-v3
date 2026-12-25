package com.habitat.companion.v3.integration.curbox

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.DeadObjectException
import android.os.IBinder
import android.os.RemoteException
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.curbox.CurboxInstallCandidate
import com.habitat.companion.v3.core.domain.curbox.CurboxLockStartRequest
import com.habitat.companion.v3.core.domain.curbox.CurboxSnapshot
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import neth.iecal.curbox.api.ICurboxApi
import neth.iecal.curbox.api.ICurboxListener
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Clean AIDL v7 Binder client for Curbox (`docs/reference/curbox/CURBOX_API.md`).
 * - Discovers release & debug installations explicitly via `queryIntentServices()` (no `QUERY_ALL_PACKAGES`).
 * - Runs all Binder calls off the main thread on `Dispatchers.IO`.
 * - Enforces [CurboxContract.requirePermittedCommand] so ONLY `START_FOCUS` may be executed.
 * - Supports live `ICurboxListener` (`"FOCUS"` and `"FOCUS_GROUPS"`, v6+/v7+) with 500ms debounce.
 * - Handles `DeadObjectException`, `RemoteException`, `onBindingDied`, and `onNullBinding` gracefully.
 * - Emits [HabitatEvent.IntegrationActivated] once on transition to connected & granted.
 */
class AndroidCurboxGateway(
    private val context: Context,
    private val eventBus: HabitatEventBus? = null,
    private val listenerDebounceMs: Long = DEFAULT_LISTENER_DEBOUNCE_MS
) : CurboxGateway {

    private val activationEmitted = AtomicBoolean(false)
    private val listenerLock = Any()
    private val listenerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var listenerPackage: String? = null
    private var listenerConnection: ServiceConnection? = null
    private var listenerApi: ICurboxApi? = null
    private var listenerStub: ICurboxListener? = null
    private var debounceJob: Job? = null

    override fun discoverInstallations(): List<CurboxInstallation> {
        val pm = context.packageManager
        val intent = Intent(CurboxContract.ACTION_BIND)
        return runCatching {
            pm.queryIntentServices(intent, 0)
                .distinctBy { it.serviceInfo.packageName }
                .map { info ->
                    CurboxInstallation(
                        packageName = info.serviceInfo.packageName,
                        label = info.loadLabel(pm).toString()
                    )
                }
        }.getOrDefault(emptyList())
    }

    override fun discoverCandidates(selectedPackageName: String?): List<CurboxInstallCandidate> {
        return discoverInstallations().map { install ->
            CurboxInstallCandidate(
                packageName = install.packageName,
                label = install.label,
                isSelected = install.packageName == selectedPackageName
            )
        }
    }

    override suspend fun fetchStatus(packageName: String): CurboxSyncResult {
        val installs = discoverInstallations()
        if (installs.none { it.packageName == packageName }) {
            return CurboxSyncResult.NotInstalled("Selected Curbox package ($packageName) is not installed")
        }
        return withBoundApi(packageName) { api ->
            val version = api.apiVersion()
            val granted = api.isGranted
            if (!granted) {
                return@withBoundApi CurboxSyncResult.ApprovalRequired(packageName, version)
            }
            emitActivatedOnce()
            val focus = CurboxJsonParser.parseFocusActive(
                safeCall { api.query(CurboxContract.QUERY_FOCUS_ACTIVE) }
            )
            val groups = CurboxJsonParser.parseFocusGroups(
                safeCall { api.list(CurboxContract.LIST_FOCUS_GROUPS) }
            )
            CurboxSyncResult.Connected(
                packageName = packageName,
                apiVersion = version,
                isGranted = true,
                focus = focus,
                groups = groups
            )
        } ?: CurboxSyncResult.Error("Could not bind to Curbox service ($packageName)")
    }

    override suspend fun captureFullSnapshot(
        packageName: String,
        nowEpochMs: Long
    ): CurboxSnapshot? {
        val installs = discoverInstallations()
        if (installs.none { it.packageName == packageName }) return null
        val timestampMs = if (nowEpochMs > 0L) nowEpochMs else System.currentTimeMillis()
        return withBoundApi(packageName) { api ->
            val version = api.apiVersion()
            val granted = api.isGranted
            if (!granted) {
                return@withBoundApi CurboxSnapshot(
                    packageName = packageName,
                    apiVersion = version,
                    isGranted = false,
                    capturedAtEpochMs = timestampMs
                )
            }
            emitActivatedOnce()

            val focus = CurboxJsonParser.parseFocusActive(
                safeCall { api.query(CurboxContract.QUERY_FOCUS_ACTIVE) }
            )
            val screenTime = CurboxJsonParser.parseScreenTimeToday(
                safeCall { api.query(CurboxContract.QUERY_SCREENTIME_TODAY) }
            )
            val reels = CurboxJsonParser.parseReelsToday(
                safeCall { api.query(CurboxContract.QUERY_REELS_TODAY) }
            )
            val detailsRaw = if (version >= CurboxContract.DETAILS_API_VERSION) {
                safeCall { api.list(CurboxContract.LIST_FOCUS_GROUP_DETAILS) }
            } else {
                null
            }
            val fallbackGroupsRaw = if (detailsRaw.isNullOrBlank()) {
                safeCall { api.list(CurboxContract.LIST_FOCUS_GROUPS) }
            } else {
                null
            }
            val focusGroups = CurboxJsonParser.parseFocusGroupDetails(detailsRaw, fallbackGroupsRaw)
            val appBlockers = CurboxJsonParser.parseAppBlockerGroups(
                safeCall { api.list(CurboxContract.LIST_APP_BLOCKER_GROUPS) }
            )
            val keywords = CurboxJsonParser.parseKeywordGroups(
                safeCall { api.list(CurboxContract.LIST_KEYWORD_GROUPS) }
            )
            val grayscale = CurboxJsonParser.parseGrayscaleGroups(
                safeCall { api.list(CurboxContract.LIST_GRAYSCALE_GROUPS) }
            )
            val statusSummary = CurboxJsonParser.parseStatus(
                safeCall { api.list(CurboxContract.LIST_STATUS) }
            )

            CurboxSnapshot(
                packageName = packageName,
                apiVersion = version,
                isGranted = true,
                capturedAtEpochMs = timestampMs,
                focusGroupActive = focus?.active ?: statusSummary?.focusActive ?: false,
                activeFocusGroupId = focus?.groupId ?: statusSummary?.focusGroupId.orEmpty(),
                activeFocusGroupName = focus?.groupName ?: statusSummary?.focusGroup.orEmpty(),
                focusRemainingMinutes = focus?.remainingMinutes ?: statusSummary?.focusRemainingMinutes ?: 0,
                focusEndsAtEpochMs = focus?.endsAtEpochMs ?: statusSummary?.focusEndsAtEpochMs ?: 0L,
                focusPhase = focus?.phase ?: statusSummary?.focusPhase.orEmpty(),
                focusGroups = focusGroups,
                standaloneGroups = appBlockers + keywords + grayscale,
                statusSummary = statusSummary,
                screenTimeMinutesToday = screenTime,
                reelsToday = reels
            )
        }
    }

    override suspend fun startFocusSession(
        packageName: String,
        groupId: String,
        minutes: Int
    ): CurboxStartResult = startFocus(
        packageName = packageName,
        request = CurboxLockStartRequest(groupId = groupId, minutes = minutes)
    )

    override suspend fun startFocus(
        packageName: String,
        request: CurboxLockStartRequest
    ): CurboxStartResult {
        val permittedCmd = CurboxContract.requirePermittedCommand(CurboxContract.CMD_START_FOCUS)
        val safeMinutes = request.minutes.coerceAtLeast(1)
        val result = withBoundApi(packageName) { api ->
            if (!api.isGranted) {
                return@withBoundApi CurboxStartResult.Denied("Curbox API approval required")
            }
            emitActivatedOnce()
            val args = Bundle().apply {
                putString(CurboxContract.ARG_TARGET, request.groupId)
                putInt(CurboxContract.ARG_MINUTES, safeMinutes)
                val endsAt = request.endsAtEpochMs
                if (endsAt != null && endsAt > 0L) {
                    putLong(CurboxContract.ARG_ENDS_AT, endsAt)
                }
            }
            when (val status = api.execute(permittedCmd, args)) {
                CurboxContract.RESULT_OK -> CurboxStartResult.Started(request.groupId, safeMinutes)
                CurboxContract.RESULT_DENIED -> CurboxStartResult.Denied("Access denied by Curbox")
                CurboxContract.RESULT_UNKNOWN_COMMAND -> CurboxStartResult.Failed("Unsupported Curbox version")
                else -> CurboxStartResult.Failed("Curbox returned $status")
            }
        }
        return result ?: CurboxStartResult.Failed("Unable to connect to Curbox ($packageName)")
    }

    override fun attachListener(packageName: String, onChanged: (String) -> Unit): Boolean {
        synchronized(listenerLock) {
            if (listenerPackage == packageName && listenerConnection != null) {
                return true
            }
            detachListenerLocked()

            val stub = object : ICurboxListener.Stub() {
                override fun onChanged(what: String?) {
                    val eventType = what ?: return
                    if (eventType != CurboxContract.EVENT_FOCUS &&
                        eventType != CurboxContract.EVENT_FOCUS_GROUPS
                    ) {
                        return
                    }
                    synchronized(listenerLock) {
                        debounceJob?.cancel()
                        debounceJob = listenerScope.launch {
                            delay(listenerDebounceMs)
                            onChanged(eventType)
                        }
                    }
                }
            }

            val conn = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName, service: IBinder) {
                    val api = ICurboxApi.Stub.asInterface(service) ?: return
                    synchronized(listenerLock) {
                        listenerApi = api
                        runCatching {
                            if (api.apiVersion() >= CurboxContract.LISTENER_API_VERSION && api.isGranted) {
                                api.addListener(stub)
                                emitActivatedOnce()
                            }
                        }
                    }
                }

                override fun onServiceDisconnected(name: ComponentName) {
                    synchronized(listenerLock) {
                        listenerApi = null
                    }
                }

                override fun onBindingDied(name: ComponentName) {
                    synchronized(listenerLock) {
                        detachListenerLocked()
                    }
                }

                override fun onNullBinding(name: ComponentName) {
                    synchronized(listenerLock) {
                        detachListenerLocked()
                    }
                }
            }

            val bound = try {
                context.bindService(
                    Intent(CurboxContract.ACTION_BIND).setPackage(packageName),
                    conn,
                    Context.BIND_AUTO_CREATE
                )
            } catch (_: SecurityException) {
                false
            }

            if (!bound) return false
            listenerPackage = packageName
            listenerConnection = conn
            listenerStub = stub
            return true
        }
    }

    override fun detachListener() {
        synchronized(listenerLock) {
            detachListenerLocked()
        }
    }

    private fun detachListenerLocked() {
        debounceJob?.cancel()
        debounceJob = null
        val api = listenerApi
        val stub = listenerStub
        if (api != null && stub != null) {
            runCatching { api.removeListener(stub) }
        }
        val conn = listenerConnection
        if (conn != null) {
            runCatching { context.unbindService(conn) }
        }
        listenerApi = null
        listenerStub = null
        listenerConnection = null
        listenerPackage = null
    }

    private fun emitActivatedOnce() {
        val bus = eventBus ?: return
        if (activationEmitted.compareAndSet(false, true)) {
            bus.tryEmit(
                HabitatEvent.IntegrationActivated(
                    integrationId = HabitatModuleId.CURBOX.name,
                    timestampEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    private inline fun <T> safeCall(block: () -> T): T? = try {
        block()
    } catch (_: DeadObjectException) {
        null
    } catch (_: RemoteException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private suspend fun <T> withBoundApi(
        packageName: String,
        block: (ICurboxApi) -> T
    ): T? {
        val binder = bindTemporarily(packageName) ?: return null
        val (connection, api) = binder
        return try {
            withContext(Dispatchers.IO) { block(api) }
        } catch (_: DeadObjectException) {
            null
        } catch (_: RemoteException) {
            null
        } catch (_: SecurityException) {
            null
        } finally {
            runCatching { context.unbindService(connection) }
        }
    }

    private suspend fun bindTemporarily(packageName: String): Pair<ServiceConnection, ICurboxApi>? {
        return withTimeoutOrNull(BIND_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                var resumed = false
                val conn = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName, service: IBinder) {
                        if (!resumed && cont.isActive) {
                            resumed = true
                            val api = ICurboxApi.Stub.asInterface(service)
                            if (api != null) {
                                cont.resume(this to api)
                            } else {
                                runCatching { context.unbindService(this) }
                                cont.resume(null)
                            }
                        }
                    }

                    override fun onServiceDisconnected(name: ComponentName) = Unit

                    override fun onBindingDied(name: ComponentName) {
                        if (!resumed && cont.isActive) {
                            resumed = true
                            runCatching { context.unbindService(this) }
                            cont.resume(null)
                        }
                    }

                    override fun onNullBinding(name: ComponentName) {
                        if (!resumed && cont.isActive) {
                            resumed = true
                            runCatching { context.unbindService(this) }
                            cont.resume(null)
                        }
                    }
                }

                val bound = try {
                    context.bindService(
                        Intent(CurboxContract.ACTION_BIND).setPackage(packageName),
                        conn,
                        Context.BIND_AUTO_CREATE
                    )
                } catch (_: SecurityException) {
                    false
                }

                if (!bound && !resumed && cont.isActive) {
                    resumed = true
                    cont.resume(null)
                }

                cont.invokeOnCancellation {
                    runCatching { context.unbindService(conn) }
                }
            }
        }
    }

    private companion object {
        const val BIND_TIMEOUT_MS = 4_000L
        const val DEFAULT_LISTENER_DEBOUNCE_MS = 500L
    }
}
