package com.habitat.companion.v3.integration.curbox

import com.habitat.companion.v3.core.data.friction.FrictionRepository
import com.habitat.companion.v3.core.domain.curbox.CurboxBaselineResetResult
import com.habitat.companion.v3.core.domain.curbox.CurboxPendingAlert
import com.habitat.companion.v3.core.domain.curbox.CurboxSnapshot
import com.habitat.companion.v3.core.domain.curbox.CurboxTamperChangeKind
import com.habitat.companion.v3.core.domain.curbox.CurboxTamperCheckResult
import com.habitat.companion.v3.core.domain.curbox.CurboxTamperEngine
import com.habitat.companion.v3.core.domain.curbox.CurboxTamperEvent
import com.habitat.companion.v3.core.domain.friction.FrictionGateSession
import com.habitat.companion.v3.core.domain.friction.FrictionRuleId
import kotlinx.coroutines.flow.first
import java.time.ZoneId

/**
 * Coordinates Curbox snapshot diffing, baseline persistence in `habitat_curbox` DataStore,
 * Anti-Bum callout selection via [FrictionRepository], and system notification delivery with
 * automatic in-app alert queueing when `POST_NOTIFICATIONS` is denied.
 */
class CurboxTamperWatcher(
    private val curboxGateway: CurboxGateway,
    private val preferencesStore: CurboxPreferencesStore,
    private val frictionRepository: FrictionRepository,
    private val notifier: CurboxTamperNotifier
) {
    suspend fun checkNow(
        packageName: String,
        nowEpochMs: Long = System.currentTimeMillis(),
        focusLockExpectedActive: Boolean = false
    ): CurboxTamperCheckResult {
        val snapshot = curboxGateway.captureFullSnapshot(packageName, nowEpochMs)
            ?: return CurboxTamperCheckResult(
                baselineInitialized = false,
                packageSwitched = false,
                events = emptyList(),
                alertsCreated = emptyList(),
                updatedBaseline = null
            )
        if (!snapshot.isGranted) {
            return CurboxTamperCheckResult(
                baselineInitialized = false,
                packageSwitched = false,
                events = emptyList(),
                alertsCreated = emptyList(),
                updatedBaseline = null
            )
        }
        return evaluateSnapshot(snapshot, focusLockExpectedActive)
    }

    suspend fun evaluateSnapshot(
        snapshot: CurboxSnapshot,
        focusLockExpectedActive: Boolean = false
    ): CurboxTamperCheckResult {
        val existingBaseline = preferencesStore.lastBaseline.first()
        val nextBaseline = CurboxTamperEngine.buildBaseline(snapshot)

        if (existingBaseline == null) {
            preferencesStore.saveBaseline(nextBaseline)
            return CurboxTamperCheckResult(
                baselineInitialized = true,
                packageSwitched = false,
                events = emptyList(),
                alertsCreated = emptyList(),
                updatedBaseline = nextBaseline
            )
        }

        if (existingBaseline.packageName != snapshot.packageName) {
            preferencesStore.saveBaseline(nextBaseline)
            return CurboxTamperCheckResult(
                baselineInitialized = false,
                packageSwitched = true,
                events = emptyList(),
                alertsCreated = emptyList(),
                updatedBaseline = nextBaseline
            )
        }

        val alertOnAdditions = preferencesStore.alertOnAdditions.first()
        val events = CurboxTamperEngine.diffAgainstBaseline(
            baseline = existingBaseline,
            current = snapshot,
            focusLockExpectedActive = focusLockExpectedActive,
            alertOnAdditions = alertOnAdditions
        )

        val alerts = if (events.isNotEmpty()) {
            val displayConfig = frictionRepository.warningDisplayConfig.first()
            events.mapIndexed { idx, event ->
                val callout = frictionRepository.emitCurboxTamperAlert(
                    groupId = event.groupId,
                    changeKind = event.changeKind.name,
                    exactDiffAvailable = event.exactDiffAvailable,
                    nowEpochMs = event.detectedAtEpochMs,
                    seed = event.detectedAtEpochMs + idx
                )
                val delivered = notifier.notifyTamper(event, callout.text, displayConfig)
                val alert = CurboxPendingAlert(
                    id = "alert:${event.id}",
                    tamperEvent = event,
                    calloutText = callout.text,
                    calloutQuoteId = callout.id,
                    deliveredAsNotification = delivered,
                    createdAtEpochMs = event.detectedAtEpochMs,
                    dismissed = false,
                    isSyntheticDev = event.isSyntheticDev
                )
                preferencesStore.appendTamperAlert(alert)
                alert
            }
        } else {
            emptyList()
        }

        // Preserve active focus deadline while lock stays active; always refresh latest snapshot.
        preferencesStore.saveBaseline(nextBaseline)

        return CurboxTamperCheckResult(
            baselineInitialized = false,
            packageSwitched = false,
            events = events,
            alertsCreated = alerts,
            updatedBaseline = nextBaseline
        )
    }

    /**
     * Resets the stored Curbox baseline ONLY after passing the Anti-Bum Friction Gate
     * for [FrictionRuleId.MODIFY_CURBOX_ALLOWLIST_SETTINGS].
     */
    suspend fun resetBaselineAfterFrictionBypass(
        packageName: String,
        session: FrictionGateSession,
        typedInput: String?,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        note: String = "User reset Curbox tamper baseline"
    ): CurboxBaselineResetResult {
        if (session.ruleId != FrictionRuleId.MODIFY_CURBOX_ALLOWLIST_SETTINGS) {
            return CurboxBaselineResetResult.Rejected(
                "Baseline reset requires friction rule ${FrictionRuleId.MODIFY_CURBOX_ALLOWLIST_SETTINGS.name}."
            )
        }
        val bypassResult = frictionRepository.confirmGateBypass(
            session = session,
            typedInput = typedInput,
            nowEpochMs = nowEpochMs,
            zoneId = zoneId,
            note = note
        )
        if (bypassResult.isFailure) {
            return CurboxBaselineResetResult.Rejected(
                bypassResult.exceptionOrNull()?.message ?: "Friction gate not satisfied."
            )
        }
        val snapshot = curboxGateway.captureFullSnapshot(packageName, nowEpochMs)
            ?: return CurboxBaselineResetResult.Rejected("Could not capture fresh Curbox snapshot ($packageName).")
        if (!snapshot.isGranted) {
            return CurboxBaselineResetResult.Rejected("Curbox API permission is required to rebuild baseline.")
        }
        val freshBaseline = CurboxTamperEngine.buildBaseline(snapshot)
        preferencesStore.saveBaseline(freshBaseline)
        return CurboxBaselineResetResult.Reset(freshBaseline)
    }

    /**
     * Headless Dev Lab helper: runs the full callout + notifier + in-memory queue pipeline
     * tagged strictly with `isSyntheticDev = true`.
     */
    suspend fun emitSyntheticTamperAlert(
        exactDiffAvailable: Boolean = true,
        nowEpochMs: Long = System.currentTimeMillis()
    ): CurboxPendingAlert {
        val event = if (exactDiffAvailable) {
            CurboxTamperEvent(
                id = "devlab_tamper_exact_$nowEpochMs",
                groupId = "devlab_focus_group",
                groupName = "Deep Study (Dev)",
                changeKind = CurboxTamperChangeKind.FOCUS_PACKAGE_REMOVED,
                exactDiffAvailable = true,
                detailSummary = "Removed 1 app(s) from 'Deep Study (Dev)': com.example.videoapp",
                removedItems = listOf("com.example.videoapp"),
                previousCount = 4,
                currentCount = 3,
                detectedAtEpochMs = nowEpochMs,
                isSyntheticDev = true
            )
        } else {
            CurboxTamperEvent(
                id = "devlab_tamper_count_$nowEpochMs",
                groupId = "APP_BLOCKER:devlab_apps",
                groupName = "Distractions (Dev)",
                changeKind = CurboxTamperChangeKind.STANDALONE_COUNT_DROPPED,
                exactDiffAvailable = false,
                detailSummary = "APP_BLOCKER group 'Distractions (Dev)' count dropped from 5 to 4 (Curbox exposes counts only).",
                previousCount = 5,
                currentCount = 4,
                detectedAtEpochMs = nowEpochMs,
                isSyntheticDev = true
            )
        }
        val callout = frictionRepository.emitCurboxTamperAlert(
            groupId = event.groupId,
            changeKind = event.changeKind.name,
            exactDiffAvailable = event.exactDiffAvailable,
            nowEpochMs = nowEpochMs,
            seed = nowEpochMs
        )
        val displayConfig = frictionRepository.warningDisplayConfig.first()
        val delivered = notifier.notifyTamper(event, callout.text, displayConfig)
        val alert = CurboxPendingAlert(
            id = "alert:${event.id}",
            tamperEvent = event,
            calloutText = callout.text,
            calloutQuoteId = callout.id,
            deliveredAsNotification = delivered,
            createdAtEpochMs = nowEpochMs,
            dismissed = false,
            isSyntheticDev = true
        )
        preferencesStore.enqueueSyntheticAlert(alert)
        return alert
    }
}
