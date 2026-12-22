package com.reelcounter.app.service

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager

/** Switching the accessibility service on again after it was turned off for another app. */
object AutoPause {
    /** Only true if the user granted this from a computer. Android never offers it on the phone. */
    fun canSwitchOn(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    fun component(context: Context) = ComponentName(context, ReelAccessibilityService::class.java)

    fun isSwitchedOn(context: Context): Boolean =
        enabledServices(context).any { ComponentName.unflattenFromString(it) == component(context) }

    /** What other apps see: whether Android lists the service as active right now. */
    fun isActive(context: Context): Boolean = context.getSystemService(AccessibilityManager::class.java)
        .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        .any { it.resolveInfo?.serviceInfo?.run { packageName == context.packageName } == true }

    /** Adds Feedbrake to the enabled services and leaves everyone else's alone. */
    fun switchOn(context: Context): Boolean {
        if (!canSwitchOn(context)) return false
        if (isSwitchedOn(context)) return true
        val all = enabledServices(context) + component(context).flattenToString()
        return try {
            Settings.Secure.putString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, all.joinToString(":"))
            Settings.Secure.putInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun enabledServices(context: Context): List<String> =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().split(':').filter { it.isNotBlank() }
}
