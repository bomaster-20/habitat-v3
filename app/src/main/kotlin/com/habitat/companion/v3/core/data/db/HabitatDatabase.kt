package com.habitat.companion.v3.core.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        HabitatTaskEntity::class,
        BossStateEntity::class,
        RelicRewardEntity::class,
        ParsedTransactionEntity::class,
        SpokeSyncStateEntity::class,
        ActivityEventEntity::class,
        WorkoutSessionEntity::class,
        TaskSubtaskEntity::class,
        DungeonRunEntity::class,
        SkillUnlockEntity::class,
        StoryUnlockEntity::class,
        OwnedBoonEntity::class,
        TimeBankEntryEntity::class,
        ActiveBumSessionEntity::class,
        FreeWeekdayPassEntity::class,
        FrictionQuoteEntity::class,
        RuleBreakRecordEntity::class,
        FrictionCooldownEntity::class
    ],
    version = 6,
    exportSchema = true
)
abstract class HabitatDatabase : RoomDatabase() {
    abstract fun taskDao(): HabitatTaskDao
    abstract fun taskSubtaskDao(): TaskSubtaskDao
    abstract fun bossStateDao(): BossStateDao
    abstract fun relicRewardDao(): RelicRewardDao
    abstract fun parsedTransactionDao(): ParsedTransactionDao
    abstract fun spokeSyncStateDao(): SpokeSyncStateDao
    abstract fun activityEventDao(): ActivityEventDao
    abstract fun workoutSessionDao(): WorkoutSessionDao
    abstract fun dungeonRunDao(): DungeonRunDao
    abstract fun skillUnlockDao(): SkillUnlockDao
    abstract fun storyUnlockDao(): StoryUnlockDao
    abstract fun ownedBoonDao(): OwnedBoonDao
    abstract fun timeBankEntryDao(): TimeBankEntryDao
    abstract fun activeBumSessionDao(): ActiveBumSessionDao
    abstract fun freeWeekdayPassDao(): FreeWeekdayPassDao
    abstract fun frictionQuoteDao(): FrictionQuoteDao
    abstract fun ruleBreakRecordDao(): RuleBreakRecordDao
    abstract fun frictionCooldownDao(): FrictionCooldownDao

    companion object {
        /**
         * Explicit, lossless migration from schema v1 -> v2 (ZERO destructive fallbacks).
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `boss_states` ADD COLUMN `startDateEpochMs` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "UPDATE `boss_states` SET `startDateEpochMs` = `weekStartEpochDay` * 86400000 WHERE `startDateEpochMs` = 0"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `spoke_sync_state` (
                        `spokeId` TEXT NOT NULL,
                        `lastSyncedEpochMs` INTEGER NOT NULL,
                        `lastDateEpochDay` INTEGER NOT NULL,
                        `lastMetricCount` INTEGER NOT NULL,
                        `appliedDeltaToday` INTEGER NOT NULL,
                        `lastCursorHash` TEXT NOT NULL,
                        PRIMARY KEY(`spokeId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `activity_events` (
                        `id` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `epochDay` INTEGER NOT NULL,
                        `count` INTEGER NOT NULL,
                        `recordedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Explicit, lossless migration from schema v2 -> v3 (ZERO destructive fallbacks).
         * - Adds parsed_transactions.normalizedMerchant (backfilled lower/trimmed) + sliding-window index idx_tx_sliding_window.
         * - Creates workout_sessions for idempotent openGym SAF JSON imports.
         */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `parsed_transactions` ADD COLUMN `normalizedMerchant` TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "UPDATE `parsed_transactions` SET `normalizedMerchant` = lower(trim(`merchantOrCounterparty`)) WHERE `normalizedMerchant` = ''"
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `idx_tx_sliding_window`
                    ON `parsed_transactions` (`source`, `direction`, `amountMinorUnits`, `currency`, `normalizedMerchant`, `timestampEpochMs`)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workout_sessions` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `dateIso` TEXT NOT NULL,
                        `startedAtEpochMs` INTEGER NOT NULL,
                        `durationMin` INTEGER NOT NULL,
                        `setCount` INTEGER NOT NULL,
                        `totalVolumeKg` REAL NOT NULL,
                        `prCount` INTEGER NOT NULL,
                        `importedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Explicit, lossless migration from schema v3 -> v4 (ZERO destructive fallbacks).
         * - Adds nullable reward evaluation columns on `tasks`.
         * - Creates `task_subtasks` with CASCADE FK on `tasks(id)` and `taskId` index.
         */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `evaluatedDamageOverride` INTEGER")
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `evaluatedXp` INTEGER")
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `evaluationReason` TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `task_subtasks` (
                        `id` TEXT NOT NULL,
                        `taskId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `completedAtEpochMs` INTEGER,
                        `position` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_task_subtasks_taskId` ON `task_subtasks` (`taskId`)"
                )
            }
        }

        /**
         * Explicit, lossless migration from schema v4 -> v5 (ZERO destructive fallbacks).
         * Adds `dungeon_runs`, `skill_unlocks`, `story_unlocks`, and `owned_boons`.
         */
        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `dungeon_runs` (
                        `runId` TEXT NOT NULL,
                        `seed` INTEGER NOT NULL,
                        `weekIndex` INTEGER NOT NULL,
                        `bossId` TEXT,
                        `currentNodeId` TEXT NOT NULL,
                        `visitedNodeIdsJson` TEXT NOT NULL,
                        `availableSteps` INTEGER NOT NULL,
                        `lootCollectedCount` INTEGER NOT NULL,
                        `isBossDefeated` INTEGER NOT NULL,
                        `startedAtEpochMs` INTEGER NOT NULL,
                        `skillPointsEarned` INTEGER NOT NULL,
                        `graphJson` TEXT,
                        PRIMARY KEY(`runId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `skill_unlocks` (
                        `skillId` TEXT NOT NULL,
                        `unlockedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`skillId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `story_unlocks` (
                        `storyId` TEXT NOT NULL,
                        `runId` TEXT,
                        `unlockedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`storyId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `owned_boons` (
                        `boonId` TEXT NOT NULL,
                        `runId` TEXT,
                        `draftedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`boonId`)
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Explicit, lossless migration from schema v5 -> v6 (ZERO destructive fallbacks).
         * Adds Wave 1B Time Bank tables (`time_bank_entries`, `active_bum_sessions`, `free_weekday_passes`)
         * and Anti-Bum Friction tables (`friction_quotes`, `rule_break_records`, `friction_cooldowns`).
         */
        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `time_bank_entries` (
                        `id` TEXT NOT NULL,
                        `epochMs` INTEGER NOT NULL,
                        `localDateIso` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `deltaMinutes` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `referenceId` TEXT,
                        `isSyntheticDev` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `idx_tb_entries_localDateIso` ON `time_bank_entries` (`localDateIso`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `idx_tb_entries_isSyntheticDev` ON `time_bank_entries` (`isSyntheticDev`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `idx_tb_entries_referenceId` ON `time_bank_entries` (`referenceId`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `active_bum_sessions` (
                        `sessionId` TEXT NOT NULL,
                        `plannedMinutes` INTEGER NOT NULL,
                        `startedAtEpochMs` INTEGER NOT NULL,
                        `expiresAtEpochMs` INTEGER NOT NULL,
                        `spentEntryId` TEXT NOT NULL,
                        `isSyntheticDev` INTEGER NOT NULL,
                        PRIMARY KEY(`sessionId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `idx_active_bum_isSyntheticDev` ON `active_bum_sessions` (`isSyntheticDev`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `free_weekday_passes` (
                        `id` TEXT NOT NULL,
                        `localDateIso` TEXT NOT NULL,
                        `grantedAtEpochMs` INTEGER NOT NULL,
                        `source` TEXT NOT NULL,
                        `isSyntheticDev` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `idx_fwp_localDateIso` ON `free_weekday_passes` (`localDateIso`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `idx_fwp_isSyntheticDev` ON `free_weekday_passes` (`isSyntheticDev`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `friction_quotes` (
                        `id` TEXT NOT NULL,
                        `pool` TEXT NOT NULL,
                        `text` TEXT NOT NULL,
                        `emoji` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `isBuiltIn` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `idx_friction_quotes_pool` ON `friction_quotes` (`pool`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `rule_break_records` (
                        `id` TEXT NOT NULL,
                        `ruleId` TEXT NOT NULL,
                        `severity` TEXT NOT NULL,
                        `epochMs` INTEGER NOT NULL,
                        `quoteShown` TEXT NOT NULL,
                        `typedQuoteUsed` TEXT,
                        `cooldownUntilEpochMs` INTEGER,
                        `debtMinutesApplied` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `isSyntheticDev` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `idx_rule_breaks_ruleId` ON `rule_break_records` (`ruleId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `idx_rule_breaks_isSyntheticDev` ON `rule_break_records` (`isSyntheticDev`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `friction_cooldowns` (
                        `ruleId` TEXT NOT NULL,
                        `cooldownUntilEpochMs` INTEGER NOT NULL,
                        `reason` TEXT NOT NULL,
                        `isSyntheticDev` INTEGER NOT NULL,
                        PRIMARY KEY(`ruleId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `idx_friction_cooldowns_isSyntheticDev` ON `friction_cooldowns` (`isSyntheticDev`)"
                )
            }
        }

        @Volatile
        private var instance: HabitatDatabase? = null

        fun getInstance(context: Context): HabitatDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    HabitatDatabase::class.java,
                    "habitat_v3.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6
                    )
                    .build()
                    .also { instance = it }
            }
    }
}
