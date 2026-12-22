package com.reelcounter.app.core

import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.view.WindowManager

object CameraCutout {
    /** Bounds of the front camera hole when it sits in the top centre of an upright screen. */
    fun centred(context: Context): Rect? {
        val wm = context.getSystemService(WindowManager::class.java)
        @Suppress("DEPRECATION")
        val cutout = when {
            Build.VERSION.SDK_INT >= 30 -> wm.currentWindowMetrics.windowInsets.displayCutout
            Build.VERSION.SDK_INT >= 29 -> wm.defaultDisplay.cutout
            else -> null
        } ?: return null
        val top = cutout.boundingRectTop29() ?: return null
        val width = context.resources.displayMetrics.widthPixels
        return top.takeIf { kotlin.math.abs(it.centerX() - width / 2) < width * 0.08f }
    }

    private fun android.view.DisplayCutout.boundingRectTop29(): Rect? =
        if (Build.VERSION.SDK_INT >= 29) boundingRectTop.takeIf { !it.isEmpty } else null

    fun statusBarHeight(context: Context): Int {
        if (Build.VERSION.SDK_INT >= 30) {
            val insets = context.getSystemService(WindowManager::class.java).currentWindowMetrics.windowInsets
            return insets.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.statusBars()).top
        }
        return (24 * context.resources.displayMetrics.density).toInt()
    }
}
