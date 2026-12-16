package com.cppquiz.app

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.cppquiz.R

enum class Cue { CORRECT, WRONG, TAP, COMPLETE }

/** Short sound effects. The pool loads on first use, so start-up never waits for it. */
class Sounds(private val context: Context) {
    @Volatile private var soundOn = true
    @Volatile var hapticsOn = true
        private set

    private val pool: SoundPool by lazy {
        SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
        ).build()
    }
    private val ids: Map<Cue, Int> by lazy {
        mapOf(
            Cue.CORRECT to pool.load(context, R.raw.sfx_correct, 1),
            Cue.WRONG to pool.load(context, R.raw.sfx_wrong, 1),
            Cue.TAP to pool.load(context, R.raw.sfx_tap, 1),
            Cue.COMPLETE to pool.load(context, R.raw.sfx_complete, 1),
        )
    }

    fun enabled(sound: Boolean, haptics: Boolean) {
        soundOn = sound
        hapticsOn = haptics
        if (sound) ids // start loading the samples
    }

    fun play(c: Cue) {
        if (!soundOn) return
        val v = if (c == Cue.TAP) 0.4f else 0.8f
        ids[c]?.let { pool.play(it, v, v, 1, 0, 1f) }
    }
}

/** Plays a cue with its haptic, each only when switched on in Settings. */
class Feedback(private val sounds: Sounds, private val view: View) {
    fun cue(c: Cue) {
        sounds.play(c)
        if (!sounds.hapticsOn) return
        val type = when (c) {
            Cue.CORRECT, Cue.COMPLETE -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
            Cue.WRONG -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
            Cue.TAP -> HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(type)
    }
}

@Composable
fun rememberFeedback(): Feedback {
    val context = LocalContext.current
    val view = LocalView.current
    return remember(view) { Feedback(context.container.sounds, view) }
}
