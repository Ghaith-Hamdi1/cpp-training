package com.cppquiz.feature.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.cppquiz.app.Cue
import com.cppquiz.app.rememberFeedback
import com.cppquiz.domain.DONT_KNOW
import com.cppquiz.domain.Exercise
import com.cppquiz.domain.Exercises
import com.cppquiz.domain.PuzzleResult
import com.cppquiz.domain.QuestionKind
import com.cppquiz.ui.components.CodeBlock
import com.cppquiz.ui.components.MarkdownText
import com.cppquiz.ui.components.OptionCard
import com.cppquiz.ui.components.OptionState
import com.cppquiz.ui.components.RichText
import com.cppquiz.ui.theme.CodeStyle

/**
 * Shows one exercise. [onFirstAttempt] fires once, with what was answered first (the log records only that);
 * [onDone] fires on Continue with whether that first answer was right.
 */
@Composable
fun ExerciseView(
    exercise: Exercise,
    retry: Boolean,
    mode: PlayMode,
    onFirstAttempt: (Attempt) -> Unit,
    onDone: (Boolean) -> Unit,
) {
    when (exercise) {
        is Exercise.Choice -> ChoiceView(exercise, retry, mode, onFirstAttempt, onDone)
        is Exercise.Build -> BuildView(exercise, retry, mode, onFirstAttempt, onDone)
        is Exercise.Fix -> FixView(exercise, retry, mode, onFirstAttempt, onDone)
        is Exercise.PuzzleQ -> PuzzleView(exercise, mode, onFirstAttempt, onDone)
    }
}

/** The first attempt is reported once; whether it was right is kept across rotation and process death. */
private class Tracker(private val reportedState: androidx.compose.runtime.MutableState<Boolean>, private val okState: androidx.compose.runtime.MutableState<Boolean>, val onFirstAttempt: (Attempt) -> Unit) {
    val firstOk: Boolean get() = okState.value
    fun first(a: Attempt) {
        if (reportedState.value) return
        reportedState.value = true
        okState.value = a.ok
        onFirstAttempt(a)
    }
}

@Composable
private fun rememberTracker(key: String, onFirstAttempt: (Attempt) -> Unit): Tracker {
    val reported = rememberSaveable(key) { mutableStateOf(false) }
    val ok = rememberSaveable(key) { mutableStateOf(false) }
    return remember(key) { Tracker(reported, ok, onFirstAttempt) }
}

// ---------------------------------------------------------------- multiple choice

@Composable
private fun ChoiceView(ex: Exercise.Choice, retry: Boolean, mode: PlayMode, onFirstAttempt: (Attempt) -> Unit, onDone: (Boolean) -> Unit) {
    val fb = rememberFeedback()
    val tracker = rememberTracker(ex.id + retry, onFirstAttempt)
    var selected by rememberSaveable(ex.id, retry) { mutableIntStateOf(-1) }
    var out by rememberSaveable(ex.id, retry) { mutableStateOf(listOf<Int>()) }
    var verdict by rememberSaveable(ex.id, retry) { mutableStateOf<Verdict?>(null) }
    val q = ex.question
    val mono = q.kind == QuestionKind.OUTPUT

    fun check() {
        val ok = selected == ex.correct
        tracker.first(Attempt(ex.options[selected], ok))
        fb.cue(if (ok) Cue.CORRECT else Cue.WRONG)
        verdict = when {
            ok -> Verdict.RIGHT
            mode == PlayMode.QUIZ -> Verdict.WRONG
            ex.options.indices.count { it != selected && it !in out } <= 1 -> Verdict.WRONG
            else -> Verdict.TRY_AGAIN
        }
    }

    ExerciseFrame(
        verdict = verdict,
        feedback = { Explanation(q.explanation, if (verdict == Verdict.RIGHT) null else ex.options[ex.correct]) },
        actions = {
            CheckActions(selected >= 0, mode, ::check) {
                tracker.first(Attempt(DONT_KNOW, false)); selected = -1; verdict = Verdict.SHOWN
            }
        },
        onContinue = { onDone(tracker.firstOk) },
        onTryAgain = { out = out + selected; selected = -1; verdict = null },
        onShowAnswer = { out = out + selected; verdict = Verdict.SHOWN },
    ) {
        Prompt(q.prompt, q.kind.label, retry)
        q.code?.let { CodeBlock(it, fileName = "main.cpp") }
        val done = verdict != null && verdict != Verdict.TRY_AGAIN
        ex.options.forEachIndexed { i, text ->
            val state = when {
                done && i == ex.correct -> OptionState.CORRECT
                (done || verdict == Verdict.TRY_AGAIN) && i == selected -> OptionState.WRONG
                i in out -> OptionState.DIMMED
                i == selected -> OptionState.SELECTED
                else -> OptionState.IDLE
            }
            OptionCard(
                text, state, enabled = verdict == null && i !in out, mono = mono,
                onClick = { selected = i; fb.cue(Cue.TAP) },
            )
        }
    }
}

// ---------------------------------------------------------------- tap the snippets in order

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuildView(ex: Exercise.Build, retry: Boolean, mode: PlayMode, onFirstAttempt: (Attempt) -> Unit, onDone: (Boolean) -> Unit) {
    val fb = rememberFeedback()
    val tracker = rememberTracker(ex.id + retry, onFirstAttempt)
    var picked by rememberSaveable(ex.id, retry) { mutableStateOf(listOf<Int>()) }
    var verdict by rememberSaveable(ex.id, retry) { mutableStateOf<Verdict?>(null) }
    var hint by rememberSaveable(ex.id, retry) { mutableStateOf(false) }
    val b = ex.exercise
    val n = b.answer.size

    fun check() {
        val given = picked.map { ex.tiles[it] }
        val ok = given == b.answer
        tracker.first(Attempt(given.joinToString(" "), ok))
        fb.cue(if (ok) Cue.CORRECT else Cue.WRONG)
        verdict = if (ok) Verdict.RIGHT else if (mode == PlayMode.QUIZ) Verdict.WRONG else Verdict.TRY_AGAIN
    }

    ExerciseFrame(
        verdict = verdict,
        feedback = { Explanation(b.explanation, if (verdict == Verdict.RIGHT) null else "`" + b.answerText + "`") },
        actions = {
            CheckActions(picked.isNotEmpty(), mode, ::check) {
                tracker.first(Attempt(DONT_KNOW, false)); verdict = Verdict.SHOWN
            }
        },
        onContinue = { onDone(tracker.firstOk) },
        onTryAgain = { picked = emptyList(); verdict = null },
        onShowAnswer = { verdict = Verdict.SHOWN },
    ) {
        Prompt(b.prompt, "Build the code", retry)
        // the line being built
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
            modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp).semantics {
                contentDescription = if (picked.isEmpty()) "Your code: empty" else "Your code: " + picked.joinToString(" ") { ex.tiles[it] }
            },
        ) {
            FlowRow(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (picked.isEmpty()) {
                    Text("Tap the pieces below in order", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                picked.forEachIndexed { pos, i ->
                    InputChip(
                        selected = false, enabled = verdict == null,
                        onClick = { picked = picked.take(pos) + picked.drop(pos + 1) },
                        label = { Text(ex.tiles[i], style = CodeStyle) },
                        modifier = Modifier.semantics { contentDescription = "${ex.tiles[i]}, placed ${pos + 1} of $n, tap to take back" },
                    )
                }
            }
        }
        if (verdict == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { picked = emptyList() }, enabled = picked.isNotEmpty()) {
                    Icon(Icons.Rounded.RestartAlt, null); Text("  Reset")
                }
                TextButton(onClick = { picked = picked.dropLast(1) }, enabled = picked.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Rounded.Backspace, null); Text("  Undo")
                }
                if (mode == PlayMode.LESSON && !hint) {
                    TextButton(onClick = { hint = true }) { Icon(Icons.Rounded.Lightbulb, null); Text("  Hint") }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ex.tiles.forEachIndexed { i, t ->
                    if (i !in picked) {
                        val next = hint && picked.size < n && t == b.answer[picked.size]
                        FilledTonalButton(
                            onClick = { picked = picked + i; fb.cue(Cue.TAP) },
                            modifier = Modifier.heightIn(min = 48.dp).semantics { if (next) contentDescription = "$t, the next piece" },
                        ) { Text(t, style = CodeStyle, color = if (next) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSecondaryContainer) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- fix the line

/** Symbols that are slow to reach on a phone keyboard. */
private val SYMBOLS = listOf(";", "{", "}", "(", ")", "<", ">", "&", "*", "::", "=", "\"", "[", "]", ",", ".", "->", "~", "!", "+", "-", "_", "'", ":")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FixView(ex: Exercise.Fix, retry: Boolean, mode: PlayMode, onFirstAttempt: (Attempt) -> Unit, onDone: (Boolean) -> Unit) {
    val fb = rememberFeedback()
    val tracker = rememberTracker(ex.id + retry, onFirstAttempt)
    val f = ex.exercise
    val lines = remember(f) { f.code.lines() }
    val start = remember(f) { lines.getOrElse(f.line) { "" }.trim() }
    var text by rememberSaveable(ex.id, retry) { mutableStateOf(start) }
    var value by remember(ex.id, retry) { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    var verdict by rememberSaveable(ex.id, retry) { mutableStateOf<Verdict?>(null) }
    var hint by rememberSaveable(ex.id, retry) { mutableStateOf(false) }

    fun check() {
        val ok = Exercises.fixAccepted(f, value.text)
        tracker.first(Attempt(value.text.trim(), ok))
        fb.cue(if (ok) Cue.CORRECT else Cue.WRONG)
        verdict = if (ok) Verdict.RIGHT else if (mode == PlayMode.QUIZ) Verdict.WRONG else Verdict.TRY_AGAIN
    }

    fun insert(sym: String) {
        val t = value.text
        val a = value.selection.min
        val b = value.selection.max
        value = TextFieldValue(t.substring(0, a) + sym + t.substring(b), TextRange(a + sym.length))
        text = value.text
    }

    ExerciseFrame(
        verdict = verdict,
        feedback = { Explanation(f.explanation, if (verdict == Verdict.RIGHT) null else "`" + f.accept.first() + "`") },
        actions = {
            CheckActions(value.text.isNotBlank(), mode, ::check) {
                tracker.first(Attempt(DONT_KNOW, false)); verdict = Verdict.SHOWN
            }
        },
        onContinue = { onDone(tracker.firstOk) },
        onTryAgain = { verdict = null },
        onShowAnswer = { verdict = Verdict.SHOWN },
    ) {
        Prompt(f.prompt, "Fix the code", retry)
        CodeBlock(f.code, fileName = "main.cpp", highlightLine = f.line + 1)
        OutlinedTextField(
            value = value,
            onValueChange = { value = it; text = it.text },
            enabled = verdict == null,
            label = { Text("Line ${f.line + 1}, fixed") },
            textStyle = CodeStyle.copy(color = MaterialTheme.colorScheme.onSurface),
            singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Ascii),
            modifier = Modifier.fillMaxWidth(),
        )
        if (verdict == null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SYMBOLS.forEach { s ->
                    AssistChip(onClick = { insert(s) }, label = { Text(s, style = CodeStyle) }, modifier = Modifier.semantics { contentDescription = "Insert $s" })
                }
            }
            if (mode == PlayMode.LESSON && f.hint != null) {
                if (hint) RichText("Hint: " + f.hint, style = MaterialTheme.typography.bodyMedium)
                else TextButton(onClick = { hint = true }) { Icon(Icons.Rounded.Lightbulb, null); Text("  Show a hint") }
            }
        }
    }
}

// ---------------------------------------------------------------- CppQuiz puzzles

@Composable
private fun PuzzleView(ex: Exercise.PuzzleQ, mode: PlayMode, onFirstAttempt: (Attempt) -> Unit, onDone: (Boolean) -> Unit) {
    val fb = rememberFeedback()
    val tracker = rememberTracker(ex.id, onFirstAttempt)
    val p = ex.puzzle
    var choice by rememberSaveable(ex.id) { mutableIntStateOf(-1) }
    var typed by rememberSaveable(ex.id) { mutableStateOf("") }
    var verdict by rememberSaveable(ex.id) { mutableStateOf<Verdict?>(null) }
    var hint by rememberSaveable(ex.id) { mutableStateOf(false) }
    val results = PuzzleResult.entries

    fun check() {
        val r = results[choice]
        val ok = Exercises.puzzleCorrect(p, r, typed)
        tracker.first(Attempt(if (r == PuzzleResult.PRINTS) "It prints: " + typed.trim() else r.label, ok && !hint))
        fb.cue(if (ok) Cue.CORRECT else Cue.WRONG)
        verdict = if (ok) Verdict.RIGHT else Verdict.WRONG
    }

    ExerciseFrame(
        verdict = verdict,
        feedback = {
            RichText("**Answer:** " + if (p.result == PuzzleResult.PRINTS) "it prints `" + p.answer.ifEmpty { "(nothing)" } + "`." else p.result.label + ".")
            MarkdownText(p.explanation)
            Text("Puzzle from CppQuiz.org, CC BY-SA 4.0", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        actions = {
            CheckActions(choice >= 0 && (results[choice] != PuzzleResult.PRINTS || typed.isNotBlank()), mode, ::check) {
                tracker.first(Attempt(DONT_KNOW, false)); verdict = Verdict.SHOWN
            }
        },
        onContinue = { onDone(tracker.firstOk) },
    ) {
        Prompt("According to the C++ standard, what happens when this program runs?", "CppQuiz puzzle · difficulty ${p.difficulty} of 3", false)
        CodeBlock(p.code, fileName = "main.cpp")
        val done = verdict != null
        results.forEachIndexed { i, r ->
            val state = when {
                done && r == p.result -> OptionState.CORRECT
                done && i == choice -> OptionState.WRONG
                i == choice -> OptionState.SELECTED
                else -> OptionState.IDLE
            }
            OptionCard(r.label, state, enabled = !done, onClick = { choice = i; fb.cue(Cue.TAP) })
        }
        if (choice >= 0 && results[choice] == PuzzleResult.PRINTS && !done) {
            OutlinedTextField(
                typed, { typed = it }, singleLine = true, label = { Text("The exact output") },
                textStyle = CodeStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!done && mode == PlayMode.LESSON) {
            if (hint) RichText("Hint: " + p.hint, style = MaterialTheme.typography.bodyMedium)
            else TextButton(onClick = { hint = true }) { Icon(Icons.Rounded.Lightbulb, null); Text("  Show a hint") }
        }
    }
}
