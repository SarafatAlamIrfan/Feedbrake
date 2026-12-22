package com.reelcounter.app.service

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object Haptics {
    /**
     * A short buzz that also works while another app is in front. Android only promises that to
     * alarm, ringtone and notification vibrations, and of those only alarms ignore silent mode and
     * the phone's touch-vibration setting. The user's own switch in Feedbrake decides instead.
     */
    fun tick(context: Context) {
        val vibrator = vibrator(context)
        if (vibrator == null || !vibrator.hasVibrator()) return
        val strength = if (vibrator.hasAmplitudeControl()) 255 else VibrationEffect.DEFAULT_AMPLITUDE
        val effect = VibrationEffect.createOneShot(60, strength)
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    /** Buzzes now and again in five seconds, which leaves time to switch to another app. */
    fun test(context: Context) {
        val app = context.applicationContext
        tick(app)
        Handler(Looper.getMainLooper()).postDelayed({ tick(app) }, 5_000)
    }

    @Suppress("DEPRECATION") // VibratorManager only exists from Android 12.
    private fun vibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else context.getSystemService(Vibrator::class.java)
}
