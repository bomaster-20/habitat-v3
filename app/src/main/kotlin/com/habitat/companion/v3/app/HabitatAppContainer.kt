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
import com.habitat.companion.v3.core.data.rpg.BossPreferencesStore
import com.habitat.companion.v3.core.data.rpg.CombatPreferencesStore
import com.habitat.companion.v3.core.data.rpg.DataStoreBossPreferencesStore
import com.habitat.companion.v3.core.data.rpg.DataStoreCombatPreferencesStore
import com.habitat.companion.v3.core.data.rpg.DataStoreDungeonPreferencesStore
import com.habitat.companion.v3.core.data.rpg.DataStoreRpgPreferencesStore
import com.habitat.companion.v3.core.data.rpg.DungeonPreferencesStore
import com.habitat.companion.v3.core.data.rpg.RpgBossCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgCombatCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgCoreCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgDungeonCoordinator
import com.habitat.companion.v3.core.data.rpg.DataStoreGamblingPreferencesStore
import com.habitat.companion.v3.core.data.rpg.DataStoreShopPreferencesStore
import com.habitat.companion.v3.core.data.rpg.DataStoreSkillTreePreferencesStore
import com.habitat.companion.v3.core.data.rpg.DataStoreWrappedPreferencesStore
import com.habitat.companion.v3.core.data.rpg.GamblingPreferencesStore
import com.habitat.companion.v3.core.data.rpg.RpgGamblingCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgPreferencesStore
import com.habitat.companion.v3.core.data.rpg.RpgShopCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgSkillTreeCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgWrappedCoordinator
import com.habitat.companion.v3.core.data.rpg.ShopPreferencesStore
import com.habitat.companion.v3.core.data.rpg.SkillTreePreferencesStore
import com.habitat.companion.v3.core.data.rpg.WrappedPreferencesStore
import com.habitat.companion.v3.core.data.security.LocalSecretVault
import com.habitat.companion.v3.core.data.synergy.DataStoreSynergyPreferencesStore
import com.habitat.companion.v3.core.data.synergy.HabitatSynergyCoordinator
import com.habitat.companion.v3.core.data.synergy.SynergyPreferencesStore
import com.habitat.companion.v3.core.ui.synergy.SynergyHookBridge
import com.habitat.companion.v3.core.data.timebank.RoomTimeBankRepository
import com.habitat.companion.v3.core.data.timebank.TimeBankRepository
import com.habitat.companion.v3.core.domain.bus.DefaultHabitatEventBus
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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

    val synergyHookBridge: SynergyHookBridge = SynergyHookBridge(
        isRpgEnabledProvider = {
            HabitatModuleId.RPG_ENGINE in onboardingCoordinator.state.value.enabledModules
        }
    )

    val rpgPreferencesStore: RpgPreferencesStore =
        DataStoreRpgPreferencesStore(appContext)
    val rpgCoreCoordinator: RpgCoreCoordinator = RpgCoreCoordinator(
        preferencesStore = rpgPreferencesStore,
        eventBus = eventBus,
        isRpgEnabledProvider = {
            HabitatModuleId.RPG_ENGINE in onboardingCoordinator.state.value.enabledModules
        },
        timeBankRepository = timeBankRepository,
        frictionConsequencePolicyProvider = {
            frictionRepository.consequencePolicy.first()
        },
        effectiveRewardConfigProvider = synergyHookBridge::effectiveRewardConfig
    )

    val bossPreferencesStore: BossPreferencesStore =
        DataStoreBossPreferencesStore(appContext)
    val rpgBossCoordinator: RpgBossCoordinator = RpgBossCoordinator(
        preferencesStore = bossPreferencesStore,
        rpgCoreCoordinator = rpgCoreCoordinator,
        timeBankRepository = timeBankRepository,
        eventBus = eventBus,
        isRpgEnabledProvider = {
            HabitatModuleId.RPG_ENGINE in onboardingCoordinator.state.value.enabledModules
        },
        frictionRepository = frictionRepository,
        effectiveBossConfigProvider = synergyHookBridge::effectiveBossConfig
    )

    val dungeonPreferencesStore: DungeonPreferencesStore =
        DataStoreDungeonPreferencesStore(appContext)
    val rpgDungeonCoordinator: RpgDungeonCoordinator = RpgDungeonCoordinator(
        preferencesStore = dungeonPreferencesStore,
        rpgCoreCoordinator = rpgCoreCoordinator,
        bossActCycleProvider = {
            val snap = rpgBossCoordinator.snapshot.value
            snap.currentActIndex to snap.prestigeCycle
        },
        eventBus = eventBus,
        isRpgEnabledProvider = {
            HabitatModuleId.RPG_ENGINE in onboardingCoordinator.state.value.enabledModules
        },
        effectiveDungeonConfigProvider = synergyHookBridge::effectiveDungeonConfig
    )

    val combatPreferencesStore: CombatPreferencesStore =
        DataStoreCombatPreferencesStore(appContext)
    val rpgCombatCoordinator: RpgCombatCoordinator = RpgCombatCoordinator(
        preferencesStore = combatPreferencesStore,
        rpgCoreCoordinator = rpgCoreCoordinator,
        rpgDungeonCoordinator = rpgDungeonCoordinator,
        eventBus = eventBus,
        isRpgEnabledProvider = {
            HabitatModuleId.RPG_ENGINE in onboardingCoordinator.state.value.enabledModules
        },
        effectiveCombatConfigProvider = synergyHookBridge::effectiveCombatConfig
    )

    val skillTreePreferencesStore: SkillTreePreferencesStore =
        DataStoreSkillTreePreferencesStore(appContext)
    val rpgSkillTreeCoordinator: RpgSkillTreeCoordinator = RpgSkillTreeCoordinator(
        preferencesStore = skillTreePreferencesStore,
        rpgCoreCoordinator = rpgCoreCoordinator,
        eventBus = eventBus,
        isRpgEnabledProvider = {
            HabitatModuleId.RPG_ENGINE in onboardingCoordinator.state.value.enabledModules
        },
        isRpgEnabledFlow = onboardingCoordinator.state.map {
            HabitatModuleId.RPG_ENGINE in it.enabledModules
        }
    )

    val shopPreferencesStore: ShopPreferencesStore =
        DataStoreShopPreferencesStore(appContext)
    val rpgShopCoordinator: RpgShopCoordinator = RpgShopCoordinator(
        preferencesStore = shopPreferencesStore,
        combatPreferencesStore = combatPreferencesStore,
        rpgCoreCoordinator = rpgCoreCoordinator,
        rpgDungeonCoordinator = rpgDungeonCoordinator,
        rpgSkillTreeCoordinator = rpgSkillTreeCoordinator,
        eventBus = eventBus,
        isRpgEnabledProvider = {
            HabitatModuleId.RPG_ENGINE in onboardingCoordinator.state.value.enabledModules
        },
        isRpgEnabledFlow = onboardingCoordinator.state.map {
            HabitatModuleId.RPG_ENGINE in it.enabledModules
        }
    )

    val gamblingPreferencesStore: GamblingPreferencesStore =
        DataStoreGamblingPreferencesStore(appContext)
    val rpgGamblingCoordinator: RpgGamblingCoordinator = RpgGamblingCoordinator(
        preferencesStore = gamblingPreferencesStore,
        rpgCoreCoordinator = rpgCoreCoordinator,
        timeBankRepository = timeBankRepository,
        eventBus = eventBus,
        isRpgEnabledProvider = {
            HabitatModuleId.RPG_ENGINE in onboardingCoordinator.state.value.enabledModules
        },
        isRpgEnabledFlow = onboardingCoordinator.state.map {
            HabitatModuleId.RPG_ENGINE in it.enabledModules
        }
    )

    val wrappedPreferencesStore: WrappedPreferencesStore =
        DataStoreWrappedPreferencesStore(appContext)
    val rpgWrappedCoordinator: RpgWrappedCoordinator = RpgWrappedCoordinator(
        preferencesStore = wrappedPreferencesStore,
        eventBus = eventBus,
        enabledModulesProvider = { onboardingCoordinator.state.value.enabledModules },
        timeBankRepository = timeBankRepository,
        tasksPreferencesStore = tasksPreferencesStore,
        calendarPreferencesStore = calendarPreferencesStore,
        ankiPreferencesStore = ankiPreferencesStore,
        healthPreferencesStore = healthPreferencesStore,
        fitnessPreferencesStore = fitnessPreferencesStore,
        financePreferencesStore = financePreferencesStore,
        rpgPreferencesStore = rpgPreferencesStore,
        rpgCoreCoordinator = rpgCoreCoordinator,
        rpgBossCoordinator = rpgBossCoordinator,
        rpgDungeonCoordinator = rpgDungeonCoordinator,
        dungeonPreferencesStore = dungeonPreferencesStore,
        rpgCombatCoordinator = rpgCombatCoordinator,
        rpgSkillTreeCoordinator = rpgSkillTreeCoordinator,
        rpgShopCoordinator = rpgShopCoordinator,
        rpgGamblingCoordinator = rpgGamblingCoordinator
    )

    val synergyPreferencesStore: SynergyPreferencesStore =
        DataStoreSynergyPreferencesStore(appContext)
    val habitatSynergyCoordinator: HabitatSynergyCoordinator = HabitatSynergyCoordinator(
        preferencesStore = synergyPreferencesStore,
        eventBus = eventBus,
        enabledModulesProvider = { onboardingCoordinator.state.value.enabledModules },
        ankiPreferencesStore = ankiPreferencesStore,
        calendarPreferencesStore = calendarPreferencesStore,
        curboxPreferencesStore = curboxPreferencesStore,
        tasksPreferencesStore = tasksPreferencesStore,
        healthPreferencesStore = healthPreferencesStore,
        fitnessPreferencesStore = fitnessPreferencesStore,
        financePreferencesStore = financePreferencesStore,
        rpgCoreCoordinator = rpgCoreCoordinator,
        rpgBossCoordinator = rpgBossCoordinator,
        rpgDungeonCoordinator = rpgDungeonCoordinator,
        rpgCombatCoordinator = rpgCombatCoordinator,
        rpgSkillTreeCoordinator = rpgSkillTreeCoordinator,
        rpgShopCoordinator = rpgShopCoordinator,
        rpgWrappedCoordinator = rpgWrappedCoordinator
    )

    init {
        // Late-bound read-only wiring (zero circular constructor init; RpgGamblingCoordinator excluded).
        synergyHookBridge.bind(
            effectiveReward = habitatSynergyCoordinator::effectiveRewardConfig,
            effectiveBoss = habitatSynergyCoordinator::effectiveBossConfig,
            effectiveDungeon = habitatSynergyCoordinator::effectiveDungeonConfig,
            effectiveCombat = habitatSynergyCoordinator::effectiveCombatConfig
        )
    }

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
        financeAlertsSyncCoordinator = financeAlertsSyncCoordinator,
        rpgCoreCoordinator = rpgCoreCoordinator,
        rpgBossCoordinator = rpgBossCoordinator,
        rpgDungeonCoordinator = rpgDungeonCoordinator,
        rpgCombatCoordinator = rpgCombatCoordinator,
        rpgSkillTreeCoordinator = rpgSkillTreeCoordinator,
        rpgShopCoordinator = rpgShopCoordinator,
        rpgGamblingCoordinator = rpgGamblingCoordinator,
        rpgWrappedCoordinator = rpgWrappedCoordinator,
        habitatSynergyCoordinator = habitatSynergyCoordinator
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
