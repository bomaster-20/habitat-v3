package com.habitat.companion.v3.core.ui.wrapped

import com.habitat.companion.v3.core.domain.rpg.wrapped.WeeklyWrappedReport
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedDataStatus
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedShareCardPayload
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedWeeklyStat
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedWeeklyStatId
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedYearlyPageId
import com.habitat.companion.v3.core.domain.rpg.wrapped.YearlyWrappedPage
import com.habitat.companion.v3.core.domain.rpg.wrapped.YearlyWrappedReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WrappedViewerStateMapperTest {

    private fun safeCard(id: String, safe: Boolean = true) = WrappedShareCardPayload(
        cardId = id,
        headline = "Headline $id",
        metricLine = "42 min",
        subline = "Subline",
        isSafeToShare = safe
    )

    @Test
    fun weeklyStatsMapAllSevenInOrderAndNeutralizeNonDataStates() {
        val stats = WrappedWeeklyStatId.entries.mapIndexed { idx, id ->
            val status = when (idx) {
                0 -> WrappedDataStatus.HAS_DATA
                1 -> WrappedDataStatus.NO_DATA
                2 -> WrappedDataStatus.MODULE_DISABLED
                else -> WrappedDataStatus.OPTED_OUT
            }
            WrappedWeeklyStat(
                id = id,
                title = id.name,
                status = status,
                primaryValueFormatted = "999 raw",
                secondaryDeltaText = "+5%"
            )
        }
        val report = WeeklyWrappedReport(
            weekStartIso = "2026-12-18",
            weekEndIso = "2026-12-25",
            generatedAtEpochMs = 1L,
            stats = stats,
            overallActiveDaysCount = 3,
            hasAnyRealData = true,
            shareCard = safeCard("w1")
        )

        val mapped = WrappedViewerStateMapper.mapWeeklyStats(report)
        assertEquals(7, mapped.size)
        assertEquals("999 raw", mapped[0].primaryText)
        assertEquals("+5%", mapped[0].deltaText)
        assertEquals(WrappedEmptyPresentation.NO_DATA, mapped[1].presentation)
        assertEquals("No local records yet", mapped[1].primaryText)
        assertNull(mapped[1].deltaText)
        assertEquals(WrappedEmptyPresentation.MODULE_DISABLED, mapped[2].presentation)
        assertEquals(WrappedEmptyPresentation.OPTED_OUT, mapped[3].presentation)
        assertEquals("Opted out", mapped[3].primaryText)
    }

    @Test
    fun yearlyPagesSortDeterministicallyAndKeepOptedOutNeutral() {
        val pages = WrappedYearlyPageId.entries.mapIndexed { idx, id ->
            val status = if (id == WrappedYearlyPageId.P13_SKILLS_RELICS_AND_FAIR_PLAY) {
                WrappedDataStatus.OPTED_OUT
            } else {
                WrappedDataStatus.HAS_DATA
            }
            YearlyWrappedPage(
                pageIndex = idx,
                id = id,
                title = "Page $idx",
                status = status,
                headlineMetric = "100",
                narrative = "Narrative $idx",
                detailBullets = listOf("Detail $idx"),
                shareCard = safeCard("p$idx", safe = idx != 2)
            )
        }.reversed()

        val report = YearlyWrappedReport(
            year = 2026,
            generatedAtEpochMs = 1L,
            archetypeTitle = "Fresh Chapter",
            archetypeKey = "fresh",
            pages = pages,
            dataCoverageCount = 13,
            hasAnyRealData = true,
            disclaimerNote = "Rolling local windows apply."
        )

        val mapped = WrappedViewerStateMapper.mapYearlyPages(report)
        assertEquals(14, mapped.size)
        assertEquals(0, mapped.first().pageIndex)
        assertEquals(13, mapped.last().pageIndex)
        assertNull(mapped[2].shareCardIfSafe)
        assertNotNull(mapped[0].shareCardIfSafe)

        val p13 = mapped.first { it.id == WrappedYearlyPageId.P13_SKILLS_RELICS_AND_FAIR_PLAY }
        assertEquals(WrappedEmptyPresentation.OPTED_OUT, p13.presentation)
        assertTrue(p13.bullets.isEmpty())
        assertEquals("Opted out", p13.headlineMetric)
    }

    @Test
    fun safeShareCardOrNullRejectsUnsafeOrBlankPayloads() {
        assertNull(WrappedViewerStateMapper.safeShareCardOrNull(safeCard("bad", safe = false)))
        assertNull(
            WrappedViewerStateMapper.safeShareCardOrNull(
                WrappedShareCardPayload("blank", "", "10", "sub", isSafeToShare = true)
            )
        )
        assertNotNull(WrappedViewerStateMapper.safeShareCardOrNull(safeCard("ok", safe = true)))
    }
}
