package com.reelcounter.app.data

import com.reelcounter.app.core.Metric
import com.reelcounter.app.core.Platform

enum class ThemeMode(val label: String) { SYSTEM("Same as phone"), LIGHT("Light"), DARK("Dark") }

enum class PillPosition { BELOW_STATUS_BAR, AROUND_CAMERA }

enum class AtLimit { BRAKE, NOTIFY, NOTHING }

data class Settings(
    val reelLimit: Int = 50,
    val minuteLimit: Int = 30,
    val customApps: List<Platform> = emptyList(),
    /** The apps being tracked right now, a subset of [apps]. */
    val platforms: Set<Platform> = Platform.builtIn.filter { it.onByDefault }.toSet(),
    val pill: Boolean = true,
    val notification: Boolean = true,
    val pillPosition: PillPosition = PillPosition.BELOW_STATUS_BAR,
    val atLimit: AtLimit = AtLimit.BRAKE,
    val haptics: Boolean = true,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val hideFromRecents: Boolean = false,
    val setupSeen: Boolean = false,
) {
    /** Everything the user can switch on or off. */
    val apps: List<Platform> get() = Platform.builtIn + customApps

    fun limit(metric: Metric): Int = if (metric == Metric.REELS) reelLimit else minuteLimit

    /** The tracked app a package belongs to, or null if it is not being tracked. */
    fun trackedApp(packageName: String): Platform? = platforms.firstOrNull { packageName in it.packageNames }

    fun withApp(app: Platform) = copy(customApps = customApps - app + app, platforms = platforms + app)

    fun withoutApp(app: Platform) = copy(customApps = customApps - app, platforms = platforms - app)
}
