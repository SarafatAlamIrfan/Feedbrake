package com.reelcounter.app.core

import kotlin.math.abs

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
}
