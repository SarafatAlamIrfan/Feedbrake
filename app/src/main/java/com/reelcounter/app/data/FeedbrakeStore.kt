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
            putInt("reel_limit", s.reelLimit)
            putInt("minute_limit", s.minuteLimit)
            Platform.entries.forEach { putBoolean("track_platform_${it.name}", it in s.platforms) }
            putString("live_counter", s.liveCounter.name)
            putString("pill_position", s.pillPosition.name)
            putString("at_limit", s.atLimit.name)
            putBoolean("haptics", s.haptics)
            putBoolean("setup_seen", s.setupSeen)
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
                for (p in Platform.entries) {
                    val reels = day.reels[p] ?: 0
                    val millis = day.millis[p] ?: 0L
                    if (reels > 0 || millis > 0) append("$d,${p.displayName},$reels,${millis / 60_000}\n")
                }
            }
        }
    }

    private fun changeToday(change: (DayStats) -> DayStats) = synchronized(lock) {
        val day = change(refreshDay())
        write(day)
        _today.value = day
    }

    private fun write(day: DayStats) {
        prefs.edit().apply {
            putInt("${day.date}_total", day.totalReels)
            day.reels.forEach { (p, n) -> putInt("${day.date}_${p.name}", n) }
            Platform.entries.forEach { p ->
                val ms = day.millis[p]
                if (ms != null) putLong("${day.date}_ms_${p.name}", ms) else remove("${day.date}_ms_${p.name}")
            }
        }.apply()
    }

    private fun readDay(date: LocalDate) = DayStats(
        date = date,
        reels = Platform.entries.associateWith { prefs.getInt("${date}_${it.name}", 0) }.filterValues { it > 0 },
        millis = Platform.entries.associateWith { prefs.getLong("${date}_ms_${it.name}", 0L) }.filterValues { it > 0 },
    )

    private fun readSettings(): Settings {
        val d = Settings()
        return Settings(
            reelLimit = prefs.getInt("reel_limit", d.reelLimit),
            minuteLimit = prefs.getInt("minute_limit", d.minuteLimit),
            platforms = Platform.entries.filter { prefs.getBoolean("track_platform_${it.name}", it.onByDefault) }.toSet(),
            liveCounter = enumPref("live_counter", if (prefs.getString("display_mode", "") == "NOTIFICATION_BAR") LiveCounter.NOTIFICATION else d.liveCounter),
            pillPosition = enumPref("pill_position", d.pillPosition),
            atLimit = enumPref("at_limit", d.atLimit),
            haptics = prefs.getBoolean("haptics", d.haptics),
            setupSeen = prefs.getBoolean("setup_seen", d.setupSeen),
        )
    }

    private inline fun <reified T : Enum<T>> enumPref(key: String, default: T): T =
        enumValues<T>().firstOrNull { it.name == prefs.getString(key, null) } ?: default

    companion object {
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
