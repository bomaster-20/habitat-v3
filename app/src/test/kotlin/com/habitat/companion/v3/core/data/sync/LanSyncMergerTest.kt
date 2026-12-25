package com.habitat.companion.v3.core.data.sync

import com.habitat.companion.v3.core.data.backup.BossStateBackupDto
import com.habitat.companion.v3.core.data.backup.DungeonRunBackupDto
import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.data.backup.HabitatTaskBackupDto
import com.habitat.companion.v3.core.data.backup.OwnedBoonBackupDto
import com.habitat.companion.v3.core.data.backup.ParsedTransactionBackupDto
import com.habitat.companion.v3.core.data.backup.SkillUnlockBackupDto
import com.habitat.companion.v3.core.data.backup.TaskSubtaskBackupDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanSyncMergerTest {

    @Test
    fun merge_isDeterministicAndPreservesSubtasksUnlocksAndDedupsTransactions() {
        val local = HabitatBackupDto(
            tasks = listOf(
                HabitatTaskBackupDto(
                    id = "t1",
                    title = "Pathology Lecture",
                    isFrog = true,
                    isPr = false,
                    completed = false,
                    createdAtEpochMs = 1_000L,
                    subtasks = listOf(TaskSubtaskBackupDto("s1", "Notes", isCompleted = true, completedAtEpochMs = 2_000L))
                )
            ),
            bossStates = listOf(
                BossStateBackupDto("b1", "Warden", 20000L, maxHp = 200, currentHp = 150, defeated = false, resetCount = 0)
            ),
            parsedTransactions = listOf(
                ParsedTransactionBackupDto(15000L, "EGP", "DEBIT", "INSTAPAY", "Cafe Nile", 1_000_000L, "hash_a")
            ),
            dungeonRuns = listOf(
                DungeonRunBackupDto("run1", 42L, 1, "b1", "n1", listOf("start", "n1"), availableSteps = 1)
            ),
            skillUnlocks = listOf(SkillUnlockBackupDto("sk1", 5_000L))
        )

        val remote = HabitatBackupDto(
            tasks = listOf(
                HabitatTaskBackupDto(
                    id = "t1",
                    title = "Pathology Lecture",
                    isFrog = true,
                    isPr = false,
                    completed = true,
                    completedAtEpochMs = 5_000L,
                    createdAtEpochMs = 1_000L,
                    subtasks = listOf(TaskSubtaskBackupDto("s2", "Anki deck", isCompleted = false))
                ),
                HabitatTaskBackupDto(
                    id = "t2",
                    title = "Honor Pad task",
                    isFrog = false,
                    isPr = true,
                    completed = false,
                    createdAtEpochMs = 3_000L
                )
            ),
            bossStates = listOf(
                BossStateBackupDto("b1", "Warden", 20000L, maxHp = 200, currentHp = 80, defeated = false, resetCount = 0)
            ),
            parsedTransactions = listOf(
                // Same logical alert 2 minutes later with different hash -> sliding window must collapse it!
                ParsedTransactionBackupDto(15000L, "EGP", "DEBIT", "INSTAPAY", "cafe nile", 1_120_000L, "hash_b"),
                ParsedTransactionBackupDto(25000L, "EGP", "DEBIT", "TELDA", "Metro", 2_000_000L, "hash_c")
            ),
            dungeonRuns = listOf(
                DungeonRunBackupDto("run1", 42L, 1, "b1", "n2", listOf("start", "n1", "n2"), availableSteps = 2, lootCollectedCount = 1)
            ),
            ownedBoons = listOf(OwnedBoonBackupDto("boon1", "run1", 6_000L))
        )

        val merged1 = LanSyncMerger.merge(local, remote)
        val merged2 = LanSyncMerger.merge(remote, local)

        assertEquals(2, merged1.merged.tasks.size)
        val t1 = merged1.merged.tasks.first { it.id == "t1" }
        assertTrue(t1.completed)
        assertEquals(2, t1.subtasks.size)

        // Earned boss damage preserved
        assertEquals(80, merged1.merged.bossStates.first().currentHp)

        // Sliding window collapsed duplicate transaction
        assertEquals(2, merged1.merged.parsedTransactions.size)
        assertEquals(1, merged1.stats.collapsedDuplicateTransactions)

        // Dungeon run & unlocks unioned
        val run = merged1.merged.dungeonRuns.first()
        assertEquals(listOf("start", "n1", "n2"), run.visitedNodeIds)
        assertEquals(1, run.lootCollectedCount)
        assertEquals(1, merged1.merged.skillUnlocks.size)
        assertEquals(1, merged1.merged.ownedBoons.size)

        // Order-independent determinism
        assertEquals(merged1.merged.tasks, merged2.merged.tasks)
        assertEquals(merged1.merged.bossStates, merged2.merged.bossStates)
        assertEquals(merged1.merged.parsedTransactions, merged2.merged.parsedTransactions)
    }
}
