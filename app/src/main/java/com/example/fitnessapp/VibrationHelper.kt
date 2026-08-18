package com.example.fitnessapp

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object VibrationHelper {

    fun vibrateExerciseCompleted(context: Context) {
        vibrate(context, longArrayOf(0, 90, 55, 140))
    }

    fun vibrateRestFinished(context: Context) {
        vibrate(
            context,
            longArrayOf(0, 350, 180, 350, 180, 600)
        )
    }

    @Suppress("DEPRECATION")
    private fun vibrate(context: Context, pattern: LongArray) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager =
                context.getSystemService(VibratorManager::class.java)
            val vibrator = manager.defaultVibrator

            if (vibrator.hasVibrator()) {
                vibrator.vibrate(
                    VibrationEffect.createWaveform(pattern, -1)
                )
            }
            return
        }

        val vibrator =
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator

        if (!vibrator.hasVibrator()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(
                VibrationEffect.createWaveform(pattern, -1)
            )
        } else {
            vibrator.vibrate(pattern, -1)
        }
    }
}