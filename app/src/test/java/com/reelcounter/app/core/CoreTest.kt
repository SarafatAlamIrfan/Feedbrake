package com.reelcounter.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PageSnapTest {
    private val list = Box(0, 0, 1080, 2200)

    @Test fun `full page video is a feed at rest`() {
        assertEquals(true, PageSnap.isResting(list, listOf(Box(0, 0, 1080, 2200))))
    }

    @Test fun `home feed post halfway up the screen is not`() {
        assertEquals(false, PageSnap.isResting(list, listOf(Box(0, 0, 1080, 700), Box(0, 700, 1080, 2200))))
    }

    @Test fun `comments are not`() {
        assertEquals(false, PageSnap.isResting(list, (0..9).map { Box(0, it * 220, 1080, it * 220 + 220) }))
    }

    @Test fun `a single page is a video, a lined-up post is not`() {
        val screen = Box(0, 0, 1080, 2000)
        assertTrue(PageSnap.isSinglePage(screen, listOf(Box(0, 0, 1080, 2000))))
        assertTrue(PageSnap.isSinglePage(screen, listOf(Box(0, 0, 1080, 1750), Box(0, 2000, 1080, 4000))))
        // The next post shows below, or the post is taller than the screen.
        assertFalse(PageSnap.isSinglePage(screen, listOf(Box(0, 0, 1080, 1700), Box(0, 1700, 1080, 2600))))
        assertFalse(PageSnap.isSinglePage(screen, listOf(Box(0, 0, 1080, 2500))))
        assertFalse(PageSnap.isSinglePage(screen, emptyList()))
    }

    @Test fun `only an obvious news feed is called one`() {
        val screen = Box(0, 0, 1080, 2000)
        assertTrue(PageSnap.isPlainFeed(screen, listOf(Box(0, -300, 1080, 700), Box(0, 700, 1080, 1900))))
        assertFalse(PageSnap.isPlainFeed(screen, listOf(Box(0, 0, 1080, 2000))))
        assertFalse(PageSnap.isPlainFeed(screen, listOf(Box(0, 700, 1080, 1000))))
        assertFalse(PageSnap.isPlainFeed(screen, emptyList()))
    }

    @Test fun `video pages move by whole screens`() {
        assertTrue(PageSnap.isWholePages(2000, 2000))
        assertTrue(PageSnap.isWholePages(-4050, 2000))
        assertFalse(PageSnap.isWholePages(2700, 2000))
        assertFalse(PageSnap.isWholePages(0, 2000))
    }

    @Test fun `unknown without children`() = assertNull(PageSnap.isResting(list, emptyList()))

    @Test fun `half height sheet is not feed sized`() {
        assertFalse(PageSnap.isFeedSized(Box(0, 1200, 1080, 2300), 1080, 2300))
        assertTrue(PageSnap.isFeedSized(list, 1080, 2400))
    }
}

class StatsTest {
    private val today = LocalDate.of(2026, 12, 22)
    private fun days(vararg reels: Int) = reels.mapIndexed { i, n ->
        DayStats(today.minusDays((reels.size - 1 - i).toLong()), if (n > 0) mapOf(Platform.TIKTOK to n) else emptyMap())
    }

    @Test fun `streak counts back from today and stops at a day over the limit`() {
        assertEquals(2, StatsMath.streak(days(10, 60, 20, 30), Metric.REELS, 50))
        assertEquals(0, StatsMath.streak(days(10, 50), Metric.REELS, 50))
    }

    @Test fun `days before the first use are not part of a streak`() {
        assertEquals(1, StatsMath.streak(days(0, 0, 0, 5), Metric.REELS, 50))
        assertEquals(0, StatsMath.streak(days(0, 0), Metric.REELS, 50))
    }

    @Test fun `summary ignores days before first use and today as best day`() {
        val s = StatsMath.summary(days(0, 40, 60, 5), Metric.REELS, 50)
        assertEquals(35, s.average)
        assertEquals(2, s.daysWithin)
        assertEquals(3, s.days)
        assertEquals(40, s.best?.totalReels)
    }

    @Test fun levels() {
        assertEquals(Level.CALM, levelFor(34, 50))
        assertEquals(Level.CLOSE, levelFor(35, 50))
        assertEquals(Level.OVER, levelFor(50, 50))
    }

    @Test fun `brake steps in at the limit and after the extra runs out`() {
        assertFalse(BrakePolicy.shouldBrake(49, 50, 0))
        assertTrue(BrakePolicy.shouldBrake(50, 50, 0))
        assertFalse(BrakePolicy.shouldBrake(54, 50, 55))
        assertTrue(BrakePolicy.shouldBrake(55, 50, 55))
    }

    @Test fun minutes() {
        assertEquals("59 min", formatMinutes(59))
        assertEquals("2 h", formatMinutes(120))
        assertEquals("1 h 5 min", formatMinutes(65))
    }
}

class UsageTallyTest {
    private val apps = setOf("ig")
    private fun on(pkg: String, t: Long, screen: String = "a") = UsageMark(pkg, screen, t, true)
    private fun off(pkg: String, t: Long, screen: String = "a") = UsageMark(pkg, screen, t, false)
    private fun tally(vararg m: UsageMark) = UsageTally.millisByPackage(m.toList(), 0, 1000, apps)["ig"] ?: 0

    @Test fun `open and close`() = assertEquals(50, tally(on("ig", 100), off("ig", 150)))
    @Test fun `still open counts up to now`() = assertEquals(900, tally(on("ig", 100)))
    @Test fun `open since before midnight`() = assertEquals(70, tally(off("ig", 70)))
    @Test fun `switching screens inside an app is not counted twice`() =
        assertEquals(100, tally(on("ig", 100), on("ig", 150, "b"), off("ig", 160), off("ig", 200, "b")))
    @Test fun `another app or the display going off ends it`() {
        assertEquals(20, tally(on("ig", 100), on("bank", 120)))
        assertEquals(30, tally(on("ig", 100), UsageMark(null, null, 130, false)))
    }
    @Test fun `other apps are ignored`() = assertEquals(0, tally(on("bank", 100), off("bank", 500)))
}

class ReturnWatchTest {
    private val watch = ReturnWatch(setOf("bank"), setOf("ig"), graceMillis = 15_000)

    @Test fun `stays off while the app is open`() {
        assertFalse(watch.update("bank", 0))
        assertFalse(watch.update("bank", 600_000))
    }

    @Test fun `a quick look at another app does not end it`() {
        watch.update("bank", 0)
        assertFalse(watch.update("sms", 10_000))
        assertFalse(watch.update("bank", 20_000))
        assertFalse(watch.update("sms", 30_000))
        assertTrue(watch.update("sms", 45_000))
    }

    @Test fun `opening a tracked app ends it at once`() {
        watch.update("bank", 0)
        assertTrue(watch.update("ig", 2_000))
    }

    @Test fun `a late report of the previous app is not mistaken for closing`() {
        assertFalse(watch.update("ig", 0))
        assertFalse(watch.update("bank", 1_500))
        assertFalse(watch.update(null, 60_000))
    }
}
