package com.reelcounter.app.service

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator

object Haptics {
    /**
     * A short buzz that also works while another app is in front. Android silently drops ordinary
     * vibrations from background apps, so the purpose has to be stated.
     */
    @Suppress("DEPRECATION") // VibratorManager only exists from Android 12.
    fun tick(context: Context) {
        val vibrator = context.getSystemService(Vibrator::class.java) ?: return
        val strength = if (vibrator.hasAmplitudeControl()) 255 else VibrationEffect.DEFAULT_AMPLITUDE
        val effect = VibrationEffect.createOneShot(40, strength)
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_HARDWARE_FEEDBACK))
        } else {
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
        }
    }
}
