package com.habitat.companion.v3.ui

import com.habitat.companion.v3.core.domain.integration.WorkoutSessionSummary
import com.habitat.companion.v3.integration.anki.AnkiSyncResult
import com.habitat.companion.v3.integration.calendar.CalendarSyncResult
import com.habitat.companion.v3.integration.curbox.CurboxInstallation
import com.habitat.companion.v3.integration.curbox.CurboxSyncResult
import com.habitat.companion.v3.integration.financealerts.FinanceSmsScanResult
import com.habitat.companion.v3.integration.healthconnect.HealthConnectSyncResult
import com.habitat.companion.v3.integration.tasks.TasksSyncResult

data class SpokeDashboardState(
    val curboxInstallations: List<CurboxInstallation> = emptyList(),
    val selectedCurboxPackage: String? = null,
    val curboxResult: CurboxSyncResult? = null,
    val ankiResult: AnkiSyncResult? = null,
    val ankiDeltaToday: Long = 0L,
    val tasksResult: TasksSyncResult? = null,
    val calendarResult: CalendarSyncResult? = null,
    val healthResult: HealthConnectSyncResult? = null,
    val workoutSessions: List<WorkoutSessionSummary> = emptyList(),
    val lastWorkoutImportStatus: String? = null,
    val lastFinanceSmsResult: FinanceSmsScanResult? = null,
    val isSyncing: Boolean = false
)
