package com.habitat.companion.v3.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FrictionQuoteDao {
    @Query("SELECT * FROM friction_quotes ORDER BY pool ASC, sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<FrictionQuoteEntity>>

    @Query("SELECT * FROM friction_quotes ORDER BY pool ASC, sortOrder ASC, id ASC")
    suspend fun getAllOnce(): List<FrictionQuoteEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(quotes: List<FrictionQuoteEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(quote: FrictionQuoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(quotes: List<FrictionQuoteEntity>)

    @Query("DELETE FROM friction_quotes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM friction_quotes")
    suspend fun deleteAll()
}

@Dao
interface RuleBreakRecordDao {
    @Query("SELECT * FROM rule_break_records ORDER BY epochMs DESC")
    fun observeAll(): Flow<List<RuleBreakRecordEntity>>

    @Query("SELECT * FROM rule_break_records ORDER BY epochMs DESC")
    suspend fun getAllOnce(): List<RuleBreakRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: RuleBreakRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<RuleBreakRecordEntity>)

    @Query("DELETE FROM rule_break_records WHERE isSyntheticDev = 1")
    suspend fun deleteSyntheticDevRecords(): Int

    @Query("DELETE FROM rule_break_records")
    suspend fun deleteAll()
}

@Dao
interface FrictionCooldownDao {
    @Query("SELECT * FROM friction_cooldowns ORDER BY cooldownUntilEpochMs DESC")
    fun observeAll(): Flow<List<FrictionCooldownEntity>>

    @Query("SELECT * FROM friction_cooldowns WHERE ruleId = :ruleId LIMIT 1")
    suspend fun getByRuleId(ruleId: String): FrictionCooldownEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(cooldown: FrictionCooldownEntity)

    @Query("DELETE FROM friction_cooldowns WHERE isSyntheticDev = 1")
    suspend fun deleteSyntheticDevCooldowns(): Int

    @Query("DELETE FROM friction_cooldowns")
    suspend fun deleteAll()
}
