package com.habitat.companion.v3.integration.anki

import com.habitat.companion.v3.core.data.timebank.TimeBankRepository
import com.habitat.companion.v3.core.domain.anki.AnkiDailyHistoryEntry
import com.habitat.companion.v3.core.domain.anki.AnkiDeckTreeBuilder
import com.habitat.companion.v3.core.domain.anki.AnkiRawDeckRow
import com.habitat.companion.v3.core.domain.anki.AnkiStageEvaluation
import com.habitat.companion.v3.core.domain.anki.AnkiStagePayoutEngine
import com.habitat.companion.v3.core.domain.anki.AnkiSyncSnapshot
import com.habitat.companion.v3.core.domain.anki.AnkiTargetPreset
import com.habitat.companion.v3.core.domain.anki.AnkiTrackingConfig
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.devlab.DevLabActionResult
import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntryType
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Isolates Wave 6 AnkiDroid tree reconciliation, idempotent `S1 (+15m) + S2 (+10m)` Time Bank
 * credits, bus-event dedup, tracking config mutations, and Dev Lab simulations so
 * `HabitatSpokeCoordinator` and `HabitatDevLabController` stay thin.
 */
class AnkiSyncCoordinator(
    private val ankiGateway: AnkiGateway,
    private val preferencesStore: AnkiPreferencesStore,
    private val timeBankRepository: TimeBankRepository,
    private val eventBus: HabitatEventBus
) {
    suspend fun syncAndEvaluate(
        activeModuleCodes: Set<String> = emptySet(),
        nowEpochMs: Long,
        zoneId: ZoneId
    ): AnkiSyncSnapshot {
        val localDateIso = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate().toString()
        val readResult = ankiGateway.readDeckRows(localDateIso, nowEpochMs)
        val config = preferencesStore.trackingConfig.first()

        val tree = AnkiDeckTreeBuilder.build(
            rawRows = readResult.rows,
            config = config,
            activeModuleCodes = activeModuleCodes
        )

        // Check both DataStore award markers AND actual ledger referenceIds for crash-safe idempotency.
        val s1Ref = AnkiStagePayoutEngine.stageReferenceId(localDateIso, stage = 1)
        val s2Ref = AnkiStagePayoutEngine.stageReferenceId(localDateIso, stage = 2)
        val existingEntries = timeBankRepository.observeEntries().first()
        val s1AlreadyInLedger = existingEntries.any { it.referenceId == s1Ref && !it.isSyntheticDev }
        val s2AlreadyInLedger = existingEntries.any { it.referenceId == s2Ref && !it.isSyntheticDev }
        val s1Awarded = (preferencesStore.lastAwardedStage1DateIso.first() == localDateIso) || s1AlreadyInLedger
        val s2Awarded = (preferencesStore.lastAwardedStage2DateIso.first() == localDateIso) || s2AlreadyInLedger

        val evaluation = AnkiStagePayoutEngine.evaluate(
            localDateIso = localDateIso,
            treeResult = tree,
            config = config,
            stage1AlreadyAwardedToday = s1Awarded,
            stage2AlreadyAwardedToday = s2Awarded
        )

        var s1Final = s1Awarded
        var s2Final = s2Awarded
        val tbConfig = timeBankRepository.config.first()

        if (evaluation.stage1EligibleNow) {
            if (!s1AlreadyInLedger) {
                timeBankRepository.earn(
                    type = TimeBankEntryType.ANKI_STAGE1_EARN,
                    category = TimeBankCategory.ANKI,
                    requestedMinutes = tbConfig.ankiStage1RewardMinutes,
                    nowEpochMs = nowEpochMs,
                    zoneId = zoneId,
                    note = "Anki Stage 1 cleared (${tree.trackedReviewedToday}/${evaluation.effectiveStage1Target})",
                    referenceId = s1Ref
                )
            }
            preferencesStore.markStage1Awarded(localDateIso)
            s1Final = true
            eventBus.tryEmit(
                HabitatEvent.AnkiStageCleared(
                    stageId = "S1",
                    reviewsCount = tree.trackedReviewedToday,
                    timestampEpochMs = nowEpochMs
                )
            )
        }

        if (evaluation.stage2EligibleNow) {
            if (!s2AlreadyInLedger) {
                timeBankRepository.earn(
                    type = TimeBankEntryType.ANKI_STAGE2_EARN,
                    category = TimeBankCategory.ANKI,
                    requestedMinutes = tbConfig.ankiStage2RewardMinutes,
                    nowEpochMs = nowEpochMs,
                    zoneId = zoneId,
                    note = "Anki Stage 2 cleared (queue empty)",
                    referenceId = s2Ref
                )
            }
            preferencesStore.markStage2Awarded(localDateIso)
            s2Final = true
            eventBus.tryEmit(
                HabitatEvent.AnkiStageCleared(
                    stageId = "S2",
                    reviewsCount = tree.trackedReviewedToday,
                    timestampEpochMs = nowEpochMs
                )
            )
        }

        val syncKey = "$localDateIso:${readResult.totalCumulativeReps}:${tree.trackedReviewedToday}:${tree.trackedDueRemaining}"
        val prevSyncKey = preferencesStore.lastSyncCompletedKey.first()
        if (readResult.rows.isNotEmpty() && syncKey != prevSyncKey) {
            eventBus.tryEmit(
                HabitatEvent.AnkiSyncCompleted(
                    cumulativeReps = readResult.totalCumulativeReps,
                    deltaReps = tree.trackedReviewedToday.toLong(),
                    timestampEpochMs = nowEpochMs
                )
            )
        }

        val historyEntry = AnkiDailyHistoryEntry(
            localDateIso = localDateIso,
            reviewedCount = tree.trackedReviewedToday,
            trackedDueRemaining = tree.trackedDueRemaining,
            stage1Cleared = s1Final,
            stage2Cleared = s2Final
        )
        preferencesStore.recordSyncResult(nowEpochMs, syncKey, historyEntry)
        val updatedHistory = preferencesStore.dailyHistory.first()

        val finalEval = evaluation.copy(
            stage1EarnedToday = s1Final,
            stage1EligibleNow = false,
            stage2EarnedToday = s2Final,
            stage2EligibleNow = false
        )

        return AnkiSyncSnapshot(
            syncedAtEpochMs = nowEpochMs,
            localDateIso = localDateIso,
            permissionState = readResult.permissionState,
            rawDeckCount = readResult.rows.size,
            rootNodes = tree.rootNodes,
            trackedDeckCount = tree.trackedDeckCount,
            trackedReviewedToday = tree.trackedReviewedToday,
            trackedDueRemaining = tree.trackedDueRemaining,
            stageEvaluation = finalEval,
            examMatchSummary = tree.examMatchSummary,
            history = updatedHistory
        )
    }

    suspend fun toggleDeckTracked(path: String, enabled: Boolean) {
        val clean = AnkiDeckTreeBuilder.canonicalizePath(path)
        if (clean.isEmpty()) return
        val current = preferencesStore.trackingConfig.first()
        val updated = if (enabled) current.trackedDeckPaths + clean else current.trackedDeckPaths - clean
        preferencesStore.updateTrackingConfig(current.copy(trackedDeckPaths = updated))
    }

    suspend fun toggleGroupTracked(groupPrefix: String, enabled: Boolean) {
        val clean = AnkiDeckTreeBuilder.canonicalizePath(groupPrefix)
        if (clean.isEmpty()) return
        val current = preferencesStore.trackingConfig.first()
        val updated = if (enabled) current.trackedGroupPrefixes + clean else current.trackedGroupPrefixes - clean
        preferencesStore.updateTrackingConfig(current.copy(trackedGroupPrefixes = updated))
    }

    suspend fun setTargetForPath(path: String, targetCards: Int) {
        val clean = AnkiDeckTreeBuilder.canonicalizePath(path)
        if (clean.isEmpty()) return
        val normalized = AnkiTargetPreset.normalize(targetCards)
        val current = preferencesStore.trackingConfig.first()
        preferencesStore.updateTrackingConfig(
            current.copy(targetByPath = current.targetByPath + (clean to normalized))
        )
    }

    suspend fun clearAllTracking() {
        val current = preferencesStore.trackingConfig.first()
        preferencesStore.updateTrackingConfig(
            current.copy(trackedDeckPaths = emptySet(), trackedGroupPrefixes = emptySet())
        )
    }

    // --- Headless Dev Lab Simulations (strictly synthetic, zero real ledger pollution) ---

    suspend fun simulateNestedDeckSync(): DevLabActionResult {
        val sampleRows = listOf(
            AnkiRawDeckRow(1L, "IPKA::Year 2::NEU205", dueNew = 10, dueLearn = 5, dueReview = 20, reviewedToday = 35),
            AnkiRawDeckRow(2L, "IPKA::Year 2::PAT210", dueNew = 5, dueLearn = 2, dueReview = 8, reviewedToday = 20),
            AnkiRawDeckRow(3L, "German::B1", dueNew = 12, dueLearn = 0, dueReview = 15, reviewedToday = 10)
        )
        preferencesStore.setSyntheticRawDecks(sampleRows)
        val tree = AnkiDeckTreeBuilder.build(
            rawRows = sampleRows,
            config = AnkiTrackingConfig(trackedGroupPrefixes = setOf("IPKA::Year 2")),
            activeModuleCodes = setOf("NEU205", "PAT210")
        )
        return DevLabActionResult.Success(
            summary = "Simulated nested Anki tree (${tree.rootNodes.size} roots, ${tree.trackedDeckCount} tracked)",
            details = mapOf(
                "rootCount" to tree.rootNodes.size.toString(),
                "trackedDeckCount" to tree.trackedDeckCount.toString(),
                "trackedReviewedToday" to tree.trackedReviewedToday.toString(),
                "trackedDueRemaining" to tree.trackedDueRemaining.toString()
            )
        )
    }

    suspend fun simulateStageClear(
        stage: Int,
        nowEpochMs: Long,
        zoneId: ZoneId
    ): DevLabActionResult {
        val safeStage = if (stage == 2) 2 else 1
        val dateIso = LocalDate.now(zoneId).toString()
        val sampleRows = listOf(
            AnkiRawDeckRow(
                deckId = 1L,
                fullName = "IPKA::Year 2::NEU205",
                dueNew = 0,
                dueLearn = 0,
                dueReview = if (safeStage == 2) 0 else 10,
                reviewedToday = 55
            )
        )
        val config = AnkiTrackingConfig(trackedDeckPaths = setOf("IPKA::Year 2::NEU205"))
        val tree = AnkiDeckTreeBuilder.build(sampleRows, config)
        val eval = AnkiStagePayoutEngine.evaluate(
            localDateIso = dateIso,
            treeResult = tree,
            config = config,
            stage1AlreadyAwardedToday = safeStage == 2
        )
        preferencesStore.markSyntheticStageAwarded(safeStage, dateIso)
        eventBus.tryEmit(
            HabitatEvent.AnkiStageCleared(
                stageId = "S$safeStage",
                reviewsCount = tree.trackedReviewedToday,
                timestampEpochMs = nowEpochMs
            )
        )
        val reward = if (safeStage == 1) AnkiStageEvaluation.STAGE1_REWARD_MINUTES else AnkiStageEvaluation.STAGE2_REWARD_MINUTES
        return DevLabActionResult.Success(
            summary = "Simulated Anki S$safeStage clear (+${reward}m synthetic preview, real ledger untouched)",
            details = mapOf(
                "stage" to "S$safeStage",
                "eligibleNow" to (if (safeStage == 1) eval.stage1EligibleNow else eval.stage2EligibleNow).toString(),
                "rewardMinutes" to reward.toString()
            )
        )
    }

    suspend fun simulateExamModuleMatch(
        activeModuleCodes: Set<String>
    ): DevLabActionResult {
        val sampleRows = listOf(
            AnkiRawDeckRow(1L, "IPKA::Year 2::NEU205", dueNew = 0, dueLearn = 0, dueReview = 0, reviewedToday = 42),
            AnkiRawDeckRow(2L, "IPKA::Year 2::PAT210", dueNew = 0, dueLearn = 0, dueReview = 0, reviewedToday = 18)
        )
        val tree = AnkiDeckTreeBuilder.build(
            rawRows = sampleRows,
            config = AnkiTrackingConfig(trackedGroupPrefixes = setOf("IPKA::Year 2")),
            activeModuleCodes = activeModuleCodes
        )
        val summary = tree.examMatchSummary
        return DevLabActionResult.Success(
            summary = "Exam module match: ${summary.matchedDeckPaths.size} deck(s), reviewShieldReady=${summary.reviewShieldReady}",
            details = mapOf(
                "matchedDeckPaths" to summary.matchedDeckPaths.joinToString(","),
                "examDueRemaining" to summary.examDueRemaining.toString(),
                "examReviewedToday" to summary.examReviewedToday.toString(),
                "reviewShieldReady" to summary.reviewShieldReady.toString()
            )
        )
    }
}
