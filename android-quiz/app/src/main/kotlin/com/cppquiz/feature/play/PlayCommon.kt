package com.cppquiz.feature.play

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cppquiz.ui.components.RichText
import com.cppquiz.ui.theme.extraColors

/** How exercises behave: a lesson allows a second try and hints; a quiz takes one try and offers "Don't know". */
enum class PlayMode { LESSON, QUIZ }

/** What the learner did with an exercise. [ok] is for the first try; [given] is what the log records. */
@Immutable
data class Attempt(val given: String, val ok: Boolean)

/** The result line after checking: right, wrong with another try, or the answer shown. */
enum class Verdict { RIGHT, TRY_AGAIN, WRONG, SHOWN }

/** Content width on large screens: lines of text stay readable. */
val ReadableWidth = 720.dp

/**
 * The frame of every exercise: a scrolling body, then either the action bar or the feedback panel.
 */
@Composable
fun ExerciseFrame(
    verdict: Verdict?,
    feedback: @Composable ColumnScope.() -> Unit,
    actions: @Composable () -> Unit,
    onContinue: () -> Unit,
    onTryAgain: () -> Unit = {},
    onShowAnswer: () -> Unit = {},
    body: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = ReadableWidth).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                body()
            }
        }
        if (verdict == null) {
            Surface(tonalElevation = 3.dp) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.Center) {
                    Row(Modifier.widthIn(max = ReadableWidth).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { actions() }
                }
            }
        } else {
            FeedbackPanel(verdict, onContinue, onTryAgain, onShowAnswer, feedback)
        }
    }
}

@Composable
private fun FeedbackPanel(
    verdict: Verdict,
    onContinue: () -> Unit,
    onTryAgain: () -> Unit,
    onShowAnswer: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val ex = extraColors
    val (title, color, icon) = when (verdict) {
        Verdict.RIGHT -> Triple("Correct", ex.success, Icons.Rounded.CheckCircle)
        Verdict.TRY_AGAIN -> Triple("Not quite", cs.error, Icons.Rounded.Refresh)
        Verdict.WRONG -> Triple("Wrong", cs.error, Icons.Rounded.Cancel)
        Verdict.SHOWN -> Triple("The answer", cs.primary, Icons.Rounded.Info)
    }
    Surface(color = cs.surfaceContainer, tonalElevation = 3.dp) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalDivider(color = color, thickness = 3.dp)
            Column(Modifier.widthIn(max = ReadableWidth).fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite; heading() },
                ) {
                    Icon(icon, null, tint = color, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.size(10.dp))
                    Text(title, style = MaterialTheme.typography.titleLarge, color = color)
                }
                AnimatedVisibility(verdict != Verdict.TRY_AGAIN, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 260.dp).padding(top = 10.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) { content() }
                }
                if (verdict == Verdict.TRY_AGAIN) {
                    Text("Look at the code again: one detail decides it.", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                }
                Spacer(Modifier.size(14.dp))
                if (verdict == Verdict.TRY_AGAIN) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onShowAnswer, Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Show answer") }
                        Button(onTryAgain, Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Try again") }
                    }
                } else {
                    Button(onContinue, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Continue") }
                }
            }
        }
    }
}

/** The question above an exercise, with a small kind label ("Guess the output") and a retry marker. */
@Composable
fun Prompt(text: String, kind: String?, retry: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (retry) {
            Text("One more try", style = MaterialTheme.typography.labelLarge, color = extraColors.warning)
        }
        if (kind != null) {
            Text(kind, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        RichText(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    }
}

/** The Check button, with "Don't know" beside it in a quiz. */
@Composable
fun CheckActions(enabled: Boolean, mode: PlayMode, onCheck: () -> Unit, onDontKnow: () -> Unit) {
    if (mode == PlayMode.QUIZ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onDontKnow, Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Don't know") }
            Button(onCheck, Modifier.weight(1.4f).heightIn(min = 52.dp), enabled = enabled) { Text("Check") }
        }
    } else {
        Button(onCheck, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = enabled) { Text("Check") }
    }
}

/** The explanation in the feedback panel, with the right answer first when it was missed. */
@Composable
fun Explanation(text: String, rightAnswer: String? = null) {
    if (rightAnswer != null) {
        RichText("**Answer:** $rightAnswer", style = MaterialTheme.typography.bodyLarge)
    }
    RichText(text, style = MaterialTheme.typography.bodyMedium)
}
