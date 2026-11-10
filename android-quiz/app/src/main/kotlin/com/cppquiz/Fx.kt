package com.cppquiz

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** Sound effects and vibration, both switchable in Settings. */
class Fx(context: Context) {
    private val prefs = context.getSharedPreferences("cppquiz", Context.MODE_PRIVATE)
    var soundOn by mutableStateOf(prefs.getBoolean("soundOn", true)); private set
    var hapticsOn by mutableStateOf(prefs.getBoolean("hapticsOn", true)); private set

    private val pool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val ids = mapOf(
        Sfx.CORRECT to pool.load(context, R.raw.sfx_correct, 1),
        Sfx.WRONG to pool.load(context, R.raw.sfx_wrong, 1),
        Sfx.TAP to pool.load(context, R.raw.sfx_tap, 1),
        Sfx.COMPLETE to pool.load(context, R.raw.sfx_complete, 1),
        Sfx.STREAK to pool.load(context, R.raw.sfx_streak, 1),
    )
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun play(s: Sfx) {
        if (soundOn) ids[s]?.let { pool.play(it, if (s == Sfx.TAP) 0.5f else 0.9f, if (s == Sfx.TAP) 0.5f else 0.9f, 1, 0, 1f) }
        if (hapticsOn) buzz(s)
    }

    private fun buzz(s: Sfx) {
        val v = vibrator ?: return
        val effect = when (s) {
            Sfx.TAP -> VibrationEffect.createOneShot(12, 60)
            Sfx.CORRECT -> VibrationEffect.createWaveform(longArrayOf(0, 18, 60, 24), intArrayOf(0, 120, 0, 180), -1)
            Sfx.WRONG -> VibrationEffect.createWaveform(longArrayOf(0, 40, 50, 40), intArrayOf(0, 200, 0, 200), -1)
            Sfx.COMPLETE, Sfx.STREAK -> VibrationEffect.createWaveform(longArrayOf(0, 20, 40, 20, 40, 40), intArrayOf(0, 120, 0, 160, 0, 220), -1)
        }
        v.vibrate(effect)
    }

    fun setSound(on: Boolean) { soundOn = on; prefs.edit().putBoolean("soundOn", on).apply() }
    fun setHaptics(on: Boolean) { hapticsOn = on; prefs.edit().putBoolean("hapticsOn", on).apply() }
}

enum class Sfx { CORRECT, WRONG, TAP, COMPLETE, STREAK }

val LocalFx = staticCompositionLocalOf<Fx?> { null }
