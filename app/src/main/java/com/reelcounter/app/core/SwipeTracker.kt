package com.reelcounter.app.core

import kotlin.math.abs
import kotlin.math.roundToInt

/** One scroll event. [from]/[to] are visible item positions (-1 = unknown); [dx]/[dy] are pixels. */
data class Scroll(val from: Int, val to: Int, val dx: Int, val dy: Int)

/** Where a gesture ended: still on the same video, on one not watched yet, or on an earlier one. */
enum class Landing { SAME, NEW, SEEN }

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

    /** Some apps always report the same position. Only believe positions once they have changed. */
    var knowsPosition = false
        private set
    private var restedAt = UNKNOWN

    /** How far the gesture in progress moved the feed up or down, in pixels. */
    val distance: Long get() = sumDy

    /** Where the last settled gesture ended. */
    var landing = Landing.SAME
        private set

    /** Positions that were passed or left too soon. Going back to one and watching it still counts. */
    private val unwatched = mutableSetOf<Int>()

    /** Call when the video on screen has been watched long enough, so it is never counted again. */
    fun markWatched() {
        current?.let(unwatched::remove)
    }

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

    /**
     * Call once the feed is at rest. Returns the number of videos not seen before in this session.
     * [pageChanged] says whether a different item fills the screen than before, null if unknown. It
     * decides when the app reports neither a position nor a distance.
     */
    fun settle(pageHeight: Int, pageChanged: Boolean? = null): Int {
        landing = Landing.SAME
        if (events == 0) return 0
        if (lastFrom != UNKNOWN) {
            if (firstFrom != lastFrom || (restedAt != UNKNOWN && restedAt != lastFrom)) knowsPosition = true
            restedAt = lastFrom
            if (!knowsPosition && current == null) {
                // Remember where this started, in case positions turn out to be real.
                current = lastFrom
                furthest = if (sumDy < 0) maxOf(firstFrom, firstTo) else lastFrom
            }
        }
        val sideways = deltasKnown && abs(sumDx) > abs(sumDy)
        val byPosition = !sideways && lastFrom != UNKNOWN && knowsPosition
        val result = when {
            sideways -> 0
            byPosition -> settleByPosition()
            sumDy != 0L -> settleByDistance(pageHeight, pageChanged)
            // Lists also report "scrolled by nothing" when their content is laid out again.
            deltasKnown || lastFrom != UNKNOWN -> if (pageChanged == true) 1 else 0
            else -> if (pageChanged == false) 0 else 1
        }
        if (!byPosition) {
            val wentBack = !sideways && sumDy < 0 && (pageChanged == true || -sumDy > pageHeight / 2)
            landing = if (result > 0) Landing.NEW else if (wentBack) Landing.SEEN else Landing.SAME
        }
        discardGesture()
        return result
    }

    /** For the problem report. */
    override fun toString() = "events $events, position $firstFrom to $lastFrom, moved ${if (deltasKnown) "$sumDx,$sumDy" else "unknown"}"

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
        forgetPosition()
    }

    /** Forget where the feed was, but keep the gesture in progress. */
    fun forgetPosition() {
        current = null
        knowsPosition = false
        restedAt = UNKNOWN
        landing = Landing.SAME
        unwatched.clear()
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
            unwatched.clear()
            unwatched += now
            landing = Landing.NEW
            return 1
        }
        val new = (now - furthest).coerceAtLeast(0)
        if (new > 0) unwatched += (if (jumped) now else furthest + 1)..now
        landing = if (now == start) Landing.SAME else if (now in unwatched) Landing.NEW else Landing.SEEN
        furthest = maxOf(furthest, now)
        return if (jumped) new.coerceAtMost(1) else new
    }

    private fun settleByDistance(pageHeight: Int, pageChanged: Boolean?): Int {
        if (sumDy < 0 || pageHeight <= 0) return 0
        val pages = (sumDy.toFloat() / pageHeight).roundToInt().coerceAtMost(MAX_JUMP)
        // Android may skip some scroll events, which makes a full swipe look short.
        return if (pageChanged == true) maxOf(pages, 1) else pages
    }

    private companion object {
        const val UNKNOWN = -1
        const val MAX_JUMP = 10
        const val REFRESH_FROM = 3
    }
}
