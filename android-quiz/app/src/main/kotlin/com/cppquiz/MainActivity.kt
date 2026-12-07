package com.cppquiz

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Content.load(applicationContext)
        Families.load(applicationContext)
        QuizLog.load(applicationContext)
        Content.currentCourse = CourseChoice.load(applicationContext)
        val store = Store(applicationContext)
        val fx = Fx(applicationContext)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density * UI_SCALE, d.fontScale), LocalFx provides fx) {
                    ProvideTextStyle(TextStyle(fontFamily = F.sans, color = Color.White)) {
                        Surface(Modifier.fillMaxSize(), color = C.Bg) {
                            Box(Modifier.safeDrawingPadding().background(C.Bg)) { App(store) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The app is a quiz and a refresher: pick topics and how many questions, answer them one try each, and every answer
 * is recorded so the Progress tab can say how well each topic is known and what to revise next. Learning itself
 * happens in the web course on a computer.
 */
@Composable
private fun App(store: Store) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf<List<Step>?>(null) }
    var results by remember { mutableStateOf<List<Answer>?>(null) }
    var topic by remember { mutableStateOf<Topic?>(null) }
    var session by remember { mutableStateOf<QuizSession?>(null) }
    var onboarding by remember { mutableStateOf(!store.onboarded && QuizLog.answers.isEmpty()) }
    var empty by remember { mutableStateOf(false) }

    fun start(topics: List<Topic>, count: Int) {
        val steps = QuizPicker(topics, EndlessStore(ctx)).build(count)
        if (steps.isEmpty()) empty = true else running = steps
    }
    fun finish(answers: List<Answer>) {
        running = null
        if (answers.isEmpty()) return
        QuizLog.save(answers, QuizSession(answers.first().session, System.currentTimeMillis(), answers.size, answers.count { it.ok }, answers.map { it.section }.distinct()), ctx)
        results = answers
    }

    val r = running
    val res = results
    val t = topic
    val s = session
    when {
        onboarding -> {
            BackHandler { }
            Onboarding(store) { onboarding = false }
        }
        r != null -> {
            BackHandler { }
            QuizRun(r) { finish(it) }
        }
        res != null -> {
            BackHandler { results = null }
            QuizResults(res, onRetry = { steps -> results = null; running = steps }, onNew = { results = null; tab = 0 }, onDone = { results = null })
        }
        t != null -> {
            BackHandler { topic = null }
            TopicDetail(t, onBack = { topic = null }, onQuiz = { topic = null; start(listOf(t), 10) })
        }
        s != null -> {
            BackHandler { session = null }
            SessionDetail(s) { session = null }
        }
        else -> Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                when (tab) {
                    0 -> QuizHome { topics, count -> start(topics, count) }
                    1 -> ProgressScreen(onTopic = { topic = it }, onSession = { session = it }, onQuiz = { start(it, QuizPrefs.count(ctx)) })
                    else -> QuizProfile(store)
                }
            }
            BottomNav(tab, { tab = it }, QUIZ_TABS)
        }
    }
    if (empty) {
        NoticeSheet(Icons.Rounded.Quiz, C.Lavender, "No questions there", "Those topics have no questions yet. Pick some others.", "OK", { empty = false }, onSecondary = { empty = false })
    }
}
