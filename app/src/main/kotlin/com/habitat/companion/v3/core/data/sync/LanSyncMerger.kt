package com.habitat.companion.v3.core.data.sync

import com.habitat.companion.v3.core.data.backup.BackupCodec
import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.data.backup.HabitatTaskBackupDto
import com.habitat.companion.v3.core.data.backup.BossStateBackupDto
import com.habitat.companion.v3.core.data.backup.DungeonRunBackupDto
import com.habitat.companion.v3.core.data.backup.OwnedBoonBackupDto
import com.habitat.companion.v3.core.data.backup.ParsedTransactionBackupDto
import com.habitat.companion.v3.core.data.backup.RelicRewardBackupDto
import com.habitat.companion.v3.core.data.backup.SkillUnlockBackupDto
import com.habitat.companion.v3.core.data.backup.StoryUnlockBackupDto
import com.habitat.companion.v3.core.data.backup.TaskSubtaskBackupDto
import java.util.Locale
import kotlin.math.abs

data class LanSyncMergeStats(
    val mergedTasks: Int,
    val mergedSubtasks: Int,
    val mergedBosses: Int,
    val mergedRelics: Int,
    val mergedTransactions: Int,
    val collapsedDuplicateTransactions: Int,
    val mergedDungeonRuns: Int,
    val mergedSkills: Int,
    val mergedStories: Int,
    val mergedBoons: Int
)

data class LanSyncMergeResult(
    val merged: HabitatBackupDto,
    val stats: LanSyncMergeStats
)

/**
 * Deterministic field-level LWW / monotonic-union snapshot merger for Phone ↔ Tablet LAN sync (ADR-0006).
 * Preserves earned progress, collapses duplicate transactions via dedupHash + 10-minute sliding window,
 * and never loses subtasks or unlocks during offline concurrent edits.
 */
object LanSyncMerger {

    private const val SLIDING_WINDOW_MS: Long = 10 * 60 * 1000L

    fun merge(local: HabitatBackupDto, remote: HabitatBackupDto): LanSyncMergeResult {
        val mergedTasks = mergeTasks(local.tasks, remote.tasks)
        val mergedBosses = mergeBosses(local.bossStates, remote.bossStates)
        val mergedRelics = mergeRelics(local.relicRewards, remote.relicRewards)
        val (mergedTx, collapsedTx) = mergeTransactions(local.parsedTransactions, remote.parsedTransactions)
        val mergedRuns = mergeDungeonRuns(local.dungeonRuns, remote.dungeonRuns)
        val mergedSkills = mergeSkills(local.skillUnlocks, remote.skillUnlocks)
        val mergedStories = mergeStories(local.storyUnlocks, remote.storyUnlocks)
        val mergedBoons = mergeBoons(local.ownedBoons, remote.ownedBoons)

        val mergedDto = HabitatBackupDto(
            schemaVersion = maxOf(local.schemaVersion, remote.schemaVersion, HabitatBackupDto.CURRENT_SCHEMA_VERSION),
            themeMode = local.themeMode,
            tasks = mergedTasks,
            bossStates = mergedBosses,
            relicRewards = mergedRelics,
            parsedTransactions = mergedTx,
            dungeonRuns = mergedRuns,
            skillUnlocks = mergedSkills,
            storyUnlocks = mergedStories,
            ownedBoons = mergedBoons
        )
        // Guarantee merged snapshot strictly satisfies allow-list & poison-key rules
        BackupCodec.exportToJson(mergedDto)

        return LanSyncMergeResult(
            merged = mergedDto,
            stats = LanSyncMergeStats(
                mergedTasks = mergedTasks.size,
                mergedSubtasks = mergedTasks.sumOf { it.subtasks.size },
                mergedBosses = mergedBosses.size,
                mergedRelics = mergedRelics.size,
                mergedTransactions = mergedTx.size,
                collapsedDuplicateTransactions = collapsedTx,
                mergedDungeonRuns = mergedRuns.size,
                mergedSkills = mergedSkills.size,
                mergedStories = mergedStories.size,
                mergedBoons = mergedBoons.size
            )
        )
    }

    private fun mergeTasks(
        local: List<HabitatTaskBackupDto>,
        remote: List<HabitatTaskBackupDto>
    ): List<HabitatTaskBackupDto> {
        val map = LinkedHashMap<String, HabitatTaskBackupDto>()
        for (t in local + remote) {
            val existing = map[t.id]
            if (existing == null) {
                map[t.id] = t.copy(subtasks = t.subtasks.sortedBy { it.id })
            } else {
                val winner = pickWinningTask(existing, t)
                val other = if (winner === existing) t else existing
                val mergedSubtasks = mergeSubtasks(existing.subtasks, t.subtasks)
                map[t.id] = winner.copy(
                    subtasks = mergedSubtasks,
                    evaluatedDamageOverride = winner.evaluatedDamageOverride ?: other.evaluatedDamageOverride,
                    evaluatedXp = winner.evaluatedXp ?: other.evaluatedXp,
                    evaluationReason = winner.evaluationReason ?: other.evaluationReason
                )
            }
        }
        return map.values.sortedWith(compareBy<HabitatTaskBackupDto> { it.createdAtEpochMs }.thenBy { it.id })
    }

    private fun pickWinningTask(a: HabitatTaskBackupDto, b: HabitatTaskBackupDto): HabitatTaskBackupDto {
        val aDone = a.completed
        val bDone = b.completed
        return when {
            aDone && !bDone -> a
            bDone && !aDone -> b
            aDone && bDone -> {
                val aTs = a.completedAtEpochMs ?: a.createdAtEpochMs
                val bTs = b.completedAtEpochMs ?: b.createdAtEpochMs
                if (bTs > aTs) b else if (aTs > bTs) a else if (b.id > a.id) b else a
            }
            else -> {
                if (b.createdAtEpochMs > a.createdAtEpochMs) b
                else if (a.createdAtEpochMs > b.createdAtEpochMs) a
                else if (b.title.length > a.title.length) b
                else a
            }
        }
    }

    private fun mergeSubtasks(
        a: List<TaskSubtaskBackupDto>,
        b: List<TaskSubtaskBackupDto>
    ): List<TaskSubtaskBackupDto> {
        val map = LinkedHashMap<String, TaskSubtaskBackupDto>()
        for (s in a + b) {
            val existing = map[s.id]
            if (existing == null) {
                map[s.id] = s
            } else {
                map[s.id] = when {
                    s.isCompleted && !existing.isCompleted -> s
                    existing.isCompleted && !s.isCompleted -> existing
                    (s.completedAtEpochMs ?: 0L) > (existing.completedAtEpochMs ?: 0L) -> s
                    else -> existing
                }
            }
        }
        return map.values.sortedBy { it.id }
    }

    private fun mergeBosses(
        local: List<BossStateBackupDto>,
        remote: List<BossStateBackupDto>
    ): List<BossStateBackupDto> {
        val map = LinkedHashMap<String, BossStateBackupDto>()
        for (b in local + remote) {
            val existing = map[b.id]
            if (existing == null) {
                map[b.id] = b
            } else {
                // Prefer newer cycle (resetCount / weekStartEpochDay), then defeated, then lower HP (more earned damage)
                map[b.id] = when {
                    b.resetCount > existing.resetCount -> b
                    existing.resetCount > b.resetCount -> existing
                    b.weekStartEpochDay > existing.weekStartEpochDay -> b
                    existing.weekStartEpochDay > b.weekStartEpochDay -> existing
                    b.defeated && !existing.defeated -> b
                    existing.defeated && !b.defeated -> existing
                    b.currentHp < existing.currentHp -> b
                    else -> existing
                }
            }
        }
        return map.values.sortedBy { it.id }
    }

    private fun mergeRelics(
        local: List<RelicRewardBackupDto>,
        remote: List<RelicRewardBackupDto>
    ): List<RelicRewardBackupDto> {
        val map = LinkedHashMap<String, RelicRewardBackupDto>()
        for (r in local + remote) {
            val existing = map[r.id]
            if (existing == null || r.unlockedAtEpochMs < existing.unlockedAtEpochMs) {
                map[r.id] = r
            }
        }
        return map.values.sortedWith(compareBy<RelicRewardBackupDto> { it.unlockedAtEpochMs }.thenBy { it.id })
    }

    private fun mergeTransactions(
        local: List<ParsedTransactionBackupDto>,
        remote: List<ParsedTransactionBackupDto>
    ): Pair<List<ParsedTransactionBackupDto>, Int> {
        val seenHashes = HashSet<String>()
        val kept = mutableListOf<ParsedTransactionBackupDto>()
        var collapsed = 0

        val allSorted = (local + remote).sortedWith(
            compareBy<ParsedTransactionBackupDto> { it.timestampEpochMs }.thenBy { it.dedupHash }
        )
        for (tx in allSorted) {
            if (!seenHashes.add(tx.dedupHash)) {
                collapsed++
                continue
            }
            val normMerchant = tx.merchantOrCounterparty.trim().lowercase(Locale.ROOT)
            val isSlidingDuplicate = kept.any { existing ->
                existing.source == tx.source &&
                    existing.direction == tx.direction &&
                    existing.amountMinorUnits == tx.amountMinorUnits &&
                    existing.currency == tx.currency &&
                    existing.merchantOrCounterparty.trim().lowercase(Locale.ROOT) == normMerchant &&
                    abs(existing.timestampEpochMs - tx.timestampEpochMs) <= SLIDING_WINDOW_MS
            }
            if (isSlidingDuplicate) {
                collapsed++
            } else {
                kept.add(tx)
            }
        }
        return kept to collapsed
    }

    private fun mergeDungeonRuns(
        local: List<DungeonRunBackupDto>,
        remote: List<DungeonRunBackupDto>
    ): List<DungeonRunBackupDto> {
        val map = LinkedHashMap<String, DungeonRunBackupDto>()
        for (r in local + remote) {
            val existing = map[r.runId]
            if (existing == null) {
                map[r.runId] = r
            } else {
                val visitedUnion = (existing.visitedNodeIds + r.visitedNodeIds).distinct()
                val winner = when {
                    r.isBossDefeated && !existing.isBossDefeated -> r
                    existing.isBossDefeated && !r.isBossDefeated -> existing
                    r.visitedNodeIds.size > existing.visitedNodeIds.size -> r
                    existing.visitedNodeIds.size > r.visitedNodeIds.size -> existing
                    r.lootCollectedCount > existing.lootCollectedCount -> r
                    else -> existing
                }
                map[r.runId] = winner.copy(
                    visitedNodeIds = visitedUnion,
                    lootCollectedCount = maxOf(existing.lootCollectedCount, r.lootCollectedCount),
                    skillPointsEarned = maxOf(existing.skillPointsEarned, r.skillPointsEarned),
                    availableSteps = maxOf(existing.availableSteps, r.availableSteps),
                    graphJson = winner.graphJson ?: existing.graphJson ?: r.graphJson
                )
            }
        }
        return map.values.sortedWith(compareBy<DungeonRunBackupDto> { it.weekIndex }.thenBy { it.runId })
    }

    private fun mergeSkills(
        local: List<SkillUnlockBackupDto>,
        remote: List<SkillUnlockBackupDto>
    ): List<SkillUnlockBackupDto> {
        val map = LinkedHashMap<String, SkillUnlockBackupDto>()
        for (s in local + remote) {
            val existing = map[s.skillId]
            if (existing == null || s.unlockedAtEpochMs < existing.unlockedAtEpochMs) {
                map[s.skillId] = s
            }
        }
        return map.values.sortedBy { it.skillId }
    }

    private fun mergeStories(
        local: List<StoryUnlockBackupDto>,
        remote: List<StoryUnlockBackupDto>
    ): List<StoryUnlockBackupDto> {
        val map = LinkedHashMap<String, StoryUnlockBackupDto>()
        for (s in local + remote) {
            val existing = map[s.storyId]
            if (existing == null || s.unlockedAtEpochMs < existing.unlockedAtEpochMs) {
                map[s.storyId] = s
            }
        }
        return map.values.sortedBy { it.storyId }
    }

    private fun mergeBoons(
        local: List<OwnedBoonBackupDto>,
        remote: List<OwnedBoonBackupDto>
    ): List<OwnedBoonBackupDto> {
        val map = LinkedHashMap<String, OwnedBoonBackupDto>()
        for (b in local + remote) {
            val existing = map[b.boonId]
            if (existing == null || b.draftedAtEpochMs < existing.draftedAtEpochMs) {
                map[b.boonId] = b
            }
        }
        return map.values.sortedBy { it.boonId }
    }
}
