package com.juandev.otobit.domain.model

import java.time.LocalDate
import java.time.YearMonth

/** [week] holds the last seven days, today last. */
data class ListeningSummary(val todayMs: Long = 0, val week: List<Pair<LocalDate, Long>> = emptyList(), val monthMs: Long = 0, val totalMs: Long = 0) {
    val weekMs: Long get() = week.sumOf { it.second }
}

fun summarizeListening(days: Map<LocalDate, Long>, today: LocalDate): ListeningSummary = ListeningSummary(
    todayMs = days[today] ?: 0,
    week = (6L downTo 0L).map { today.minusDays(it) }.map { it to (days[it] ?: 0) },
    monthMs = days.filterKeys { YearMonth.from(it) == YearMonth.from(today) }.values.sum(),
    totalMs = days.values.sum(),
)

/** "45 min", "3 h 5 min", "120 h": minutes stop mattering after 100 hours. */
fun hoursLabel(ms: Long): String {
    val minutes = ms / 60_000
    val hours = minutes / 60
    return when {
        hours == 0L -> "$minutes min"
        hours >= 100 || minutes % 60 == 0L -> "$hours h"
        else -> "$hours h ${minutes % 60} min"
    }
}
