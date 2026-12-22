package com.reelcounter.app.core

/** A screen coming to the front ([resumed]) or leaving it. A null [pkg] means the display went off. */
data class UsageMark(val pkg: String?, val screen: String?, val time: Long, val resumed: Boolean)

/** Adds up time in front per app. Used by the Lite edition. */
object UsageTally {
    /** [marks] must be in time order. The app still in front at [end] is counted up to [end]. */
    fun millisByPackage(marks: List<UsageMark>, start: Long, end: Long, packages: Set<String>): Map<String, Long> {
        val total = HashMap<String, Long>()
        var front: UsageMark? = null

        fun close(at: Long) {
            front?.let { f ->
                val pkg = f.pkg
                if (pkg in packages && pkg != null) total.merge(pkg, (at - maxOf(f.time, start)).coerceAtLeast(0), Long::plus)
            }
            front = null
        }

        marks.forEachIndexed { i, m ->
            when {
                m.pkg == null -> close(m.time)
                m.resumed -> { close(m.time); front = m }
                // Ignore a late pause from a screen that is already covered by the next one.
                front != null -> if (front?.pkg == m.pkg && front?.screen == m.screen) close(m.time)
                // The very first event is a pause: that app was already open when the day started.
                i == 0 -> { front = UsageMark(m.pkg, m.screen, start, true); close(m.time) }
            }
        }
        close(end)
        return total.filterValues { it > 0 }
    }
}
