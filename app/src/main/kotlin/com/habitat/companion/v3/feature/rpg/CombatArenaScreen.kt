package com.habitat.companion.v3.feature.rpg

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.data.rpg.CombatPersistedState
import com.habitat.companion.v3.core.design.components.HabitatEmptyStateCard
import com.habitat.companion.v3.core.design.components.HabitatEmptyStateModel
import com.habitat.companion.v3.core.design.components.HabitatSectionCard
import com.habitat.companion.v3.core.design.components.HabitatStoppingCueBanner
import com.habitat.companion.v3.core.design.components.HabitatTwoPaneLayout
import com.habitat.companion.v3.core.design.components.StoppingCueKind
import com.habitat.companion.v3.core.design.theme.HabitatRpgMood
import com.habitat.companion.v3.core.design.theme.HabitatRpgMoodSurface
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.HabitatTouchTargets
import com.habitat.companion.v3.core.design.theme.HabitatWindowSizeClass
import com.habitat.companion.v3.core.design.theme.LocalHabitatRpgPalette
import com.habitat.companion.v3.core.design.theme.habitatHitImpact
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.rpg.BossRosterSnapshot
import com.habitat.companion.v3.core.domain.rpg.RpgCoreSnapshot
import com.habitat.companion.v3.core.domain.rpg.combat.CombatAction
import com.habitat.companion.v3.core.domain.rpg.combat.CombatStatus
import com.habitat.companion.v3.core.domain.rpg.combat.DownedRecoveryStatus
import com.habitat.companion.v3.core.domain.rpg.combat.EnemyKind
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedDataStatus
import com.habitat.companion.v3.core.ui.layout.HabitatWindowLayoutSpec
import com.habitat.companion.v3.core.ui.rpg.RpgMoodAndScreenMapper
import com.habitat.companion.v3.core.ui.rpg.StippleBossGenerator

/**
 * Wave 12C/12H Boss Roster/Arena & Active Combat screen rendered in the `TORCHSTONE_CAVERN` mood.
 * - `COMPACT`/`MEDIUM`: clean single-column stacked roster -> arena flow.
 * - `EXPANDED` (Honor Pad 10 landscape): two-pane split (`38%` roster / `62%` active arena).
 */
@Composable
fun CombatArenaScreen(
    rpgEngineEnabled: Boolean,
    rpgCore: RpgCoreSnapshot,
    bossRoster: BossRosterSnapshot,
    combatState: CombatPersistedState,
    onCombatAction: (CombatAction) -> Unit,
    onStartPendingEncounter: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    HabitatRpgMoodSurface(mood = HabitatRpgMood.TORCHSTONE_CAVERN) {
        val cavern = LocalHabitatRpgPalette.current
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(cavern.background)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .testTag("combat_arena_screen")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = HabitatSpacing.Sm, vertical = HabitatSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Xs)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("combat_arena_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = cavern.inkPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("TORCHSTONE CAVERN", style = MaterialTheme.typography.labelSmall, color = cavern.accentPrimary)
                    Text("Boss Arena & Combat", style = MaterialTheme.typography.titleLarge, color = cavern.inkPrimary)
                }
            }

            if (!rpgEngineEnabled) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(HabitatSpacing.Lg),
                    verticalArrangement = Arrangement.Center
                ) {
                    HabitatEmptyStateCard(
                        state = HabitatEmptyStateModel.DataStatusEmpty(
                            status = WrappedDataStatus.MODULE_DISABLED,
                            moduleLabel = "RPG Engine"
                        )
                    )
                }
                return@HabitatRpgMoodSurface
            }

            val session = combatState.activeSession
            val hitKey = session?.turnNumber ?: 0
            val isDowned = combatState.permadeathSnapshot.status == DownedRecoveryStatus.DOWNED_RECOVERY_WINDOW

            val rosterContent: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)) {
                    if (isDowned) {
                        HabitatSectionCard(
                            containerColor = cavern.surfaceElevated,
                            contentColor = cavern.inkPrimary,
                            accentStripColor = cavern.warning,
                            testTag = "combat_downed_recovery_card"
                        ) {
                            Text("DOWNED RECOVERY WINDOW", style = MaterialTheme.typography.labelSmall, color = cavern.warning)
                            Text(
                                text = "Complete real tasks or approved study proofs to recover cleanly within the 48h grace window.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = cavern.inkPrimary
                            )
                        }
                    }
                    bossRoster.activeBoss?.let { activeBoss ->
                        val bossFraction = if (activeBoss.effectiveMaxHp > 0) {
                            (activeBoss.currentHp.toFloat() / activeBoss.effectiveMaxHp.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        val bossVisualState = StippleBossGenerator.resolveBossState(
                            boss = activeBoss,
                            isDowned = isDowned
                        )
                        HabitatSectionCard(
                            containerColor = cavern.surface,
                            contentColor = cavern.inkPrimary,
                            accentStripColor = if (activeBoss.isPromotedMegaBoss) cavern.ember else cavern.accentPrimary,
                            testTag = "arena_roster_boss_card"
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Md),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StippleBossCanvas(
                                    bossId = activeBoss.bossId,
                                    bossName = activeBoss.definition.name,
                                    tier = activeBoss.effectiveTier,
                                    elementTag = activeBoss.definition.elementTag,
                                    state = bossVisualState,
                                    size = if (session == null) 96.dp else 64.dp,
                                    thumbnailMode = session != null,
                                    testTag = "arena_roster_boss_portrait"
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Xs)
                                ) {
                                    Text(
                                        text = "ACT ${bossRoster.currentActIndex} • ${bossRoster.activePackTitle.uppercase()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cavern.accentPrimary
                                    )
                                    Text(activeBoss.definition.name, style = MaterialTheme.typography.titleLarge, color = cavern.inkPrimary)
                                    Text(
                                        text = "${activeBoss.currentHp} / ${activeBoss.effectiveMaxHp} HP • ${bossRoster.defeatedCount}/${bossRoster.totalBossCount} defeated",
                                        style = MaterialTheme.typography.labelMedium.tabular(),
                                        color = cavern.ember
                                    )
                                    LinearProgressIndicator(
                                        progress = { bossFraction },
                                        color = cavern.ember,
                                        trackColor = cavern.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                    HabitatSectionCard(
                        containerColor = cavern.surfaceElevated,
                        contentColor = cavern.inkPrimary,
                        accentStripColor = cavern.accentSecondary,
                        testTag = "combat_hero_summary_card"
                    ) {
                        Text("HERO READOUT", style = MaterialTheme.typography.labelSmall, color = cavern.accentSecondary)
                        Text(
                            text = "LVL ${rpgCore.level} • HP ${rpgCore.currentHp}/${rpgCore.maxHp}",
                            style = MaterialTheme.typography.titleSmall.tabular(),
                            color = cavern.inkPrimary
                        )
                        Text(
                            text = "Pending Relic Shards: ${combatState.pendingRelicShardsBanked}",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = cavern.inkSecondary
                        )
                    }
                }
            }

            val arenaContent: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)) {
                    if (session != null) {
                        val enemyAccent = when (session.enemy.kind) {
                            EnemyKind.CRITTER -> cavern.frost
                            EnemyKind.ELITE_MONSTER -> cavern.arcane
                            EnemyKind.ACT_BOSS_GUARDIAN -> cavern.ember
                            EnemyKind.STANDARD_MONSTER -> cavern.shield
                        }
                        val enemyHpFrac = if (session.enemy.maxHp > 0) {
                            (session.enemy.currentHp.toFloat() / session.enemy.maxHp.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        val heroHpFrac = if (session.heroMaxHp > 0) {
                            (session.heroCurrentHp.toFloat() / session.heroMaxHp.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        val enemyVisualState = StippleBossGenerator.resolveEnemyState(
                            enemy = session.enemy,
                            isDowned = isDowned
                        )
                        val enemyTier = StippleBossGenerator.resolveTierForEnemyKind(session.enemy.kind)
                        val enemyElement = StippleBossGenerator.resolveElementForEnemyKind(session.enemy.kind)

                        HabitatSectionCard(
                            modifier = Modifier.habitatHitImpact(triggerKey = hitKey),
                            containerColor = cavern.surface,
                            contentColor = cavern.inkPrimary,
                            accentStripColor = enemyAccent,
                            testTag = "combat_enemy_card"
                        ) {
                            StippleBossCanvas(
                                bossId = session.enemy.enemyId,
                                bossName = session.enemy.name,
                                tier = enemyTier,
                                elementTag = enemyElement,
                                state = enemyVisualState,
                                size = 160.dp,
                                thumbnailMode = false,
                                hitTriggerKey = hitKey,
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                                testTag = "combat_enemy_portrait"
                            )
                            Text(
                                text = "${session.enemy.kind.name.replace('_', ' ')} • TURN ${session.turnNumber}",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = enemyAccent
                            )
                            Text(session.enemy.name, style = MaterialTheme.typography.headlineSmall, color = cavern.inkPrimary)
                            Text(
                                text = RpgMoodAndScreenMapper.enemyIntentLabel(session.enemy.kind, session.enemy.escapeTurnsRemaining),
                                style = MaterialTheme.typography.labelMedium,
                                color = cavern.frost
                            )
                            Text(
                                text = "HP ${session.enemy.currentHp}/${session.enemy.maxHp} • ATK ${session.enemy.attack} • DEF ${session.enemy.defense}",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = cavern.inkSecondary
                            )
                            LinearProgressIndicator(
                                progress = { enemyHpFrac },
                                color = enemyAccent,
                                trackColor = cavern.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        HabitatSectionCard(
                            containerColor = cavern.surfaceElevated,
                            contentColor = cavern.inkPrimary,
                            accentStripColor = cavern.verdant,
                            testTag = "combat_hero_card"
                        ) {
                            Text("HERO STATUS", style = MaterialTheme.typography.labelSmall, color = cavern.verdant)
                            Text(
                                text = "HP ${session.heroCurrentHp}/${session.heroMaxHp} • MP ${session.heroCurrentMana}/${session.heroMaxMana} • Shield ${session.heroShield}",
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                color = cavern.inkPrimary
                            )
                            LinearProgressIndicator(
                                progress = { heroHpFrac },
                                color = cavern.verdant,
                                trackColor = cavern.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (RpgMoodAndScreenMapper.combatStoppingCueNeeded(session.status)) {
                            HabitatStoppingCueBanner(
                                kind = StoppingCueKind.FOCUS_BLOCK_COMPLETE,
                                stopLabel = "Return to Journey",
                                detailNote = "Encounter finished (${session.status.name.replace('_', ' ')}). Step back to review your run.",
                                onStop = onBack,
                                testTag = "combat_complete_stopping_cue"
                            )
                        } else if (session.status == CombatStatus.IN_PROGRESS) {
                            Column(verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)) {
                                    CombatActionButton("Attack", cavern.ember, cavern.onAccentPrimary, Modifier.weight(1f), "combat_attack_button") {
                                        onCombatAction(CombatAction.ATTACK)
                                    }
                                    CombatActionButton("Defend", cavern.shield, cavern.background, Modifier.weight(1f), "combat_defend_button") {
                                        onCombatAction(CombatAction.DEFEND)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)) {
                                    CombatActionButton("Power (10 MP)", cavern.accentPrimary, cavern.onAccentPrimary, Modifier.weight(1f), "combat_power_button") {
                                        onCombatAction(CombatAction.SKILL_POWER_STRIKE)
                                    }
                                    CombatActionButton("Guard (8 MP)", cavern.frost, cavern.background, Modifier.weight(1f), "combat_guard_button") {
                                        onCombatAction(CombatAction.SKILL_GUARD_PULSE)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)) {
                                    CombatActionButton("Mend (12 MP)", cavern.verdant, cavern.onAccentSecondary, Modifier.weight(1f), "combat_mend_button") {
                                        onCombatAction(CombatAction.SKILL_MENDING_SPARK)
                                    }
                                    OutlinedButton(
                                        onClick = { onCombatAction(CombatAction.FLEE) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = HabitatTouchTargets.Minimum)
                                            .testTag("combat_flee_button")
                                    ) { Text("Flee", color = cavern.inkPrimary) }
                                }
                            }
                        }

                        if (session.log.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Xs)) {
                                Text("Combat Log", style = MaterialTheme.typography.titleSmall, color = cavern.inkSecondary)
                                session.log.takeLast(6).reversed().forEach { entry ->
                                    Text(
                                        text = "T${entry.turnNumber} ${entry.actor}: ${entry.summary}",
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        color = if (entry.wasCrit) cavern.accentPrimary else cavern.inkSecondary
                                    )
                                }
                            }
                        }
                    } else {
                        HabitatSectionCard(
                            containerColor = cavern.surface,
                            contentColor = cavern.inkPrimary,
                            accentStripColor = cavern.shield,
                            testTag = "combat_idle_card"
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = cavern.shield)
                            Text("No active combat encounter", style = MaterialTheme.typography.titleMedium, color = cavern.inkPrimary)
                            Text(
                                text = "Advance across dungeon nodes in Journey to trigger encounters, or check any pending room encounter below.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = cavern.inkSecondary
                            )
                            Text(
                                text = "Hero LVL ${rpgCore.level} • HP ${rpgCore.currentHp}/${rpgCore.maxHp} • Pending shards: ${combatState.pendingRelicShardsBanked}",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = cavern.accentPrimary
                            )
                            Button(
                                onClick = onStartPendingEncounter,
                                colors = ButtonDefaults.buttonColors(containerColor = cavern.accentPrimary, contentColor = cavern.onAccentPrimary),
                                modifier = Modifier.heightIn(min = HabitatTouchTargets.Minimum).testTag("start_pending_encounter_button")
                            ) {
                                Text("Check Pending Encounter")
                            }
                        }
                    }
                }
            }

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val metrics = remember(maxWidth, maxHeight) {
                    HabitatWindowLayoutSpec.resolveMetrics(maxWidth.value.toInt(), maxHeight.value.toInt())
                }
                if (metrics.widthClass == HabitatWindowSizeClass.EXPANDED) {
                    HabitatTwoPaneLayout(
                        metrics = metrics,
                        primaryWeight = 0.38f,
                        secondaryWeight = 0.62f,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = HabitatSpacing.Lg),
                        primary = { paneMod ->
                            LazyColumn(
                                modifier = paneMod.fillMaxHeight(),
                                contentPadding = PaddingValues(top = HabitatSpacing.Sm, bottom = HabitatSpacing.Xxl),
                                verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)
                            ) {
                                item(key = "roster_pane") { rosterContent() }
                            }
                        },
                        secondary = { paneMod ->
                            LazyColumn(
                                modifier = paneMod.fillMaxHeight(),
                                contentPadding = PaddingValues(top = HabitatSpacing.Sm, bottom = HabitatSpacing.Xxl),
                                verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)
                            ) {
                                item(key = "arena_pane") { arenaContent() }
                            }
                        }
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = HabitatSpacing.Lg,
                            end = HabitatSpacing.Lg,
                            top = HabitatSpacing.Sm,
                            bottom = HabitatSpacing.Xxl
                        ),
                        verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)
                    ) {
                        item(key = "roster_stacked") { rosterContent() }
                        item(key = "arena_stacked") { arenaContent() }
                    }
                }
            }
        }
    }
}

@Composable
private fun CombatActionButton(
    label: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = containerColor, contentColor = contentColor),
        modifier = modifier
            .heightIn(min = HabitatTouchTargets.Minimum)
            .testTag(testTag)
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge.tabular())
    }
}
