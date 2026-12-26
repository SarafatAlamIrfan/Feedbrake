package com.reelcounter.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SwipeTrackerTest {
    private val page = 2000
    private val t = SwipeTracker()

    private fun gesture(vararg s: Scroll): Int {
        s.forEach(t::onScroll)
        return t.settle(page)
    }

    private fun swipe(from: Int, to: Int) = gesture(Scroll(from, from + 1, 0, 900), Scroll(to, to, 0, 1100))

    @Test fun `one slow swipe with many events counts once`() {
        assertEquals(1, gesture(Scroll(0, 1, 0, 300), Scroll(0, 1, 0, 500), Scroll(0, 1, 0, 700), Scroll(1, 1, 0, 500)))
    }

    @Test fun `fast flick over three videos counts three`() = assertEquals(3, swipe(4, 7))

    @Test fun `swipe that springs back counts nothing`() {
        assertEquals(0, gesture(Scroll(3, 4, 0, 300), Scroll(3, 3, 0, -300)))
    }

    @Test fun `going back and forward again does not count twice`() {
        assertEquals(1, swipe(0, 1))
        assertEquals(1, swipe(1, 2))
        assertEquals(0, gesture(Scroll(1, 2, 0, -900), Scroll(1, 1, 0, -1100)))
        assertEquals(0, swipe(1, 2))
        assertEquals(1, swipe(2, 3))
    }

    @Test fun `refreshing the feed starts counting again`() {
        swipe(0, 1); swipe(1, 2); swipe(2, 3)
        assertEquals(1, gesture(Scroll(0, 0, 0, -6000)))
        assertEquals(1, swipe(0, 1))
    }

    @Test fun `sideways swipes are ignored`() = assertEquals(0, gesture(Scroll(0, 1, 500, 0), Scroll(1, 1, 580, 0)))

    @Test fun `without positions distance decides`() {
        assertEquals(1, gesture(Scroll(-1, -1, 0, 1200), Scroll(-1, -1, 0, 800)))
        assertEquals(2, gesture(Scroll(-1, -1, 0, 4000)))
        assertEquals(0, gesture(Scroll(-1, -1, 0, 200)))
        assertEquals(0, gesture(Scroll(-1, -1, 0, -2000)))
    }

    @Test fun `without any detail one gesture is one video`() {
        assertEquals(1, gesture(Scroll(-1, -1, -1, -1), Scroll(-1, -1, -1, -1)))
    }

    @Test fun `settling without events counts nothing`() = assertEquals(0, t.settle(page))

    @Test fun `rapid swiping without a pause counts every video`() {
        repeat(25) { t.onScroll(Scroll(it, it + 1, 0, 2000)) }
        t.onScroll(Scroll(25, 25, 0, 0))
        assertEquals(25, t.settle(page))
    }

    @Test fun `the app jumping by itself counts as one`() {
        assertEquals(1, gesture(Scroll(0, 0, 0, 10), Scroll(500, 500, 0, 10)))
    }

    @Test fun `starting partway and going back counts nothing`() {
        assertEquals(1, swipe(5, 6))
        assertEquals(0, gesture(Scroll(5, 6, 0, -900), Scroll(3, 3, 0, -5000)))
        assertEquals(0, swipe(3, 6))
        assertEquals(1, swipe(6, 7))
    }

    @Test fun `first swipe of a session going back is remembered correctly`() {
        assertEquals(0, gesture(Scroll(4, 5, 0, -900), Scroll(4, 4, 0, -1100)))
        assertEquals(0, swipe(4, 5))
        assertEquals(1, swipe(5, 6))
    }

    @Test fun `a position that never changes is not believed`() {
        assertEquals(1, gesture(Scroll(0, 0, 0, 900), Scroll(0, 0, 0, 1100)))
        assertEquals(1, gesture(Scroll(0, 0, 0, 900), Scroll(0, 0, 0, 1100)))
    }

    @Test fun `without position or distance a new page decides`() {
        t.onScroll(Scroll(0, 0, 0, 0))
        assertEquals(1, t.settle(page, pageChanged = true))
        t.onScroll(Scroll(0, 0, 0, 0))
        assertEquals(0, t.settle(page, pageChanged = false))
        t.onScroll(Scroll(-1, -1, 0, 0))
        assertEquals(0, t.settle(page))
    }

    @Test fun `a swipe that looks short counts when the page changed`() {
        t.onScroll(Scroll(-1, -1, 0, 300))
        assertEquals(1, t.settle(page, pageChanged = true))
        t.onScroll(Scroll(-1, -1, 0, -300))
        assertEquals(0, t.settle(page, pageChanged = true))
    }

    @Test fun `real positions win over a changed page`() {
        assertEquals(1, swipe(0, 1))
        t.onScroll(Scroll(0, 0, 0, -2000))
        assertEquals(0, t.settle(page, pageChanged = true))
    }

    @Test fun `a discarded gesture leaves no trace`() {
        swipe(0, 1)
        t.onScroll(Scroll(8, 9, 0, 900))
        t.discardGesture()
        assertEquals(1, swipe(1, 2))
    }

    private fun land(from: Int, to: Int): Landing {
        swipe(from, to)
        return t.landing
    }

    @Test fun `a skipped video can still be watched later, a watched one cannot`() {
        assertEquals(Landing.NEW, land(0, 1))
        t.markWatched()
        assertEquals(Landing.NEW, land(1, 4))
        t.markWatched()
        gesture(Scroll(3, 4, 0, -900), Scroll(3, 3, 0, -1100))
        assertEquals(Landing.NEW, t.landing)
        gesture(Scroll(1, 2, 0, -900), Scroll(1, 1, 0, -3000))
        assertEquals(Landing.SEEN, t.landing)
        assertEquals(Landing.SEEN, land(1, 4))
    }

    @Test fun `springing back or sliding sideways stays on the same video`() {
        swipe(0, 1)
        gesture(Scroll(1, 2, 0, 300), Scroll(1, 1, 0, -300))
        assertEquals(Landing.SAME, t.landing)
        gesture(Scroll(0, 1, 500, 0), Scroll(1, 1, 580, 0))
        assertEquals(Landing.SAME, t.landing)
    }

    @Test fun `going back without positions leaves the video`() {
        gesture(Scroll(-1, -1, 0, 2000))
        assertEquals(Landing.NEW, t.landing)
        gesture(Scroll(-1, -1, 0, -2000))
        assertEquals(Landing.SEEN, t.landing)
    }

    @Test fun `a refreshed feed starts with an unwatched video`() {
        repeat(4) {
            swipe(it, it + 1)
            t.markWatched()
        }
        gesture(Scroll(0, 0, 0, -8000))
        assertEquals(Landing.NEW, t.landing)
    }
}
