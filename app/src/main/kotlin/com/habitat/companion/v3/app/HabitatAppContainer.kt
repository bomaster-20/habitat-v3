package com.habitat.companion.v3.app

import android.content.Context
import com.habitat.companion.v3.core.data.ai.GeminiRewardEvaluator
import com.habitat.companion.v3.core.data.db.HabitatDatabase
import com.habitat.companion.v3.core.data.db.HabitatRepository
import com.habitat.companion.v3.core.data.db.RoomHabitatRepository
import com.habitat.companion.v3.core.data.preferences.AppPreferencesRepository
import com.habitat.companion.v3.core.data.preferences.DataStoreAppPreferencesRepository
import com.habitat.companion.v3.core.data.security.LocalSecretVault
import com.habitat.companion.v3.core.domain.bus.DefaultHabitatEventBus
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.integration.anki.AndroidAnkiGateway
import com.habitat.companion.v3.integration.anki.AnkiGateway
import com.habitat.companion.v3.integration.calendar.AndroidCalendarGateway
import com.habitat.companion.v3.integration.calendar.CalendarGateway
import com.habitat.companion.v3.integration.curbox.AndroidCurboxGateway
import com.habitat.companion.v3.integration.curbox.CurboxGateway
import com.habitat.companion.v3.integration.financealerts.AndroidFinanceSmsScanner
import com.habitat.companion.v3.integration.fitness.AndroidFitnessGateway
import com.habitat.companion.v3.integration.fitness.FitnessGateway
import com.habitat.companion.v3.integration.healthconnect.AndroidHealthConnectGateway
import com.habitat.companion.v3.integration.healthconnect.HealthConnectGateway
import com.habitat.companion.v3.integration.tasks.AndroidTasksGateway
import com.habitat.companion.v3.integration.tasks.TasksGateway

/**
 * Lightweight manual dependency container keeping process-scoped singletons
 * (including the single shared [HabitatEventBus]) cleanly out of `MainActivity`.
 */
class HabitatAppContainer(context: Context) {
    private val appContext = context.applicationContext

    val preferencesRepository: AppPreferencesRepository =
        DataStoreAppPreferencesRepository(appContext)
    val database: HabitatDatabase = HabitatDatabase.getInstance(appContext)
    val habitatRepository: HabitatRepository =
        RoomHabitatRepository(database, preferencesRepository)
    val eventBus: HabitatEventBus = DefaultHabitatEventBus()

    val secretVault: LocalSecretVault = LocalSecretVault(appContext)
    val geminiRewardEvaluator: GeminiRewardEvaluator = GeminiRewardEvaluator()

    val curboxGateway: CurboxGateway = AndroidCurboxGateway(appContext)
    val ankiGateway: AnkiGateway = AndroidAnkiGateway(appContext)
    val tasksGateway: TasksGateway = AndroidTasksGateway(appContext)
    val calendarGateway: CalendarGateway = AndroidCalendarGateway(appContext)
    val fitnessGateway: FitnessGateway = AndroidFitnessGateway(appContext)
    val healthConnectGateway: HealthConnectGateway = AndroidHealthConnectGateway(appContext)
    val financeSmsScanner: AndroidFinanceSmsScanner = AndroidFinanceSmsScanner(appContext)

    val spokeCoordinator: HabitatSpokeCoordinator = HabitatSpokeCoordinator(
        repository = habitatRepository,
        eventBus = eventBus,
        curboxGateway = curboxGateway,
        ankiGateway = ankiGateway,
        tasksGateway = tasksGateway,
        calendarGateway = calendarGateway,
        fitnessGateway = fitnessGateway,
        healthConnectGateway = healthConnectGateway,
        financeSmsScanner = financeSmsScanner
    )

    val backupCoordinator: HabitatBackupCoordinator = HabitatBackupCoordinator(
        appContext = appContext,
        repository = habitatRepository
    )

    companion object {
        @Volatile
        private var instance: HabitatAppContainer? = null

        fun getInstance(context: Context): HabitatAppContainer =
            instance ?: synchronized(this) {
                instance ?: HabitatAppContainer(context).also { instance = it }
            }
    }
}
