package com.habitat.companion.v3.core.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.habitat.companion.v3.core.domain.timebank.ActiveBumSession
import com.habitat.companion.v3.core.domain.timebank.FreeWeekdayPassRecord
import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntry
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntryType

@Entity(
    tableName = "time_bank_entries",
    indices = [
        Index(value = ["localDateIso"], name = "idx_tb_entries_localDateIso"),
        Index(value = ["isSyntheticDev"], name = "idx_tb_entries_isSyntheticDev"),
        Index(value = ["referenceId"], name = "idx_tb_entries_referenceId")
    ]
)
data class TimeBankEntryEntity(
    @PrimaryKey val id: String,
    val epochMs: Long,
    val localDateIso: String,
    val type: String,
    val category: String,
    val deltaMinutes: Int,
    val note: String,
    val referenceId: String?,
    val isSyntheticDev: Boolean
) {
    fun toDomain(): TimeBankEntry = TimeBankEntry(
        id = id,
        epochMs = epochMs,
        localDateIso = localDateIso,
        type = TimeBankEntryType.entries.firstOrNull { it.name == type } ?: TimeBankEntryType.NON_STUDY_EARN,
        category = TimeBankCategory.entries.firstOrNull { it.name == category } ?: TimeBankCategory.SYSTEM,
        deltaMinutes = deltaMinutes,
        note = note,
        referenceId = referenceId,
        isSyntheticDev = isSyntheticDev
    )

    companion object {
        fun fromDomain(entry: TimeBankEntry): TimeBankEntryEntity = TimeBankEntryEntity(
            id = entry.id,
            epochMs = entry.epochMs,
            localDateIso = entry.localDateIso,
            type = entry.type.name,
            category = entry.category.name,
            deltaMinutes = entry.deltaMinutes,
            note = entry.note,
            referenceId = entry.referenceId,
            isSyntheticDev = entry.isSyntheticDev
        )
    }
}

@Entity(
    tableName = "active_bum_sessions",
    indices = [
        Index(value = ["isSyntheticDev"], name = "idx_active_bum_isSyntheticDev")
    ]
)
data class ActiveBumSessionEntity(
    @PrimaryKey val sessionId: String,
    val plannedMinutes: Int,
    val startedAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val spentEntryId: String,
    val isSyntheticDev: Boolean
) {
    fun toDomain(): ActiveBumSession = ActiveBumSession(
        sessionId = sessionId,
        plannedMinutes = plannedMinutes,
        startedAtEpochMs = startedAtEpochMs,
        expiresAtEpochMs = expiresAtEpochMs,
        spentEntryId = spentEntryId,
        isSyntheticDev = isSyntheticDev
    )

    companion object {
        fun fromDomain(session: ActiveBumSession): ActiveBumSessionEntity = ActiveBumSessionEntity(
            sessionId = session.sessionId,
            plannedMinutes = session.plannedMinutes,
            startedAtEpochMs = session.startedAtEpochMs,
            expiresAtEpochMs = session.expiresAtEpochMs,
            spentEntryId = session.spentEntryId,
            isSyntheticDev = session.isSyntheticDev
        )
    }
}

@Entity(
    tableName = "free_weekday_passes",
    indices = [
        Index(value = ["localDateIso"], name = "idx_fwp_localDateIso"),
        Index(value = ["isSyntheticDev"], name = "idx_fwp_isSyntheticDev")
    ]
)
data class FreeWeekdayPassEntity(
    @PrimaryKey val id: String,
    val localDateIso: String,
    val grantedAtEpochMs: Long,
    val source: String,
    val isSyntheticDev: Boolean
) {
    fun toDomain(): FreeWeekdayPassRecord = FreeWeekdayPassRecord(
        id = id,
        localDateIso = localDateIso,
        grantedAtEpochMs = grantedAtEpochMs,
        source = source,
        isSyntheticDev = isSyntheticDev
    )

    companion object {
        fun fromDomain(record: FreeWeekdayPassRecord): FreeWeekdayPassEntity = FreeWeekdayPassEntity(
            id = record.id,
            localDateIso = record.localDateIso,
            grantedAtEpochMs = record.grantedAtEpochMs,
            source = record.source,
            isSyntheticDev = record.isSyntheticDev
        )
    }
}
