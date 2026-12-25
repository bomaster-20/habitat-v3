package com.habitat.companion.v3.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.tabular
import com.kizitonwose.calendar.compose.HeatMapCalendar
import com.kizitonwose.calendar.compose.heatmapcalendar.rememberHeatMapCalendarState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

/**
 * 12-week GitHub-style Activity Heatmap powered by com.kizitonwose.calendar:compose:2.10.1 (MIT).
 * Strictly driven by real persisted Room completion counts (empty/all-zero on fresh install).
 */
@Composable
fun HabitatActivityHeatmap(
    countsByDate: Map<LocalDate, Int>,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val today = remember { LocalDate.now() }
    val endMonth = remember(today) { YearMonth.from(today) }
    val startMonth = remember(endMonth) { endMonth.minusMonths(2) } // ~12 weeks window

    val state = rememberHeatMapCalendarState(
        startMonth = startMonth,
        endMonth = endMonth,
        firstVisibleMonth = endMonth,
        firstDayOfWeek = DayOfWeek.MONDAY
    )

    val zeroColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val levels = remember(colors, zeroColor) {
        listOf(
            zeroColor,
            colors.gold.copy(alpha = 0.25f),
            colors.gold.copy(alpha = 0.50f),
            colors.gold.copy(alpha = 0.76f),
            colors.gold
        )
    }
    val totalCompleted = remember(countsByDate) { countsByDate.values.sum() }
    val activeLocale = LocalLocale.current.platformLocale

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "12-Week Activity",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$totalCompleted completed",
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = colors.gold
            )
        }
        Spacer(Modifier.height(10.dp))

        HeatMapCalendar(
            state = state,
            modifier = Modifier.fillMaxWidth(),
            monthHeader = { month ->
                Text(
                    text = month.yearMonth.month.getDisplayName(TextStyle.SHORT, activeLocale),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp, start = 2.dp)
                )
            },
            weekHeader = { dayOfWeek ->
                Text(
                    text = dayOfWeek.getDisplayName(TextStyle.NARROW, activeLocale),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(16.dp)
                        .padding(top = 1.dp)
                )
            },
            dayContent = { day, _ ->
                val count = countsByDate[day.date] ?: 0
                val isToday = day.date == today
                val level = when {
                    count <= 0 -> 0
                    count == 1 -> 1
                    count == 2 -> 2
                    count <= 4 -> 3
                    else -> 4
                }
                val cellColor = if (day.date.isAfter(today)) {
                    MaterialTheme.colorScheme.surfaceContainerLowest
                } else {
                    levels[level]
                }
                Box(
                    modifier = Modifier
                        .padding(2.dp)
                        .size(14.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(cellColor)
                        .then(
                            if (isToday) Modifier.border(1.dp, colors.gold, RoundedCornerShape(3.dp))
                            else Modifier
                        )
                )
            }
        )

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Less",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(4.dp))
            levels.forEach { swatch ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = 1.5.dp)
                        .size(10.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(swatch)
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = "More",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
