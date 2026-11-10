package com.cppquiz

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.random.Random

/** A question with its options shuffled for one run. */
class RunQ(val id: String, val q: Question, val options: List<String>, val correct: Int)

/** A build exercise with its tiles shuffled for one run. */
class RunB(val id: String, val b: BuildExercise, val tiles: List<String>)

fun runQuestion(id: String, rnd: Random): RunQ {
    val q = Content.question(id)
    return if (q.type == QType.TRUE_FALSE) {
        RunQ(id, q, q.options, q.answer)
    } else {
        val order = q.options.indices.shuffled(rnd)
        RunQ(id, q, order.map { q.options[it] }, order.indexOf(q.answer))
    }
}

sealed interface Step {
    val id: String
    val retry: Boolean

    data class Info(val text: String) : Step {
        override val id get() = ""
        override val retry get() = false
    }
    data class Quiz(val rq: RunQ, override val retry: Boolean = false) : Step {
        override val id get() = rq.id
    }
    data class Build(val rb: RunB, override val retry: Boolean = false) : Step {
        override val id get() = rb.id
    }
    data class PuzzleStep(val p: Puzzle, override val retry: Boolean = false) : Step {
        override val id get() = p.id
    }
}

/** Builds the step for an item id: a build exercise when Content knows it as one, else a quiz question. */
fun stepFor(id: String, rnd: Random, retry: Boolean = false): Step {
    Content.puzzle(id)?.let { return Step.PuzzleStep(it, retry) }
    val b = Content.build(id)
    return if (b != null) {
        Step.Build(RunB(id, b, (b.answer + b.extra).shuffled(rnd)), retry)
    } else {
        Step.Quiz(runQuestion(id, rnd), retry)
    }
}

@Composable
fun LessonRunner(
    steps: List<Step>,
    onQuit: () -> Unit,
    onDone: (results: List<Pair<String, Boolean>>, recovered: List<String>) -> Unit,
    allowRetry: Boolean = true,
) {
    val all = remember { mutableStateListOf<Step>().apply { addAll(steps) } }
    var idx by remember { mutableIntStateOf(0) }
    var selected by remember { mutableIntStateOf(-1) }
    var picked by remember { mutableStateOf(listOf<Int>()) }
    var submitted by remember { mutableStateOf(false) }
    var lastOk by remember { mutableStateOf(false) }
    var pcat by remember { mutableIntStateOf(-1) }
    var ptext by remember { mutableStateOf("") }
    var phint by remember { mutableStateOf(false) }
    var removed by remember { mutableStateOf(setOf<Int>()) }
    var bhint by remember { mutableStateOf(false) }
    var confirmQuit by remember { mutableStateOf(false) }
    var retriesAdded by remember { mutableStateOf(false) }
    val results = remember { mutableListOf<Pair<String, Boolean>>() }
    val recovered = remember { mutableListOf<String>() }
    val missedIds = remember { mutableListOf<String>() }

    fun record(step: Step, ok: Boolean) {
        lastOk = ok
        submitted = true
        if (step.retry) {
            if (ok) recovered += step.id
        } else {
            results += step.id to ok
            // A puzzle already shows its full explanation, so only the other items come back for a retry.
            if (!ok && step !is Step.PuzzleStep) missedIds += step.id
        }
    }

    fun next() {
        if (allowRetry && idx + 1 >= all.size && !retriesAdded && missedIds.isNotEmpty()) {
            retriesAdded = true
            val rnd = Random(System.nanoTime())
            missedIds.forEach { all += stepFor(it, rnd, retry = true) }
        }
        if (idx + 1 < all.size) {
            idx++; selected = -1; picked = emptyList(); submitted = false
            pcat = -1; ptext = ""; phint = false; removed = emptySet(); bhint = false
        } else {
            onDone(results.toList(), recovered.toList())
        }
    }

    val step = all[idx]
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        Column(Modifier.fillMaxSize()) {
            LessonTopBar(idx / all.size.toFloat(), onClose = { confirmQuit = true })
            when (step) {
                is Step.Info -> InfoStep(step.text, onContinue = ::next)
                is Step.Quiz -> QuizStep(
                    rq = step.rq, retry = step.retry, selected = selected, submitted = submitted, removed = removed,
                    onSelect = { if (!submitted) selected = it },
                    onHint = {
                        removed = step.rq.options.indices.filter { it != step.rq.correct }.shuffled().take(2).toSet()
                        if (selected in removed) selected = -1
                    },
                    onSubmit = { record(step, selected == step.rq.correct) },
                    onContinue = ::next,
                )
                is Step.PuzzleStep -> PuzzleView(
                    p = step.p, cat = pcat, text = ptext, hint = phint, submitted = submitted, ok = lastOk,
                    onCat = { if (!submitted) pcat = it },
                    onText = { if (!submitted) ptext = it },
                    onHint = { phint = true },
                    onSubmit = {
                        val code = PUZZLE_RESULTS[pcat].first
                        record(step, code == step.p.result && (step.p.result != "OK" || ptext.trim() == step.p.answer.trim()))
                    },
                    onContinue = ::next,
                )
                is Step.Build -> BuildStep(
                    rb = step.rb, retry = step.retry, picked = picked, submitted = submitted, ok = lastOk,
                    hinted = bhint, onHint = { bhint = true },
                    onPick = { if (!submitted) picked = picked + it },
                    onUndo = { if (!submitted && picked.isNotEmpty()) picked = picked.dropLast(1) },
                    onClear = { if (!submitted) picked = emptyList() },
                    onSubmit = { record(step, picked.map { step.rb.tiles[it] } == step.rb.b.answer) },
                    onContinue = ::next,
                )
            }
        }
        if (confirmQuit) QuitSheet(onCancel = { confirmQuit = false }, onQuit = onQuit)
    }
}

// ---------------------------------------------------------------- shared lesson chrome

/** Top bar of a lesson: close, progress. */
@Composable
fun LessonTopBar(fraction: Float, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(C.Bar).padding(start = 10.dp, end = 20.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Close, "Quit", tint = C.Dim,
            modifier = Modifier.size(40.dp).clickable(onClick = onClose).padding(4.dp),
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) { ProgressPill(fraction, height = 14.dp) }
    }
}

@Composable
private fun InfoStep(text: String, onContinue: () -> Unit) {
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(36.dp))
            Mascot(if (text.length > 160) 130.dp else 180.dp)
            Spacer(Modifier.height(34.dp))
            Text(md(text), color = Color.White, fontSize = 20.sp, lineHeight = 31.sp, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) { Chunky("Continue", onClick = onContinue) }
    }
}

@Composable
private fun RetryTag(retry: Boolean) {
    if (retry) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
            Icon(Icons.Rounded.Refresh, null, tint = C.Yellow, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("TRY AGAIN · you missed this one", color = C.Yellow, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
        }
    }
}

@Composable
private fun Kicker(text: String) {
    Text(text, color = C.Dim, fontSize = 14.sp)
}

@Composable
private fun HintLink(text: String, onClick: () -> Unit) {
    Row(
        Modifier.clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Lightbulb, null, tint = C.Lavender, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = C.Lavender, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

private enum class Mark { NONE, SELECTED, RIGHT, WRONG }

@Composable
private fun OptionCard(text: AnnotatedString, mono: Boolean, mark: Mark, faded: Boolean, onClick: (() -> Unit)?) {
    val border = when (mark) {
        Mark.SELECTED -> C.Cyan
        Mark.RIGHT -> C.Green
        Mark.WRONG -> C.Red
        Mark.NONE -> Color.Transparent
    }
    val click = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Box(
        Modifier.padding(vertical = 6.dp).fillMaxWidth().alpha(if (faded) 0.3f else 1f)
            .background(if (mark == Mark.SELECTED) C.Card else C.Option, RoundedCornerShape(18.dp))
            .border(3.dp, border, RoundedCornerShape(18.dp))
            .then(click)
            .padding(horizontal = 22.dp, vertical = 20.dp),
    ) {
        Text(text, color = Color.White, fontSize = if (mono) 18.sp else 19.sp, lineHeight = 26.sp, fontFamily = if (mono) F.mono else null)
    }
}

@Composable
private fun SubmitBar(enabled: Boolean, onSubmit: () -> Unit) {
    Box(Modifier.fillMaxWidth().background(C.Bar).padding(horizontal = 20.dp, vertical = 16.dp)) {
        Chunky("Submit", enabled = enabled, onClick = onSubmit)
    }
}

@Composable
private fun SpeechBubble(content: @Composable () -> Unit) {
    Box(
        Modifier.background(C.Bubble, RoundedCornerShape(16.dp))
            .border(1.5.dp, C.BubbleLine, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) { content() }
}

private val cheers = listOf("Let's keep it going.", "That's the idea.", "Exactly right.", "You've got it.", "Nicely reasoned.")

/**
 * The answer sheet: the robot with two speech bubbles, the explanation (scrolling inside the sheet when long)
 * and Continue. Its height is reported so the question above can scroll clear of it.
 */
@Composable
private fun FeedbackSheet(
    ok: Boolean, seed: String, modifier: Modifier, onHeight: (Int) -> Unit, onContinue: () -> Unit,
    body: @Composable () -> Unit,
) {
    Column(
        modifier.fillMaxWidth()
            .onSizeChanged { onHeight(it.height) }
            .background(C.Bar, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .clickable(enabled = false) {}
            .padding(horizontal = 18.dp).padding(bottom = 16.dp),
    ) {
        SheetHandle()
        Row(verticalAlignment = Alignment.Bottom) {
            Mascot(86.dp, if (ok) Mood.HAPPY else Mood.SAD)
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SpeechBubble {
                    Text(
                        if (ok) "Well done!" else "Not quite",
                        color = if (ok) C.Green else C.Red, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                    )
                }
                SpeechBubble {
                    Text(
                        if (ok) cheers[(seed.hashCode() and 0x7fffffff) % cheers.size] else "The right answer is marked in green.",
                        color = Color.White, fontSize = 16.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Column(Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState())) { body() }
        Spacer(Modifier.height(14.dp))
        Chunky("Continue", onClick = onContinue)
    }
}

/** Scrolls the question to its end once the sheet is up, so the marked answers sit just above it. */
@Composable
private fun ScrollClearOfSheet(submitted: Boolean, sheetPx: Int, scroll: ScrollState) {
    LaunchedEffect(submitted, sheetPx) {
        if (submitted && sheetPx > 0) {
            delay(60)
            scroll.animateScrollTo(scroll.maxValue)
        }
    }
}

@Composable
private fun QuizStep(
    rq: RunQ, retry: Boolean, selected: Int, submitted: Boolean, removed: Set<Int>,
    onSelect: (Int) -> Unit, onHint: () -> Unit, onSubmit: () -> Unit, onContinue: () -> Unit,
) {
    val ok = selected == rq.correct
    val scroll = rememberScrollState()
    var sheetPx by remember { mutableIntStateOf(0) }
    val sheetDp = with(LocalDensity.current) { sheetPx.toDp() }
    ScrollClearOfSheet(submitted, sheetPx, scroll)
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 20.dp)
                    .padding(top = 20.dp, bottom = if (submitted) sheetDp + 12.dp else 12.dp),
            ) {
                RetryTag(retry)
                Kicker(rq.q.type.label + " · " + rq.q.topic)
                Spacer(Modifier.height(8.dp))
                Text(md(rq.q.prompt), color = Color.White, fontSize = 21.sp, lineHeight = 30.sp)
                rq.q.code?.let { Spacer(Modifier.height(16.dp)); CodeBlock(it) }
                Spacer(Modifier.height(14.dp))
                rq.options.forEachIndexed { i, t ->
                    val mark = when {
                        submitted && i == rq.correct -> Mark.RIGHT
                        submitted && i == selected -> Mark.WRONG
                        !submitted && i == selected -> Mark.SELECTED
                        else -> Mark.NONE
                    }
                    OptionCard(
                        md(t), rq.q.type == QType.OUTPUT, mark, faded = i in removed,
                        onClick = if (!submitted && i !in removed) ({ onSelect(i) }) else null,
                    )
                }
                if (!submitted && removed.isEmpty() && rq.options.size >= 3 && rq.q.type != QType.TRUE_FALSE) {
                    HintLink("Hint: remove two wrong answers", onHint)
                }
            }
            if (!submitted) SubmitBar(selected >= 0, onSubmit)
        }
        if (submitted) {
            FeedbackSheet(ok, rq.id, Modifier.align(Alignment.BottomCenter), { sheetPx = it }, onContinue) {
                Text(md(rq.q.explanation), color = Color.White, fontSize = 16.sp, lineHeight = 24.sp)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuildStep(
    rb: RunB, retry: Boolean, picked: List<Int>, submitted: Boolean, ok: Boolean, hinted: Boolean, onHint: () -> Unit,
    onPick: (Int) -> Unit, onUndo: () -> Unit, onClear: () -> Unit,
    onSubmit: () -> Unit, onContinue: () -> Unit,
) {
    val scroll = rememberScrollState()
    var sheetPx by remember { mutableIntStateOf(0) }
    val sheetDp = with(LocalDensity.current) { sheetPx.toDp() }
    ScrollClearOfSheet(submitted, sheetPx, scroll)
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(bottom = if (submitted) sheetDp + 12.dp else 0.dp)) {
                Column(Modifier.padding(horizontal = 20.dp).padding(top = 20.dp)) {
                    RetryTag(retry)
                    Kicker("Build the code · " + rb.b.topic)
                    Spacer(Modifier.height(8.dp))
                    Text(md(rb.b.prompt), color = Color.White, fontSize = 21.sp, lineHeight = 30.sp)
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Info, null, tint = C.Dim, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Tap the snippets below", color = C.Dim, fontSize = 16.sp)
                    }
                }
                Spacer(Modifier.height(16.dp))
                // Full-width editor with a file tab, as in the reference app.
                Text(
                    "main.cpp", color = C.Dim, fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().background(C.CodeTab).padding(horizontal = 20.dp, vertical = 10.dp),
                )
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 140.dp).background(C.Code)
                        .border(2.dp, if (!submitted) Color.Transparent else if (ok) C.Green else C.Red)
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                ) {
                    if (picked.isEmpty()) {
                        Box(Modifier.width(3.dp).height(24.dp).background(C.Lavender))
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            picked.forEach { i ->
                                Text(
                                    rb.tiles[i], fontFamily = F.mono, fontSize = 17.sp, color = Color(0xFFE6E6F2),
                                    modifier = Modifier.background(C.CodeSpan, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ToolIcon(Icons.AutoMirrored.Rounded.Undo, "Undo", enabled = !submitted && picked.isNotEmpty(), onClick = onUndo)
                    ToolIcon(Icons.AutoMirrored.Outlined.Backspace, "Clear", enabled = !submitted && picked.isNotEmpty(), onClick = onClear)
                    if (!submitted && !hinted) ToolIcon(Icons.Outlined.Lightbulb, "Hint", enabled = true, onClick = onHint)
                    Spacer(Modifier.weight(1f))
                    val can = !submitted && picked.isNotEmpty()
                    Raised(
                        Modifier.size(62.dp), face = if (can) C.Purple else Color(0xFF423F79), edge = if (can) C.PurpleEdge else Color(0xFF383566),
                        shape = RoundedCornerShape(16.dp), depth = 5.dp, onClick = if (can) onSubmit else null,
                    ) {
                        Box(Modifier.fillMaxWidth().height(57.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Check, "Check", tint = if (can) Color.White else Color(0xFF8C8AB5), modifier = Modifier.size(34.dp))
                        }
                    }
                }
            }
            if (!submitted) {
                // The snippet tray; a used snippet leaves an empty slot behind.
                FlowRow(
                    Modifier.fillMaxWidth().background(C.Bar).padding(horizontal = 16.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rb.tiles.forEachIndexed { i, t ->
                        val used = i in picked
                        val hintMe = hinted && !used && t == rb.b.answer.first()
                        if (used) {
                            Text(
                                t, fontFamily = F.mono, fontSize = 18.sp, color = Color.Transparent,
                                modifier = Modifier.padding(bottom = 4.dp).background(Color(0xFF2B2E57), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                        } else {
                            Raised(
                                Modifier.border(if (hintMe) 2.dp else 0.dp, if (hintMe) C.Cyan else Color.Transparent, RoundedCornerShape(12.dp)),
                                face = C.Option, edge = C.CardEdge, shape = RoundedCornerShape(12.dp), depth = 4.dp,
                                onClick = { onPick(i) }, wrap = true,
                            ) {
                                Text(t, fontFamily = F.mono, fontSize = 18.sp, color = Color.White, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                            }
                        }
                    }
                }
            }
        }
        if (submitted) {
            FeedbackSheet(ok, rb.id, Modifier.align(Alignment.BottomCenter), { sheetPx = it }, onContinue) {
                val shown = if (ok) rb.b.explanation else "Correct code: `${rb.b.answer.joinToString(" ").replace(" ;", ";")}`\n\n${rb.b.explanation}"
                Text(md(shown), color = Color.White, fontSize = 16.sp, lineHeight = 24.sp)
            }
        }
    }
}

@Composable
private fun ToolIcon(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Icon(
        icon, label, tint = if (enabled) Color.White else C.Faint,
        modifier = Modifier.size(48.dp).clickable(enabled = enabled, onClick = onClick).padding(10.dp),
    )
}

val PUZZLE_RESULTS = listOf(
    "OK" to "It prints:",
    "CE" to "It does not compile",
    "UD" to "Undefined behavior",
    "US" to "Unspecified or implementation-defined",
)

/** Turns the few HTML bits and *italic* marks of the puzzle texts into plain text; code spans stay untouched. */
private fun cleanInline(s: String): String {
    val decoded = s.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
        .replace(Regex("<sup>(.*?)</sup>"), "^$1")
    return decoded.split('`').mapIndexed { i, seg ->
        if (i % 2 == 0) {
            seg.replace(Regex("</?[a-z]+>"), "").replace(Regex("(?<![*\\w])\\*([^*\\n]+?)\\*(?![*\\w])"), "$1")
        } else {
            seg
        }
    }.joinToString("`")
}

/** The small Markdown the puzzle explanations use: paragraphs, lists, quotes, links and fenced code. */
@Composable
fun MarkdownBlock(src: String) {
    val link = Regex("""\[([^\]]+)\]\([^)]*\)""")
    val parts = src.replace("\r\n", "\n").split("```")
    Column(Modifier.fillMaxWidth()) {
        parts.forEachIndexed { i, part ->
            if (i % 2 == 1) {
                CodeBlock(part.substringAfter('\n').trimEnd())
                Spacer(Modifier.height(10.dp))
            } else {
                part.trim().split(Regex("""\n\s*\n""")).filter { it.isNotBlank() }.forEach { para ->
                    val text = para.lines().joinToString("\n") { line ->
                        line.replace(Regex("^>\\s?"), "").replace(Regex("^\\s*[-*] "), "• ")
                    }.let { cleanInline(link.replace(it, "$1")) }
                    Text(md(text), color = Color.White, fontSize = 16.sp, lineHeight = 24.sp)
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun PuzzleView(
    p: Puzzle, cat: Int, text: String, hint: Boolean, submitted: Boolean, ok: Boolean,
    onCat: (Int) -> Unit, onText: (String) -> Unit, onHint: () -> Unit,
    onSubmit: () -> Unit, onContinue: () -> Unit,
) {
    val scroll = rememberScrollState()
    var sheetPx by remember { mutableIntStateOf(0) }
    val sheetDp = with(LocalDensity.current) { sheetPx.toDp() }
    ScrollClearOfSheet(submitted, sheetPx, scroll)
    val prints = cat == 0
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 20.dp)
                    .padding(top = 20.dp, bottom = if (submitted) sheetDp + 12.dp else 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.EmojiEvents, null, tint = C.Yellow, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("BOSS PUZZLE · DIFFICULTY ${p.difficulty}/3", color = C.Yellow, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
                }
                Spacer(Modifier.height(8.dp))
                Text("According to the C++ standard, what happens when this program runs?", color = Color.White, fontSize = 21.sp, lineHeight = 30.sp)
                Spacer(Modifier.height(16.dp))
                CodeBlock(p.code, fileName = "main.cpp")
                Spacer(Modifier.height(14.dp))
                PUZZLE_RESULTS.forEachIndexed { i, (code, label) ->
                    val mark = when {
                        submitted && code == p.result -> Mark.RIGHT
                        submitted && i == cat -> Mark.WRONG
                        !submitted && i == cat -> Mark.SELECTED
                        else -> Mark.NONE
                    }
                    OptionCard(AnnotatedString(label), false, mark, faded = false, onClick = if (!submitted) ({ onCat(i) }) else null)
                }
                if (prints && !submitted) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = text, onValueChange = onText, singleLine = true,
                        label = { Text("Type the exact output") },
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
                        textStyle = TextStyle(fontFamily = F.mono, fontSize = 18.sp, color = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            focusedBorderColor = C.Cyan, unfocusedBorderColor = C.Card,
                            focusedLabelColor = C.Cyan, unfocusedLabelColor = C.Dim, cursorColor = C.Cyan,
                            focusedContainerColor = C.Option, unfocusedContainerColor = C.Option,
                        ),
                    )
                }
                if (!submitted) {
                    if (hint) {
                        Spacer(Modifier.height(12.dp))
                        SpeechBubble { Text("Hint: " + p.hint, color = Color.White, fontSize = 15.sp, lineHeight = 22.sp) }
                    } else {
                        HintLink("Show a hint", onHint)
                    }
                }
            }
            if (!submitted) SubmitBar(cat >= 0 && (cat != 0 || text.isNotBlank()), onSubmit)
        }
        if (submitted) {
            FeedbackSheet(ok, p.id, Modifier.align(Alignment.BottomCenter), { sheetPx = it }, onContinue) {
                val answer = if (p.result == "OK") "It prints `" + (p.answer.ifEmpty { "(nothing)" }) + "`." else PUZZLE_RESULTS.first { it.first == p.result }.second + "."
                Text(md("**Answer:** $answer"), color = Color.White, fontSize = 17.sp)
                Spacer(Modifier.height(10.dp))
                MarkdownBlock(p.explanation)
                Text("Puzzle from CppQuiz.org, CC BY-SA 4.0", color = C.Dim, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun QuitSheet(onCancel: () -> Unit, onQuit: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onCancel)) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(C.Bg, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clickable(enabled = false) {}
                .padding(horizontal = 20.dp).padding(bottom = 20.dp),
        ) {
            SheetHandle()
            Text("Are you sure you want to quit?", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, lineHeight = 30.sp)
            Spacer(Modifier.height(8.dp))
            Text("You'll lose your progress from this lesson.", color = C.Dim, fontSize = 17.sp)
            Spacer(Modifier.height(22.dp))
            Chunky("Quit lesson", onClick = onQuit)
            Spacer(Modifier.height(12.dp))
            SecondaryButton("Keep learning", onClick = onCancel)
        }
    }
}

@Composable
fun LessonResult(results: List<Pair<String, Boolean>>, onContinue: () -> Unit) {
    val correct = results.count { it.second }
    val pct = if (results.isEmpty()) 0 else correct * 100 / results.size
    val deeper = Content.deeper(results.filter { !it.second }.map { it.first })
    Column(Modifier.fillMaxSize().background(C.Bg).padding(20.dp)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(if (deeper.isEmpty()) 56.dp else 16.dp))
            Mascot(if (deeper.isEmpty()) 170.dp else 120.dp, Mood.HAPPY)
            Spacer(Modifier.height(18.dp))
            Text("Lesson complete!", color = Color.White, fontFamily = F.mono, fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("You earned ${correct * 10} XP", color = C.Dim, fontSize = 17.sp)
            Spacer(Modifier.height(22.dp))
            StatRow(
                Triple(Icons.Rounded.Bolt, C.Yellow, "+${correct * 10}" to "XP"),
                Triple(Icons.Rounded.CheckCircle, C.Green, "$correct/${results.size}" to "CORRECT"),
                Triple(Icons.Rounded.TrackChanges, C.Cyan, "$pct%" to "ACCURACY"),
            )
            if (deeper.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Raised(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Rounded.MenuBook, null, tint = C.Lavender, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(10.dp))
                            Overline("Go deeper")
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Sections to read again", color = Color.White, fontFamily = F.mono, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        deeper.forEach { d ->
                            Spacer(Modifier.height(14.dp))
                            Text(d.title, color = C.Lavender, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            d.rows.forEach { r ->
                                Text(r, color = Color.White, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        Chunky("Continue", onClick = onContinue)
    }
}

@Composable
fun ChapterComplete(title: String, bonus: Int, next: String?, onContinue: () -> Unit) {
    Column(Modifier.fillMaxSize().background(C.Bg).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(132.dp).background(C.Bar, CircleShape).border(3.dp, C.Card, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.EmojiEvents, null, tint = C.Yellow, modifier = Modifier.size(84.dp))
        }
        Spacer(Modifier.height(18.dp))
        Mascot(110.dp, Mood.HAPPY)
        Spacer(Modifier.height(18.dp))
        Text("Chapter complete!", color = Color.White, fontFamily = F.mono, fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(title, color = C.Dim, fontSize = 18.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(22.dp))
        Raised(shape = RoundedCornerShape(18.dp), wrap = true) {
            Row(Modifier.padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bolt, null, tint = C.Yellow, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(8.dp))
                Text("+$bonus XP bonus", color = Color.White, fontFamily = F.mono, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (next != null) {
            Spacer(Modifier.height(16.dp))
            Text("Next up: $next", color = C.Dim, fontSize = 16.sp, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.weight(1f))
        Chunky("Continue", onClick = onContinue)
    }
}
