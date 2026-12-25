package com.habitat.companion.v3.core.data.timebank

import com.habitat.companion.v3.core.domain.timebank.EarnOutcome
import com.habitat.companion.v3.core.domain.timebank.FreeWeekdayEligibility
import com.habitat.companion.v3.core.domain.timebank.FreeWeekdayPassRecord
import com.habitat.companion.v3.core.domain.timebank.RelockOutcome
import com.habitat.companion.v3.core.domain.timebank.SpendOutcome
import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import com.habitat.companion.v3.core.domain.timebank.TimeBankConfig
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntry
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntryType
import com.habitat.companion.v3.core.domain.timebank.TimeBankSnapshot
import kotlinx.coroutines.flow.Flow
import java.time.ZoneId

/**
 * Dedicated repository API for the Time Bank ledger and active Bum Time sessions.
 * Kept isolated from `RoomHabitatRepository` per the Anti-Spaghetti contract.
 */
interface TimeBankRepository {
    val config: Flow<TimeBankConfig>
    fun observeSnapshot(
        nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Flow<TimeBankSnapshot>

    fun observeEntries(): Flow<List<TimeBankEntry>>
    fun observeFreeWeekdayPasses(): Flow<List<FreeWeekdayPassRecord>>

    suspend fun updateConfig(config: TimeBankConfig)

    suspend fun earn(
        type: TimeBankEntryType,
        category: TimeBankCategory,
        requestedMinutes: Int,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        note: String = "",
        referenceId: String? = null,
        routeToDebtFirst: Boolean = true,
        debtPaydownMultiplier: Double = 1.0,
        routeToPiggyBank: Boolean = false,
        isSyntheticDev: Boolean = false
    ): EarnOutcome

    suspend fun earnFromFocus(
        completedFocusMinutes: Int,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        referenceId: String? = null,
        isSyntheticDev: Boolean = false
    ): EarnOutcome

    suspend fun startBumSession(
        plannedMinutes: Int,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        authorizedOverride: Boolean = false,
        note: String = "Bum Time session",
        isSyntheticDev: Boolean = false
    ): SpendOutcome

    suspend fun earlyRelock(
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): RelockOutcome

    suspend fun grantFreeWeekdayPass(
        isExamWeek: Boolean,
        allCurrentWeekRequiredTasksDone: Boolean,
        hasUnresolvedRuleBreakCooldown: Boolean,
        source: String,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        isSyntheticDev: Boolean = false
    ): FreeWeekdayEligibility

    suspend fun recordRuleBreakPenalty(
        penaltyMinutes: Int,
        reason: String,
        referenceId: String? = null,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        isDebt: Boolean = false,
        isSyntheticDev: Boolean = false
    ): TimeBankEntry

    suspend fun appendEntry(entry: TimeBankEntry)

    suspend fun clearSyntheticDevEntries(): Int
}
