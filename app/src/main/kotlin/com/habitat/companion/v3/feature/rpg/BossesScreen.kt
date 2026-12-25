package com.habitat.companion.v3.feature.rpg

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.R
import com.habitat.companion.v3.core.design.components.HabitatBossProgressBar
import com.habitat.companion.v3.core.design.components.StippleCanvas
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.expressivePressScale
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.rpg.BossDamageEngine
import com.habitat.companion.v3.core.domain.rpg.BossState
import com.habitat.companion.v3.core.domain.rpg.RelicRarity
import com.habitat.companion.v3.core.domain.rpg.RelicReward

@Composable
fun BossesScreen(
    bosses: List<BossState>,
    activeBossId: String?,
    relics: List<RelicReward>,
    onSelectActiveBoss: (String) -> Unit,
    onCreateBoss: (name: String, maxHp: Int) -> Unit,
    onExamWeekReset: (bossId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var bossPendingReset by remember { mutableStateOf<BossState?>(null) }

    val activeBoss = remember(bosses, activeBossId) {
        bosses.firstOrNull { it.id == activeBossId } ?: bosses.firstOrNull()
    }
    val secondaryBosses = remember(bosses, activeBoss) {
        bosses.filter { it.id != activeBoss?.id }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("bosses_screen"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MILESTONE BOSSES",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.gold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.bosses_title),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                val createInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = { showCreateDialog = true },
                    interactionSource = createInteraction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.gold,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .expressivePressScale(createInteraction)
                        .testTag("create_boss_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("New Boss", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Active Boss Hero Card with StippleCanvas emblem & wavy HP progress bar
        item {
            if (activeBoss != null) {
                val hpFraction = if (activeBoss.maxHp > 0) {
                    activeBoss.currentHp.toFloat() / activeBoss.maxHp.toFloat()
                } else 0f
                val statusColor = if (activeBoss.defeated) colors.positive else colors.gold

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("active_boss_card"),
                    shape = RoundedCornerShape(tokens.cardCornerRadiusDp + 6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(tokens.borderWidthDp, if (activeBoss.defeated) colors.positive else colors.border)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        StippleCanvas(
                            primaryColor = statusColor.copy(alpha = tokens.stippleOpacity),
                            secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = tokens.stippleOpacity),
                            seed = activeBoss.id.hashCode(),
                            dotCount = 150,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .align(Alignment.TopCenter)
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                                        text = if (activeBoss.defeated) "DEFEATED" else "ACTIVE",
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
                                val suggestReset = remember(activeBoss, nowMs) {
                                    BossDamageEngine.shouldSuggestSoftReset(activeBoss, nowMs)
                                }
                                Text(
                                    text = activeBoss.name,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${activeBoss.currentHp} / ${activeBoss.maxHp} HP",
                                    style = MaterialTheme.typography.titleLarge.tabular(),
                                    color = statusColor
                                )
                                Text(
                                    text = if (suggestReset) {
                                        "Cycle Day $cycleDay • Gentle reset available anytime"
                                    } else {
                                        "Cycle Day $cycleDay"
                                    },
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            HabitatBossProgressBar(
                                progress = hpFraction,
                                color = statusColor
                            )

                            OutlinedButton(
                                onClick = { bossPendingReset = activeBoss },
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("exam_week_reset_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = colors.gold,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Exam-Week Reset (Zero Punishment)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            } else {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bosses_empty_state"),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        StippleCanvas(
                            primaryColor = colors.gold,
                            secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            seed = 21,
                            dotCount = 140,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = colors.gold,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "No Milestone Boss yet",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Create your own weekly Milestone Boss to turn completed tasks into damage and deterministic Relic Chests. Zero fake bosses are pre-seeded.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Damage legend
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, colors.border)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Damage Multipliers",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DamageChip("Base", "${BossDamageEngine.BASE_TASK_DAMAGE} HP", Modifier.weight(1f))
                        DamageChip("Frog", "${BossDamageEngine.FROG_CRIT_DAMAGE} HP", Modifier.weight(1f))
                        DamageChip("PR", "${BossDamageEngine.PR_CRIT_DAMAGE} HP", Modifier.weight(1f))
                        DamageChip("Frog+PR", "${BossDamageEngine.FROG_PR_CRIT_DAMAGE} HP", Modifier.weight(1f))
                    }
                }
            }
        }

        // Additional bosses switcher
        if (secondaryBosses.isNotEmpty()) {
            item {
                Text(
                    text = "Other Bosses",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(secondaryBosses, key = { it.id }) { boss ->
                Surface(
                    onClick = { onSelectActiveBoss(boss.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("select_boss_${boss.id}"),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = boss.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (boss.defeated) "Defeated" else "Tap to set active",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${boss.currentHp}/${boss.maxHp} HP",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = if (boss.defeated) colors.positive else colors.gold
                        )
                    }
                }
            }
        }

        // Relic Collection grid
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Relic Collection",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${relics.size}",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = colors.gold
                )
            }
        }

        if (relics.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Defeat a Milestone Boss to earn a deterministic Relic Chest reward.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            val chunked = relics.chunked(2)
            items(chunked) { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowItems.forEach { relic ->
                        val rarityColor = when (relic.rarity) {
                            RelicRarity.GOLDEN -> colors.gold
                            RelicRarity.EPIC -> colors.danger
                            RelicRarity.RARE -> colors.positive
                            RelicRarity.COMMON -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, rarityColor.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = relic.rarity.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = rarityColor
                                )
                                Text(
                                    text = relic.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    if (rowItems.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateBossDialog(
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
            title = {
                Text(
                    text = "Exam-Week Reset",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = "Restore \"${target.name}\" to ${target.maxHp} HP for a gentle restart. Your collected relics stay intact — zero XP penalty and zero negative HP debt.",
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
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_exam_week_reset_button")
                ) {
                    Text("Reset Kindly")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { bossPendingReset = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DamageChip(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = LocalHabitatColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.elevated)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = colors.gold,
            maxLines = 1
        )
    }
}

@Composable
private fun CreateBossDialog(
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
        title = {
            Text(
                text = "Create Milestone Boss",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Boss name") },
                    placeholder = { Text("e.g., Week 1 Sprint") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("boss_name_input")
                )
                OutlinedTextField(
                    value = hpInput,
                    onValueChange = { input -> hpInput = input.filter { it.isDigit() }.take(4) },
                    label = { Text("Max HP (10–2000)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("boss_hp_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    if (cleanName.isNotEmpty() && parsedHp != null) {
                        onConfirm(cleanName, parsedHp)
                    }
                },
                enabled = name.trim().isNotEmpty() && parsedHp != null,
                colors = ButtonDefaults.buttonColors(containerColor = colors.gold),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_boss_button")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}
