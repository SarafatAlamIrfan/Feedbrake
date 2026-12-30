package com.reelcounter.app.data

import android.content.SharedPreferences
import com.reelcounter.app.core.Platform
import com.reelcounter.app.core.Platform.Companion.INSTAGRAM
import com.reelcounter.app.core.Platform.Companion.REDDIT
import com.reelcounter.app.core.Platform.Companion.TIKTOK
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

class FeedbrakeStoreTest {
    private val prefs = MemoryPrefs()
    private var date = LocalDate.of(2026, 12, 31)
    private val store by lazy { FeedbrakeStore(prefs) { date } }

    @Test fun `a new day starts at zero and keeps yesterday`() {
        store.addReels(TIKTOK, 7)
        store.allowUntil(60)
        date = date.plusDays(1)
        store.addReels(INSTAGRAM, 2)
        assertEquals(mapOf(INSTAGRAM to 2), store.today.value.reels)
        assertEquals(7, store.history(2).first().totalReels)
        assertEquals(0, store.allowedUntil)
    }

    @Test fun `the power button is on at first and is remembered`() {
        assertEquals(true, store.settings.value.power)
        store.update { it.copy(power = false) }
        assertEquals(false, FeedbrakeStore(prefs) { date }.settings.value.power)
    }

    @Test fun `counts from many threads are all kept`() {
        val threads = List(8) { Thread { repeat(500) { store.addReels(TIKTOK, 1) } } }
        threads.forEach(Thread::start)
        threads.forEach(Thread::join)
        assertEquals(4000, store.today.value.totalReels)
        assertEquals(4000, FeedbrakeStore(prefs) { date }.today.value.totalReels)
    }

    @Test fun `data and choices from version 1 are read`() {
        prefs.map += mapOf(
            "2026-12-31_total" to 12, "2026-12-31_TIKTOK" to 12,
            "track_platform_REDDIT" to true, "display_mode" to "NOTIFICATION_BAR",
        )
        assertEquals(12, store.today.value.totalReels)
        assertTrue(REDDIT in store.settings.value.platforms)
        assertTrue(store.settings.value.notification)
        assertFalse(store.settings.value.pill)
    }

    @Test fun `recalculating time leaves apps that are not measured alone`() {
        store.addTime(TIKTOK, 60_000)
        store.addTime(INSTAGRAM, 60_000)
        store.setTime(date, setOf(TIKTOK), mapOf(TIKTOK to 120_000))
        assertEquals(mapOf(INSTAGRAM to 60_000L, TIKTOK to 120_000L), store.today.value.millis)
    }

    @Test fun `an added app is tracked, stored and found by its package`() {
        val app = Platform.custom("com.example.clips", "Clips, \"Pro\"")
        store.update { it.withApp(app) }
        store.addReels(app, 4)
        val reopened = FeedbrakeStore(prefs) { date }
        assertEquals(app, reopened.settings.value.trackedApp("com.example.clips"))
        assertEquals(4, reopened.today.value.totalReels)
        assertTrue(reopened.exportCsv().contains("2026-12-31,\"Clips, \"\"Pro\"\"\",4,0"))
    }

    @Test fun `removing an added app keeps its old counts`() {
        val app = Platform.custom("com.example.clips", "Clips")
        store.update { it.withApp(app) }
        store.addReels(app, 4)
        store.update { it.withoutApp(app) }
        val reopened = FeedbrakeStore(prefs) { date }
        assertEquals(null, reopened.settings.value.trackedApp("com.example.clips"))
        assertTrue(reopened.settings.value.customApps.isEmpty())
        assertEquals(4, reopened.today.value.totalReels)
        reopened.update { it.withApp(app) }
        assertEquals(listOf(app), FeedbrakeStore(prefs) { date }.settings.value.customApps)
    }

    @Test fun `the single counter choice of 2_0 is carried over`() {
        prefs.map["live_counter"] = "PILL"
        assertTrue(store.settings.value.pill)
        assertFalse(store.settings.value.notification)
    }

    @Test fun `an app is either tracked or paused for`() {
        val app = Platform.custom("com.example.pay", "Pay")
        store.update { it.withApp(app) }
        store.update { it.withPauseApp(app) }
        val saved = FeedbrakeStore(prefs) { date }.settings.value
        assertEquals(app, saved.pauseApp("com.example.pay"))
        assertEquals(null, saved.trackedApp("com.example.pay"))
        store.update { it.withApp(app) }
        assertTrue(store.settings.value.pauseApps.isEmpty())
    }

    @Test fun `settings survive a restart and deleting history`() {
        store.update { it.copy(reelLimit = 20, atLimit = AtLimit.NOTIFY, stepsDone = setOf("background"), platforms = setOf(TIKTOK)) }
        store.addReels(TIKTOK, 3)
        store.clearHistory()
        assertEquals("date,app,videos,minutes\n", store.exportCsv())
        assertEquals(store.settings.value, FeedbrakeStore(prefs) { date }.settings.value)
    }
}

private class MemoryPrefs : SharedPreferences {
    val map = ConcurrentHashMap<String, Any>()
    override fun getAll(): MutableMap<String, *> = HashMap(map)
    override fun getString(key: String, defValue: String?) = map[key] as String? ?: defValue
    override fun getStringSet(key: String, defValues: MutableSet<String>?) = defValues
    override fun getInt(key: String, defValue: Int) = map[key] as Int? ?: defValue
    override fun getLong(key: String, defValue: Long) = map[key] as Long? ?: defValue
    override fun getFloat(key: String, defValue: Float) = map[key] as Float? ?: defValue
    override fun getBoolean(key: String, defValue: Boolean) = map[key] as Boolean? ?: defValue
    override fun contains(key: String) = map.containsKey(key)
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    override fun edit() = object : SharedPreferences.Editor {
        private val changes = ArrayList<() -> Unit>()
        private fun put(key: String, value: Any?) = apply { changes += { if (value == null) map.remove(key) else map[key] = value } }
        override fun putString(key: String, value: String?) = put(key, value)
        override fun putStringSet(key: String, values: MutableSet<String>?) = put(key, values)
        override fun putInt(key: String, value: Int) = put(key, value)
        override fun putLong(key: String, value: Long) = put(key, value)
        override fun putFloat(key: String, value: Float) = put(key, value)
        override fun putBoolean(key: String, value: Boolean) = put(key, value)
        override fun remove(key: String) = put(key, null)
        override fun clear() = apply { changes += { map.clear() } }
        override fun commit() = true.also { changes.forEach { it() } }
        override fun apply() { commit() }
    }
}
