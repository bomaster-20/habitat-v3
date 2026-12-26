package com.habitat.companion.v3.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.rememberEffectiveReducedMotion
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingPlayResult
import com.habitat.companion.v3.core.domain.rpg.shop.DefaultShopAndRelicCatalog
import com.habitat.companion.v3.core.domain.rpg.shop.RelicForgeResult
import com.habitat.companion.v3.core.domain.rpg.shop.ShopPurchaseResult
import com.habitat.companion.v3.core.domain.rpg.skills.DefaultSkillTreeCatalog
import com.habitat.companion.v3.core.domain.rpg.skills.SkillUnlockResult
import com.habitat.companion.v3.core.ui.gambling.GamblingAnimationSpec
import com.habitat.companion.v3.core.ui.gambling.GamblingPlaybackState
import com.habitat.companion.v3.core.ui.rpg.ForgeBeatTimeline
import com.habitat.companion.v3.core.ui.rpg.ShopForgeMotionSpec
import com.habitat.companion.v3.core.ui.rpg.ShopReceiptBeat
import com.habitat.companion.v3.feature.gambling.GamblingFairPlayScreen
import com.habitat.companion.v3.feature.rpg.CanonicalSkillTreeBinding
import com.habitat.companion.v3.feature.rpg.CombatArenaScreen
import com.habitat.companion.v3.feature.rpg.LocalCanonicalSkillTreeBinding
import com.habitat.companion.v3.feature.rpg.ShopAndForgeScreen
import com.habitat.companion.v3.feature.rpg.SkillTreeContent
import com.habitat.companion.v3.feature.synergy.SynergyDiscoveryScreen
import com.habitat.companion.v3.feature.wrapped.WrappedViewerScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Thin Wave 12C route adapters connecting read-only coordinator snapshots and existing public
 * action methods to the new Compose screens — keeping `HabitatNavigationHost.kt` compact.
 */
@Composable
fun ShopAndForgeRoute(
    container: HabitatAppContainer,
    rpgEngineEnabled: Boolean,
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val rpgCore by container.rpgCoreCoordinator.snapshot.collectAsStateWithLifecycle()
    val shopSnapshot by container.rpgShopCoordinator.snapshot.collectAsStateWithLifecycle()
    val reducedMotion = rememberEffectiveReducedMotion()
    var eventSeq by remember { mutableIntStateOf(0) }
    var isActionBusy by remember { mutableStateOf(false) }
    var latestForgeBeat by remember { mutableStateOf<ForgeBeatTimeline?>(null) }
    var latestReceiptBeat by remember { mutableStateOf<ShopReceiptBeat?>(null) }

    val relicNameResolver: (String) -> String = { id ->
        DefaultShopAndRelicCatalog.relics.firstOrNull { it.relicId == id }?.name ?: "Relic"
    }

    ShopAndForgeScreen(
        rpgEngineEnabled = rpgEngineEnabled,
        rpgCore = rpgCore,
        shopSnapshot = shopSnapshot,
        latestForgeBeat = latestForgeBeat,
        latestReceiptBeat = latestReceiptBeat,
        isActionBusy = isActionBusy,
        onBuyItem = { item ->
            if (isActionBusy) return@ShopAndForgeScreen
            isActionBusy = true
            scope.launch {
                try {
                    val res = container.rpgShopCoordinator.purchaseItem(item.itemId)
                    eventSeq += 1
                    latestReceiptBeat = ShopForgeMotionSpec.mapPurchaseResultToReceipt(
                        result = res,
                        itemName = item.name,
                        sequenceId = eventSeq,
                        reducedMotion = reducedMotion
                    )
                    val msg = when (res) {
                        is ShopPurchaseResult.Purchased -> "Bought ${item.name} (-${res.goldSpent}g)"
                        is ShopPurchaseResult.InsufficientGold -> "Need ${res.required}g (have ${res.available}g)"
                        is ShopPurchaseResult.InventoryFull -> "Inventory cap (${res.maxOwned}) reached"
                        else -> "Purchase unavailable right now"
                    }
                    snackbarHostState.showSnackbar(msg)
                } finally {
                    isActionBusy = false
                }
            }
        },
        onUseItem = { item ->
            scope.launch {
                container.rpgShopCoordinator.useConsumable(item.itemId)
                snackbarHostState.showSnackbar("Checked ${item.name}")
            }
        },
        onForgeRelic = { relic ->
            if (isActionBusy) return@ShopAndForgeScreen
            isActionBusy = true
            scope.launch {
                try {
                    val res = container.rpgShopCoordinator.forgeRelic(relic.relicId)
                    eventSeq += 1
                    latestForgeBeat = ShopForgeMotionSpec.mapForgeResultToBeat(
                        result = res,
                        relicNameResolver = relicNameResolver,
                        sequenceId = eventSeq,
                        reducedMotion = reducedMotion
                    )
                    val msg = when (res) {
                        is RelicForgeResult.ForgedNew -> "Forged ${relic.name} (Tier ${res.newTier})"
                        is RelicForgeResult.Upgraded -> "Upgraded ${relic.name} to Tier ${res.newTier}"
                        is RelicForgeResult.InsufficientShards -> "Need ${res.required} shards (have ${res.available})"
                        else -> "Forge unavailable"
                    }
                    snackbarHostState.showSnackbar(msg)
                } finally {
                    isActionBusy = false
                }
            }
        },
        onForgeMysteryRelic = {
            if (isActionBusy) return@ShopAndForgeScreen
            isActionBusy = true
            scope.launch {
                try {
                    val res = container.rpgShopCoordinator.forgeMysteryRelic(seed = System.nanoTime())
                    eventSeq += 1
                    latestForgeBeat = ShopForgeMotionSpec.mapForgeResultToBeat(
                        result = res,
                        relicNameResolver = relicNameResolver,
                        sequenceId = eventSeq,
                        reducedMotion = reducedMotion
                    )
                    val msg = when (res) {
                        is RelicForgeResult.ForgedNew -> "Forged relic (Tier ${res.newTier})"
                        is RelicForgeResult.Upgraded -> "Upgraded relic to Tier ${res.newTier}"
                        is RelicForgeResult.SalvagedMaxTier -> "Max tier salvage: +${res.shardsRefunded} shards"
                        is RelicForgeResult.InsufficientShards -> "Need ${res.required} shards (have ${res.available})"
                        else -> "Mystery forge unavailable"
                    }
                    snackbarHostState.showSnackbar(msg)
                } finally {
                    isActionBusy = false
                }
            }
        },
        onToggleEquipRelic = { relic ->
            scope.launch {
                val res = container.rpgShopCoordinator.toggleEquipRelic(relic.relicId)
                eventSeq += 1
                latestReceiptBeat = ShopForgeMotionSpec.mapEquipResultToReceipt(
                    result = res,
                    relicName = relic.name,
                    sequenceId = eventSeq,
                    reducedMotion = reducedMotion
                )
            }
        },
        onBack = onBack
    )
}

@Composable
fun CombatArenaRoute(
    container: HabitatAppContainer,
    rpgEngineEnabled: Boolean,
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val rpgCore by container.rpgCoreCoordinator.snapshot.collectAsStateWithLifecycle()
    val bossRoster by container.rpgBossCoordinator.snapshot.collectAsStateWithLifecycle()
    val combatState by container.rpgCombatCoordinator.state.collectAsStateWithLifecycle()

    CombatArenaScreen(
        rpgEngineEnabled = rpgEngineEnabled,
        rpgCore = rpgCore,
        bossRoster = bossRoster,
        combatState = combatState,
        onCombatAction = { action ->
            scope.launch {
                container.rpgCombatCoordinator.performAction(action)
            }
        },
        onStartPendingEncounter = {
            scope.launch {
                val started = container.rpgCombatCoordinator.startPendingEncounter()
                if (started == null) {
                    snackbarHostState.showSnackbar("No pending combat encounter right now.")
                }
            }
        },
        onBack = onBack
    )
}

@Composable
fun WrappedViewerRoute(
    container: HabitatAppContainer,
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val wrappedSnapshot by container.rpgWrappedCoordinator.snapshot.collectAsStateWithLifecycle()

    WrappedViewerScreen(
        snapshot = wrappedSnapshot,
        onRefreshAll = {
            scope.launch {
                container.rpgWrappedCoordinator.refreshAll()
                snackbarHostState.showSnackbar("Updated local Wrapped summary.")
            }
        },
        onBack = onBack
    )
}

@Composable
fun GamblingFairPlayRoute(
    container: HabitatAppContainer,
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val gamblingSnapshot by container.rpgGamblingCoordinator.snapshot.collectAsStateWithLifecycle()
    val reducedMotion = rememberEffectiveReducedMotion()
    var playbackSeq by remember { mutableIntStateOf(0) }
    var latestPlayback by remember { mutableStateOf<GamblingPlaybackState?>(null) }

    fun publishSettled(result: GamblingPlayResult) {
        if (result is GamblingPlayResult.Settled) {
            playbackSeq += 1
            latestPlayback = GamblingAnimationSpec.buildPlaybackState(
                sequenceId = playbackSeq,
                record = result.record,
                reducedMotion = reducedMotion
            )
        }
    }

    GamblingFairPlayScreen(
        snapshot = gamblingSnapshot,
        latestPlayback = latestPlayback,
        onPlayCoinFlip = { choice, wager ->
            scope.launch {
                val res = container.rpgGamblingCoordinator.playCoinFlip(choice, wager)
                publishSettled(res)
                if (res !is GamblingPlayResult.Settled) {
                    snackbarHostState.showSnackbar(res::class.simpleName ?: "Round checked")
                }
            }
        },
        onPlayDice = { choice, wager ->
            scope.launch {
                val res = container.rpgGamblingCoordinator.playDiceOverUnder(choice, wager)
                publishSettled(res)
                if (res !is GamblingPlayResult.Settled) {
                    snackbarHostState.showSnackbar(res::class.simpleName ?: "Round checked")
                }
            }
        },
        onPlayHighLow = { guess, wager ->
            scope.launch {
                val res = container.rpgGamblingCoordinator.playHighLowCard(guess, wager)
                publishSettled(res)
                if (res !is GamblingPlayResult.Settled) {
                    snackbarHostState.showSnackbar(res::class.simpleName ?: "Round checked")
                }
            }
        },
        onPlayLootWheel = { wager ->
            scope.launch {
                val res = container.rpgGamblingCoordinator.playLootWheel(wager)
                publishSettled(res)
                if (res !is GamblingPlayResult.Settled) {
                    snackbarHostState.showSnackbar(res::class.simpleName ?: "Round checked")
                }
            }
        },
        onDealBlackjack = { wager ->
            scope.launch {
                val res = container.rpgGamblingCoordinator.dealBlackjack(wager)
                publishSettled(res)
                if (res !is GamblingPlayResult.Settled && res !is GamblingPlayResult.BlackjackHandUpdated) {
                    snackbarHostState.showSnackbar(res::class.simpleName ?: "Hand checked")
                }
            }
        },
        onActBlackjack = { action ->
            scope.launch {
                val res = container.rpgGamblingCoordinator.actBlackjack(action)
                publishSettled(res)
            }
        },
        onPause24Hours = {
            scope.launch {
                val untilMs = System.currentTimeMillis() + 24L * 60L * 60L * 1000L
                container.rpgGamblingCoordinator.pauseGamblingUntil(untilMs)
                snackbarHostState.showSnackbar("Self-exclusion pause active for 24 hours.")
            }
        },
        onOptInEnable = {
            scope.launch {
                container.rpgGamblingCoordinator.setGamblingEnabled(true)
                snackbarHostState.showSnackbar("Fair-Play Corner enabled (applyMultipliers = false).")
            }
        },
        onBack = onBack
    )
}

@Composable
fun SkillTreeOverlayRoute(
    container: HabitatAppContainer,
    unlockedLegacySkillIds: Set<String>,
    totalLegacyPoints: Int,
    onUnlockLegacySkill: (String) -> Unit,
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    ProvideCanonicalSkillTreeBinding(
        container = container,
        scope = scope,
        snackbarHostState = snackbarHostState
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("skill_tree_overlay_screen"),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = HabitatSpacing.Sm, vertical = HabitatSpacing.Sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Xs)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("skill_tree_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("5-BRANCH CANONICAL DAG", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Skill Tree", style = MaterialTheme.typography.titleLarge)
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = HabitatSpacing.Lg, vertical = HabitatSpacing.Sm)
                ) {
                    SkillTreeContent(
                        unlockedSkillIds = unlockedLegacySkillIds,
                        totalEarnedPoints = totalLegacyPoints,
                        onUnlockSkill = onUnlockLegacySkill
                    )
                }
            }
        }
    }
}

@Composable
fun SynergyDiscoveryRoute(
    container: HabitatAppContainer,
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit
) {
    val synergySnapshot by container.habitatSynergyCoordinator.snapshot.collectAsStateWithLifecycle()

    SynergyDiscoveryScreen(
        snapshot = synergySnapshot,
        liveHooksWired = container.synergyHookBridge.isBound,
        onRefreshNow = {
            scope.launch {
                container.habitatSynergyCoordinator.evaluateNow()
                snackbarHostState.showSnackbar("Synergy discovery refreshed.")
            }
        },
        onBack = onBack
    )
}

@Composable
fun ProvideCanonicalSkillTreeBinding(
    container: HabitatAppContainer,
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    content: @Composable () -> Unit
) {
    val skillTreeSnapshot by container.rpgSkillTreeCoordinator.snapshot.collectAsStateWithLifecycle()
    val onboardingState by container.onboardingCoordinator.state.collectAsStateWithLifecycle()
    val rpgEngineEnabled = isRpgEngineEnabled(onboardingState.enabledModules)
    var isUnlockBusy by remember { mutableStateOf(false) }
    var lastFeedback by remember { mutableStateOf<String?>(null) }

    val nodeNameById = remember {
        DefaultSkillTreeCatalog.nodes.associate { it.nodeId to it.name }
    }

    val binding = remember(skillTreeSnapshot, rpgEngineEnabled, isUnlockBusy, lastFeedback, container.synergyHookBridge.isBound) {
        CanonicalSkillTreeBinding(
            snapshot = skillTreeSnapshot,
            rpgEngineEnabled = rpgEngineEnabled,
            isUnlockBusy = isUnlockBusy,
            lastFeedbackMessage = lastFeedback,
            synergyHooksWired = container.synergyHookBridge.isBound,
            onClearFeedback = { lastFeedback = null },
            onUnlockNode = { nodeId ->
                if (isUnlockBusy) return@CanonicalSkillTreeBinding
                isUnlockBusy = true
                scope.launch {
                    try {
                        val res = container.rpgSkillTreeCoordinator.unlockNode(nodeId)
                        val nodeName = nodeNameById[nodeId] ?: nodeId
                        val message = when (res) {
                            is SkillUnlockResult.Unlocked ->
                                "Unlocked $nodeName (-${res.spentCost} SP)"
                            is SkillUnlockResult.AlreadyUnlocked ->
                                "$nodeName is already unlocked."
                            is SkillUnlockResult.NodeNotFound ->
                                "Unknown skill node: ${res.nodeId}"
                            is SkillUnlockResult.PrerequisitesNotMet ->
                                "Missing prerequisites (${res.mode.name}): ${res.missingIds.joinToString(", ")}"
                            is SkillUnlockResult.InsufficientSkillPoints ->
                                "Need ${res.required} SP (have ${res.available} SP)"
                            SkillUnlockResult.Disabled ->
                                "Enable RPG Engine to unlock canonical skills."
                        }
                        lastFeedback = message
                        snackbarHostState.showSnackbar(message)
                    } finally {
                        isUnlockBusy = false
                    }
                }
            }
        )
    }

    CompositionLocalProvider(
        LocalCanonicalSkillTreeBinding provides binding,
        content = content
    )
}

fun isRpgEngineEnabled(enabledModules: Set<HabitatModuleId>): Boolean =
    HabitatModuleId.RPG_ENGINE in enabledModules
