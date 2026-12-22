package com.reelcounter.app.data

import com.reelcounter.app.core.Metric
import com.reelcounter.app.core.Platform

enum class LiveCounter { PILL, NOTIFICATION, OFF }

enum class PillPosition { BELOW_STATUS_BAR, AROUND_CAMERA }

enum class AtLimit { BRAKE, NOTIFY, NOTHING }

data class Settings(
    val reelLimit: Int = 50,
    val minuteLimit: Int = 30,
    val platforms: Set<Platform> = Platform.entries.filter { it.onByDefault }.toSet(),
    val liveCounter: LiveCounter = LiveCounter.PILL,
    val pillPosition: PillPosition = PillPosition.BELOW_STATUS_BAR,
    val atLimit: AtLimit = AtLimit.BRAKE,
    val haptics: Boolean = true,
    val setupSeen: Boolean = false,
) {
    fun limit(metric: Metric): Int = if (metric == Metric.REELS) reelLimit else minuteLimit
}
