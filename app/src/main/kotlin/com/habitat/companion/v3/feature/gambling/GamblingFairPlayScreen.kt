package com.habitat.companion.v3.feature.gambling

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.components.HabitatEmptyStateCard
import com.habitat.companion.v3.core.design.components.HabitatEmptyStateModel
import com.habitat.companion.v3.core.design.components.HabitatReadableContainer
import com.habitat.companion.v3.core.design.components.HabitatSectionCard
import com.habitat.companion.v3.core.design.components.HabitatSheetFrame
import com.habitat.companion.v3.core.design.components.HabitatStoppingCueBanner
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.HabitatTouchTargets
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.rpg.gambling.BlackjackAction
import com.habitat.companion.v3.core.domain.rpg.gambling.CoinFlipChoice
import com.habitat.companion.v3.core.domain.rpg.gambling.DiceOverUnderChoice
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingConfig
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingMode
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStakeCurrency
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStatsSnapshot
import com.habitat.companion.v3.core.domain.rpg.gambling.HighLowChoice
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedDataStatus
import com.habitat.companion.v3.core.ui.gambling.GamblingAnimationSpec
import com.habitat.companion.v3.core.ui.gambling.GamblingPlaybackPhase
import com.habitat.companion.v3.core.ui.gambling.GamblingPlaybackState
import com.habitat.companion.v3.core.ui.gambling.GamblingUiGuardMapper
import com.habitat.companion.v3.core.ui.layout.HabitatWindowLayoutSpec

/**
 * Wave 12C/12H Opt-In Fair-Play Virtual Gambling screen.
 * - Strictly blocked with a neutral `OPTED_OUT` state while `gamblingEnabled == false` (zero upsells).
 * - Displays published RTPs (`0.960–0.985`), `applyMultipliers = false`, dual-currency label,
 *   self-exclusion pause controls, and `HabitatStoppingCueBanner` on caps/pause.
 * - Mandatory `HabitatSheetFrame` confirmation before wagering `BUM_TIME_MINUTES`.
 * - Zero auto-spin, zero near-miss rigging, zero loss-chasing loops.
 * - Capped at `560.dp` readable width on `MEDIUM`/`EXPANDED` tablets so cards stay calm & focused.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamblingFairPlayScreen(
    snapshot: GamblingStatsSnapshot,
    config: GamblingConfig = GamblingConfig(),
    onPlayCoinFlip: (choice: CoinFlipChoice, wager: Int) -> Unit,
    onPlayDice: (choice: DiceOverUnderChoice, wager: Int) -> Unit,
    onPlayHighLow: (guess: HighLowChoice, wager: Int) -> Unit,
    onPlayLootWheel: (wager: Int) -> Unit,
    onDealBlackjack: (wager: Int) -> Unit,
    onActBlackjack: (BlackjackAction) -> Unit,
    onPause24Hours: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    latestPlayback: GamblingPlaybackState? = null,
    onOptInEnable: (() -> Unit)? = null
) {
    BackHandler(onBack = onBack)

    val nowMs = remember(snapshot.dailyCounters.roundsPlayed, snapshot.pausedUntilEpochMs) {
        System.currentTimeMillis()
    }
    val guard = remember(snapshot, config, nowMs) {
        GamblingUiGuardMapper.resolveGuardState(snapshot, config, nowMs)
    }

    var wagerAmount by rememberSaveable(snapshot.activeCurrency) {
        mutableIntStateOf(if (snapshot.activeCurrency == GamblingStakeCurrency.RPG_GOLD) 5 else 2)
    }
    var pendingBumTimeAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var playbackPhase by remember { mutableStateOf(GamblingPlaybackPhase.IDLE) }

    val maxWager = GamblingUiGuardMapper.maxSingleWager(snapshot.activeCurrency, config)
    val safeWager = wagerAmount.coerceIn(1, maxWager)

    fun invokeWithEthicalConfirm(actionLabel: String, execute: () -> Unit) {
        if (guard.requiresExplicitConfirmSheet) {
            pendingBumTimeAction = actionLabel to execute
        } else {
            execute()
        }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("gambling_fair_play_screen"),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            HabitatReadableContainer(
                maxWidthDp = HabitatWindowLayoutSpec.MAX_GAMBLING_WIDTH_DP.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = HabitatSpacing.Sm, vertical = HabitatSpacing.Sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Xs)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("gambling_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("OPTIONAL VIRTUAL PLAY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Fair-Play Corner", style = MaterialTheme.typography.titleLarge)
                    }
                }
            }

            if (!guard.isAccessible) {
                var showOptInConfirm by rememberSaveable { mutableStateOf(false) }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(HabitatSpacing.Lg),
                    verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    HabitatReadableContainer(
                        maxWidthDp = HabitatWindowLayoutSpec.MAX_GAMBLING_WIDTH_DP.dp
                    ) {
                        HabitatEmptyStateCard(
                            state = HabitatEmptyStateModel.DataStatusEmpty(
                                status = WrappedDataStatus.OPTED_OUT,
                                moduleLabel = "Virtual Play"
                            ),
                            testTag = "gambling_opted_out_card"
                        )
                        if (onOptInEnable != null) {
                            Button(
                                onClick = { showOptInConfirm = true },
                                modifier = Modifier
                                    .padding(top = HabitatSpacing.Md)
                                    .heightIn(min = HabitatTouchTargets.Minimum)
                                    .testTag("gambling_opt_in_button")
                            ) {
                                Text("Review & Opt In")
                            }
                        }
                    }
                }
                if (showOptInConfirm && onOptInEnable != null) {
                    AlertDialog(
                        onDismissRequest = { showOptInConfirm = false },
                        title = { Text("Enable Fair-Play Virtual Stakes?") },
                        text = {
                            Text(
                                "Virtual play uses zero real money, zero ads, and published RTPs (applyMultipliers = false). " +
                                    "Daily caps and a 24-hour self-exclusion pause are always enforced."
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showOptInConfirm = false
                                    onOptInEnable()
                                },
                                modifier = Modifier.heightIn(min = HabitatTouchTargets.Minimum).testTag("gambling_opt_in_confirm_button")
                            ) { Text("Enable Fair Play") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showOptInConfirm = false }, modifier = Modifier.heightIn(min = HabitatTouchTargets.Minimum)) {
                                Text("Keep OFF")
                            }
                        }
                    )
                }
                return@Surface
            }

            val controlsLocked = GamblingAnimationSpec.areControlsLocked(playbackPhase)
            val canWagerNow = !controlsLocked && !guard.isSelfExcluded && !guard.isDailyRoundsCapReached && !guard.isDailyLossCapReached

            HabitatReadableContainer(
                maxWidthDp = HabitatWindowLayoutSpec.MAX_GAMBLING_WIDTH_DP.dp,
                modifier = Modifier.weight(1f)
            ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(HabitatSpacing.Lg),
                verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)
            ) {
                // Fairness disclosure card
                item {
                    HabitatSectionCard(
                        accentStripColor = MaterialTheme.colorScheme.primary,
                        testTag = "gambling_fairness_banner"
                    ) {
                        Text(guard.fairnessBannerText, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Active currency: ${GamblingUiGuardMapper.currencyLabel(snapshot.activeCurrency)} • Rounds today: ${snapshot.dailyCounters.roundsPlayed}/${config.sanitized().maxDailyRounds}",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Ethical stopping cue on self-exclusion or daily cap
                guard.stoppingCueKind?.let { cue ->
                    item {
                        HabitatStoppingCueBanner(
                            kind = cue,
                            stopLabel = "Leave for now",
                            detailNote = guard.stoppingCueDetail,
                            onStop = onBack,
                            testTag = "gambling_stopping_cue"
                        )
                    }
                }

                // Outcome-first settled round visualizer (strict <= 900ms, zero LDW, zero near-miss)
                latestPlayback?.let { playback ->
                    item(key = "gambling_settled_stage") {
                        GamblingSettledStageCard(
                            playback = playback,
                            onPlaybackPhaseChanged = { nextPhase -> playbackPhase = nextPhase }
                        )
                    }
                }

                // Active Blackjack hand (crash-safe recovery)
                snapshot.activeBlackjackHand?.let { hand ->
                    item {
                        HabitatSectionCard(
                            accentStripColor = MaterialTheme.colorScheme.secondary,
                            testTag = "gambling_active_blackjack_card"
                        ) {
                            Text("BLACKJACK IN PROGRESS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            Text("Wager: ${hand.wagerAmount} ${GamblingUiGuardMapper.currencyLabel(hand.currency)}", style = MaterialTheme.typography.labelMedium.tabular())
                            Text("Player: ${hand.playerCards.joinToString(" ") { it.shortLabel() }}", style = MaterialTheme.typography.titleMedium.tabular())
                            Text("Dealer: ${hand.dealerCards.firstOrNull()?.shortLabel() ?: "—"} ?", style = MaterialTheme.typography.bodyMedium.tabular())
                            Row(horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)) {
                                Button(
                                    onClick = { onActBlackjack(BlackjackAction.HIT) },
                                    enabled = !controlsLocked,
                                    modifier = Modifier.weight(1f).heightIn(min = HabitatTouchTargets.Minimum).testTag("blackjack_hit_button")
                                ) { Text("Hit") }
                                OutlinedButton(
                                    onClick = { onActBlackjack(BlackjackAction.STAND) },
                                    enabled = !controlsLocked,
                                    modifier = Modifier.weight(1f).heightIn(min = HabitatTouchTargets.Minimum).testTag("blackjack_stand_button")
                                ) { Text("Stand") }
                            }
                        }
                    }
                }

                // Fixed single-round wager stepper (no auto-spin)
                item {
                    HabitatSectionCard(testTag = "gambling_wager_card") {
                        Text(
                            text = "Single-round wager: $safeWager / $maxWager ${GamblingUiGuardMapper.currencyLabel(snapshot.activeCurrency)}",
                            style = MaterialTheme.typography.titleSmall.tabular()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)) {
                            OutlinedButton(
                                onClick = { wagerAmount = (safeWager - 1).coerceAtLeast(1) },
                                enabled = safeWager > 1,
                                modifier = Modifier.heightIn(min = HabitatTouchTargets.Minimum).testTag("wager_minus_button")
                            ) { Text("-1") }
                            OutlinedButton(
                                onClick = { wagerAmount = (safeWager + 1).coerceAtMost(maxWager) },
                                enabled = safeWager < maxWager,
                                modifier = Modifier.heightIn(min = HabitatTouchTargets.Minimum).testTag("wager_plus_button")
                            ) { Text("+1") }
                        }
                        if (guard.requiresExplicitConfirmSheet) {
                            Text(
                                text = "Confirmation sheet required before locking Bum Time minutes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Published-RTP modes list (5 modes)
                items(snapshot.modesMetadata, key = { it.mode.name }) { meta ->
                    HabitatSectionCard(testTag = "gambling_mode_${meta.mode.name.lowercase()}") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(meta.displayName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "RTP ${GamblingUiGuardMapper.formatRtpPercent(meta.theoreticalRtpRatio)}",
                                style = MaterialTheme.typography.labelLarge.tabular(),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(meta.publishedOddsSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        when (meta.mode) {
                            GamblingMode.COIN_FLIP -> Row(horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)) {
                                OutlinedButton(
                                    onClick = { invokeWithEthicalConfirm("Coin Flip (Heads)") { onPlayCoinFlip(CoinFlipChoice.HEADS, safeWager) } },
                                    enabled = canWagerNow && snapshot.activeBlackjackHand == null,
                                    modifier = Modifier.weight(1f).heightIn(min = HabitatTouchTargets.Minimum)
                                ) { Text("Heads") }
                                OutlinedButton(
                                    onClick = { invokeWithEthicalConfirm("Coin Flip (Tails)") { onPlayCoinFlip(CoinFlipChoice.TAILS, safeWager) } },
                                    enabled = canWagerNow && snapshot.activeBlackjackHand == null,
                                    modifier = Modifier.weight(1f).heightIn(min = HabitatTouchTargets.Minimum)
                                ) { Text("Tails") }
                            }
                            GamblingMode.DICE_OVER_UNDER -> Row(horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)) {
                                OutlinedButton(
                                    onClick = { invokeWithEthicalConfirm("Dice Over 50") { onPlayDice(DiceOverUnderChoice(50, isOver = true), safeWager) } },
                                    enabled = canWagerNow && snapshot.activeBlackjackHand == null,
                                    modifier = Modifier.weight(1f).heightIn(min = HabitatTouchTargets.Minimum)
                                ) { Text("Over 50") }
                                OutlinedButton(
                                    onClick = { invokeWithEthicalConfirm("Dice Under 50") { onPlayDice(DiceOverUnderChoice(50, isOver = false), safeWager) } },
                                    enabled = canWagerNow && snapshot.activeBlackjackHand == null,
                                    modifier = Modifier.weight(1f).heightIn(min = HabitatTouchTargets.Minimum)
                                ) { Text("Under 50") }
                            }
                            GamblingMode.HIGH_LOW_CARD -> Row(horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)) {
                                OutlinedButton(
                                    onClick = { invokeWithEthicalConfirm("High-Low (Higher)") { onPlayHighLow(HighLowChoice.HIGHER, safeWager) } },
                                    enabled = canWagerNow && snapshot.activeBlackjackHand == null,
                                    modifier = Modifier.weight(1f).heightIn(min = HabitatTouchTargets.Minimum)
                                ) { Text("Higher") }
                                OutlinedButton(
                                    onClick = { invokeWithEthicalConfirm("High-Low (Lower)") { onPlayHighLow(HighLowChoice.LOWER, safeWager) } },
                                    enabled = canWagerNow && snapshot.activeBlackjackHand == null,
                                    modifier = Modifier.weight(1f).heightIn(min = HabitatTouchTargets.Minimum)
                                ) { Text("Lower") }
                            }
                            GamblingMode.LOOT_WHEEL -> OutlinedButton(
                                onClick = { invokeWithEthicalConfirm("Loot Wheel") { onPlayLootWheel(safeWager) } },
                                enabled = canWagerNow && snapshot.activeBlackjackHand == null,
                                modifier = Modifier.heightIn(min = HabitatTouchTargets.Minimum)
                            ) { Text("Spin Once") }
                            GamblingMode.BLACKJACK -> OutlinedButton(
                                onClick = { invokeWithEthicalConfirm("Blackjack Deal") { onDealBlackjack(safeWager) } },
                                enabled = canWagerNow && snapshot.activeBlackjackHand == null,
                                modifier = Modifier.heightIn(min = HabitatTouchTargets.Minimum)
                            ) { Text("Deal Hand") }
                        }
                    }
                }

                // Non-shortenable self-exclusion button
                item {
                    HabitatSectionCard(testTag = "gambling_self_exclusion_card") {
                        Text("Self-Exclusion Pause", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (guard.isSelfExcluded) {
                                "Active (~${guard.pauseRemainingMinutes} min remaining). Pauses cannot be shortened."
                            } else {
                                "Pause virtual play for 24 hours immediately. Active pauses cannot be shortened."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onPause24Hours,
                            modifier = Modifier.heightIn(min = HabitatTouchTargets.Minimum).testTag("gambling_pause_24h_button")
                        ) {
                            Icon(Icons.Rounded.PauseCircle, contentDescription = null)
                            Text("  Pause 24 Hours")
                        }
                    }
                }
            }
            }
        }

        pendingBumTimeAction?.let { (actionLabel, execute) ->
            ModalBottomSheet(onDismissRequest = { pendingBumTimeAction = null }) {
                HabitatSheetFrame(
                    title = "Confirm Bum Time Wager",
                    subtitle = "$safeWager min • $actionLabel",
                    confirmLabel = "Lock & Play",
                    onConfirm = {
                        execute()
                        pendingBumTimeAction = null
                    },
                    onDismiss = { pendingBumTimeAction = null },
                    testTag = "gambling_bum_time_confirm_sheet"
                ) {
                    Text(
                        text = "You are about to lock $safeWager minute(s) from your Time Bank for a single fair-odds round (applyMultipliers = false).",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Cancel anytime if you prefer to keep your minutes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
