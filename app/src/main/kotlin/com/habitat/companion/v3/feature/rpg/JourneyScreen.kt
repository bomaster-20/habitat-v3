package com.habitat.companion.v3.feature.rpg

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.R
import com.habitat.companion.v3.core.design.components.HabitatBossProgressBar
import com.habitat.companion.v3.core.design.components.HabitatEmptyStateCard
import com.habitat.companion.v3.core.design.components.HabitatEmptyStateModel
import com.habitat.companion.v3.core.design.components.HabitatLazyThumbCta
import com.habitat.companion.v3.core.design.components.HabitatSectionCard
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.ParticleEmitter
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.components.StippleCanvas
import com.habitat.companion.v3.core.design.theme.HabitatMotion
import com.habitat.companion.v3.core.design.theme.HabitatRpgMood
import com.habitat.companion.v3.core.design.theme.HabitatRpgMoodSurface
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatRpgPalette
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.TorchstoneCavernPalette
import com.habitat.companion.v3.core.design.theme.TownSunlightPalette
import com.habitat.companion.v3.core.design.theme.habitatHitImpact
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.rpg.RpgCoreSnapshot
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedDataStatus
import com.habitat.companion.v3.core.domain.synergy.SynergyTransientBuffs
import com.habitat.companion.v3.core.ui.rpg.RpgMoodAndScreenMapper
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.integration.ActivityEvent
import com.habitat.companion.v3.core.domain.integration.WorkoutSessionSummary
import com.habitat.companion.v3.core.domain.rpg.BoonDefinition
import com.habitat.companion.v3.core.domain.rpg.BossDamageEngine
import com.habitat.companion.v3.core.domain.rpg.BossState
import com.habitat.companion.v3.core.domain.rpg.DungeonMapGenerator
import com.habitat.companion.v3.core.domain.rpg.DungeonMapGraph
import com.habitat.companion.v3.core.domain.rpg.DungeonNode
import com.habitat.companion.v3.core.domain.rpg.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.DungeonRunState
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.rpg.RelicRarity
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import com.habitat.companion.v3.core.domain.rpg.SkillTreeCatalog
import com.habitat.companion.v3.core.domain.rpg.StoryAndBoonCatalog
import com.habitat.companion.v3.core.domain.ui.HabitatBuiltInPresets
import kotlinx.serialization.json.Json

enum class JourneyTab(val label: String) {
    MAP("Map"),
    SKILL_TREE("Skill Tree"),
    STORY_RELICS("Relics")
}

private val journeyGraphJson = Json { ignoreUnknownKeys = true }

/**
 * Unified Slice 5C Journey Screen (replaces standalone Bosses view while preserving all boss controls).
 *
 * Tabs: Map (2D procedural dot dungeon + Weekly Boss finale) | Skill Tree (Graph + List) | Story & Relics.
 * Zero @OptIn annotations outside core/design/.
 */
@Composable
fun JourneyScreen(
    bosses: List<BossState>,
    activeBossId: String?,
    relics: List<RelicReward>,
    tasks: List<HabitatTask>,
    activityEvents: List<ActivityEvent>,
    workouts: List<WorkoutSessionSummary>,
    transactions: List<ParsedTransaction>,
    dungeonRuns: List<DungeonRunState>,
    unlockedSkillIds: Set<String>,
    unlockedStoryIds: Set<String>,
    ownedBoonIds: Set<String>,
    unlockedBossThemeIds: Set<String>,
    curboxFocusActive: Boolean,
    lastHitKey: Int,
    lastHitDamage: Int,
    pendingBoonChoices: List<BoonDefinition>,
    newlyUnlockedThemeId: String?,
    onSelectActiveBoss: (String) -> Unit,
    onCreateBoss: (name: String, maxHp: Int) -> Unit,
    onExamWeekReset: (bossId: String) -> Unit,
    onAdvanceToNode: (runId: String, nodeId: String) -> Unit,
    onStartNextRun: () -> Unit,
    onUnlockSkill: (String) -> Unit,
    onPickBoon: (String) -> Unit,
    onDismissBoonDraft: () -> Unit,
    onApplyBossTheme: (String) -> Unit,
    onDismissUnlockedThemeBanner: () -> Unit,
    initialTab: JourneyTab? = null,
    rpgEngineEnabled: Boolean = true,
    rpgCoreSnapshot: RpgCoreSnapshot? = null,
    synergyBuffs: SynergyTransientBuffs? = null,
    onOpenShopForge: (() -> Unit)? = null,
    onOpenCombatArena: (() -> Unit)? = null,
    onOpenWrapped: (() -> Unit)? = null,
    onOpenSynergyBoard: (() -> Unit)? = null,
    onEnableRpgEngine: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = HabitatMotion.isReducedMotion()
    val haptic = LocalHapticFeedback.current

    if (!rpgEngineEnabled) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(tokens.contentPaddingDp)
                .testTag("journey_disabled_state"),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HabitatEmptyStateCard(
                state = HabitatEmptyStateModel.DataStatusEmpty(
                    status = WrappedDataStatus.MODULE_DISABLED,
                    moduleLabel = "RPG Engine"
                ),
                testTag = "journey_module_disabled_card"
            )
            if (onEnableRpgEngine != null) {
                Button(
                    onClick = onEnableRpgEngine,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.gold),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("journey_enable_rpg_button")
                ) {
                    Text("Enable RPG Engine")
                }
            }
        }
        return
    }

    var selectedTab by rememberSaveable(initialTab) { mutableStateOf(initialTab ?: JourneyTab.MAP) }
    var compactMapMode by rememberSaveable { mutableStateOf(false) }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var bossPendingReset by remember { mutableStateOf<BossState?>(null) }
    var inspectedNode by remember { mutableStateOf<DungeonNode?>(null) }

    val activeBoss = remember(bosses, activeBossId) {
        bosses.firstOrNull { it.id == activeBossId } ?: bosses.firstOrNull()
    }
    val secondaryBosses = remember(bosses, activeBoss) {
        bosses.filter { it.id != activeBoss?.id }
    }
    val activeRun = remember(dungeonRuns) {
        dungeonRuns.firstOrNull { !it.isBossDefeated } ?: dungeonRuns.firstOrNull()
    }
    val activeGraph = remember(activeRun?.runId, activeRun?.seed, activeRun?.graphJson) {
        activeRun?.let { run ->
            run.graphJson?.let { raw ->
                runCatching { journeyGraphJson.decodeFromString(DungeonMapGraph.serializer(), raw) }.getOrNull()
            } ?: DungeonMapGenerator.generate(run.seed, activeBoss?.name)
        }
    }
    val totalEarnedSp = remember(dungeonRuns, bosses) {
        maxOf(dungeonRuns.sumOf { it.skillPointsEarned }, bosses.count { it.defeated })
    }
    val modifiers = remember(unlockedSkillIds, ownedBoonIds) {
        (SkillTreeCatalog.aggregateModifiers(unlockedSkillIds) + StoryAndBoonCatalog.aggregateBoonModifiers(ownedBoonIds)).clamped()
    }

    // Hit-stop micro-shake and floating damage number on real boss hits
    val shakeAnim = remember { Animatable(0f) }
    val dmgFloatAnim = remember { Animatable(0f) }
    LaunchedEffect(lastHitKey) {
        if (lastHitKey > 0 && lastHitDamage > 0 && !reducedMotion && !tokens.simpleMode) {
            if (tokens.hapticsEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            shakeAnim.snapTo(1f)
            dmgFloatAnim.snapTo(0f)
            shakeAnim.animateTo(0f, tween(220))
            dmgFloatAnim.animateTo(1f, tween(700))
        }
    }
    val shakeOffsetPx = shakeAnim.value * kotlin.math.sin(shakeAnim.value * Math.PI.toFloat() * 6f) * 8f

    Box(modifier = modifier.fillMaxSize()) {
        JourneyAdaptiveLayout(
            contentPaddingDp = tokens.contentPaddingDp,
            itemGapDp = tokens.itemGapDp,
            leftPaneItems = {
            // Header (TOWN_SUNLIGHT mood)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (curboxFocusActive) "JOURNEY • FOCUS LOCK ACTIVE" else "TOWN SUNLIGHT • JOURNEY HUB",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (curboxFocusActive) colors.positive else TownSunlightPalette.accentPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.nav_journey),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Button(
                        onClick = { showCreateDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.gold,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("create_boss_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("New Boss", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Town Sunlight hero readout + quick destinations + honest Synergy buff badges
            if (rpgCoreSnapshot != null || onOpenShopForge != null || onOpenCombatArena != null) {
                item {
                    HabitatRpgMoodSurface(mood = HabitatRpgMood.TOWN_SUNLIGHT) {
                        val sun = LocalHabitatRpgPalette.current
                        val badges = remember(synergyBuffs) {
                            synergyBuffs?.let {
                                RpgMoodAndScreenMapper.synergyBuffBadges(it, liveHooksWired = false)
                            }.orEmpty()
                        }
                        HabitatSectionCard(
                            containerColor = sun.surface,
                            contentColor = sun.inkPrimary,
                            accentStripColor = sun.accentPrimary,
                            testTag = "journey_town_summary_card"
                        ) {
                            if (rpgCoreSnapshot != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "LVL ${rpgCoreSnapshot.level}",
                                            style = MaterialTheme.typography.titleMedium.tabular(),
                                            color = sun.inkPrimary
                                        )
                                        Text(
                                            text = "HP ${rpgCoreSnapshot.currentHp}/${rpgCoreSnapshot.maxHp} • MP ${rpgCoreSnapshot.currentMana}/${rpgCoreSnapshot.maxMana}",
                                            style = MaterialTheme.typography.labelSmall.tabular(),
                                            color = sun.inkSecondary
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "${rpgCoreSnapshot.goldBalance} Gold",
                                            style = MaterialTheme.typography.titleMedium.tabular(),
                                            color = sun.accentPrimary
                                        )
                                        Text(
                                            text = "${rpgCoreSnapshot.xpIntoCurrentLevel}/${rpgCoreSnapshot.xpRequiredForNextLevel} XP",
                                            style = MaterialTheme.typography.labelSmall.tabular(),
                                            color = sun.inkSecondary
                                        )
                                    }
                                }
                            }
                            if (badges.isNotEmpty()) {
                                badges.forEach { badge ->
                                    Text(
                                        text = "${badge.label} — ${badge.detail}",
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = sun.accentSecondary
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (onOpenShopForge != null) {
                                    OutlinedButton(
                                        onClick = onOpenShopForge,
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_shop_forge_button")
                                    ) { Text("Shop & Forge", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                }
                                if (onOpenCombatArena != null) {
                                    OutlinedButton(
                                        onClick = onOpenCombatArena,
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_combat_arena_button")
                                    ) { Text("Arena", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                }
                            }
                            if (onOpenWrapped != null || onOpenSynergyBoard != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (onOpenWrapped != null) {
                                        TextButton(
                                            onClick = onOpenWrapped,
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_wrapped_button")
                                        ) { Text("Wrapped 7/14", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    }
                                    if (onOpenSynergyBoard != null) {
                                        TextButton(
                                            onClick = onOpenSynergyBoard,
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_synergy_board_button")
                                        ) { Text("Synergies (7)", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Unlocked Boss Theme celebration banner with one-tap Apply Theme
            if (newlyUnlockedThemeId != null) {
                val slot = HabitatBuiltInPresets.bossSlotById(newlyUnlockedThemeId)
                if (slot != null) {
                    item {
                        HabitatSegmentedCard(
                            position = SegmentPosition.SINGLE,
                            containerColor = colors.gold.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("unlocked_boss_theme_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(slot.previewAccentHex))
                                        .border(2.dp, Color(slot.previewBackgroundHex), CircleShape)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("BOSS THEME UNLOCKED", style = MaterialTheme.typography.labelSmall, color = colors.gold)
                                    Text(slot.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                                Button(
                                    onClick = {
                                        onApplyBossTheme(slot.id)
                                        onDismissUnlockedThemeBanner()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.gold),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("apply_unlocked_boss_theme_button")
                                ) {
                                    Text("Apply Theme", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            // Segmented tab switcher: Map | Skill Tree | Story & Relics
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(tokens.cardShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(BorderStroke(tokens.borderWidthDp, colors.border), tokens.cardShape(14.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    JourneyTab.entries.forEach { tab ->
                        val active = tab == selectedTab
                        Surface(
                            onClick = { selectedTab = tab },
                            shape = tokens.buttonShape(10.dp),
                            color = if (active) colors.gold.copy(alpha = 0.20f) else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("journey_tab_${tab.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) colors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    softWrap = true,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            },
            rightPaneItems = {
            when (selectedTab) {
                JourneyTab.MAP -> {
                    // 2D Procedural Dungeon Map card
                    if (activeRun != null && activeGraph != null) {
                        item {
                            val currentNode = activeGraph.nodeById(activeRun.currentNodeId) ?: activeGraph.startNode()
                            HabitatSectionCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("journey_dungeon_card"),
                                containerColor = TorchstoneCavernPalette.surface,
                                contentColor = TorchstoneCavernPalette.inkPrimary,
                                accentStripColor = TorchstoneCavernPalette.accentPrimary
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = "WEEK ${activeRun.weekIndex} • LAYER ${currentNode.layer + 1}/${activeGraph.layerCount}",
                                                style = MaterialTheme.typography.labelSmall.tabular(),
                                                color = colors.gold
                                            )
                                            Text(
                                                text = "${activeRun.availableSteps} step${if (activeRun.availableSteps == 1) "" else "s"} ready",
                                                style = MaterialTheme.typography.titleMedium.tabular(),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        TextButton(
                                            onClick = { compactMapMode = !compactMapMode },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("toggle_compact_map_button")
                                        ) {
                                            Icon(
                                                imageVector = if (compactMapMode) Icons.Rounded.OpenInFull else Icons.Rounded.CloseFullscreen,
                                                contentDescription = null,
                                                tint = colors.gold,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = if (compactMapMode) "Full Map" else "Compact",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.gold
                                            )
                                        }
                                    }

                                    if (compactMapMode) {
                                        DungeonMiniPathBar(
                                            layerCount = activeGraph.layerCount,
                                            currentLayer = currentNode.layer,
                                            bossDefeated = activeRun.isBossDefeated,
                                            curboxFocusActive = curboxFocusActive,
                                            modifier = Modifier.padding(vertical = 8.dp)
                                        )
                                    } else {
                                        DungeonMapCanvas(
                                            graph = activeGraph,
                                            run = activeRun,
                                            selectedNodeId = inspectedNode?.id,
                                            curboxFocusActive = curboxFocusActive,
                                            onNodeTapped = { tapped ->
                                                inspectedNode = tapped
                                                if (DungeonMapGenerator.canMoveTo(activeRun, activeGraph, tapped.id)) {
                                                    onAdvanceToNode(activeRun.runId, tapped.id)
                                                }
                                            }
                                        )
                                    }

                                    // Active / reachable node detail strip
                                    val displayNode = inspectedNode ?: currentNode
                                    val canStep = DungeonMapGenerator.canMoveTo(activeRun, activeGraph, displayNode.id)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(tokens.buttonShape(10.dp))
                                            .background(colors.elevated.copy(alpha = 0.65f))
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${displayNode.type.name.replace('_', ' ')} • ${displayNode.title}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = nodeHint(displayNode.type),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (canStep) {
                                            Button(
                                                onClick = { onAdvanceToNode(activeRun.runId, displayNode.id) },
                                                colors = ButtonDefaults.buttonColors(containerColor = colors.gold),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("advance_dungeon_node_button")
                                            ) {
                                                Text("Step", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }

                                    if (activeRun.isBossDefeated) {
                                        OutlinedButton(
                                            onClick = onStartNextRun,
                                            border = BorderStroke(1.dp, colors.positive),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("start_next_run_button")
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = colors.positive, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Start Next Procedural Run", color = colors.positive)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Active Boss Hero Card (TORCHSTONE_CAVERN mood) with reduced-motion-safe hit impact
                    item {
                        Box(
                            modifier = Modifier
                                .habitatHitImpact(triggerKey = lastHitKey)
                                .graphicsLayer { translationX = shakeOffsetPx }
                        ) {
                            if (activeBoss != null) {
                                val hpFraction = if (activeBoss.maxHp > 0) {
                                    activeBoss.currentHp.toFloat() / activeBoss.maxHp.toFloat()
                                } else 0f
                                val statusColor = if (activeBoss.defeated) TorchstoneCavernPalette.verdant else TorchstoneCavernPalette.accentPrimary

                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("active_boss_card"),
                                    shape = tokens.cardShape(tokens.cardCornerRadiusDp + 4.dp),
                                    color = TorchstoneCavernPalette.surface,
                                    contentColor = TorchstoneCavernPalette.inkPrimary,
                                    border = BorderStroke(tokens.borderWidthDp, if (activeBoss.defeated) TorchstoneCavernPalette.verdant else TorchstoneCavernPalette.border)
                                ) {
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        StippleCanvas(
                                            primaryColor = statusColor.copy(alpha = tokens.stippleOpacity),
                                            secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = tokens.stippleOpacity),
                                            seed = activeBoss.id.hashCode(),
                                            dotCount = 130,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(140.dp)
                                                .align(Alignment.TopCenter)
                                        )
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(20.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(999.dp))
                                                        .background(statusColor.copy(alpha = 0.16f))
                                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                                ) {
                                                    Text(
                                                        text = if (activeBoss.defeated) "DEFEATED" else "WEEKLY BOSS",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = statusColor
                                                    )
                                                }
                                                Text(
                                                    text = "Resets: ${activeBoss.resetCount}",
                                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                val nowMs = remember(activeBoss.id, activeBoss.resetCount) { System.currentTimeMillis() }
                                                val cycleDay = remember(activeBoss, nowMs) {
                                                    BossDamageEngine.daysElapsedSinceStart(activeBoss, nowMs) + 1L
                                                }
                                                Text(activeBoss.name, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                                                Text("${activeBoss.currentHp} / ${activeBoss.maxHp} HP", style = MaterialTheme.typography.titleLarge.tabular(), color = statusColor)
                                                Text("Cycle Day $cycleDay", style = MaterialTheme.typography.labelSmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            HabitatBossProgressBar(progress = hpFraction, color = statusColor)
                                            OutlinedButton(
                                                onClick = { bossPendingReset = activeBoss },
                                                border = BorderStroke(1.dp, colors.border),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .testTag("exam_week_reset_button")
                                            ) {
                                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = colors.gold, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(8.dp))
                                                Text("Exam-Week Reset (Zero Punishment)", color = MaterialTheme.colorScheme.onSurface)
                                            }
                                        }
                                    }
                                }
                            } else {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("bosses_empty_state"),
                                    shape = tokens.cardShape(),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(tokens.borderWidthDp, colors.border)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = colors.gold, modifier = Modifier.size(30.dp))
                                        Text("No Weekly Boss yet", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                                        Text(
                                            text = "Create your own Weekly Boss above. Completed tasks, subtasks, Anki deltas, workouts, and focus sessions earn steps and deal real damage.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            // Floating damage readout on real boss hit
                            if (lastHitDamage > 0 && dmgFloatAnim.value in 0.01f..0.98f && !reducedMotion && !tokens.simpleMode) {
                                Text(
                                    text = "-$lastHitDamage HP",
                                    style = MaterialTheme.typography.titleLarge.tabular(),
                                    color = colors.gold,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(16.dp)
                                        .graphicsLayer {
                                            translationY = -dmgFloatAnim.value * 48f
                                            alpha = 1f - dmgFloatAnim.value
                                        }
                                )
                            }
                        }
                    }

                    // Daily Recap Card built strictly from real persisted data
                    item {
                        RunRecapCard(
                            tasks = tasks,
                            activityEvents = activityEvents,
                            activeRun = activeRun,
                            workouts = workouts,
                            transactions = transactions,
                            relics = relics,
                            ownedBoonCount = ownedBoonIds.size,
                            modifiers = modifiers
                        )
                    }

                    // Secondary bosses switcher
                    if (secondaryBosses.isNotEmpty()) {
                        item {
                            Text("Other Bosses", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        items(secondaryBosses, key = { it.id }) { boss ->
                            Surface(
                                onClick = { onSelectActiveBoss(boss.id) },
                                shape = tokens.cardShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(tokens.borderWidthDp, colors.border),
                                modifier = Modifier.fillMaxWidth().testTag("select_boss_${boss.id}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(boss.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                        Text(if (boss.defeated) "Defeated" else "Tap to set active", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text("${boss.currentHp}/${boss.maxHp} HP", style = MaterialTheme.typography.labelMedium.tabular(), color = if (boss.defeated) colors.positive else colors.gold)
                                }
                            }
                        }
                    }
                }

                JourneyTab.SKILL_TREE -> {
                    item {
                        SkillTreeContent(
                            unlockedSkillIds = unlockedSkillIds,
                            totalEarnedPoints = totalEarnedSp,
                            onUnlockSkill = onUnlockSkill
                        )
                    }
                }

                JourneyTab.STORY_RELICS -> {
                    // Unlocked Boss Themes with one-tap Apply
                    item {
                        Text("Boss Themes", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            HabitatBuiltInPresets.bossThemeSlots.forEach { slot ->
                                val unlocked = slot.id in unlockedBossThemeIds
                                HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(Color(slot.previewAccentHex))
                                                .border(2.dp, Color(slot.previewBackgroundHex), CircleShape)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(slot.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                            Text(
                                                text = if (unlocked) "Unlocked — tap to equip" else slot.unlockHint,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (unlocked) {
                                            Button(
                                                onClick = { onApplyBossTheme(slot.id) },
                                                colors = ButtonDefaults.buttonColors(containerColor = colors.gold),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("Apply", style = MaterialTheme.typography.labelMedium)
                                            }
                                        } else {
                                            Icon(Icons.Rounded.Lock, contentDescription = "Locked", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Overarching Story Chapters
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Chronicle", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                            Text("${unlockedStoryIds.size}/${StoryAndBoonCatalog.storyBeats.size}", style = MaterialTheme.typography.labelMedium.tabular(), color = colors.gold)
                        }
                    }
                    items(StoryAndBoonCatalog.storyBeats, key = { it.id }) { beat ->
                        val unlocked = beat.id in unlockedStoryIds
                        HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("CHAPTER ${beat.chapterNumber}", style = MaterialTheme.typography.labelSmall.tabular(), color = if (unlocked) colors.gold else MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (!unlocked) Icon(Icons.Rounded.Lock, contentDescription = "Locked chapter", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                                }
                                Text(if (unlocked) beat.title else "Uncharted Margin", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = if (unlocked) beat.reflection else "Reach a ${beat.trigger.name.replace('_', ' ').lowercase()} to uncover this page.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Drafted Boons
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Boons", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                            Text("${ownedBoonIds.size}/${StoryAndBoonCatalog.boons.size}", style = MaterialTheme.typography.labelMedium.tabular(), color = colors.gold)
                        }
                    }
                    if (ownedBoonIds.isEmpty()) {
                        item {
                            HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Defeat a Weekly Boss to draft 1 of 3 permanent run boons.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        val ownedList = ownedBoonIds.mapNotNull { StoryAndBoonCatalog.boonById(it) }
                        items(ownedList, key = { it.id }) { boon ->
                            HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(boon.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                        Text(boon.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(boon.statTag, style = MaterialTheme.typography.labelMedium.tabular(), color = colors.gold)
                                }
                            }
                        }
                    }

                    // Relic Collection
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Relic Collection", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                            Text("${relics.size}", style = MaterialTheme.typography.labelMedium.tabular(), color = colors.gold)
                        }
                    }
                    if (relics.isEmpty()) {
                        item {
                            HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Defeat a Weekly Boss to earn a deterministic Relic Chest.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    } else {
                        items(relics.chunked(2)) { rowItems ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                rowItems.forEach { relic ->
                                    val rarityColor = when (relic.rarity) {
                                        RelicRarity.GOLDEN -> colors.gold
                                        RelicRarity.EPIC -> colors.danger
                                        RelicRarity.RARE -> colors.positive
                                        RelicRarity.COMMON -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.weight(1f)) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(relic.rarity.name, style = MaterialTheme.typography.labelSmall, color = rarityColor)
                                            Text(relic.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
                                }
                                if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            }
        )

        ParticleEmitter(
            burstKey = lastHitKey,
            primaryColor = colors.gold,
            secondaryColor = colors.positive,
            accentColor = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxSize()
        )
    }

    if (pendingBoonChoices.isNotEmpty()) {
        BoonDraftDialog(
            choices = pendingBoonChoices,
            onPick = onPickBoon,
            onDismiss = onDismissBoonDraft
        )
    }

    if (showCreateDialog) {
        JourneyCreateBossDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, maxHp ->
                onCreateBoss(name, maxHp)
                showCreateDialog = false
            }
        )
    }

    bossPendingReset?.let { target ->
        AlertDialog(
            onDismissRequest = { bossPendingReset = null },
            containerColor = colors.elevated,
            title = { Text("Exam-Week Reset", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Text(
                    text = "Restore \"${target.name}\" to ${target.maxHp} HP for a gentle restart. Your relics, boons, skills, and story chapters remain intact.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onExamWeekReset(target.id)
                        bossPendingReset = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.gold),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_exam_week_reset_button")
                ) { Text("Reset Kindly") }
            },
            dismissButton = {
                TextButton(onClick = { bossPendingReset = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            }
        )
    }
}

private fun nodeHint(type: DungeonNodeType): String = when (type) {
    DungeonNodeType.START -> "Free first step onto the weekly path"
    DungeonNodeType.TASK_ROOM -> "Steady advance from completed tasks"
    DungeonNodeType.LOOT_CACHE -> "Awards +1 Skill Point (more with perks)"
    DungeonNodeType.CRIT_SHRINE -> "Marks a sharpened focus checkpoint"
    DungeonNodeType.REST_CAMP -> "Quiet waypoint — zero pressure"
    DungeonNodeType.STORY_BEACON -> "Unlocks the next Chronicle chapter"
    DungeonNodeType.WEEKLY_BOSS -> "Defeat the active Weekly Boss to clear"
}

@Composable
fun BoonDraftDialog(
    choices: List<BoonDefinition>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevated,
        title = {
            Column {
                Text("BOSS DEFEATED • BOON DRAFT", style = MaterialTheme.typography.labelSmall, color = colors.gold)
                Text("Choose 1 Synergy", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                choices.forEach { boon ->
                    Surface(
                        onClick = { onPick(boon.id) },
                        shape = tokens.cardShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, colors.gold.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth().testTag("boon_choice_${boon.id}")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(boon.name, style = MaterialTheme.typography.titleSmall, color = colors.gold)
                                Text(boon.statTag, style = MaterialTheme.typography.labelSmall.tabular(), color = colors.positive)
                            }
                            Text(boon.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Later")
            }
        }
    )
}

@Composable
private fun JourneyCreateBossDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, maxHp: Int) -> Unit
) {
    val colors = LocalHabitatColors.current
    var name by rememberSaveable { mutableStateOf("") }
    var hpInput by rememberSaveable { mutableStateOf("100") }
    val parsedHp = hpInput.toIntOrNull()?.coerceIn(10, 2000)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevated,
        title = { Text("Create Weekly Boss", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Boss name") },
                    placeholder = { Text("e.g., Week 1 Sprint") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("boss_name_input")
                )
                OutlinedTextField(
                    value = hpInput,
                    onValueChange = { input -> hpInput = input.filter { it.isDigit() }.take(4) },
                    label = { Text("Max HP (10–2000)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("boss_hp_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = name.trim()
                    if (clean.isNotEmpty() && parsedHp != null) onConfirm(clean, parsedHp)
                },
                enabled = name.trim().isNotEmpty() && parsedHp != null,
                colors = ButtonDefaults.buttonColors(containerColor = colors.gold),
                modifier = Modifier.heightIn(min = 48.dp).testTag("save_boss_button")
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}
