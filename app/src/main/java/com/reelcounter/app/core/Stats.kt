package com.reelcounter.app.core

import java.time.LocalDate
import kotlin.math.roundToInt

/** What an edition measures and sets its limit in. */
enum class Metric { REELS, MINUTES }

data class DayStats(
    val date: LocalDate,
    val reels: Map<Platform, Int> = emptyMap(),
    val millis: Map<Platform, Long> = emptyMap(),
) {
    val totalReels: Int get() = reels.values.sum()
    val totalMinutes: Int get() = (millis.values.sum() / 60_000L).toInt()
    val isEmpty: Boolean get() = totalReels == 0 && millis.values.sum() == 0L

    fun value(metric: Metric): Int = if (metric == Metric.REELS) totalReels else totalMinutes

    fun value(metric: Metric, platform: Platform): Int =
        if (metric == Metric.REELS) reels[platform] ?: 0 else ((millis[platform] ?: 0L) / 60_000L).toInt()
}

enum class Level { CALM, CLOSE, OVER }

fun levelFor(value: Int, limit: Int): Level = when {
    value >= limit -> Level.OVER
    value >= limit * 0.7f -> Level.CLOSE
    else -> Level.CALM
}

data class Summary(val average: Int, val daysWithin: Int, val days: Int, val best: DayStats?)

object StatsMath {
    /** [days] is in date order and ends today. Days before the first recorded day are not judged. */
    fun summary(days: List<DayStats>, metric: Metric, limit: Int): Summary {
        val tracked = days.dropWhile { it.isEmpty }
        if (tracked.isEmpty()) return Summary(0, 0, 0, null)
        return Summary(
            average = tracked.map { it.value(metric) }.average().roundToInt(),
            daysWithin = tracked.count { it.value(metric) < limit },
            days = tracked.size,
            // Today is still running, so it cannot be the best day yet.
            best = tracked.dropLast(1).minByOrNull { it.value(metric) },
        )
    }

    /** Consecutive days within the limit, up to and including today. */
    fun streak(days: List<DayStats>, metric: Metric, limit: Int): Int =
        days.dropWhile { it.isEmpty }.asReversed().takeWhile { it.value(metric) < limit }.size
}

/** Decides when to step in: at the limit, then again each time the granted extra runs out. */
object BrakePolicy {
    fun shouldBrake(value: Int, limit: Int, allowedUntil: Int): Boolean =
        value >= limit && value >= allowedUntil
}

fun formatMinutes(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}
