package com.habitat.companion.v3.core.domain.rpg

import com.habitat.companion.v3.core.data.backup.BackupCodec
import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.data.backup.HabitatTaskBackupDto
import com.habitat.companion.v3.core.data.backup.TaskSubtaskBackupDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtasksAndRewardOverrideTest {

    @Test
    fun subtaskToggle_isIdempotentAndUpdatesProgressFraction() {
        val task = HabitatTask(
            id = "t1",
            title = "Write lab report",
            subtasks = listOf(
                TaskSubtask(id = "s1", title = "Draft outline"),
                TaskSubtask(id = "s2", title = "Add plots")
            )
        )
        assertEquals(0f, task.subtaskCompletionFraction, 0.001f)

        val (afterFirst, changed1) = BossDamageEngine.toggleSubtaskIdempotent(task, "s1", true, 1000L)
        assertTrue(changed1)
        assertEquals(1, afterFirst.completedSubtaskCount)
        assertEquals(0.5f, afterFirst.subtaskCompletionFraction, 0.001f)
        assertEquals(1000L, afterFirst.subtasks.first { it.id == "s1" }.completedAtEpochMs)

        // Re-toggling same subtask completed=true is a no-op (idempotent)
        val (afterRepeat, changed2) = BossDamageEngine.toggleSubtaskIdempotent(afterFirst, "s1", true, 2000L)
        assertFalse(changed2)
        assertEquals(1000L, afterRepeat.subtasks.first { it.id == "s1" }.completedAtEpochMs)
        assertEquals(1, afterRepeat.completedSubtaskCount)

        // Unchecking clears completedAtEpochMs cleanly
        val (afterUncheck, changed3) = BossDamageEngine.toggleSubtaskIdempotent(afterRepeat, "s1", false, 3000L)
        assertFalse(changed3)
        assertEquals(0, afterUncheck.completedSubtaskCount)
        assertNull(afterUncheck.subtasks.first { it.id == "s1" }.completedAtEpochMs)
    }

    @Test
    fun calculateDamage_usesValidOverrideAndFallsBackWhenInvalidOrNull() {
        val valid = HabitatTask(id = "1", title = "Custom", isFrog = false, isPr = false, evaluatedDamageOverride = 37)
        assertEquals(37, BossDamageEngine.calculateDamage(valid))

        val edgeMin = valid.copy(evaluatedDamageOverride = 5)
        val edgeMax = valid.copy(evaluatedDamageOverride = 45)
        assertEquals(5, BossDamageEngine.calculateDamage(edgeMin))
        assertEquals(45, BossDamageEngine.calculateDamage(edgeMax))

        val frogNull = HabitatTask(id = "2", title = "Frog", isFrog = true, isPr = false, evaluatedDamageOverride = null)
        assertEquals(BossDamageEngine.FROG_CRIT_DAMAGE, BossDamageEngine.calculateDamage(frogNull))

        val tooHigh = frogNull.copy(evaluatedDamageOverride = 999)
        val tooLow = frogNull.copy(evaluatedDamageOverride = 4)
        val negative = frogNull.copy(evaluatedDamageOverride = -5)
        assertEquals(BossDamageEngine.FROG_CRIT_DAMAGE, BossDamageEngine.calculateDamage(tooHigh))
        assertEquals(BossDamageEngine.FROG_CRIT_DAMAGE, BossDamageEngine.calculateDamage(tooLow))
        assertEquals(BossDamageEngine.FROG_CRIT_DAMAGE, BossDamageEngine.calculateDamage(negative))
    }

    @Test
    fun backupRoundTrip_preservesSubtasksAndRewardFields_andDecodesLegacySchemaV1() {
        val dto = HabitatBackupDto(
            schemaVersion = 1,
            tasks = listOf(
                HabitatTaskBackupDto(
                    id = "t1",
                    title = "DIG206 Lab",
                    tag = "DIG206",
                    isFrog = true,
                    isPr = false,
                    completed = false,
                    createdAtEpochMs = 100L,
                    subtasks = listOf(
                        TaskSubtaskBackupDto(id = "s1", title = "Part A", isCompleted = true, completedAtEpochMs = 150L),
                        TaskSubtaskBackupDto(id = "s2", title = "Part B", isCompleted = false)
                    ),
                    evaluatedDamageOverride = 28,
                    evaluatedXp = 52,
                    evaluationReason = "Two-part lab with synthesis."
                )
            )
        )

        val encoded = BackupCodec.exportToJson(dto)
        val decoded = BackupCodec.importFromJson(encoded).getOrThrow()
        val task = decoded.tasks.single().toDomain()
        assertEquals(2, task.subtasks.size)
        assertEquals(1, task.completedSubtaskCount)
        assertEquals(28, task.evaluatedDamageOverride)
        assertEquals(52, task.evaluatedXp)
        assertEquals("Two-part lab with synthesis.", task.evaluationReason)

        // Legacy schemaVersion=1 backup JSON without subtasks or reward fields
        val legacyJson = """
            {
              "schemaVersion": 1,
              "themeMode": "AMOLED_DARK",
              "tasks": [
                {
                  "id": "legacy1",
                  "title": "Old task",
                  "tag": "",
                  "isFrog": false,
                  "isPr": true,
                  "completed": false,
                  "completedAtEpochMs": null,
                  "createdAtEpochMs": 42
                }
              ],
              "bossStates": [],
              "relicRewards": [],
              "parsedTransactions": []
            }
        """.trimIndent()
        val legacyTask = BackupCodec.importFromJson(legacyJson).getOrThrow().tasks.single().toDomain()
        assertTrue(legacyTask.subtasks.isEmpty())
        assertNull(legacyTask.evaluatedDamageOverride)
        assertNull(legacyTask.evaluatedXp)
        assertNull(legacyTask.evaluationReason)
        assertEquals(BossDamageEngine.PR_CRIT_DAMAGE, BossDamageEngine.calculateDamage(legacyTask))
    }
}
