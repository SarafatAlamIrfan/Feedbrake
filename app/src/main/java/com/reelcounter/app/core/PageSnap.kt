package com.reelcounter.app.core

import kotlin.math.abs
import kotlin.math.roundToInt

data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
}

/**
 * Recognises a short-video feed by its shape: a near-fullscreen list that always comes to rest with
 * exactly one item filling it. Home feeds, comments and chats do not rest that way.
 */
object PageSnap {
    fun isFeedSized(list: Box, screenWidth: Int, screenHeight: Int): Boolean =
        list.width >= screenWidth * 0.85f && list.height >= screenHeight * 0.6f

    /** Null when the app does not expose the list's children, so nothing can be said. */
    fun isResting(list: Box, children: List<Box>): Boolean? {
        if (children.isEmpty()) return null
        return children.any {
            abs(it.top - list.top) <= list.height * 0.04f &&
                it.height >= list.height * 0.75f &&
                it.width >= list.width * 0.75f
        }
    }

    /**
     * Stricter than [isResting], for apps that also have a news feed. A tall post can line up with
     * the screen by chance, but then the next post shows below it, or the post is taller than the
     * screen. A video page is one screen high and alone.
     */
    fun isSinglePage(list: Box, children: List<Box>): Boolean = children.any { page ->
        isResting(list, listOf(page)) == true &&
            page.height <= list.height * 1.1f &&
            children.none { minOf(it.bottom, list.bottom) - maxOf(it.top, page.bottom) > list.height * 0.08f }
    }

    /** Whether a feed moved by whole screens, as video pages do. */
    fun isWholePages(distance: Long, pageHeight: Int): Boolean {
        if (pageHeight <= 0) return false
        val pages = abs(distance).toFloat() / pageHeight
        return pages.roundToInt() >= 1 && abs(pages - pages.roundToInt()) <= 0.06f
    }
}
