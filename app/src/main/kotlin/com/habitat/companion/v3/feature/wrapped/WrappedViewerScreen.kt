package com.habitat.companion.v3.feature.wrapped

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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.components.HabitatEmptyStateCard
import com.habitat.companion.v3.core.design.components.HabitatEmptyStateModel
import com.habitat.companion.v3.core.design.components.HabitatSectionCard
import com.habitat.companion.v3.core.design.components.HabitatSheetFrame
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.HabitatTouchTargets
import com.habitat.companion.v3.core.design.theme.rememberEffectiveReducedMotion
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedDataStatus
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedShareCardPayload
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedSnapshot
import com.habitat.companion.v3.core.ui.wrapped.WrappedEmptyPresentation
import com.habitat.companion.v3.core.ui.wrapped.WrappedViewerStateMapper
import kotlinx.coroutines.launch

enum class WrappedViewerMode(val label: String) {
    WEEKLY("Weekly (7)"),
    YEARLY("Yearly (14)")
}

/**
 * Wave 12C Weekly 7-stat & Yearly 14-page Wrapped Viewer.
 * - Zero fabrication (`NO_DATA`, `MODULE_DISABLED`, `OPTED_OUT`).
 * - Single-axis `HorizontalPager` for Yearly pages (instant snap when reduced motion is active).
 * - Share-card preview reads strictly from pre-sanitized [WrappedShareCardPayload] (`isSafeToShare == true`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WrappedViewerScreen(
    snapshot: WrappedSnapshot,
    initialMode: WrappedViewerMode = WrappedViewerMode.WEEKLY,
    onRefreshAll: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val reducedMotion = rememberEffectiveReducedMotion()
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable(initialMode) { mutableStateOf(initialMode) }
    var previewShareCard by remember { mutableStateOf<WrappedShareCardPayload?>(null) }

    val weeklyStats = remember(snapshot.latestWeekly) {
        WrappedViewerStateMapper.mapWeeklyStats(snapshot.latestWeekly)
    }
    val yearlyPages = remember(snapshot.latestYearly) {
        WrappedViewerStateMapper.mapYearlyPages(snapshot.latestYearly)
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("wrapped_viewer_screen"),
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
                IconButton(onClick = onBack, modifier = Modifier.testTag("wrapped_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("LOCAL SUMMARY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text("Habitat Wrapped", style = MaterialTheme.typography.titleLarge)
                }
                IconButton(onClick = onRefreshAll, modifier = Modifier.testTag("wrapped_refresh_button")) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh summary")
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = HabitatSpacing.Lg),
                horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)
            ) {
                WrappedViewerMode.entries.forEach { tab ->
                    val selected = tab == mode
                    Button(
                        onClick = { mode = tab },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = HabitatTouchTargets.Minimum)
                            .testTag("wrapped_tab_${tab.name.lowercase()}")
                    ) {
                        Text(tab.label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            when (mode) {
                WrappedViewerMode.WEEKLY -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(HabitatSpacing.Lg),
                        verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)
                    ) {
                        if (snapshot.latestWeekly == null || weeklyStats.isEmpty()) {
                            item {
                                HabitatEmptyStateCard(
                                    state = HabitatEmptyStateModel.FirstRunEmpty(
                                        title = "No Weekly Wrapped yet",
                                        description = "Generate a local 7-stat snapshot from your recorded activity.",
                                        primaryCtaLabel = "Generate Now",
                                        onPrimaryAction = onRefreshAll
                                    )
                                )
                            }
                        } else {
                            val weekly = snapshot.latestWeekly
                            item {
                                HabitatSectionCard(
                                    accentStripColor = MaterialTheme.colorScheme.primary,
                                    testTag = "wrapped_weekly_header_card"
                                ) {
                                    Text(
                                        text = "${weekly.weekStartIso} – ${weekly.weekEndIso}",
                                        style = MaterialTheme.typography.titleMedium.tabular()
                                    )
                                    Text(
                                        text = "${weekly.overallActiveDaysCount} active day${if (weekly.overallActiveDaysCount == 1) "" else "s"} recorded • ${weeklyStats.size}/7 stats",
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    WrappedViewerStateMapper.weeklyShareCardOrNull(weekly)?.let { card ->
                                        OutlinedButton(
                                            onClick = { previewShareCard = card },
                                            modifier = Modifier
                                                .heightIn(min = HabitatTouchTargets.Minimum)
                                                .testTag("wrapped_weekly_share_preview_button")
                                        ) {
                                            Icon(Icons.Rounded.Share, contentDescription = null)
                                            Text("  Preview Safe Share Card")
                                        }
                                    }
                                }
                            }

                            items(weeklyStats, key = { it.id }) { stat ->
                                if (stat.presentation == WrappedEmptyPresentation.CONTENT) {
                                    HabitatSectionCard(testTag = "wrapped_stat_${stat.id.lowercase()}") {
                                        Text(stat.title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        WrappedAnimatedMetricText(
                                            rawText = stat.primaryText,
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            triggerKey = "${weekly.weekStartIso}|${stat.id}"
                                        )
                                        WrappedMetricRevealBar(
                                            targetFraction = if (weekly.highlightStatId?.name == stat.id) 1f else 0.72f,
                                            accentColor = MaterialTheme.colorScheme.primary,
                                            triggerKey = "${weekly.weekStartIso}|${stat.id}"
                                        )
                                        stat.deltaText?.let { delta ->
                                            Text(delta, style = MaterialTheme.typography.bodySmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                } else {
                                    HabitatEmptyStateCard(
                                        state = HabitatEmptyStateModel.DataStatusEmpty(
                                            status = stat.status,
                                            moduleLabel = stat.title
                                        ),
                                        testTag = "wrapped_stat_empty_${stat.id.lowercase()}"
                                    )
                                }
                            }
                        }

                        item {
                            Text(
                                text = snapshot.coverageNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = HabitatSpacing.Sm)
                            )
                        }
                    }
                }

                WrappedViewerMode.YEARLY -> {
                    val yearly = snapshot.latestYearly
                    if (yearly == null || yearlyPages.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(HabitatSpacing.Lg),
                            verticalArrangement = Arrangement.Center
                        ) {
                            HabitatEmptyStateCard(
                                state = HabitatEmptyStateModel.FirstRunEmpty(
                                    title = "No Yearly Wrapped yet",
                                    description = "Build your 14-page on-device summary anytime from local records.",
                                    primaryCtaLabel = "Generate Now",
                                    onPrimaryAction = onRefreshAll
                                )
                            )
                        }
                    } else {
                        val pagerState = rememberPagerState(pageCount = { yearlyPages.size })
                        val currentPage = yearlyPages[pagerState.currentPage]
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(top = HabitatSpacing.Md),
                            verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)
                        ) {
                            WrappedStoryProgressBar(
                                currentIndex = pagerState.currentPage,
                                totalPages = yearlyPages.size,
                                modifier = Modifier.padding(horizontal = HabitatSpacing.Lg)
                            )
                            Text(
                                text = "${yearly.year} • ${yearly.archetypeTitle} • Page ${pagerState.currentPage + 1}/${yearlyPages.size}",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = HabitatSpacing.Lg)
                            )

                            HorizontalPager(
                                state = pagerState,
                                contentPadding = PaddingValues(horizontal = HabitatSpacing.Lg),
                                pageSpacing = HabitatSpacing.Md,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("wrapped_yearly_pager")
                            ) { pageIndex ->
                                val page = yearlyPages[pageIndex]
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)
                                ) {
                                    if (page.presentation == WrappedEmptyPresentation.CONTENT) {
                                        HabitatSectionCard(
                                            accentStripColor = MaterialTheme.colorScheme.primary,
                                            testTag = "wrapped_page_${page.id.name.lowercase()}"
                                        ) {
                                            Text("PAGE ${page.pageIndex + 1} / ${page.totalPages}", style = MaterialTheme.typography.labelSmall.tabular(), color = MaterialTheme.colorScheme.primary)
                                            Text(page.title, style = MaterialTheme.typography.titleLarge)
                                            WrappedAnimatedMetricText(
                                                rawText = page.headlineMetric,
                                                style = MaterialTheme.typography.displaySmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                triggerKey = "${yearly.year}|${page.pageIndex}|${pagerState.currentPage == pageIndex}"
                                            )
                                            WrappedMetricRevealBar(
                                                targetFraction = ((page.pageIndex + 1).toFloat() / page.totalPages.coerceAtLeast(1).toFloat()),
                                                accentColor = MaterialTheme.colorScheme.primary,
                                                triggerKey = "${yearly.year}|${page.pageIndex}|${pagerState.currentPage == pageIndex}"
                                            )
                                            Text(page.narrative, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            page.bullets.forEach { bullet ->
                                                Text("• $bullet", style = MaterialTheme.typography.bodySmall)
                                            }
                                            page.shareCardIfSafe?.let { card ->
                                                OutlinedButton(
                                                    onClick = { previewShareCard = card },
                                                    modifier = Modifier.heightIn(min = HabitatTouchTargets.Minimum)
                                                ) {
                                                    Icon(Icons.Rounded.Share, contentDescription = null)
                                                    Text("  Preview Share Card")
                                                }
                                            }
                                        }
                                    } else {
                                        HabitatEmptyStateCard(
                                            state = HabitatEmptyStateModel.DataStatusEmpty(
                                                status = page.status,
                                                moduleLabel = WrappedViewerStateMapper.neutralModuleLabelForPage(page.id)
                                            ),
                                            testTag = "wrapped_page_empty_${page.id.name.lowercase()}"
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = HabitatSpacing.Lg),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            val target = (pagerState.currentPage - 1).coerceAtLeast(0)
                                            if (reducedMotion) pagerState.scrollToPage(target)
                                            else pagerState.animateScrollToPage(target)
                                        }
                                    },
                                    enabled = pagerState.currentPage > 0,
                                    modifier = Modifier.testTag("wrapped_prev_page_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = "Previous page")
                                }
                                Text(
                                    text = "${pagerState.currentPage + 1} / ${yearlyPages.size}",
                                    style = MaterialTheme.typography.labelLarge.tabular()
                                )
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            val target = (pagerState.currentPage + 1).coerceAtMost(yearlyPages.lastIndex)
                                            if (reducedMotion) pagerState.scrollToPage(target)
                                            else pagerState.animateScrollToPage(target)
                                        }
                                    },
                                    enabled = pagerState.currentPage < yearlyPages.lastIndex,
                                    modifier = Modifier.testTag("wrapped_next_page_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = "Next page")
                                }
                            }

                            Text(
                                text = yearly.disclaimerNote.ifBlank { snapshot.coverageNote },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = HabitatSpacing.Lg, vertical = HabitatSpacing.Sm)
                            )
                        }
                    }
                }
            }
        }

        previewShareCard?.let { card ->
            ModalBottomSheet(onDismissRequest = { previewShareCard = null }) {
                HabitatSheetFrame(
                    title = "Sanitized Share Preview",
                    subtitle = "Privacy-checked on-device payload",
                    onDismiss = { previewShareCard = null },
                    testTag = "wrapped_share_preview_sheet"
                ) {
                    if (card.isSafeToShare) {
                        WrappedSharePosterCard(
                            card = card,
                            disclaimerNote = snapshot.latestYearly?.disclaimerNote?.ifBlank {
                                "Zero raw SMS, merchant labels, IBANs, phone numbers, API keys, or STAKE_* totals are included."
                            } ?: "Zero raw SMS, merchant labels, IBANs, phone numbers, API keys, or STAKE_* totals are included."
                        )
                    } else {
                        HabitatEmptyStateCard(
                            state = HabitatEmptyStateModel.DataStatusEmpty(
                                status = WrappedDataStatus.NO_DATA,
                                moduleLabel = "Share preview"
                            )
                        )
                    }
                }
            }
        }
    }
}
