package com.reelcounter.app.overlay

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** Hosts Compose content in an accessibility overlay window. Each instance is shown at most once. */
class OverlayWindow(
    private val service: AccessibilityService,
    private val content: @Composable () -> Unit,
) : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    private val windowManager = service.getSystemService(WindowManager::class.java)
    private var view: ComposeView? = null

    fun show(params: LayoutParams): Boolean {
        savedState.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
        val v = ComposeView(service).apply {
            setViewTreeLifecycleOwner(this@OverlayWindow)
            setViewTreeSavedStateRegistryOwner(this@OverlayWindow)
            setContent(content)
        }
        return try {
            windowManager.addView(v, params)
            view = v
            true
        } catch (e: WindowManager.BadTokenException) {
            // The service was switched off while this was being shown.
            Log.w("Feedbrake", "Overlay not shown", e)
            registry.currentState = Lifecycle.State.DESTROYED
            false
        }
    }

    fun move(params: LayoutParams) {
        view?.let { windowManager.updateViewLayout(it, params) }
    }

    fun close() {
        view?.let(windowManager::removeView)
        view = null
        registry.currentState = Lifecycle.State.DESTROYED
    }

    companion object {
        fun params(width: Int, height: Int): LayoutParams = LayoutParams(
            width, height,
            LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) {
                LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }
}
