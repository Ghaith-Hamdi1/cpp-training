package com.cppquiz

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.RestartAlt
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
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

    data class Info(val text: String, val code: String? = null) : Step {
        override val id get() = ""
        override val retry get() = false
    }
    data class Quiz(val rq: RunQ, override val retry: Boolean = false) : Step {
        override val id get() = rq.id
    }
    data class Build(val rb: RunB, override val retry: Boolean = false) : Step {
        override val id get() = rb.id
    }
    data class Walk(val trace: Trace) : Step {
        override val id get() = ""
        override val retry get() = false
    }
    data class Fix(val id0: String, val f: FixExercise, override val retry: Boolean = false) : Step {
        override val id get() = id0
    }
    data class PuzzleStep(val p: Puzzle, override val retry: Boolean = false) : Step {
        override val id get() = p.id
    }
}

/** Builds the step for an item id: a puzzle, a build exercise, or a quiz question. */
fun stepFor(id: String, rnd: Random, retry: Boolean = false): Step {
    Content.puzzle(id)?.let { return Step.PuzzleStep(it, retry) }
    Content.fix(id)?.let { return Step.Fix(id, it, retry) }
    val b = Content.build(id)
    return if (b != null) {
        Step.Build(RunB(id, b, (b.answer + b.extra).shuffled(rnd)), retry)
    } else {
        Step.Quiz(runQuestion(id, rnd), retry)
    }
}

/**
 * Set during a quiz session: each question gets one try (a wrong answer shows the right one at once, and hints are off),
 * and every answer is reported with what was given and whether it was right.
 */
class QuizSink(val report: (id: String, given: String, ok: Boolean) -> Unit, val shown: (id: String) -> Unit)
val LocalQuiz = androidx.compose.runtime.staticCompositionLocalOf<QuizSink?> { null }

/** Where an exercise is: being answered, showing the "Almost there" sheet, or finished. */
internal enum class Phase { ANSWER, WRONG, DONE }

/**
 * Runs a lesson. Each exercise follows the reference flow: Submit, then either the praise sheet with the
 * explanation, or "Almost there!" with Try again and Skip. Only a right first answer counts as correct.
 */
@Composable
fun LessonRunner(
    steps: List<Step>,
    onQuit: () -> Unit,
    onDone: (results: List<Pair<String, Boolean>>, recovered: List<String>) -> Unit,
    allowRetry: Boolean = true,
    /** Hearts left, or null when this run does not use hearts. */
    hearts: Int? = null,
    onMiss: () -> Unit = {},
    outOfHearts: (@Composable (onQuit: () -> Unit) -> Unit)? = null,
) {
    val fx = LocalFx.current
    val heartsNow by rememberUpdatedState(hearts)
    var noHearts by remember { mutableStateOf(false) }
    val all = remember { mutableStateListOf<Step>().apply { addAll(steps) } }
    var idx by remember { mutableIntStateOf(0) }
    var confirmQuit by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf(false) }
    var retriesAdded by remember { mutableStateOf(false) }
    val results = remember { mutableListOf<Pair<String, Boolean>>() }
    val recovered = remember { mutableListOf<String>() }
    val missedIds = remember { mutableListOf<String>() }

    fun finishStep(step: Step, firstTryOk: Boolean) {
        if (step.retry) {
            if (firstTryOk) recovered += step.id
        } else {
            results += step.id to firstTryOk
            if (!firstTryOk && step !is Step.PuzzleStep) missedIds += step.id
            if (!firstTryOk && heartsNow != null) onMiss()
        }
    }

    fun next() {
        // with no hearts left the lesson cannot go on to the next exercise
        if (heartsNow == 0 && idx + 1 < all.size) { noHearts = true; return }
        if (allowRetry && idx + 1 >= all.size && !retriesAdded && missedIds.isNotEmpty()) {
            retriesAdded = true
            val rnd = Random(System.nanoTime())
            missedIds.forEach { all += stepFor(it, rnd, retry = true) }
        }
        if (idx + 1 < all.size) idx++ else onDone(results.toList(), recovered.toList())
    }

    val progress by animateFloatAsState(idx / all.size.toFloat(), tween(450, easing = FastOutSlowInEasing), label = "progress")
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        Column(Modifier.fillMaxSize()) {
            LessonTopBar(progress, onClose = { confirmQuit = true }, onFlag = { report = true }, hearts = hearts)
            AnimatedContent(
                targetState = idx,
                transitionSpec = {
                    (slideInHorizontally(tween(320)) { it } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(320)) { -it / 3 } + fadeOut(tween(200)))
                },
                label = "step",
            ) { i ->
                val step = all[i]
                val quizSink = LocalQuiz.current
                LaunchedEffect(i) { quizSink?.shown(step.id) }
                when (step) {
                    is Step.Info -> InfoStep(step.text, step.code, onContinue = ::next)
                    is Step.Walk -> TraceStep(step.trace, onContinue = ::next)
                    is Step.Quiz -> QuizStep(step.rq, step.retry, fx, { finishStep(step, it) }, ::next)
                    is Step.Build -> BuildStep(step.rb, step.retry, fx, { finishStep(step, it) }, ::next)
                    is Step.PuzzleStep -> PuzzleView(step.p, fx, { finishStep(step, it) }, ::next)
                    is Step.Fix -> FixStep(step.id, step.f, step.retry, fx, { finishStep(step, it) }, ::next)
                }
            }
        }
        if (confirmQuit) QuitSheet(onCancel = { confirmQuit = false }, onQuit = onQuit)
        if (report) ReportSheet(all[idx].id, onClose = { report = false })
        if (noHearts && outOfHearts != null) outOfHearts(onQuit)
    }
}

// ---------------------------------------------------------------- lesson chrome

/** Top bar of a lesson: close, progress and the report flag. */
@Composable
fun LessonTopBar(fraction: Float, onClose: () -> Unit, onFlag: (() -> Unit)? = null, hearts: Int? = null) {
    Row(
        Modifier.fillMaxWidth().background(C.Bar).padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Close, "Quit", tint = C.Dim, modifier = Modifier.size(44.dp).clickable(onClick = onClose).padding(8.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) { ProgressPill(fraction, height = 8.dp) }
        Spacer(Modifier.width(8.dp))
        if (hearts != null) {
            val beat = remember { Animatable(1f) }
            LaunchedEffect(hearts) { beat.snapTo(1.35f); beat.animateTo(1f, spring(0.35f, 400f)) }
            Icon(
                Icons.Rounded.Favorite, "Hearts", tint = if (hearts > 0) C.RedStrong else C.Faint,
                modifier = Modifier.size(24.dp).graphicsLayer { scaleX = beat.value; scaleY = beat.value },
            )
            Spacer(Modifier.width(4.dp))
            Text("$hearts", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(4.dp))
        }
        if (onFlag != null) {
            Icon(Icons.Outlined.Flag, "Report", tint = C.Dim, modifier = Modifier.size(44.dp).clickable(onClick = onFlag).padding(9.dp))
        } else {
            Spacer(Modifier.width(44.dp))
        }
    }
}

/** The prompt band above the code and answers. */
@Composable
internal fun PromptBand(text: String, kicker: String?, retry: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 18.dp, bottom = 16.dp)) {
        if (retry) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                Icon(Icons.Rounded.Refresh, null, tint = C.Yellow, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("ONE MORE TRY", color = C.Yellow, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
            }
        }
        if (kicker != null) {
            Text(kicker, color = C.Dim, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
        }
        RichText(text, 17.sp, 25.sp, prompt = true)
    }
}

/** Full-width code area under a file tab, as in the reference app. */
@Composable
fun CodePanel(code: String, file: String = "main.cpp", minHeight: Int = 84) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            file, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth().background(C.CodeTab).padding(horizontal = 18.dp, vertical = 11.dp),
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.Card.copy(alpha = 0.5f)))
        Box(Modifier.fillMaxWidth().heightIn(min = minHeight.dp).background(C.Code).padding(horizontal = 4.dp, vertical = 2.dp)) {
            CodeText(code)
        }
    }
}

@Composable
private fun InfoStep(text: String, code: String?, onContinue: () -> Unit) {
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(26.dp))
            BouncyIn { Mascot(if (text.length > 160) 100.dp else 132.dp) }
            Spacer(Modifier.height(24.dp))
            RichText(text, 17.sp, 26.sp)
            if (code != null) { Spacer(Modifier.height(18.dp)); CodeBlock(code) }
            Spacer(Modifier.height(16.dp))
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) { Chunky("Continue", onClick = onContinue) }
    }
}

/** Grows its content in with a small spring when first shown. */
@Composable
fun BouncyIn(delayMs: Long = 0, content: @Composable () -> Unit) {
    val s = remember { Animatable(0.6f) }
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs)
        a.animateTo(1f, tween(160))
    }
    LaunchedEffect(Unit) {
        delay(delayMs)
        s.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 380f))
    }
    Box(Modifier.graphicsLayer { scaleX = s.value; scaleY = s.value; alpha = a.value }) { content() }
}

private enum class Mark { NONE, SELECTED, RIGHT, WRONG, OUT }

@Composable
private fun OptionCard(text: AnnotatedString, mono: Boolean, mark: Mark, onClick: (() -> Unit)?) {
    val border = when (mark) {
        Mark.SELECTED -> C.Cyan
        Mark.RIGHT -> C.Green
        Mark.WRONG -> C.Red
        else -> Color.Transparent
    }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(mark) {
        if (mark == Mark.WRONG) {
            for (x in listOf(10f, -9f, 7f, -5f, 3f, 0f)) shake.animateTo(x, tween(45))
        }
    }
    val pop = remember { Animatable(1f) }
    LaunchedEffect(mark) {
        if (mark == Mark.RIGHT) { pop.animateTo(1.03f, tween(90)); pop.animateTo(1f, spring(0.4f, 500f)) }
    }
    val click = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Box(
        Modifier.padding(horizontal = 14.dp, vertical = 5.dp).fillMaxWidth()
            .graphicsLayer { translationX = shake.value * density; scaleX = pop.value; scaleY = pop.value }
            .alpha(if (mark == Mark.OUT) 0.35f else 1f)
            .background(if (mark == Mark.SELECTED) C.Card else C.Option, RoundedCornerShape(16.dp))
            .border(2.5.dp, border, RoundedCornerShape(16.dp))
            .then(click)
            .padding(horizontal = 18.dp, vertical = 15.dp),
    ) {
        Text(
            text, color = Color.White, fontSize = if (mono) 16.sp else 17.sp, lineHeight = 24.sp,
            fontFamily = if (mono) F.mono else null, style = if (mono) noLiga else TextStyle.Default,
            textDecoration = if (mark == Mark.OUT) TextDecoration.LineThrough else null,
        )
    }
}

@Composable
private fun SubmitBar(enabled: Boolean, onDontKnow: (() -> Unit)? = null, onSubmit: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(C.Bar).padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (onDontKnow != null) Box(Modifier.weight(1f)) { SecondaryButton("Don't know", onClick = onDontKnow) }
        Box(Modifier.weight(if (onDontKnow != null) 1.4f else 1f)) { Chunky("Check", enabled = enabled, onClick = onSubmit) }
    }
}

/** What a quiz records when the answer is not known: it counts as a miss, so a lucky guess never inflates a score. */
const val DONT_KNOW = "Don't know"

@Composable
private fun HintLink(text: String, onClick: () -> Unit) {
    Row(
        Modifier.padding(horizontal = 14.dp).clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Lightbulb, null, tint = C.Lavender, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = C.Lavender, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun TapHint(text: String) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Info, null, tint = C.Dim, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = C.Dim, fontSize = 14.sp)
    }
}

// ---------------------------------------------------------------- the answer sheet


@Composable
private fun SpeechBubble(delayMs: Long, content: @Composable () -> Unit) {
    BouncyIn(delayMs) {
        Box(
            Modifier.border(1.5.dp, C.BubbleLine, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 9.dp),
        ) { content() }
    }
}

/**
 * The bottom sheet after Submit. [state] is RIGHT (praise and explanation, Continue), WRONG (Almost there,
 * Skip and Try again) or REVEALED (the answer and explanation after Skip, Continue).
 */
internal enum class Sheet { RIGHT, WRONG, REVEALED, MISSED }

@Composable
internal fun AnswerSheet(
    state: Sheet, seed: String, hint: String?,
    onContinue: () -> Unit, onTryAgain: () -> Unit, onSkip: () -> Unit,
    body: @Composable () -> Unit,
) {
    // a plain result line: no mascot, no rotating praise
    val (title, color, icon) = when (state) {
        Sheet.RIGHT -> Triple("Correct", C.Green, Icons.Rounded.Check)
        Sheet.WRONG -> Triple("Not quite", C.Red, Icons.Rounded.Close)
        Sheet.REVEALED -> Triple("Answer", C.Lavender, Icons.Outlined.Info)
        Sheet.MISSED -> Triple("Wrong", C.Red, Icons.Rounded.Close)
    }
    Column(
        Modifier.fillMaxWidth()
            .background(C.Bar, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .border(1.dp, C.CardEdge, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .clickable(enabled = false) {}
            .padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(title, color = color, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
        if (state == Sheet.WRONG) {
            Spacer(Modifier.height(6.dp))
            Text(hint ?: "Have another look at the code.", color = C.Dim, fontSize = 15.sp, lineHeight = 21.sp)
        }
        if (state != Sheet.WRONG) {
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().heightIn(max = 210.dp).verticalScroll(rememberScrollState())) { body() }
        }
        Spacer(Modifier.height(14.dp))
        if (state == Sheet.WRONG) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f)) { SecondaryButton("Skip", onClick = onSkip) }
                Box(Modifier.weight(1f)) { Chunky("Try again", onClick = onTryAgain) }
            }
        } else {
            Chunky("Continue", onClick = onContinue)
        }
    }
}

/** Places the answer sheet over the bottom of the step and slides it in. */
@Composable
internal fun SheetHost(visible: Boolean, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible,
            enter = slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(120)),
            exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(150)),
        ) { content() }
    }
}

// ---------------------------------------------------------------- multiple choice

@Composable
private fun QuizStep(rq: RunQ, retry: Boolean, fx: Fx?, onFinished: (Boolean) -> Unit, onNext: () -> Unit) {
    val quiz = LocalQuiz.current
    var selected by remember { mutableIntStateOf(-1) }
    var out by remember { mutableStateOf(setOf<Int>()) }
    var phase by remember { mutableStateOf(Phase.ANSWER) }
    var gotIt by remember { mutableStateOf(false) }
    var hinted by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LaunchedEffect(phase) { if (phase != Phase.ANSWER) { delay(80); scroll.animateScrollTo(scroll.maxValue) } }

    fun submit() {
        quiz?.report(rq.id, rq.options[selected], selected == rq.correct)
        if (selected == rq.correct) {
            fx?.play(Sfx.CORRECT); gotIt = true; phase = Phase.DONE
            onFinished(out.isEmpty() && !hinted)
        } else if (quiz != null) {
            fx?.play(Sfx.WRONG); gotIt = false; phase = Phase.DONE; onFinished(false)
        } else {
            fx?.play(Sfx.WRONG)
            val left = rq.options.indices.count { it != selected && it !in out }
            if (left <= 1) { out = out + selected; gotIt = false; phase = Phase.DONE; onFinished(false) } else phase = Phase.WRONG
        }
    }

    fun dontKnow() {
        quiz?.report(rq.id, DONT_KNOW, false)
        selected = -1; gotIt = false; phase = Phase.DONE; onFinished(false)
    }

    Box(Modifier.fillMaxSize().background(C.Bg)) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(bottom = if (phase == Phase.ANSWER) 12.dp else 300.dp)) {
                PromptBand(rq.q.prompt, rq.q.type.label, retry)
                rq.q.code?.let { CodePanel(it); Spacer(Modifier.height(10.dp)) } ?: Spacer(Modifier.height(4.dp))
                rq.options.forEachIndexed { i, t ->
                    val mark = when {
                        phase == Phase.DONE && i == rq.correct -> Mark.RIGHT
                        phase == Phase.DONE && quiz != null && i == selected -> Mark.WRONG
                        phase == Phase.WRONG && i == selected -> Mark.WRONG
                        i in out -> Mark.OUT
                        phase == Phase.ANSWER && i == selected -> Mark.SELECTED
                        else -> Mark.NONE
                    }
                    OptionCard(md(t), rq.q.type == QType.OUTPUT, mark, onClick = if (phase == Phase.ANSWER && i !in out) ({ selected = i; fx?.play(Sfx.TAP) }) else null)
                }
                if (quiz == null && phase == Phase.ANSWER && !hinted && out.isEmpty() && rq.options.size >= 3) {
                    HintLink("Hint: remove two wrong answers") {
                        hinted = true
                        out = rq.options.indices.filter { it != rq.correct }.shuffled().take(2).toSet()
                        if (selected in out) selected = -1
                    }
                }
            }
            if (phase == Phase.ANSWER) SubmitBar(selected >= 0, if (quiz != null) ::dontKnow else null, ::submit)
        }
        SheetHost(phase != Phase.ANSWER) {
            AnswerSheet(
                state = if (phase == Phase.WRONG) Sheet.WRONG else if (gotIt) Sheet.RIGHT else if (quiz != null && selected >= 0) Sheet.MISSED else Sheet.REVEALED,
                seed = rq.id, hint = "Look again: one detail in the code decides it.",
                onContinue = onNext,
                onTryAgain = { out = out + selected; selected = -1; phase = Phase.ANSWER },
                onSkip = { out = out + selected; gotIt = false; phase = Phase.DONE; onFinished(false) },
            ) { RichText(rq.q.explanation, 16.sp, 24.sp) }
        }
    }
}

// ---------------------------------------------------------------- tap the snippets

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuildStep(rb: RunB, retry: Boolean, fx: Fx?, onFinished: (Boolean) -> Unit, onNext: () -> Unit) {
    val quiz = LocalQuiz.current
    var picked by remember { mutableStateOf(listOf<Int>()) }
    var missed by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf(Phase.ANSWER) }
    var tries by remember { mutableIntStateOf(0) }
    var gotIt by remember { mutableStateOf(false) }
    var hinted by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val n = rb.b.answer.size
    val answerText = rb.b.answer.joinToString(" ").replace(" ;", ";")

    fun check() {
        val ok = picked.map { rb.tiles[it] } == rb.b.answer
        quiz?.report(rb.id, picked.joinToString(" ") { rb.tiles[it] }, ok)
        if (ok) {
            fx?.play(Sfx.CORRECT); gotIt = true; phase = Phase.DONE; onFinished(tries == 0 && !hinted)
        } else if (quiz != null) {
            fx?.play(Sfx.WRONG); missed = true; gotIt = false; phase = Phase.DONE; onFinished(false)
        } else {
            fx?.play(Sfx.WRONG); tries++; phase = Phase.WRONG
        }
    }

    Box(Modifier.fillMaxSize().background(C.Bg)) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(bottom = if (phase == Phase.ANSWER) 0.dp else 300.dp)) {
                PromptBand(rb.b.prompt, "Build the code", retry)
                Text(
                    "main.cpp", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.fillMaxWidth().background(C.CodeTab).padding(horizontal = 18.dp, vertical = 11.dp),
                )
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 120.dp).background(C.Code)
                        .border(2.dp, if (phase == Phase.DONE) (if (gotIt) C.Green else C.Lavender) else if (phase == Phase.WRONG) C.Red else Color.Transparent)
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                ) {
                    if (phase == Phase.DONE && !gotIt) {
                        CodeText(answerText, padding = 0)
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            picked.forEach { i ->
                                BouncyIn {
                                    Text(
                                        rb.tiles[i], fontFamily = F.mono, style = noLiga, fontSize = 16.sp, color = Syn.Plain,
                                        modifier = Modifier.background(C.Blank, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 5.dp),
                                    )
                                }
                            }
                            // one empty blank per missing snippet, the first with a blinking caret
                            repeat((n - picked.size).coerceAtLeast(0)) { k ->
                                Box(Modifier.size(width = 22.dp, height = 30.dp).background(C.Blank, RoundedCornerShape(6.dp)), contentAlignment = Alignment.CenterStart) {
                                    if (k == 0 && phase == Phase.ANSWER) Caret()
                                }
                            }
                        }
                    }
                }
            }
            if (phase == Phase.ANSWER) {
                Column(Modifier.fillMaxWidth().background(C.Bar)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        ToolIcon(Icons.Rounded.RestartAlt, "Reset", enabled = picked.isNotEmpty()) { picked = emptyList() }
                        ToolIcon(Icons.AutoMirrored.Outlined.Backspace, "Delete", enabled = picked.isNotEmpty()) { picked = picked.dropLast(1) }
                        if (!hinted && quiz == null) ToolIcon(Icons.Outlined.Lightbulb, "Hint", enabled = true) { hinted = true }
                        Spacer(Modifier.weight(1f))
                        if (quiz != null) {
                            Text(
                                "Don't know", color = C.Lavender, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable {
                                    quiz.report(rb.id, DONT_KNOW, false); gotIt = false; phase = Phase.DONE; onFinished(false)
                                }.padding(horizontal = 12.dp, vertical = 12.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        val can = picked.isNotEmpty()
                        Raised(
                            Modifier.size(52.dp), face = if (can) C.Purple else C.Disabled, edge = if (can) C.PurpleEdge else C.Disabled,
                            shape = RoundedCornerShape(14.dp), depth = 4.dp, onClick = if (can) ::check else null,
                        ) {
                            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Check, "Check", tint = if (can) Color.White else Color(0xFF8E88B8), modifier = Modifier.size(30.dp))
                            }
                        }
                    }
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(top = 4.dp, bottom = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rb.tiles.forEachIndexed { i, t ->
                            val used = i in picked
                            val hintMe = hinted && !used && picked.size < n && t == rb.b.answer[picked.size]
                            if (used) {
                                Text(
                                    t, fontFamily = F.mono, style = noLiga, fontSize = 16.sp, color = Color.Transparent,
                                    modifier = Modifier.padding(bottom = 3.dp).background(C.Option.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 16.dp, vertical = 11.dp),
                                )
                            } else {
                                Raised(
                                    Modifier.border(if (hintMe) 2.dp else 0.dp, if (hintMe) C.Cyan else Color.Transparent, RoundedCornerShape(10.dp)),
                                    face = C.Option, edge = C.CardEdge, shape = RoundedCornerShape(10.dp), depth = 3.dp,
                                    onClick = { picked = picked + i }, wrap = true,
                                ) {
                                    Text(t, fontFamily = F.mono, style = noLiga, fontSize = 16.sp, color = Color.White, modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        SheetHost(phase != Phase.ANSWER) {
            AnswerSheet(
                state = if (phase == Phase.WRONG) Sheet.WRONG else if (gotIt) Sheet.RIGHT else if (missed) Sheet.MISSED else Sheet.REVEALED,
                seed = rb.id, hint = "Make sure the snippets are in the right order: start with `${rb.b.answer.first()}`.".replace("`", ""),
                onContinue = onNext,
                onTryAgain = { picked = emptyList(); phase = Phase.ANSWER },
                onSkip = { gotIt = false; phase = Phase.DONE; onFinished(false) },
            ) {
                if (!gotIt) { CodeBlock(answerText); Spacer(Modifier.height(10.dp)) }
                RichText(rb.b.explanation, 16.sp, 24.sp)
            }
        }
    }
}

/** The blinking text cursor of an empty code blank. */
@Composable
fun Caret() {
    var on by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { while (true) { delay(530); on = !on } }
    Box(Modifier.padding(start = 6.dp).width(2.dp).height(20.dp).background(if (on) Color(0xFF7FB7FF) else Color.Transparent))
}

@Composable
internal fun ToolIcon(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Icon(
        icon, label, tint = if (enabled) Color.White else C.Faint,
        modifier = Modifier.size(48.dp).clickable(enabled = enabled, onClick = onClick).padding(10.dp),
    )
}

// ---------------------------------------------------------------- boss puzzles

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
                    RichText(text, 16.sp, 24.sp)
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun PuzzleView(p: Puzzle, fx: Fx?, onFinished: (Boolean) -> Unit, onNext: () -> Unit) {
    val quiz = LocalQuiz.current
    var cat by remember { mutableIntStateOf(-1) }
    var text by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var ok by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LaunchedEffect(done) { if (done) { delay(80); scroll.animateScrollTo(scroll.maxValue) } }
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(bottom = if (done) 320.dp else 12.dp)) {
                Row(Modifier.padding(start = 16.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.EmojiEvents, null, tint = C.Yellow, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("BOSS PUZZLE · DIFFICULTY ${p.difficulty}/3", color = C.Yellow, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                }
                PromptBand("According to the C++ standard, what happens when this program runs?", null, false)
                CodePanel(p.code)
                Spacer(Modifier.height(10.dp))
                PUZZLE_RESULTS.forEachIndexed { i, (code, label) ->
                    val mark = when {
                        done && code == p.result -> Mark.RIGHT
                        done && i == cat -> Mark.WRONG
                        !done && i == cat -> Mark.SELECTED
                        else -> Mark.NONE
                    }
                    OptionCard(AnnotatedString(label), false, mark, onClick = if (!done) ({ cat = i; fx?.play(Sfx.TAP) }) else null)
                }
                if (cat == 0 && !done) {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it }, singleLine = true,
                        label = { Text("Type the exact output") },
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
                        textStyle = TextStyle(fontFamily = F.mono, fontSize = 17.sp, color = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            focusedBorderColor = C.Cyan, unfocusedBorderColor = C.Card,
                            focusedLabelColor = C.Cyan, unfocusedLabelColor = C.Dim, cursorColor = C.Cyan,
                            focusedContainerColor = C.Option, unfocusedContainerColor = C.Option,
                        ),
                    )
                }
                if (!done && quiz == null) {
                    if (hint) {
                        Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp).border(1.5.dp, C.BubbleLine, RoundedCornerShape(14.dp)).padding(14.dp)) {
                            Text("Hint: " + p.hint, color = Color.White, fontSize = 15.sp, lineHeight = 22.sp)
                        }
                    } else {
                        HintLink("Show a hint") { hint = true }
                    }
                }
            }
            if (!done) SubmitBar(cat >= 0 && (cat != 0 || text.isNotBlank()), onDontKnow = if (quiz != null) ({
                quiz.report(p.id, DONT_KNOW, false); cat = -1; ok = false; done = true; onFinished(false)
            }) else null) {
                ok = PUZZLE_RESULTS[cat].first == p.result && (p.result != "OK" || text.trim() == p.answer.trim())
                quiz?.report(p.id, if (cat == 0) "It prints: " + text.trim() else PUZZLE_RESULTS[cat].second, ok)
                fx?.play(if (ok) Sfx.CORRECT else Sfx.WRONG)
                done = true
                onFinished(ok && !hint)
            }
        }
        SheetHost(done) {
            AnswerSheet(if (ok) Sheet.RIGHT else if (quiz != null && cat >= 0) Sheet.MISSED else Sheet.REVEALED, p.id, null, onNext, {}, {}) {
                val answer = if (p.result == "OK") "It prints `" + (p.answer.ifEmpty { "(nothing)" }) + "`." else PUZZLE_RESULTS.first { it.first == p.result }.second + "."
                Text(md("**Answer:** $answer"), color = Color.White, fontSize = 16.sp)
                Spacer(Modifier.height(10.dp))
                MarkdownBlock(p.explanation)
                Text("Puzzle from CppQuiz.org, CC BY-SA 4.0", color = C.Dim, fontSize = 12.sp)
            }
        }
    }
}

// ---------------------------------------------------------------- sheets

@Composable
private fun Scrim(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onDismiss), contentAlignment = Alignment.BottomCenter) {
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { shown = true }
        AnimatedVisibility(shown, enter = slideInVertically(tween(260)) { it }) { content() }
    }
}

@Composable
private fun QuitSheet(onCancel: () -> Unit, onQuit: () -> Unit) {
    Scrim(onCancel) {
        Column(
            Modifier.fillMaxWidth().background(C.Bg, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clickable(enabled = false) {}.padding(horizontal = 16.dp).padding(bottom = 18.dp),
        ) {
            SheetHandle()
            Text("Are you sure you want to quit?", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp)
            Spacer(Modifier.height(8.dp))
            Text("You'll lose your progress from this lesson.", color = C.Dim, fontSize = 16.sp)
            Spacer(Modifier.height(20.dp))
            Chunky("Quit lesson", onClick = onQuit)
            Spacer(Modifier.height(10.dp))
            Text(
                "Cancel", color = C.Lavender, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onCancel).padding(12.dp),
            )
        }
    }
}

private val reportReasons = listOf(
    "The answer is wrong", "I caught a typo", "The question or hints are confusing",
    "The code does not compile or behaves differently", "Something isn't working",
)

/** Saves a report about the current exercise on the device; reports are listed in Settings. */
@Composable
private fun ReportSheet(itemId: String, onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var pick by remember { mutableIntStateOf(-1) }
    var sent by remember { mutableStateOf(false) }
    Scrim(onClose) {
        Column(
            Modifier.fillMaxWidth().background(C.Bg, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clickable(enabled = false) {}.padding(horizontal = 16.dp).padding(bottom = 18.dp),
        ) {
            SheetHandle()
            Text("Report exercise", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
            if (sent) {
                Text("Thanks. The report is saved under Settings, so the question can be fixed.", color = C.Dim, fontSize = 16.sp, lineHeight = 22.sp)
                Spacer(Modifier.height(18.dp))
                Chunky("Close", onClick = onClose)
            } else {
                Column(Modifier.fillMaxWidth().background(C.Bar, RoundedCornerShape(16.dp))) {
                    reportReasons.forEachIndexed { i, r ->
                        Row(Modifier.fillMaxWidth().clickable { pick = i }.padding(horizontal = 16.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(20.dp).border(2.dp, if (pick == i) C.Lavender else C.Faint, CircleShape), contentAlignment = Alignment.Center) {
                                if (pick == i) Box(Modifier.size(10.dp).background(C.Lavender, CircleShape))
                            }
                            Spacer(Modifier.width(14.dp))
                            Text(r, color = Color.White, fontSize = 16.sp)
                        }
                        if (i < reportReasons.size - 1) Box(Modifier.fillMaxWidth().height(1.dp).background(C.Bg))
                    }
                }
                Spacer(Modifier.height(18.dp))
                Chunky("Report", enabled = pick >= 0) {
                    Reports.add(ctx, itemId, reportReasons[pick]); sent = true
                }
            }
        }
    }
}

// ---------------------------------------------------------------- end of lesson

/** What the end-of-lesson sequence needs to show. */
class LessonSummary(
    val results: List<Pair<String, Boolean>>,
    val goal: Int, val doneToday: Int,
    val streakBefore: Int, val streakAfter: Int, val weekDone: List<Boolean>, val todayIndex: Int,
)

/**
 * The sequence after a lesson: "Calculating your progress...", the lesson-complete card with the stats and the
 * daily goal bar, then the streak screen on the day the goal is first met.
 */
@Composable
fun LessonComplete(s: LessonSummary, onContinue: () -> Unit) {
    val fx = LocalFx.current
    var stage by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { delay(1300); stage = 1; fx?.play(Sfx.COMPLETE) }
    AnimatedContent(stage, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) }, label = "complete") { st ->
        when (st) {
            0 -> Column(Modifier.fillMaxSize().background(C.Bg), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Mascot(110.dp)
                Spacer(Modifier.height(20.dp))
                Text("Calculating your progress...", color = Color.White, fontSize = 16.sp)
            }
            1 -> CompleteCard(s, onContinue = {
                if (s.streakAfter > s.streakBefore) { stage = 2; fx?.play(Sfx.STREAK) } else onContinue()
            })
            else -> StreakScreen(s, onContinue)
        }
    }
}

@Composable
private fun CompleteCard(s: LessonSummary, onContinue: () -> Unit) {
    val correct = s.results.count { it.second }
    val pct = if (s.results.isEmpty()) 0 else correct * 100 / s.results.size
    val deeper = Content.deeper(s.results.filter { !it.second }.map { it.first })
    val goalFill = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(400); goalFill.animateTo((s.doneToday.toFloat() / s.goal).coerceAtMost(1f), tween(900, easing = FastOutSlowInEasing)) }
    Column(Modifier.fillMaxSize().background(C.Bg).padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(if (deeper.isEmpty()) 48.dp else 18.dp))
            BouncyIn { ReadingRobot(190.dp) }
            Spacer(Modifier.height(10.dp))
            Text("Lesson complete!", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("One step closer to thinking like a C++ expert.", color = C.Dim, fontSize = 15.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(22.dp))
            Row(Modifier.fillMaxWidth().border(2.dp, C.Card, RoundedCornerShape(16.dp))) {
                StatCell(Icons.AutoMirrored.Rounded.MenuBook, C.Green, "${s.results.size}", "Exercises", Modifier.weight(1f))
                Box(Modifier.width(2.dp).height(64.dp).background(C.Card).align(Alignment.CenterVertically))
                StatCell(Icons.Rounded.Bolt, C.Yellow, "${correct * 10}", "XP earned", Modifier.weight(1f))
                Box(Modifier.width(2.dp).height(64.dp).background(C.Card).align(Alignment.CenterVertically))
                StatCell(Icons.Rounded.TrackChanges, C.Cyan, "$pct%", "Accuracy", Modifier.weight(1f))
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).background(C.Track, RoundedCornerShape(50))) {
                Box(
                    Modifier.fillMaxWidth(goalFill.value.coerceAtLeast(0.02f)).height(8.dp).background(
                        androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(C.Lavender, Color(0xFF7FB7FF), C.Green)), RoundedCornerShape(50),
                    ),
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                Text(if (s.doneToday >= s.goal) "Daily goal conquered!" else "Daily goal", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text("${minOf(s.doneToday, s.goal)}/${s.goal} lessons", color = Color.White, fontSize = 14.sp)
            }
            if (deeper.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Column(Modifier.fillMaxWidth().border(2.dp, C.Card, RoundedCornerShape(16.dp)).padding(16.dp)) {
                    Overline("Go deeper")
                    Spacer(Modifier.height(4.dp))
                    Text("Sections to read again", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    deeper.forEach { d ->
                        Spacer(Modifier.height(12.dp))
                        Text(d.title, color = C.Lavender, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        d.rows.forEach { r -> Text(r, color = Color.White, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 3.dp)) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        Chunky("Continue", onClick = onContinue)
    }
}

@Composable
private fun StatCell(icon: ImageVector, tint: Color, value: String, label: String, modifier: Modifier) {
    Column(modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(4.dp))
            Text(value, color = tint, fontFamily = F.mono, style = noLiga, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, color = Color.White, fontSize = 13.sp)
    }
}

@Composable
private fun StreakScreen(s: LessonSummary, onContinue: () -> Unit) {
    val days = listOf("M", "T", "W", "T", "F", "S", "S")
    val todayPop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(500); todayPop.animateTo(1f, spring(0.45f, 300f)) }
    Column(Modifier.fillMaxSize().background(C.Bg).padding(horizontal = 16.dp).padding(bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        BouncyIn { StreakFlame(s.streakAfter, 170.dp) }
        Spacer(Modifier.height(24.dp))
        Text(
            if (s.streakAfter == 1) "You've started a streak!" else "${s.streakAfter} day streak!",
            color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 22.sp, fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Meet your daily goal every day to grow your streak and keep C++ fresh.",
            color = C.Dim, fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth().border(2.dp, C.Card, RoundedCornerShape(16.dp)).padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            days.forEachIndexed { i, d ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val isToday = i == s.todayIndex
                    val filled = s.weekDone.getOrElse(i) { false } && !isToday
                    Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(26.dp).background(C.Card, CircleShape))
                        if (filled) Box(Modifier.size(26.dp).background(C.Streak, CircleShape))
                        if (isToday) {
                            Box(Modifier.size(26.dp).scale(todayPop.value).background(C.Streak, CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp).alpha(todayPop.value))
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(d, color = if (isToday) C.Streak else C.Dim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Chunky("Continue", onClick = onContinue)
    }
}

@Composable
fun ChapterComplete(title: String, bonus: Int, next: String?, onContinue: () -> Unit) {
    val fx = LocalFx.current
    LaunchedEffect(Unit) { fx?.play(Sfx.STREAK) }
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        Confetti()
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            BouncyIn {
                Box(Modifier.size(128.dp).background(C.Bar, CircleShape).border(3.dp, C.Card, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.EmojiEvents, null, tint = C.Yellow, modifier = Modifier.size(80.dp))
                }
            }
            Spacer(Modifier.height(22.dp))
            Text("Chapter complete!", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(title, color = C.Dim, fontSize = 16.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(22.dp))
            BouncyIn(400) {
                Row(Modifier.border(2.dp, C.Card, RoundedCornerShape(16.dp)).padding(horizontal = 22.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Bolt, null, tint = C.Yellow, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("+$bonus XP bonus", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (next != null) {
                Spacer(Modifier.height(16.dp))
                Text("Next up: $next", color = C.Dim, fontSize = 15.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.weight(1f))
            Chunky("Continue", onClick = onContinue)
        }
    }
}

@Suppress("unused")
private val keepOffset = Modifier.offset()
