package com.habitat.companion.v3.app

import android.content.Context
import com.habitat.companion.v3.core.data.ai.AiPreferencesStore
import com.habitat.companion.v3.core.data.ai.DataStoreAiPreferencesStore
import com.habitat.companion.v3.core.data.ai.GeminiApiClient
import com.habitat.companion.v3.core.data.ai.GeminiRewardEvaluator
import com.habitat.companion.v3.core.data.db.HabitatDatabase
import com.habitat.companion.v3.core.data.db.HabitatRepository
import com.habitat.companion.v3.core.data.db.RoomHabitatRepository
import com.habitat.companion.v3.core.data.friction.FrictionRepository
import com.habitat.companion.v3.core.data.friction.RoomFrictionRepository
import com.habitat.companion.v3.core.data.onboarding.DataStoreOnboardingRepository
import com.habitat.companion.v3.core.data.onboarding.OnboardingRepository
import com.habitat.companion.v3.core.data.preferences.AppPreferencesRepository
import com.habitat.companion.v3.core.data.preferences.DataStoreAppPreferencesRepository
import com.habitat.companion.v3.core.data.security.LocalSecretVault
import com.habitat.companion.v3.core.data.timebank.RoomTimeBankRepository
import com.habitat.companion.v3.core.data.timebank.TimeBankRepository
import com.habitat.companion.v3.core.domain.bus.DefaultHabitatEventBus
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.integration.anki.AndroidAnkiGateway
import com.habitat.companion.v3.integration.anki.AnkiGateway
import com.habitat.companion.v3.integration.anki.AnkiPreferencesStore
import com.habitat.companion.v3.integration.anki.AnkiSyncCoordinator
import com.habitat.companion.v3.integration.anki.DataStoreAnkiPreferencesStore
import com.habitat.companion.v3.integration.calendar.AndroidCalendarGateway
import com.habitat.companion.v3.integration.calendar.CalendarGateway
import com.habitat.companion.v3.integration.calendar.CalendarPreferencesStore
import com.habitat.companion.v3.integration.calendar.CalendarSyncCoordinator
import com.habitat.companion.v3.integration.calendar.DataStoreCalendarPreferencesStore
import com.habitat.companion.v3.integration.curbox.AndroidCurboxGateway
import com.habitat.companion.v3.integration.curbox.CurboxGateway
import com.habitat.companion.v3.integration.curbox.CurboxPreferencesStore
import com.habitat.companion.v3.integration.curbox.CurboxTamperNotifier
import com.habitat.companion.v3.integration.curbox.CurboxTamperWatcher
import com.habitat.companion.v3.integration.curbox.DataStoreCurboxPreferencesStore
import com.habitat.companion.v3.integration.financealerts.AndroidFinanceSmsScanner
import com.habitat.companion.v3.integration.financealerts.DataStoreFinancePreferencesStore
import com.habitat.companion.v3.integration.financealerts.FinanceAlertsSyncCoordinator
import com.habitat.companion.v3.integration.financealerts.FinancePreferencesStore
import com.habitat.companion.v3.integration.fitness.AndroidFitnessGateway
import com.habitat.companion.v3.integration.fitness.DataStoreFitnessPreferencesStore
import com.habitat.companion.v3.integration.fitness.FitnessGateway
import com.habitat.companion.v3.integration.fitness.FitnessPreferencesStore
import com.habitat.companion.v3.integration.fitness.FitnessSyncCoordinator
import com.habitat.companion.v3.integration.healthconnect.AndroidHealthConnectGateway
import com.habitat.companion.v3.integration.healthconnect.DataStoreHealthPreferencesStore
import com.habitat.companion.v3.integration.healthconnect.HealthConnectGateway
import com.habitat.companion.v3.integration.healthconnect.HealthConnectSyncCoordinator
import com.habitat.companion.v3.integration.healthconnect.HealthPreferencesStore
import com.habitat.companion.v3.integration.tasks.AndroidTasksGateway
import com.habitat.companion.v3.integration.tasks.DataStoreTasksPreferencesStore
import com.habitat.companion.v3.integration.tasks.TasksGateway
import com.habitat.companion.v3.integration.tasks.TasksPreferencesStore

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

    val timeBankRepository: TimeBankRepository = RoomTimeBankRepository(
        database = database,
        preferences = preferencesRepository,
        eventBus = eventBus
    )
    val frictionRepository: FrictionRepository = RoomFrictionRepository(
        database = database,
        preferences = preferencesRepository,
        timeBankRepository = timeBankRepository,
        eventBus = eventBus
    )
    val onboardingRepository: OnboardingRepository =
        DataStoreOnboardingRepository(appContext)
    val onboardingCoordinator: HabitatOnboardingCoordinator = HabitatOnboardingCoordinator(
        onboardingRepository = onboardingRepository,
        eventBus = eventBus
    )
    val curboxPreferencesStore: CurboxPreferencesStore =
        DataStoreCurboxPreferencesStore(appContext)
    val curboxGateway: CurboxGateway = AndroidCurboxGateway(
        context = appContext,
        eventBus = eventBus
    )
    val curboxTamperNotifier: CurboxTamperNotifier = CurboxTamperNotifier(appContext)
    val curboxTamperWatcher: CurboxTamperWatcher = CurboxTamperWatcher(
        curboxGateway = curboxGateway,
        preferencesStore = curboxPreferencesStore,
        frictionRepository = frictionRepository,
        notifier = curboxTamperNotifier
    )

    val secretVault: LocalSecretVault = LocalSecretVault(appContext)
    val aiPreferencesStore: AiPreferencesStore = DataStoreAiPreferencesStore(appContext)
    val geminiApiClient: GeminiApiClient = GeminiApiClient(
        secretVault = secretVault,
        aiStore = aiPreferencesStore,
        eventBus = eventBus
    )
    val geminiRewardEvaluator: GeminiRewardEvaluator = GeminiRewardEvaluator()

    val tasksPreferencesStore: TasksPreferencesStore =
        DataStoreTasksPreferencesStore(appContext)
    val tasksGateway: TasksGateway = AndroidTasksGateway(
        context = appContext,
        preferencesStore = tasksPreferencesStore,
        eventBus = eventBus
    )

    val calendarPreferencesStore: CalendarPreferencesStore =
        DataStoreCalendarPreferencesStore(appContext)
    val calendarGateway: CalendarGateway = AndroidCalendarGateway(
        context = appContext,
        preferencesStore = calendarPreferencesStore,
        eventBus = eventBus
    )
    val calendarSyncCoordinator: CalendarSyncCoordinator = CalendarSyncCoordinator(
        calendarGateway = calendarGateway,
        preferencesStore = calendarPreferencesStore,
        eventBus = eventBus
    )

    val ankiPreferencesStore: AnkiPreferencesStore =
        DataStoreAnkiPreferencesStore(appContext)
    val ankiGateway: AnkiGateway = AndroidAnkiGateway(
        context = appContext,
        preferencesStore = ankiPreferencesStore,
        eventBus = eventBus
    )
    val ankiSyncCoordinator: AnkiSyncCoordinator = AnkiSyncCoordinator(
        ankiGateway = ankiGateway,
        preferencesStore = ankiPreferencesStore,
        timeBankRepository = timeBankRepository,
        eventBus = eventBus
    )

    val healthPreferencesStore: HealthPreferencesStore =
        DataStoreHealthPreferencesStore(appContext)
    val healthConnectGateway: HealthConnectGateway = AndroidHealthConnectGateway(
        context = appContext,
        eventBus = eventBus
    )
    val healthConnectSyncCoordinator: HealthConnectSyncCoordinator = HealthConnectSyncCoordinator(
        healthConnectGateway = healthConnectGateway,
        preferencesStore = healthPreferencesStore,
        eventBus = eventBus
    )

    val fitnessPreferencesStore: FitnessPreferencesStore =
        DataStoreFitnessPreferencesStore(appContext)
    val fitnessGateway: FitnessGateway = AndroidFitnessGateway(
        context = appContext,
        eventBus = eventBus
    )
    val fitnessSyncCoordinator: FitnessSyncCoordinator = FitnessSyncCoordinator(
        fitnessGateway = fitnessGateway,
        preferencesStore = fitnessPreferencesStore,
        eventBus = eventBus,
        healthConnectSyncCoordinator = healthConnectSyncCoordinator
    )

    val financePreferencesStore: FinancePreferencesStore =
        DataStoreFinancePreferencesStore(appContext)
    val financeSmsScanner: AndroidFinanceSmsScanner = AndroidFinanceSmsScanner(appContext)
    val financeAlertsSyncCoordinator: FinanceAlertsSyncCoordinator = FinanceAlertsSyncCoordinator(
        preferencesStore = financePreferencesStore,
        gateway = financeSmsScanner,
        eventBus = eventBus,
        repository = habitatRepository
    )

    val devLabController: HabitatDevLabController = HabitatDevLabController(
        preferences = preferencesRepository,
        timeBankRepository = timeBankRepository,
        frictionRepository = frictionRepository,
        onboardingRepository = onboardingRepository,
        curboxTamperWatcher = curboxTamperWatcher,
        curboxPreferencesStore = curboxPreferencesStore,
        geminiApiClient = geminiApiClient,
        aiPreferencesStore = aiPreferencesStore,
        tasksPreferencesStore = tasksPreferencesStore,
        calendarPreferencesStore = calendarPreferencesStore,
        calendarSyncCoordinator = calendarSyncCoordinator,
        ankiPreferencesStore = ankiPreferencesStore,
        ankiSyncCoordinator = ankiSyncCoordinator,
        healthPreferencesStore = healthPreferencesStore,
        healthConnectSyncCoordinator = healthConnectSyncCoordinator,
        fitnessPreferencesStore = fitnessPreferencesStore,
        fitnessSyncCoordinator = fitnessSyncCoordinator,
        financePreferencesStore = financePreferencesStore,
        financeAlertsSyncCoordinator = financeAlertsSyncCoordinator
    )

    val spokeCoordinator: HabitatSpokeCoordinator = HabitatSpokeCoordinator(
        repository = habitatRepository,
        eventBus = eventBus,
        curboxGateway = curboxGateway,
        ankiGateway = ankiGateway,
        tasksGateway = tasksGateway,
        calendarGateway = calendarGateway,
        fitnessGateway = fitnessGateway,
        healthConnectGateway = healthConnectGateway,
        financeSmsScanner = financeSmsScanner,
        curboxTamperWatcher = curboxTamperWatcher,
        frictionRepository = frictionRepository,
        geminiApiClient = geminiApiClient,
        tasksPreferencesStore = tasksPreferencesStore,
        calendarSyncCoordinator = calendarSyncCoordinator,
        ankiSyncCoordinator = ankiSyncCoordinator,
        healthConnectSyncCoordinator = healthConnectSyncCoordinator,
        fitnessSyncCoordinator = fitnessSyncCoordinator,
        financeAlertsSyncCoordinator = financeAlertsSyncCoordinator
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
