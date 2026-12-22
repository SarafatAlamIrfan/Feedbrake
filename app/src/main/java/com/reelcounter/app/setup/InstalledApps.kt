package com.reelcounter.app.setup

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.reelcounter.app.core.Platform

class InstalledApp(val app: Platform, val icon: ImageBitmap)

object InstalledApps {
    /** Apps with a launcher icon, except this one and those that are built in. Slow: not for the main thread. */
    fun load(context: Context): List<InstalledApp> {
        val pm = context.packageManager
        val builtIn = Platform.builtIn.flatMap { it.packageNames }.toSet()
        val iconSize = (40 * context.resources.displayMetrics.density).toInt()
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName !in builtIn && it.packageName != context.packageName }
            .map {
                InstalledApp(
                    Platform.custom(it.packageName, pm.getApplicationLabel(it).toString()),
                    pm.getApplicationIcon(it).toBitmap(iconSize, iconSize).asImageBitmap(),
                )
            }
            .sortedBy { it.app.displayName.lowercase() }
    }
}
