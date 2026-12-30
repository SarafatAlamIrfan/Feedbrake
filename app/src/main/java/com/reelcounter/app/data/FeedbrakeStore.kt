package com.reelcounter.app.data

import android.content.Context
import android.content.SharedPreferences
import com.reelcounter.app.core.DayStats
import com.reelcounter.app.core.Platform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/**
 * Single source of truth, kept only on this phone.
 *
 * Every change goes through [lock], so fast swipes are never lost, and [today] always belongs to the
 * current date: writers and [refreshDay] both roll it over at midnight.
 *
 * Keys written by 1.x ("2026-01-31_total", "2026-01-31_INSTAGRAM", "track_platform_X") still work.
 */
class FeedbrakeStore internal constructor(
    private val prefs: SharedPreferences,
    private val currentDate: () -> LocalDate = LocalDate::now,
) {
    private val lock = Any()

    /** Every app the user ever added. Removed ones stay here so their old days keep adding up. */
    private var everAdded: List<Platform> = readApps(CUSTOM_APPS)
    private val knownApps get() = Platform.builtIn + everAdded

    private val _today = MutableStateFlow(readDay(currentDate()))
    val today: StateFlow<DayStats> = _today.asStateFlow()

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    /** The count up to which the user asked to continue today, or 0. */
    val allowedUntil: Int
        get() = if (prefs.getString(ALLOWED_DAY, null) == currentDate().toString()) prefs.getInt(ALLOWED_UNTIL, 0) else 0

    fun allowUntil(value: Int) {
        prefs.edit().putString(ALLOWED_DAY, currentDate().toString()).putInt(ALLOWED_UNTIL, value).apply()
    }

    fun refreshDay(): DayStats = synchronized(lock) {
        val date = currentDate()
        if (_today.value.date != date) _today.value = readDay(date)
        _today.value
    }

    fun addReels(platform: Platform, count: Int) = changeToday { day ->
        day.copy(reels = day.reels + (platform to (day.reels[platform] ?: 0) + count))
    }

    fun addTime(platform: Platform, millis: Long) = changeToday { day ->
        day.copy(millis = day.millis + (platform to (day.millis[platform] ?: 0L) + millis))
    }

    /**
     * Replaces a day's measured time for the [measured] apps. The Lite edition recalculates whole
     * days. Apps that are no longer tracked keep what was saved for them.
     */
    fun setTime(date: LocalDate, measured: Set<Platform>, millis: Map<Platform, Long>) = synchronized(lock) {
        val saved = readDay(date)
        val day = saved.copy(millis = saved.millis.filterKeys { it !in measured } + millis)
        write(day)
        if (date == currentDate()) _today.value = day
    }

    /** The last [count] days in date order, ending today. */
    fun history(count: Int): List<DayStats> {
        val end = refreshDay()
        return (count - 1 downTo 1).map { readDay(end.date.minusDays(it.toLong())) } + end
    }

    fun update(change: (Settings) -> Settings) = synchronized(lock) {
        val s = change(_settings.value)
        prefs.edit().apply {
            putBoolean("power", s.power)
            putInt("reel_limit", s.reelLimit)
            putInt("minute_limit", s.minuteLimit)
            everAdded = (s.customApps + everAdded).distinct()
            putString(CUSTOM_APPS, appLines(everAdded))
            putString(PAUSE_APPS, appLines(s.pauseApps))
            putString(REMOVED_APPS, (everAdded - s.customApps.toSet()).joinToString("\n") { it.id })
            s.apps.forEach { putBoolean("track_platform_${it.id}", it in s.platforms) }
            putBoolean("show_pill", s.pill)
            putBoolean("show_notification", s.notification)
            putString("theme", s.theme.name)
            putBoolean("hide_from_recents", s.hideFromRecents)
            putString("pill_position", s.pillPosition.name)
            putString("at_limit", s.atLimit.name)
            putBoolean("haptics", s.haptics)
            putBoolean("setup_seen", s.setupSeen)
            putString("steps_done", s.stepsDone.joinToString(","))
        }.apply()
        _settings.value = s
    }

    /** Deletes the counts but keeps the settings. */
    fun clearHistory() = synchronized(lock) {
        val editor = prefs.edit()
        prefs.all.keys.filter { DAY_KEY.matches(it) }.forEach(editor::remove)
        editor.remove(ALLOWED_DAY).remove(ALLOWED_UNTIL).apply()
        _today.value = DayStats(currentDate())
    }

    fun exportCsv(): String {
        val days = prefs.all.keys.mapNotNull { DAY_KEY.matchEntire(it)?.groupValues?.get(1) }.distinct().sorted()
        return buildString {
            append("date,app,videos,minutes\n")
            for (d in days) {
                val day = readDay(LocalDate.parse(d))
                for (p in knownApps) {
                    val reels = day.reels[p] ?: 0
                    val millis = day.millis[p] ?: 0L
                    if (reels > 0 || millis > 0) append("$d,${csvField(p.displayName)},$reels,${millis / 60_000}\n")
                }
            }
        }
    }

    /** App names come from other developers, so quote them and stop spreadsheets running them. */
    private fun csvField(name: String): String {
        val safe = if (name.firstOrNull() in listOf('=', '+', '-', '@')) "'$name" else name
        return if (safe.any { it in ",\"\n" }) "\"${safe.replace("\"", "\"\"")}\"" else safe
    }

    private fun changeToday(change: (DayStats) -> DayStats) = synchronized(lock) {
        val day = change(refreshDay())
        write(day)
        _today.value = day
    }

    private fun write(day: DayStats) {
        prefs.edit().apply {
            putInt("${day.date}_total", day.totalReels)
            day.reels.forEach { (p, n) -> putInt("${day.date}_${p.id}", n) }
            knownApps.forEach { p ->
                val ms = day.millis[p]
                if (ms != null) putLong("${day.date}_ms_${p.id}", ms) else remove("${day.date}_ms_${p.id}")
            }
        }.apply()
    }

    private fun readDay(date: LocalDate) = DayStats(
        date = date,
        reels = knownApps.associateWith { prefs.getInt("${date}_${it.id}", 0) }.filterValues { it > 0 },
        millis = knownApps.associateWith { prefs.getLong("${date}_ms_${it.id}", 0L) }.filterValues { it > 0 },
    )

    private fun readSettings(): Settings {
        val d = Settings()
        val removed = prefs.getString(REMOVED_APPS, null).orEmpty().lines().toSet()
        val custom = everAdded.filter { it.id !in removed }
        // 2.0 offered one counter or the other, and 1.x had a similar choice.
        val oldChoice = prefs.getString("live_counter", null)
            ?: if (prefs.getString("display_mode", null) == "NOTIFICATION_BAR") "NOTIFICATION" else null
        return Settings(
            power = prefs.getBoolean("power", d.power),
            reelLimit = prefs.getInt("reel_limit", d.reelLimit),
            minuteLimit = prefs.getInt("minute_limit", d.minuteLimit),
            customApps = custom,
            platforms = (Platform.builtIn + custom).filter { prefs.getBoolean("track_platform_${it.id}", it.onByDefault) }.toSet(),
            pill = prefs.getBoolean("show_pill", oldChoice == null || oldChoice == "PILL"),
            notification = prefs.getBoolean("show_notification", oldChoice == null || oldChoice == "NOTIFICATION"),
            theme = enumPref("theme", d.theme),
            hideFromRecents = prefs.getBoolean("hide_from_recents", d.hideFromRecents),
            pillPosition = enumPref("pill_position", d.pillPosition),
            atLimit = enumPref("at_limit", d.atLimit),
            haptics = prefs.getBoolean("haptics", d.haptics),
            pauseApps = readApps(PAUSE_APPS),
            setupSeen = prefs.getBoolean("setup_seen", d.setupSeen),
            stepsDone = prefs.getString("steps_done", null).orEmpty().split(",").filter { it.isNotEmpty() }.toSet(),
        )
    }

    /** One app per line: package name, tab, label. */
    private fun appLines(apps: List<Platform>) =
        apps.joinToString("\n") { "${it.id}\t${it.displayName.replace(Regex("\\s+"), " ")}" }

    private fun readApps(key: String): List<Platform> = prefs.getString(key, null).orEmpty().lines()
        .filter { '\t' in it }
        .map { Platform.custom(it.substringBefore('\t'), it.substringAfter('\t')) }

    private inline fun <reified T : Enum<T>> enumPref(key: String, default: T): T =
        enumValues<T>().firstOrNull { it.name == prefs.getString(key, null) } ?: default

    companion object {
        private const val CUSTOM_APPS = "custom_apps"
        private const val PAUSE_APPS = "pause_apps"
        private const val REMOVED_APPS = "removed_apps"
        private const val ALLOWED_DAY = "allowed_day"
        private const val ALLOWED_UNTIL = "allowed_until"
        private val DAY_KEY = Regex("""(\d{4}-\d{2}-\d{2})_.+""")

        @Volatile private var instance: FeedbrakeStore? = null

        fun get(context: Context): FeedbrakeStore = instance ?: synchronized(this) {
            instance ?: FeedbrakeStore(
                context.applicationContext.getSharedPreferences("feedbrake_stats", Context.MODE_PRIVATE),
            ).also { instance = it }
        }
    }
}
