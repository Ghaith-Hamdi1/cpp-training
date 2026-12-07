package com.cppquiz

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------- settings kept in preferences

object QuizPrefs {
    private fun p(c: Context) = c.getSharedPreferences("cppquiz", Context.MODE_PRIVATE)
    fun goal(c: Context) = p(c).getInt("qGoal", 10)
    fun setGoal(c: Context, g: Int) = p(c).edit().putInt("qGoal", g).apply()
    fun count(c: Context) = p(c).getInt("qCount", 10)
    fun topics(c: Context): Set<String> = p(c).getStringSet("qTopics", null) ?: Topics.all().map { it.id }.toSet()
    fun save(c: Context, count: Int, topics: Set<String>) = p(c).edit().putInt("qCount", count).putStringSet("qTopics", topics).apply()
}

val QUIZ_TABS = listOf(
    Triple(Icons.Rounded.Quiz, Icons.Outlined.Quiz, "Quiz"),
    Triple(Icons.Rounded.Insights, Icons.Outlined.Insights, "Progress"),
    Triple(Icons.Rounded.AccountCircle, Icons.Outlined.AccountCircle, "Profile"),
)

private fun levelColor(l: Level) = when (l) {
    Level.NEW -> C.Faint
    Level.FEW -> C.Lavender
    Level.WEAK -> C.RedStrong
    Level.SHAKY -> C.Yellow
    Level.GOOD -> C.Cyan
    Level.STRONG -> C.Green
}

@Composable
private fun LevelChip(m: Mastery) {
    val c = levelColor(m.level)
    Text(
        m.level.label + if (m.rusty) " · rusty" else "", color = c, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.border(1.5.dp, c.copy(alpha = 0.6f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun MasteryBar(m: Mastery, modifier: Modifier = Modifier) {
    val f by animateFloatAsState(if (m.n == 0) 0f else if (m.level == Level.FEW) m.accuracy / 100f else m.score, tween(500), label = "m")
    Box(modifier.fillMaxWidth().height(8.dp).background(C.Track, RoundedCornerShape(50))) {
        if (f > 0f) Box(Modifier.fillMaxWidth(f.coerceIn(0.03f, 1f)).height(8.dp).background(levelColor(m.level), RoundedCornerShape(50)))
    }
}

private fun ago(t: Long?): String {
    if (t == null) return "never"
    val d = QuizLog.today() - QuizLog.dayOf(t)
    return when (d) { 0L -> "today"; 1L -> "yesterday"; else -> "$d days ago" }
}

@Composable
private fun Header(title: String, sub: String? = null, onBack: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().background(C.Bar).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(40.dp).clickable(onClick = onBack).padding(8.dp))
        Column(Modifier.weight(1f).padding(start = if (onBack != null) 4.dp else 8.dp)) {
            Text(title, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, color = C.Dim, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Raised(
        face = if (on) C.Purple else C.Option, edge = if (on) C.PurpleEdge else C.CardEdge,
        shape = RoundedCornerShape(12.dp), depth = 3.dp, onClick = onClick, wrap = true,
    ) {
        Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
    }
}

// ---------------------------------------------------------------- the Quiz tab: set up a session

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuizHome(onStart: (topics: List<Topic>, count: Int) -> Unit) {
    val ctx = LocalContext.current
    val topics = remember(QuizLog.answers.size) { Topics.all() }
    val mastery = remember(QuizLog.answers.size) { topics.associate { it.id to masteryOf(it) } }
    var count by remember { mutableIntStateOf(QuizPrefs.count(ctx)) }
    val chosen = remember { mutableStateListOf<String>().apply { addAll(QuizPrefs.topics(ctx).filter { id -> topics.any { it.id == id } }) } }
    var open by remember { mutableStateOf(setOf<String>()) }
    val goal = QuizPrefs.goal(ctx)
    val today = QuizLog.answeredToday()
    val streak = QuizLog.streak(goal)
    val revise = remember(QuizLog.answers.size) { reviseNext() }
    val all = QuizLog.answers
    fun start(list: List<Topic>, n: Int) { QuizPrefs.save(ctx, n, chosen.toSet()); onStart(list, n) }

    Column(Modifier.fillMaxSize().background(C.Bg)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfileStat(Icons.Rounded.LocalFireDepartment, if (streak > 0) C.Streak else C.FlameOff, "$streak", "DAY STREAK", Modifier.weight(1f))
                ProfileStat(Icons.Rounded.TrackChanges, C.Lavender, "$today/$goal", "TODAY", Modifier.weight(1f))
                ProfileStat(Icons.Rounded.Check, C.Green, if (all.isEmpty()) "–" else "${Math.round(100f * all.count { it.ok } / all.size)}%", "ACCURACY", Modifier.weight(1f))
            }
            if (revise.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Raised(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Overline("Revise next", C.Yellow)
                        Spacer(Modifier.height(8.dp))
                        revise.forEach { (t, m) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(t.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                    Text(t.courseTitle + " · " + m.accuracy + "% of " + m.n, color = C.Dim, fontSize = 13.sp)
                                }
                                LevelChip(m)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Study these on your computer, then come back to check.", color = C.Dim, fontSize = 13.sp)
                        Spacer(Modifier.height(12.dp))
                        Chunky("Quiz my weak topics") { start(revise.map { it.first }, count) }
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            SectionTitle("New quiz")
            Spacer(Modifier.height(10.dp))
            Overline("Questions")
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 20, 30, 50).forEach { n -> Chip("$n", count == n) { count = n } }
            }
            Spacer(Modifier.height(18.dp))
            Overline("Topics")
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("All", chosen.size == topics.size) { chosen.clear(); chosen.addAll(topics.map { it.id }) }
                Chip("Weakest", false) {
                    val weak = topics.sortedByDescending { mastery.getValue(it.id).need }.take(4).map { it.id }
                    chosen.clear(); chosen.addAll(weak)
                }
                Chip("Not quizzed", false) {
                    val fresh = topics.filter { mastery.getValue(it.id).n == 0 }.map { it.id }
                    if (fresh.isNotEmpty()) { chosen.clear(); chosen.addAll(fresh) }
                }
                Chip("None", chosen.isEmpty()) { chosen.clear() }
            }
            Spacer(Modifier.height(12.dp))
            topics.groupBy { it.course }.forEach { (course, list) ->
                val n = list.count { it.id in chosen }
                val expanded = course in open
                Raised(Modifier.fillMaxWidth().padding(vertical = 5.dp), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().clickable { open = if (expanded) open - course else open + course }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Tick(if (n == list.size) 2 else if (n > 0) 1 else 0) {
                                if (n == list.size) chosen.removeAll(list.map { it.id }) else list.forEach { if (it.id !in chosen) chosen += it.id }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(list.first().courseTitle, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Text("$n of ${list.size} topics", color = C.Dim, fontSize = 13.sp)
                            }
                            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = C.Dim)
                        }
                        if (expanded) list.forEach { t ->
                            val m = mastery.getValue(t.id)
                            Row(
                                Modifier.fillMaxWidth().clickable { if (t.id in chosen) chosen.remove(t.id) else chosen += t.id }.padding(start = 22.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Tick(if (t.id in chosen) 2 else 0) { if (t.id in chosen) chosen.remove(t.id) else chosen += t.id }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(t.name, color = Color.White, fontSize = 15.sp)
                                    Text(t.items.size.toString() + " questions" + if (t.families.isNotEmpty()) " + endless" else "", color = C.Dim, fontSize = 12.sp)
                                }
                                Box(Modifier.size(10.dp).background(levelColor(m.level), CircleShape))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Box(Modifier.fillMaxWidth().background(C.Bar).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Chunky(if (chosen.isEmpty()) "Pick at least one topic" else "Start $count questions", enabled = chosen.isNotEmpty()) {
                start(topics.filter { it.id in chosen }, count)
            }
        }
    }
}

/** A check box: 0 empty, 1 partly, 2 ticked. */
@Composable
private fun Tick(state: Int, onClick: () -> Unit) {
    Box(
        Modifier.size(24.dp).background(if (state > 0) C.Purple else Color.Transparent, RoundedCornerShape(6.dp))
            .border(2.dp, if (state > 0) C.Purple else C.Faint, RoundedCornerShape(6.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (state == 2) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
        if (state == 1) Box(Modifier.width(12.dp).height(3.dp).background(Color.White, RoundedCornerShape(2.dp)))
    }
}

// ---------------------------------------------------------------- a session

/** Runs a quiz: one try per question, every answer recorded. [onEnd] gets the answers, also when the quiz is left early. */
@Composable
fun QuizRun(steps: List<Step>, onEnd: (List<Answer>) -> Unit) {
    val sessionId = remember { System.currentTimeMillis() }
    val given = remember { mutableStateListOf<Answer>() }
    var shownAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val byId = remember { steps.associateBy { it.id } }
    val sink = remember {
        QuizSink(
            report = { id, text, ok ->
                if (given.none { it.id == id }) {
                    val now = System.currentTimeMillis()
                    val (sec, les) = placeOf(id)
                    val rq = (byId[id] as? Step.Quiz)?.rq
                    val gen = id.startsWith("fam:") && rq != null
                    given += Answer(
                        now, sessionId, id, sec, les, ok, text, now - shownAt,
                        code = if (gen) rq!!.q.code else null, right = if (gen) rq!!.options[rq.correct] else null, options = if (gen) rq!!.options else null,
                    )
                }
            },
            shown = { shownAt = System.currentTimeMillis() },
        )
    }
    CompositionLocalProvider(LocalQuiz provides sink) {
        LessonRunner(steps = steps, onQuit = { onEnd(given.toList()) }, onDone = { _, _ -> onEnd(given.toList()) }, allowRetry = false)
    }
}

/** A step that asks a recorded question again (for "retry the missed ones"). */
fun stepAgain(a: Answer): Step? = if (a.id.startsWith("fam:")) {
    val opts = a.options ?: return null
    val fam = Families.all.firstOrNull { it.id == a.id.split(':')[1] }
    val q = Question(QType.OUTPUT, fam?.topic ?: "", fam?.question ?: "What does this print?", a.code, opts, opts.indexOf(a.right).coerceAtLeast(0), viewOf(a)?.explanation ?: "")
    Step.Quiz(RunQ(a.id, q, opts.shuffled(), 0).let { r -> RunQ(r.id, q, r.options, r.options.indexOf(a.right)) })
} else if (stepKind(a.id) != null) stepFor(a.id, kotlin.random.Random(System.nanoTime())) else null

// ---------------------------------------------------------------- results of a session

@Composable
fun QuizResults(answers: List<Answer>, onRetry: (List<Step>) -> Unit, onNew: () -> Unit, onDone: () -> Unit) {
    val right = answers.count { it.ok }
    val missed = answers.filter { !it.ok }
    val topics = remember { Topics.all().associateBy { it.id } }
    val clip = LocalClipboardManager.current
    var copied by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(24.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                BouncyIn { Mascot(110.dp, if (answers.isNotEmpty() && right * 10 >= answers.size * 7) Mood.HAPPY else Mood.NEUTRAL) }
            }
            Spacer(Modifier.height(12.dp))
            Text("$right / ${answers.size}", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 44.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(
                if (answers.isEmpty()) "No answers recorded" else "${Math.round(100f * right / answers.size)}% right",
                color = C.Dim, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(20.dp))
            SectionTitle("By topic")
            Spacer(Modifier.height(8.dp))
            answers.groupBy { it.section }.forEach { (sec, list) ->
                val t = topics[sec] ?: return@forEach
                val m = masteryOf(t)
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("${list.count { it.ok }} of ${list.size} this time", color = C.Dim, fontSize = 13.sp)
                    }
                    LevelChip(m)
                }
            }
            val lessons = missed.mapNotNull { it.lesson }.distinct().mapNotNull { Content.node(it) }
            if (lessons.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                SectionTitle("Study on your computer")
                Spacer(Modifier.height(4.dp))
                Text("The lessons behind the questions you missed. Tap one to copy its link.", color = C.Dim, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                lessons.forEach { n ->
                    Raised(Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(14.dp), onClick = { clip.setText(AnnotatedString(webLesson(n.id))); copied = n.id }) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(n.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(Content.chapterOf(n.id)?.let { topics[it.id]?.courseTitle + " · " + topics[it.id]?.name } ?: "", color = C.Dim, fontSize = 12.sp)
                            }
                            Text(if (copied == n.id) "Copied" else "Copy link", color = C.Lavender, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (missed.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                SectionTitle("What you missed")
                Spacer(Modifier.height(8.dp))
                missed.forEach { AnswerCard(it, startOpen = false) }
            }
            Spacer(Modifier.height(16.dp))
        }
        Column(Modifier.fillMaxWidth().background(C.Bar).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val again = remember { missed.mapNotNull { stepAgain(it) } }
            if (again.isNotEmpty()) Chunky("Retry the ${again.size} missed") { onRetry(again) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { SecondaryButton("Done", onClick = onDone) }
                Box(Modifier.weight(1f)) { SecondaryButton("New quiz", onClick = onNew) }
            }
        }
    }
}

/** One recorded answer: the question, your answer and, when opened, the right answer and the explanation. */
@Composable
fun AnswerCard(a: Answer, startOpen: Boolean = false) {
    val v = remember(a) { viewOf(a) } ?: return
    var open by remember { mutableStateOf(startOpen) }
    Raised(Modifier.fillMaxWidth().padding(vertical = 5.dp), shape = RoundedCornerShape(16.dp), onClick = { open = !open }) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(if (a.ok) Icons.Rounded.Check else Icons.Rounded.Close, null, tint = if (a.ok) C.Green else C.RedStrong, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(v.kind + " · " + (Topics.byId(a.section)?.name ?: ""), color = C.Dim, fontSize = 12.sp)
                    RichText(v.prompt, 15.sp, 21.sp)
                }
            }
            if (open) {
                if (v.code != null) { Spacer(Modifier.height(10.dp)); CodeBlock(v.code) }
                Spacer(Modifier.height(10.dp))
                Text(AnnotatedString("You answered: ") + md(if (v.kind == "Build" || v.kind == "Fix the code") "`${a.given}`" else a.given), color = if (a.ok) C.Green else C.Red, fontSize = 14.sp)
                if (!a.ok) Text(AnnotatedString("Right answer: ") + md(if (v.kind == "Build" || v.kind == "Fix the code") "`${v.right}`" else v.right), color = C.Green, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(8.dp))
                if (v.kind == "Puzzle") MarkdownBlock(v.explanation) else RichText(v.explanation, 14.sp, 21.sp, color = C.Dim)
                Text(SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(a.t)) + " · " + (a.ms / 1000) + " s", color = C.Faint, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            } else {
                Text("Tap to see the answer", color = C.Faint, fontSize = 12.sp, modifier = Modifier.padding(start = 32.dp, top = 4.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- the Progress tab

@Composable
fun ProgressScreen(onTopic: (Topic) -> Unit, onSession: (QuizSession) -> Unit, onQuiz: (List<Topic>) -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val topics = remember(QuizLog.answers.size) { Topics.all() }
    val mastery = remember(QuizLog.answers.size) { topics.associate { it.id to masteryOf(it) } }
    val all = QuizLog.answers
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        Header("Progress", "${all.size} answer${if (all.size == 1) "" else "s"} in ${QuizLog.sessions.size} quiz${if (QuizLog.sessions.size == 1) "" else "zes"}")
        Row(Modifier.fillMaxWidth().background(C.Bar).padding(horizontal = 16.dp).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Topics", tab == 0) { tab = 0 }
            Chip("History", tab == 1) { tab = 1 }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(14.dp))
            if (tab == 0) {
                SessionChart()
                val revise = reviseNext()
                if (revise.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Raised(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Overline("Revise next", C.Yellow)
                            Text(revise.joinToString(", ") { it.first.name }, color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp))
                            Spacer(Modifier.height(12.dp))
                            Chunky("Quiz these") { onQuiz(revise.map { it.first }) }
                        }
                    }
                }
                topics.groupBy { it.course }.forEach { (_, list) ->
                    Spacer(Modifier.height(18.dp))
                    SectionTitle(list.first().courseTitle)
                    Spacer(Modifier.height(6.dp))
                    list.forEach { t ->
                        val m = mastery.getValue(t.id)
                        Column(Modifier.fillMaxWidth().clickable { onTopic(t) }.padding(vertical = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(t.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                LevelChip(m)
                            }
                            Spacer(Modifier.height(6.dp))
                            MasteryBar(m)
                            Text(
                                if (m.n == 0) "Not quizzed yet" else "${m.accuracy}% right · ${m.n} answer${if (m.n == 1) "" else "s"} · ${m.seenItems} of ${m.totalItems} questions seen · last ${ago(m.last)}",
                                color = C.Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            } else {
                if (QuizLog.sessions.isEmpty()) Text("No quizzes yet. Your sessions and every answer will show up here.", color = C.Dim, fontSize = 15.sp)
                QuizLog.sessions.reversed().forEach { s ->
                    Raised(Modifier.fillMaxWidth().padding(vertical = 5.dp), shape = RoundedCornerShape(16.dp), onClick = { onSession(s) }) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(SimpleDateFormat("EEE d MMM, HH:mm", Locale.getDefault()).format(Date(s.t)), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(s.sections.mapNotNull { id -> topics.firstOrNull { it.id == id }?.name }.joinToString(", "), color = C.Dim, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(10.dp))
                            Text("${s.right}/${s.n}", color = if (s.right * 10 >= s.n * 7) C.Green else if (s.right * 2 >= s.n) C.Yellow else C.RedStrong, fontFamily = F.mono, style = noLiga, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

/** Accuracy of the last 14 sessions as bars, with the 70% line. */
@Composable
private fun SessionChart() {
    val last = QuizLog.sessions.takeLast(14)
    Raised(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Overline("Last ${last.size} quizzes")
            Spacer(Modifier.height(10.dp))
            if (last.isEmpty()) {
                Text("Take a quiz to see your scores here.", color = C.Dim, fontSize = 14.sp)
            } else {
                Canvas(Modifier.fillMaxWidth().height(110.dp)) {
                    val n = 14
                    val gap = 6.dp.toPx()
                    val bw = (size.width - gap * (n - 1)) / n
                    val y70 = size.height * 0.3f
                    drawLine(C.Faint, Offset(0f, y70), Offset(size.width, y70), 1.dp.toPx())
                    last.forEachIndexed { i, s ->
                        val f = if (s.n == 0) 0f else s.right.toFloat() / s.n
                        val h = (size.height * f).coerceAtLeast(3.dp.toPx())
                        val c = if (f >= 0.7f) C.Green else if (f >= 0.5f) C.Yellow else C.RedStrong
                        drawRoundRect(c, Offset(i * (bw + gap), size.height - h), Size(bw, h), CornerRadius(4.dp.toPx()))
                    }
                }
                Text("The line is 70%.", color = C.Faint, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

@Composable
fun TopicDetail(t: Topic, onBack: () -> Unit, onQuiz: () -> Unit) {
    val m = remember(QuizLog.answers.size) { masteryOf(t) }
    val recent = remember(QuizLog.answers.size) { QuizLog.answers.filter { it.section == t.id }.sortedByDescending { it.t }.take(20) }
    val nodes = Content.chapters.firstOrNull { it.id == t.id }?.nodes.orEmpty().filter { !it.boss }
    val clip = LocalClipboardManager.current
    var copied by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        Header(t.name, t.courseTitle, onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfileStat(Icons.Rounded.TrackChanges, levelColor(m.level), m.level.label, "LEVEL", Modifier.weight(1f))
                ProfileStat(Icons.Rounded.Check, C.Green, if (m.n == 0) "–" else "${m.accuracy}%", "RIGHT", Modifier.weight(1f))
                ProfileStat(Icons.Rounded.Bolt, C.Yellow, "${m.n}", "ANSWERS", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "${m.seenItems} of ${m.totalItems} written questions seen" + (if (t.families.isNotEmpty()) ", plus endless generated ones" else "") + ". Last quizzed ${ago(m.last)}.",
                color = C.Dim, fontSize = 13.sp,
            )
            Spacer(Modifier.height(18.dp))
            SectionTitle("Lessons")
            Text("Tap a lesson to copy its link and study it on your computer.", color = C.Dim, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            nodes.forEach { n ->
                val lm = masteryOfLesson(n.id)
                Column(Modifier.fillMaxWidth().clickable { clip.setText(AnnotatedString(webLesson(n.id))); copied = n.id }.padding(vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(n.title, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Text(if (copied == n.id) "Copied" else if (lm.n == 0) "–" else "${lm.accuracy}% of ${lm.n}", color = if (copied == n.id) C.Lavender else C.Dim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(5.dp))
                    MasteryBar(lm)
                }
            }
            Spacer(Modifier.height(18.dp))
            SectionTitle("Recent answers")
            Spacer(Modifier.height(6.dp))
            if (recent.isEmpty()) Text("None yet.", color = C.Dim, fontSize = 14.sp)
            recent.forEach { AnswerCard(it) }
            Spacer(Modifier.height(16.dp))
        }
        Box(Modifier.fillMaxWidth().background(C.Bar).padding(horizontal = 16.dp, vertical = 12.dp)) { Chunky("Quiz this topic", onClick = onQuiz) }
    }
}

@Composable
fun SessionDetail(s: QuizSession, onBack: () -> Unit) {
    val list = remember(s.id) { QuizLog.answers.filter { it.session == s.id } }
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        Header("${s.right} / ${s.n} right", SimpleDateFormat("EEEE d MMMM yyyy, HH:mm", Locale.getDefault()).format(Date(s.t)), onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(12.dp))
            list.forEach { AnswerCard(it) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ---------------------------------------------------------------- the Profile tab

@Composable
fun QuizProfile(store: Store) {
    val ctx = LocalContext.current
    var goal by remember { mutableIntStateOf(QuizPrefs.goal(ctx)) }
    var armed by remember { mutableStateOf(false) }
    val all = QuizLog.answers
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        Header("Profile")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfileStat(Icons.Rounded.Bolt, C.Yellow, "${all.size}", "ANSWERED", Modifier.weight(1f))
                ProfileStat(Icons.Rounded.Check, C.Green, if (all.isEmpty()) "–" else "${Math.round(100f * all.count { it.ok } / all.size)}%", "RIGHT", Modifier.weight(1f))
                ProfileStat(Icons.Rounded.LocalFireDepartment, C.Streak, "${QuizLog.bestStreak(goal)}", "BEST STREAK", Modifier.weight(1f))
            }
            Spacer(Modifier.height(22.dp))
            SectionTitle("Settings", Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Raised(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Overline("Daily goal")
                    Text("Questions to answer each day", color = Color.White, fontSize = 17.sp, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (g in listOf(10, 20, 30, 50)) {
                            val on = goal == g
                            Raised(
                                Modifier.weight(1f), face = if (on) C.Purple else C.Option, edge = if (on) C.PurpleEdge else C.CardEdge,
                                shape = RoundedCornerShape(14.dp), depth = 4.dp, onClick = { goal = g; QuizPrefs.setGoal(ctx, g) },
                            ) {
                                Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                    Text("$g", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            SoundCard()
            Spacer(Modifier.height(14.dp))
            ReminderCard()
            Spacer(Modifier.height(14.dp))
            BackupCard()
            Spacer(Modifier.height(14.dp))
            Raised(Modifier.fillMaxWidth(), onClick = { if (armed) { QuizLog.clear(); store.reset(); armed = false } else armed = true }) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Refresh, null, tint = C.Lavender, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(14.dp))
                    Text(if (armed) "Tap again to erase every answer" else "Erase my answers and progress", color = if (armed) C.Red else Color.White, fontSize = 17.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Learn on your computer: ghaith-hamdi1.github.io/cpp-training/courses.html", color = C.Dim, fontSize = 13.sp)
            Spacer(Modifier.height(14.dp))
            About()
            Spacer(Modifier.height(24.dp))
        }
    }
}
