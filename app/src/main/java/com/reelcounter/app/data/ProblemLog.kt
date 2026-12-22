package com.reelcounter.app.data

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The last things that happened to tracking, for finding out why a phone stops it. Kept on the
 * phone until the user shares it. Never add names of the user's apps here.
 */
object ProblemLog {
    private const val KEEP = 80
    private val time = DateTimeFormatter.ofPattern("MMM d HH:mm:ss")

    @Synchronized
    fun add(context: Context, what: String) {
        val prefs = context.applicationContext.getSharedPreferences("feedbrake_log", Context.MODE_PRIVATE)
        val lines = prefs.getString("lines", null).orEmpty().lines().filter { it.isNotEmpty() } + "${LocalDateTime.now().format(time)}  $what"
        prefs.edit().putString("lines", lines.takeLast(KEEP).joinToString("\n")).apply()
    }

    fun report(context: Context, version: String, state: List<String>): String = buildString {
        appendLine("Feedbrake $version")
        appendLine("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, ${Build.DISPLAY}")
        state.forEach(::appendLine)
        appendLine()
        appendLine("Events")
        appendLine(context.getSharedPreferences("feedbrake_log", Context.MODE_PRIVATE).getString("lines", null) ?: "none")
        if (Build.VERSION.SDK_INT >= 30) {
            appendLine()
            appendLine("How the app was closed")
            context.getSystemService(ActivityManager::class.java)
                .getHistoricalProcessExitReasons(context.packageName, 0, 10)
                .forEach {
                    val at = LocalDateTime.ofInstant(Instant.ofEpochMilli(it.timestamp), ZoneId.systemDefault()).format(time)
                    appendLine("$at  reason ${it.reason}, ${it.description}")
                }
        }
    }
}
