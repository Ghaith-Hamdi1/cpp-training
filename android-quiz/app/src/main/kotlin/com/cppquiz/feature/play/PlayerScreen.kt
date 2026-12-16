package com.cppquiz.feature.play

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.createSavedStateHandle
import com.cppquiz.app.Cue
import com.cppquiz.app.container
import com.cppquiz.app.rememberFeedback
import com.cppquiz.domain.Exercises
import com.cppquiz.domain.PlayStep
import com.cppquiz.ui.components.CodeBlock
import com.cppquiz.ui.components.EmptyState
import com.cppquiz.ui.components.ProgressRing
import com.cppquiz.ui.components.RichText
import com.cppquiz.ui.components.SectionHeader
import com.cppquiz.ui.theme.extraColors

/** Plays a lesson or a quiz, then shows how it went. */
@Composable
fun PlayerScreen(
    source: PlaySource,
    onClose: () -> Unit,
    onNextLesson: (String) -> Unit,
) {
    val container = LocalContext.current.container
    val vm: PlayViewModel = viewModel(key = source.toString()) { PlayViewModel(container, createSavedStateHandle(), source) }
    val state by vm.state.collectAsStateWithLifecycle()
    var confirmQuit by rememberSaveable { mutableStateOf(false) }
    val inProgress = state.summary == null && !state.loading && !state.empty && state.index > 0
    BackHandler(enabled = state.summary == null) { if (inProgress) confirmQuit = true else onClose() }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            state.empty -> {
                PlayerTopBar(state.title, 0f, null, onClose)
                EmptyState(
                    Icons.Rounded.TaskAlt, "Nothing to review",
                    "Every question you missed has been answered right since. Take a quiz to find new ones.",
                    Modifier.padding(top = 48.dp),
                ) { Button(onClose) { Text("Back") } }
            }
            state.summary != null -> SummaryView(state.summary!!, vm.mode, state.title, onClose, onNextLesson)
            else -> {
                val progress by animateFloatAsState(state.progress, tween(400), label = "progress")
                PlayerTopBar(state.title, progress, "${state.index + 1} of ${state.steps.size}") {
                    if (inProgress) confirmQuit = true else onClose()
                }
                val step = state.step ?: return@Column
                AnimatedContent(
                    targetState = step, contentKey = { it.key }, label = "step",
                    transitionSpec = { (slideInHorizontally(tween(260)) { it / 4 } + fadeIn(tween(200))) togetherWith fadeOut(tween(120)) },
                    modifier = Modifier.fillMaxSize(),
                ) { s ->
                    when (s) {
                        is PlayStep.Explain -> ExplainView(s.text, s.code) { vm.next() }
                        is PlayStep.Walk -> TraceView(s.trace, s.key) { vm.next() }
                        is PlayStep.Do -> ExerciseView(s.exercise, s.retry, vm.mode, { vm.attempt(s, it) }) { ok -> vm.next(ok) }
                    }
                }
            }
        }
    }
    if (confirmQuit) {
        AlertDialog(
            onDismissRequest = { confirmQuit = false },
            title = { Text(if (vm.mode == PlayMode.LESSON) "Leave the lesson?" else "Stop the quiz?") },
            text = { Text("Your answers in this session will not be saved.") },
            confirmButton = { TextButton({ confirmQuit = false; onClose() }) { Text("Leave") } },
            dismissButton = { TextButton({ confirmQuit = false }) { Text("Keep going") } },
        )
    }
}

@Composable
private fun PlayerTopBar(title: String, progress: Float, counter: String?, onClose: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.Rounded.Close, "Close") }
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (counter != null) Text(counter, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 16.dp))
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) },
            strokeCap = StrokeCap.Round, drawStopIndicator = {},
        )
        Spacer(Modifier.size(4.dp))
    }
}

@Composable
private fun SummaryView(s: Summary, mode: PlayMode, title: String, onClose: () -> Unit, onNextLesson: (String) -> Unit) {
    val container = LocalContext.current.container
    val fb = rememberFeedback()
    androidx.compose.runtime.LaunchedEffect(Unit) { fb.cue(Cue.COMPLETE) }
    val catalog by container.content.catalog.collectAsStateWithLifecycle()
    val pct = if (s.total == 0) 0 else (100f * s.right / s.total).toInt()
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                Modifier.widthIn(max = ReadableWidth).fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.size(12.dp))
                ProgressRing(
                    if (s.total == 0) 1f else s.right / s.total.toFloat(), size = 120.dp, stroke = 10.dp,
                    color = if (pct >= 70) extraColors.success else MaterialTheme.colorScheme.primary,
                    label = if (s.total == 0) null else "$pct%", labelStyle = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { contentDescription = "${s.right} of ${s.total} right" },
                )
                Text(
                    if (mode == PlayMode.LESSON) "Lesson complete" else "Quiz complete",
                    style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() },
                )
                Text(
                    if (s.total == 0) title else "${s.right} of ${s.total} right on the first try ($pct%)",
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
                if (s.readMore.isNotEmpty()) {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Read more", style = MaterialTheme.typography.titleSmall)
                            s.readMore.forEach { r ->
                                Text(r.title, style = MaterialTheme.typography.bodyMedium)
                                r.refs.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
                if (s.wrong.isNotEmpty()) {
                    SectionHeader("To look at again")
                    val c = catalog
                    s.wrong.forEach { a ->
                        val v = c?.let { Exercises.review(a, it) } ?: return@forEach
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(v.kind, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                RichText(v.prompt, style = MaterialTheme.typography.bodyLarge)
                                v.code?.let { CodeBlock(it) }
                                RichText("**You:** " + a.given.ifEmpty { "(nothing)" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                                RichText("**Answer:** " + v.right, style = MaterialTheme.typography.bodyMedium)
                                HorizontalDivider()
                                if (v.markdown) com.cppquiz.ui.components.MarkdownText(v.explanation) else RichText(v.explanation, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
        Surface(tonalElevation = 3.dp) {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.Center) {
                Row(Modifier.widthIn(max = ReadableWidth).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (s.nextLessonId != null) {
                        OutlinedButton(onClose, Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Done") }
                        Button({ onNextLesson(s.nextLessonId) }, Modifier.weight(1.4f).heightIn(min = 52.dp)) { Text("Next lesson") }
                    } else {
                        Button(onClose, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Done") }
                    }
                }
            }
        }
    }
}
