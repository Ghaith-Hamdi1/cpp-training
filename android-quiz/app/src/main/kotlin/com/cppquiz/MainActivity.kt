package com.cppquiz

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cppquiz.app.CppQuizNav
import com.cppquiz.app.container
import com.cppquiz.data.Settings
import com.cppquiz.ui.theme.CppQuizTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        val c = container
        // the splash screen stays until content, answers and settings are loaded in the background
        splash.setKeepOnScreenCondition { !c.isReady }
        enableEdgeToEdge()
        setContent {
            val settings by c.settings.settings.collectAsStateWithLifecycle(initialValue = null)
            val ready by produceState(c.isReady) { c.awaitReady(); value = true }
            val s: Settings = settings ?: return@setContent
            if (!ready) return@setContent
            CppQuizTheme(s.theme, s.dynamicColor) {
                androidx.compose.material3.Surface {
                    CppQuizNav(onboarded = s.onboarded)
                }
            }
        }
    }
}
