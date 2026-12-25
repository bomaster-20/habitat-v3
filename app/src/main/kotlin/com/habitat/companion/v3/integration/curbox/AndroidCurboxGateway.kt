package com.habitat.companion.v3.integration.curbox

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.DeadObjectException
import android.os.IBinder
import android.os.RemoteException
import com.habitat.companion.v3.core.domain.integration.CurboxFocusGroup
import com.habitat.companion.v3.core.domain.integration.CurboxFocusSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import neth.iecal.curbox.api.ICurboxApi
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * Foreground-only Android Binder client for Curbox AIDL v7 (docs/reference/curbox/CURBOX_API.md).
 * - Discovers release & debug installations explicitly via queryIntentServices().
 * - Runs blocking Binder calls off the main thread on Dispatchers.IO.
 * - Unbinds cleanly after each foreground request (no persistent background daemon).
 * - Immutable lock boundary (ADR-0003): NEVER calls STOP_FOCUS or weakens blocker groups.
 */
class AndroidCurboxGateway(
    private val context: Context
) : CurboxGateway {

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
            val focus = parseFocusActive(api.query(CurboxContract.QUERY_FOCUS_ACTIVE))
            val groups = parseFocusGroups(api.list(CurboxContract.LIST_FOCUS_GROUPS))
            CurboxSyncResult.Connected(
                packageName = packageName,
                apiVersion = version,
                isGranted = true,
                focus = focus,
                groups = groups
            )
        } ?: CurboxSyncResult.Error("Could not bind to Curbox service ($packageName)")
    }

    override suspend fun startFocusSession(
        packageName: String,
        groupId: String,
        minutes: Int
    ): CurboxStartResult {
        val safeMinutes = minutes.coerceAtLeast(1)
        val result = withBoundApi(packageName) { api ->
            if (!api.isGranted) {
                return@withBoundApi CurboxStartResult.Denied("Curbox API approval required")
            }
            val args = Bundle().apply {
                putString(CurboxContract.ARG_TARGET, groupId)
                putInt(CurboxContract.ARG_MINUTES, safeMinutes)
            }
            when (val status = api.execute(CurboxContract.CMD_START_FOCUS, args)) {
                CurboxContract.RESULT_OK -> CurboxStartResult.Started(groupId, safeMinutes)
                CurboxContract.RESULT_DENIED -> CurboxStartResult.Denied("Access denied by Curbox")
                CurboxContract.RESULT_UNKNOWN_COMMAND -> CurboxStartResult.Failed("Unsupported Curbox version")
                else -> CurboxStartResult.Failed("Curbox returned $status")
            }
        }
        return result ?: CurboxStartResult.Failed("Unable to connect to Curbox ($packageName)")
    }

    private suspend fun <T> withBoundApi(
        packageName: String,
        block: (ICurboxApi) -> T
    ): T? {
        val binder = bindTemporarily(packageName) ?: return null
        val (connection, api) = binder
        return try {
            withContext(Dispatchers.IO) { block(api) }
        } catch (ex: DeadObjectException) {
            null
        } catch (ex: RemoteException) {
            null
        } finally {
            runCatching { context.unbindService(connection) }
        }
    }

    private suspend fun bindTemporarily(packageName: String): Pair<ServiceConnection, ICurboxApi>? {
        return withTimeoutOrNull(4_000L) {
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

    private fun parseFocusActive(raw: String?): CurboxFocusSnapshot? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(raw)
            CurboxFocusSnapshot(
                active = obj.optString("active", "false").equals("true", ignoreCase = true),
                groupId = obj.optString("focus_group_id", ""),
                groupName = obj.optString("focus_group", ""),
                remainingMinutes = obj.optString("focus_remaining", "0").toIntOrNull() ?: 0,
                endsAtEpochMs = obj.optString("focus_ends_at", "0").toLongOrNull() ?: 0L,
                phase = obj.optString("focus_phase", "")
            )
        }.getOrNull()
    }

    private fun parseFocusGroups(raw: String?): List<CurboxFocusGroup> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                CurboxFocusGroup(
                    id = obj.optString("id"),
                    name = obj.optString("name"),
                    appsCount = obj.optInt("apps", 0),
                    websitesCount = obj.optInt("websites", 0),
                    blockMode = obj.optString("blockMode", "BLOCK_SELECTED"),
                    exitable = obj.optBoolean("exitable", true)
                )
            }
        }.getOrDefault(emptyList())
    }
}
