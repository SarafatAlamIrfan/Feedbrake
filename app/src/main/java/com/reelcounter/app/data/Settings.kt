package com.reelcounter.app.data

import com.reelcounter.app.core.Metric
import com.reelcounter.app.core.Platform

enum class ThemeMode(val label: String) { SYSTEM("Same as phone"), LIGHT("Light"), DARK("Dark") }

enum class PillPosition { BELOW_STATUS_BAR, AROUND_CAMERA }

enum class AtLimit { BRAKE, NOTIFY, NOTHING }

data class Settings(
    /** The power button. Off means nothing is read or counted, while the Android permission stays on. */
    val power: Boolean = true,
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
    /** Feedbrake turns itself off while one of these is open. */
    val pauseApps: List<Platform> = emptyList(),
    val setupSeen: Boolean = false,
    /** Ids of setup steps only the user can judge, ticked by hand. */
    val stepsDone: Set<String> = emptySet(),
) {
    /** Everything the user can switch on or off. */
    val apps: List<Platform> get() = Platform.builtIn + customApps

    fun limit(metric: Metric): Int = if (metric == Metric.REELS) reelLimit else minuteLimit

    /** The tracked app a package belongs to, or null if it is not being tracked. */
    fun trackedApp(packageName: String): Platform? = platforms.firstOrNull { packageName in it.packageNames }

    fun withApp(app: Platform) = copy(customApps = customApps - app + app, platforms = platforms + app, pauseApps = pauseApps - app)

    fun withoutApp(app: Platform) = copy(customApps = customApps - app, platforms = platforms - app)

    fun pauseApp(packageName: String): Platform? = pauseApps.firstOrNull { packageName in it.packageNames }

    /** An app can't be tracked and paused for at the same time. */
    fun withPauseApp(app: Platform) = withoutApp(app).copy(pauseApps = pauseApps - app + app)

    fun withoutPauseApp(app: Platform) = copy(pauseApps = pauseApps - app)
}
