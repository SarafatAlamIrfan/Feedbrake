package com.reelcounter.app.core

/**
 * While Feedbrake is off for an app, decides when that app has really been closed. Looking up a code
 * in another app must not count, so there is a grace period, unless a tracked app is opened.
 */
class ReturnWatch(private val pausedFor: Set<String>, private val tracked: Set<String>, private val graceMillis: Long) {
    private var seen = false
    private var leftAt: Long? = null

    /** [front] is the app in front, or null if unknown. Returns true when it is time to turn on. */
    fun update(front: String?, now: Long): Boolean {
        if (front == null) return false
        if (front in pausedFor) {
            seen = true
            leftAt = null
            return false
        }
        // Android reports app switches a moment late, so don't trust the first reading.
        if (seen && front in tracked) return true
        val since = leftAt ?: now.also { leftAt = it }
        return now - since >= graceMillis
    }
}
