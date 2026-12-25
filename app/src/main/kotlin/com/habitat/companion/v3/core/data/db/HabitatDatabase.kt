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
        TaskSubtaskEntity::class
    ],
    version = 4,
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

        @Volatile
        private var instance: HabitatDatabase? = null

        fun getInstance(context: Context): HabitatDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    HabitatDatabase::class.java,
                    "habitat_v3.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
    }
}
