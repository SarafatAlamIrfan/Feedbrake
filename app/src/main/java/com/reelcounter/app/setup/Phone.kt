package com.reelcounter.app.setup

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast

/** Phone makers that move or rename the settings Feedbrake needs. */
enum class Maker(val osName: String) {
    VIVO("OriginOS / Funtouch OS"),
    XIAOMI("HyperOS / MIUI"),
    OPPO("ColorOS / realme UI / OxygenOS"),
    HUAWEI("EMUI / MagicOS"),
    SAMSUNG("One UI"),
    OTHER("Android"),
}

object Phone {
    val maker: Maker by lazy {
        val name = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        fun has(vararg names: String) = names.any { it in name }
        when {
            has("vivo", "iqoo") -> Maker.VIVO
            has("xiaomi", "redmi", "poco") -> Maker.XIAOMI
            has("oppo", "realme", "oneplus") -> Maker.OPPO
            has("huawei", "honor") -> Maker.HUAWEI
            has("samsung") -> Maker.SAMSUNG
            else -> Maker.OTHER
        }
    }

    fun installedFromPlay(context: Context): Boolean {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val installer = runCatching {
            if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(context.packageName).installingPackageName
            else pm.getInstallerPackageName(context.packageName)
        }.getOrNull()
        return installer == "com.android.vending"
    }

    /** Opens the first screen this phone has. Makers rename these, so there is always a fallback. */
    fun open(context: Context, vararg intents: Intent) {
        for (intent in intents.toList() + appInfoIntent(context) + Intent(Settings.ACTION_SETTINGS)) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        Toast.makeText(context, "Open your phone's Settings app and search for Feedbrake", Toast.LENGTH_LONG).show()
    }

    fun appInfoIntent(context: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    /**
     * Android blocks sensitive switches for apps installed from a file until the user allows them.
     * This is the step people get stuck on, because Android's own message doesn't say where to go.
     */
    fun restrictedSettingsStep(context: Context, switchName: String, appName: String, sinceSdk: Int): SetupStep? {
        if (Build.VERSION.SDK_INT < sinceSdk || installedFromPlay(context)) return null
        return SetupStep(
            id = "restricted",
            title = "If Android says \"Restricted setting\"",
            why = "Android blocks $switchName for apps installed from a file until you allow it yourself.",
            howTo = listOf(
                "First try the switch in the step above, so Android shows its \"Restricted setting\" message. Close the message.",
                "Come back here and tap Open app info.",
                "Tap the three dots in the top corner, then \"Allow restricted settings\". On some phones it is at the bottom of the page instead.",
                "Confirm with your PIN or fingerprint, then try the switch again.",
            ),
            actionLabel = "Open app info",
            action = { open(it) },
            done = null,
            note = "Skip this if the switch turned on normally. If the three dots are missing, repeat the first point: they only appear after Android has blocked $appName once.",
        )
    }

    /** Several makers close background apps, which silently switches tracking off. */
    fun keepRunningStep(context: Context, appName: String): SetupStep? {
        val howTo = when (maker) {
            Maker.VIVO -> listOf(
                "In the Autostart list, turn on $appName.",
                "Open Settings > Battery > Background power consumption management, choose $appName and allow high background use.",
                "Open recent apps, pull the $appName card down and tap the lock. Without the lock, Clear all switches tracking off, even with Autostart on.",
            )
            Maker.XIAOMI -> listOf(
                "In the Autostart list, turn on $appName.",
                "Open app info > Battery saver and choose No restrictions.",
            )
            Maker.OPPO -> listOf(
                "Open app info > Battery usage.",
                "Turn on Allow auto launch and Allow background activity.",
            )
            Maker.HUAWEI -> listOf(
                "Find $appName in the App launch list and turn off Manage automatically.",
                "Leave Auto-launch and Run in background switched on.",
            )
            Maker.SAMSUNG -> listOf("Open app info > Battery and choose Unrestricted.")
            Maker.OTHER -> return null
        }
        val screens = when (maker) {
            Maker.VIVO -> listOf(
                "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
                "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
            )
            Maker.XIAOMI -> listOf("com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity")
            Maker.HUAWEI -> listOf("com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")
            else -> emptyList()
        }.map { (pkg, cls) -> Intent().setComponent(ComponentName(pkg, cls)) }
        val unrestricted = context.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName)
        return SetupStep(
            id = "background",
            title = "Let it run in the background",
            why = "${maker.osName} closes background apps, and that switches tracking off without telling you.",
            howTo = howTo,
            actionLabel = if (screens.isEmpty()) "Open app info" else "Open autostart",
            action = { open(it, *screens.toTypedArray()) },
            // Only Samsung ties this to Android's own battery setting; elsewhere we cannot check.
            done = if (maker == Maker.SAMSUNG && unrestricted) true else null,
            note = "Menu names differ a little between versions. If you can't find one, search for \"$appName\" in Settings.",
        )
    }
}
