package com.habitat.companion.v3.core.ui.wrapped

import com.habitat.companion.v3.core.domain.rpg.wrapped.WeeklyWrappedReport
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedDataStatus
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedShareCardPayload
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedWeeklyStat
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedYearlyPageId
import com.habitat.companion.v3.core.domain.rpg.wrapped.YearlyWrappedPage
import com.habitat.companion.v3.core.domain.rpg.wrapped.YearlyWrappedReport

enum class WrappedEmptyPresentation {
    CONTENT,
    NO_DATA,
    MODULE_DISABLED,
    OPTED_OUT
}

data class WrappedWeeklyStatDisplay(
    val id: String,
    val title: String,
    val status: WrappedDataStatus,
    val presentation: WrappedEmptyPresentation,
    val primaryText: String,
    val deltaText: String?
)

data class WrappedYearlyPageDisplay(
    val pageIndex: Int,
    val totalPages: Int,
    val id: WrappedYearlyPageId,
    val title: String,
    val status: WrappedDataStatus,
    val presentation: WrappedEmptyPresentation,
    val headlineMetric: String,
    val narrative: String,
    val bullets: List<String>,
    val shareCardIfSafe: WrappedShareCardPayload?
)

/**
 * Pure-Kotlin Wave 12C Wrapped 7-stat & 14-page state mapper enforcing:
 * - Deterministic ordering (`7` weekly stats, `14` yearly pages).
 * - Zero fabrication (`NO_DATA`, `MODULE_DISABLED`, `OPTED_OUT` stay neutral).
 * - Share preview strictly gated behind `isSafeToShare == true`.
 * - ZERO `android.*` imports.
 */
object WrappedViewerStateMapper {

    const val EXPECTED_WEEKLY_STAT_COUNT: Int = 7
    const val EXPECTED_YEARLY_PAGE_COUNT: Int = 14

    fun mapStatusToPresentation(status: WrappedDataStatus): WrappedEmptyPresentation = when (status) {
        WrappedDataStatus.HAS_DATA -> WrappedEmptyPresentation.CONTENT
        WrappedDataStatus.NO_DATA -> WrappedEmptyPresentation.NO_DATA
        WrappedDataStatus.MODULE_DISABLED -> WrappedEmptyPresentation.MODULE_DISABLED
        WrappedDataStatus.OPTED_OUT -> WrappedEmptyPresentation.OPTED_OUT
    }

    fun mapWeeklyStats(report: WeeklyWrappedReport?): List<WrappedWeeklyStatDisplay> {
        if (report == null) return emptyList()
        return report.stats
            .take(EXPECTED_WEEKLY_STAT_COUNT)
            .map { stat -> stat.toDisplay() }
    }

    private fun WrappedWeeklyStat.toDisplay(): WrappedWeeklyStatDisplay {
        val presentation = mapStatusToPresentation(status)
        val primary = when (presentation) {
            WrappedEmptyPresentation.CONTENT -> primaryValueFormatted
            WrappedEmptyPresentation.NO_DATA -> "No local records yet"
            WrappedEmptyPresentation.MODULE_DISABLED -> "Module off"
            WrappedEmptyPresentation.OPTED_OUT -> "Opted out"
        }
        return WrappedWeeklyStatDisplay(
            id = id.name,
            title = title,
            status = status,
            presentation = presentation,
            primaryText = primary,
            deltaText = if (presentation == WrappedEmptyPresentation.CONTENT) secondaryDeltaText else null
        )
    }

    fun mapYearlyPages(report: YearlyWrappedReport?): List<WrappedYearlyPageDisplay> {
        if (report == null) return emptyList()
        val ordered = report.pages
            .sortedBy { it.pageIndex }
            .take(EXPECTED_YEARLY_PAGE_COUNT)
        val total = ordered.size
        return ordered.map { page -> page.toDisplay(total) }
    }

    private fun YearlyWrappedPage.toDisplay(totalPages: Int): WrappedYearlyPageDisplay {
        val presentation = mapStatusToPresentation(status)
        val safeBullets = if (presentation == WrappedEmptyPresentation.CONTENT) detailBullets else emptyList()
        val safeNarrative = when (presentation) {
            WrappedEmptyPresentation.CONTENT -> narrative
            WrappedEmptyPresentation.OPTED_OUT -> "This optional section is turned off. No activity is shown here."
            WrappedEmptyPresentation.MODULE_DISABLED -> "This optional module is currently disabled."
            WrappedEmptyPresentation.NO_DATA -> "No local entries were recorded for this window."
        }
        val safeHeadline = when (presentation) {
            WrappedEmptyPresentation.CONTENT -> headlineMetric
            WrappedEmptyPresentation.OPTED_OUT -> "Opted out"
            WrappedEmptyPresentation.MODULE_DISABLED -> "Module off"
            WrappedEmptyPresentation.NO_DATA -> "No data yet"
        }
        return WrappedYearlyPageDisplay(
            pageIndex = pageIndex,
            totalPages = totalPages,
            id = id,
            title = title,
            status = status,
            presentation = presentation,
            headlineMetric = safeHeadline,
            narrative = safeNarrative,
            bullets = safeBullets,
            shareCardIfSafe = safeShareCardOrNull(shareCard)
        )
    }

    /**
     * Never expose a share-card payload unless the sanitizer explicitly marked it safe.
     */
    fun safeShareCardOrNull(payload: WrappedShareCardPayload?): WrappedShareCardPayload? =
        payload?.takeIf { it.isSafeToShare && it.headline.isNotBlank() && it.metricLine.isNotBlank() }

    fun weeklyShareCardOrNull(report: WeeklyWrappedReport?): WrappedShareCardPayload? =
        safeShareCardOrNull(report?.shareCard)

    fun neutralModuleLabelForPage(id: WrappedYearlyPageId): String = when (id) {
        WrappedYearlyPageId.P05_ANKI_RECALL_STREAK -> "AnkiDroid"
        WrappedYearlyPageId.P06_HEALTH_STEPS_SLEEP,
        WrappedYearlyPageId.P07_NUTRITION_AND_CRONOMETER -> "Health Connect"
        WrappedYearlyPageId.P08_OPENGYM_STRENGTH_AND_PRS -> "openGym"
        WrappedYearlyPageId.P09_FINANCE_DISCIPLINE_SUMMARY -> "Finance Alerts"
        WrappedYearlyPageId.P10_CALENDAR_EXAM_WEEKS -> "Device Calendar"
        WrappedYearlyPageId.P11_RPG_HERO_JOURNEY,
        WrappedYearlyPageId.P12_BOSSES_AND_DUNGEON_CLEAR,
        WrappedYearlyPageId.P13_SKILLS_RELICS_AND_FAIR_PLAY -> "RPG Engine"
        else -> "this section"
    }
}
