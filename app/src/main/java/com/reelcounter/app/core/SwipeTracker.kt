package com.reelcounter.app.core

import kotlin.math.abs
import kotlin.math.roundToInt

/** One scroll event. [from]/[to] are visible item positions (-1 = unknown); [dx]/[dy] are pixels. */
data class Scroll(val from: Int, val to: Int, val dx: Int, val dy: Int)

/**
 * Turns a burst of scroll events into "how many new videos did that show?".
 *
 * A single swipe fires many scroll events, so events are collected until the feed comes to rest and
 * [settle] is called. Where the feed reports positions they are used directly: a slow swipe counts
 * once, a fast flick across three videos counts three, and scrolling back counts nothing.
 */
class SwipeTracker {
    private var events = 0
    private var firstFrom = UNKNOWN
    private var firstTo = UNKNOWN
    private var lastFrom = UNKNOWN
    private var sumDx = 0L
    private var sumDy = 0L
    private var deltasKnown = false

    /** The list moved further between two events than a finger can: the app jumped by itself. */
    private var jumped = false

    /** Where the feed last came to rest, and the furthest video reached. Null before the first swipe. */
    private var current: Int? = null
    private var furthest = 0

    fun onScroll(scroll: Scroll) {
        events++
        if (scroll.from >= 0) {
            if (firstFrom == UNKNOWN) {
                firstFrom = scroll.from
                firstTo = scroll.to
            } else if (abs(scroll.from - lastFrom) > MAX_JUMP) {
                jumped = true
            }
            lastFrom = scroll.from
        }
        if (scroll.dx != UNKNOWN || scroll.dy != UNKNOWN) {
            deltasKnown = true
            if (scroll.dx != UNKNOWN) sumDx += scroll.dx
            if (scroll.dy != UNKNOWN) sumDy += scroll.dy
        }
    }

    /** Call once the feed is at rest. Returns the number of videos not seen before in this session. */
    fun settle(pageHeight: Int): Int {
        if (events == 0) return 0
        val sideways = deltasKnown && abs(sumDx) > abs(sumDy)
        val result = when {
            sideways -> 0
            lastFrom != UNKNOWN -> settleByPosition()
            else -> settleByDistance(pageHeight)
        }
        discardGesture()
        return result
    }

    /** Forget the gesture in progress but keep the position in the feed. */
    fun discardGesture() {
        events = 0
        firstFrom = UNKNOWN
        firstTo = UNKNOWN
        lastFrom = UNKNOWN
        sumDx = 0
        sumDy = 0
        deltasKnown = false
        jumped = false
    }

    /** Start a fresh session. */
    fun reset() {
        discardGesture()
        current = null
    }

    /** Only videos past the furthest one count, so going back, however far, is never counted again. */
    private fun settleByPosition(): Int {
        // Mid-swipe two videos are visible. Going back, the one we came from is the later of the two.
        val start = current ?: (if (sumDy < 0) maxOf(firstFrom, firstTo) else firstFrom).also { furthest = it }
        val now = lastFrom
        current = now
        // Going straight back to the very top means the feed was refreshed with new videos.
        if (now == 0 && start >= REFRESH_FROM) {
            furthest = 0
            return 1
        }
        val new = (now - furthest).coerceAtLeast(0)
        furthest = maxOf(furthest, now)
        return if (jumped) new.coerceAtMost(1) else new
    }

    private fun settleByDistance(pageHeight: Int): Int = when {
        !deltasKnown -> 1
        sumDy <= 0 || pageHeight <= 0 -> 0
        else -> (sumDy.toFloat() / pageHeight).roundToInt().coerceAtMost(MAX_JUMP)
    }

    private companion object {
        const val UNKNOWN = -1
        const val MAX_JUMP = 10
        const val REFRESH_FROM = 3
    }
}
