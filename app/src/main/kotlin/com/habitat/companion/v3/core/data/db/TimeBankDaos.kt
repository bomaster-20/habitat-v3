package com.habitat.companion.v3.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TimeBankEntryDao {
    @Query("SELECT * FROM time_bank_entries ORDER BY epochMs DESC")
    fun observeAll(): Flow<List<TimeBankEntryEntity>>

    @Query("SELECT * FROM time_bank_entries ORDER BY epochMs DESC")
    suspend fun getAllOnce(): List<TimeBankEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: TimeBankEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<TimeBankEntryEntity>)

    @Query("DELETE FROM time_bank_entries WHERE isSyntheticDev = 1")
    suspend fun deleteSyntheticDevEntries(): Int

    @Query("DELETE FROM time_bank_entries")
    suspend fun deleteAll()
}

@Dao
interface ActiveBumSessionDao {
    @Query("SELECT * FROM active_bum_sessions ORDER BY startedAtEpochMs DESC LIMIT 1")
    fun observeActive(): Flow<ActiveBumSessionEntity?>

    @Query("SELECT * FROM active_bum_sessions ORDER BY startedAtEpochMs DESC LIMIT 1")
    suspend fun getActiveOnce(): ActiveBumSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: ActiveBumSessionEntity)

    @Query("DELETE FROM active_bum_sessions WHERE sessionId = :sessionId")
    suspend fun deleteById(sessionId: String)

    @Query("DELETE FROM active_bum_sessions WHERE isSyntheticDev = 1")
    suspend fun deleteSyntheticDevSessions(): Int

    @Query("DELETE FROM active_bum_sessions")
    suspend fun deleteAll()
}

@Dao
interface FreeWeekdayPassDao {
    @Query("SELECT * FROM free_weekday_passes ORDER BY grantedAtEpochMs DESC")
    fun observeAll(): Flow<List<FreeWeekdayPassEntity>>

    @Query("SELECT * FROM free_weekday_passes ORDER BY grantedAtEpochMs DESC")
    suspend fun getAllOnce(): List<FreeWeekdayPassEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pass: FreeWeekdayPassEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(passes: List<FreeWeekdayPassEntity>)

    @Query("DELETE FROM free_weekday_passes WHERE isSyntheticDev = 1")
    suspend fun deleteSyntheticDevPasses(): Int

    @Query("DELETE FROM free_weekday_passes")
    suspend fun deleteAll()
}
