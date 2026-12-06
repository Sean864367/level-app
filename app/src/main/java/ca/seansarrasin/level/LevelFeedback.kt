package ca.seansarrasin.level

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** One-shot beep + buzz when the level enters the within-tolerance state. */
class LevelFeedback(context: Context, private val prefs: LevelPrefs) {
    private val tone = try {
        ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60)
    } catch (e: Exception) {
        null
    }
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
            ?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private var wasLevel = false

    /** Call on every reading; fires once per entry into the level state. */
    fun onLevelState(isLevel: Boolean) {
        if (isLevel && !wasLevel) {
            if (prefs.beepEnabled) {
                tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
            }
            if (prefs.vibrateEnabled) {
                vibrator?.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
        wasLevel = isLevel
    }

    /** Immediate buzz (e.g. magnetometer spike), regardless of level state. */
    fun buzz(ms: Long = 60) {
        if (prefs.vibrateEnabled) {
            vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    fun beep() {
        if (prefs.beepEnabled) tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
    }

    fun release() {
        tone?.release()
    }
}
