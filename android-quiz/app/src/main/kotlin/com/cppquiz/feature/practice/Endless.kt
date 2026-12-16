package com.cppquiz.feature.practice

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cppquiz.app.AppContainer
import com.cppquiz.app.container
import com.cppquiz.domain.Answer
import com.cppquiz.domain.Exercise
import com.cppquiz.domain.Exercises
import com.cppquiz.domain.Generator
import com.cppquiz.domain.QuizSession
import com.cppquiz.feature.play.Attempt
import com.cppquiz.feature.play.ExerciseView
import com.cppquiz.feature.play.PlayMode
import com.cppquiz.ui.components.EmptyState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

const val LIVES = 3

@Immutable
data class EndlessState(
    val loading: Boolean = true,
    val exercise: Exercise.Choice? = null,
    val count: Int = 0,
    val lives: Int = LIVES,
    val score: Int = 0,
    val streak: Int = 0,
    val best: Int = 0,
    val over: Boolean = false,
    val record: Boolean = false,
    val noFamilies: Boolean = false,
)

/** Generated questions until three mistakes. Right answers in a row multiply the points, up to three times. */
class EndlessViewModel(private val c: AppContainer, private val scope: String) : ViewModel() {
    private val _state = MutableStateFlow(EndlessState())
    val state: StateFlow<EndlessState> = _state.asStateFlow()
    private lateinit var gen: Generator
    private val answers = ArrayList<Answer>()
    private val sessionId = System.currentTimeMillis()
    private var shownAt = sessionId

    init {
        viewModelScope.launch {
            c.awaitReady()
            val catalog = c.catalog()
            val fams = catalog.families.filter { scope == "all" || it.course == scope }
            if (fams.isEmpty()) { _state.value = EndlessState(loading = false, noFamilies = true); return@launch }
            gen = Generator(fams, c.endless, Random(System.nanoTime()))
            val best = c.endless.best(scope).first()
            _state.value = EndlessState(loading = false, exercise = Exercises.generated(gen.next()), best = best)
            shownAt = System.currentTimeMillis()
        }
    }

    fun attempt(a: Attempt) {
        val ex = _state.value.exercise ?: return
        val v = ex.generated ?: return
        val now = System.currentTimeMillis()
        answers += Answer(now, sessionId, ex.id, v.family.section, null, a.ok, a.given, now - shownAt, ex.question.code, ex.options[ex.correct], ex.options)
        // the switch that changed since the last question is what a mistake (or a right answer) is about
        v.changed?.let { c.endless.addMistake(v.family.id, it, if (a.ok) -1 else 1) }
        _state.update { s ->
            if (a.ok) {
                val gained = (10 * (1.0 + minOf(s.streak, 4) * 0.5)).toInt()
                s.copy(score = s.score + gained, streak = s.streak + 1, count = s.count + 1)
            } else {
                s.copy(lives = s.lives - 1, streak = 0, count = s.count + 1)
            }
        }
    }

    fun next() {
        val s = _state.value
        if (s.lives <= 0) {
            finish()
            return
        }
        _state.update { it.copy(exercise = Exercises.generated(gen.next())) }
        shownAt = System.currentTimeMillis()
    }

    /** Ends the run: saves the answers and the best score. */
    fun finish() {
        val s = _state.value
        if (s.over) return
        _state.update { it.copy(over = true, record = s.score > s.best, best = maxOf(s.best, s.score)) }
        val list = answers.toList()
        c.scope.launch {
            c.endless.setBest(scope, s.score)
            if (list.isNotEmpty()) {
                c.record(list, QuizSession(sessionId, System.currentTimeMillis(), list.size, list.count { it.ok }, list.map { it.section }.distinct()))
            }
        }
    }
}

@Composable
fun EndlessScreen(scope: String, onClose: () -> Unit) {
    val container = LocalContext.current.container
    val vm: EndlessViewModel = viewModel(key = "endless-$scope") { EndlessViewModel(container, scope) }
    val s by vm.state.collectAsStateWithLifecycle()
    BackHandler { if (!s.over && s.count > 0) vm.finish() else onClose() }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ if (!s.over && s.count > 0) vm.finish() else onClose() }) { Icon(Icons.Rounded.Close, "End the run") }
            Text("Endless", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "${s.lives} lives left" }) {
                repeat(LIVES) { i ->
                    Icon(
                        if (i < s.lives) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null,
                        tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp),
                    )
                }
            }
            Text(
                "${s.score}", style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp).semantics { contentDescription = "Score ${s.score}" },
            )
        }
        when {
            s.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            s.noFamilies -> EmptyState(Icons.Rounded.AllInclusive, "No generated questions here", "This course has no question families yet.")
            s.over -> GameOver(s, onClose)
            else -> {
                val ex = s.exercise ?: return@Column
                AnimatedContent(ex, contentKey = { it.id + s.count }, label = "endless", transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }) { e ->
                    ExerciseView(e, false, PlayMode.QUIZ, vm::attempt) { vm.next() }
                }
            }
        }
    }
}

@Composable
private fun GameOver(s: EndlessState, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (s.record) "New best!" else "Run over", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        Text("${s.score} points", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
        Text(
            "${s.count} questions answered. Best: ${s.best}.\nYour answers are in Progress with the rest.",
            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClose, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Done") }
    }
}
