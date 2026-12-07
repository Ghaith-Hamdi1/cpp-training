package com.cppquiz

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.TimeZone
import kotlin.math.pow
import kotlin.random.Random

// ---------------------------------------------------------------- what is recorded

/**
 * One answer given in a quiz. [id] is the item (a question, build, fix or puzzle id from the courses) or, for a
 * generated question, "fam:<family>:<switches>:<names>"; generated questions also keep their [code], [right] answer
 * and [options], since they exist nowhere else.
 */
data class Answer(
    val t: Long, val session: Long, val id: String, val section: String, val lesson: String?,
    val ok: Boolean, val given: String, val ms: Long,
    val code: String? = null, val right: String? = null, val options: List<String>? = null,
)

/** One quiz session: when, how many questions, how many right, and the topics it covered. */
data class QuizSession(val id: Long, val t: Long, val n: Int, val right: Int, val sections: List<String>)

/** The answer log and the sessions, kept as JSON lines in the app's files so nothing is ever lost or overwritten. */
object QuizLog {
    private var dir: File? = null
    val answers = mutableStateListOf<Answer>()
    val sessions = mutableStateListOf<QuizSession>()

    private fun f(name: String) = File(dir!!, name)

    fun load(c: Context) {
        dir = c.filesDir
        answers.clear(); sessions.clear()
        f("answers.jsonl").takeIf { it.exists() }?.forEachLine { l -> runCatching { answers += answerOf(JSONObject(l)) } }
        f("sessions.jsonl").takeIf { it.exists() }?.forEachLine { l -> runCatching { sessions += sessionOf(JSONObject(l)) } }
    }

    fun save(new: List<Answer>, session: QuizSession, c: Context) {
        if (new.isEmpty()) return
        f("answers.jsonl").appendText(new.joinToString("") { json(it).toString() + "\n" })
        f("sessions.jsonl").appendText(json(session).toString() + "\n")
        answers += new
        sessions += session
        // today's count for the reminder and the streak
        val p = c.getSharedPreferences("cppquiz", Context.MODE_PRIVATE)
        p.edit().putLong("qDay", today()).putInt("qToday", answeredToday()).apply()
    }

    fun clear() {
        dir?.let { f("answers.jsonl").delete(); f("sessions.jsonl").delete() }
        answers.clear(); sessions.clear()
    }

    /** Both files as text, for the progress backup. */
    fun files(): Map<String, String> = listOf("answers.jsonl", "sessions.jsonl").associateWith { n -> dir?.let { f(n).takeIf { it.exists() }?.readText() } ?: "" }

    fun restore(files: Map<String, String>, c: Context) {
        dir = c.filesDir
        files.forEach { (n, text) -> if (n == "answers.jsonl" || n == "sessions.jsonl") f(n).writeText(text) }
        load(c)
    }

    private fun json(a: Answer) = JSONObject().put("t", a.t).put("s", a.session).put("id", a.id).put("sec", a.section).put("ok", a.ok)
        .put("a", a.given).put("ms", a.ms).apply {
            a.lesson?.let { put("les", it) }
            a.code?.let { put("code", it) }
            a.right?.let { put("right", it) }
            a.options?.let { put("opts", JSONArray(it)) }
        }

    private fun answerOf(o: JSONObject) = Answer(
        o.getLong("t"), o.getLong("s"), o.getString("id"), o.getString("sec"), o.optString("les").ifEmpty { null },
        o.getBoolean("ok"), o.optString("a"), o.optLong("ms"),
        o.optString("code").ifEmpty { null }, if (o.has("right")) o.getString("right") else null,
        o.optJSONArray("opts")?.let { a -> (0 until a.length()).map { a.getString(it) } },
    )

    private fun json(s: QuizSession) = JSONObject().put("id", s.id).put("t", s.t).put("n", s.n).put("right", s.right).put("secs", JSONArray(s.sections))
    private fun sessionOf(o: JSONObject) = QuizSession(
        o.getLong("id"), o.getLong("t"), o.getInt("n"), o.getInt("right"),
        o.getJSONArray("secs").let { a -> (0 until a.length()).map { a.getString(it) } },
    )

    fun dayOf(t: Long) = (t + TimeZone.getDefault().getOffset(t)) / 86_400_000L
    fun today() = dayOf(System.currentTimeMillis())
    fun answeredToday(): Int { val d = today(); return answers.count { dayOf(it.t) == d } }

    /** Days in a row (ending today, or yesterday if today is not done yet) with at least [goal] answers. */
    fun streak(goal: Int): Int {
        val perDay = answers.groupingBy { dayOf(it.t) }.eachCount()
        var d = today()
        if ((perDay[d] ?: 0) < goal) d--
        var n = 0
        while ((perDay[d] ?: 0) >= goal) { n++; d-- }
        return n
    }

    fun bestStreak(goal: Int): Int {
        val days = answers.groupingBy { dayOf(it.t) }.eachCount().filter { it.value >= goal }.keys.sorted()
        var best = 0; var run = 0; var prev = Long.MIN_VALUE
        for (d in days) { run = if (d == prev + 1) run + 1 else 1; best = maxOf(best, run); prev = d }
        return best
    }
}

// ---------------------------------------------------------------- topics and how well each one is known

/** A quiz topic: one section of a course, with its items and the generated-question families that belong to it. */
class Topic(val id: String, val course: String, val courseTitle: String, val title: String, val items: List<String>, val families: List<Family>) {
    val name get() = title.replace(Regex("""^\d+\.\s*"""), "")
}

object Topics {
    fun all(): List<Topic> = Content.courses.flatMap { c ->
        c.chapterIds.mapNotNull { id -> Content.chapters.firstOrNull { it.id == id } }.map { ch ->
            Topic(ch.id, c.id, c.title, ch.title, ch.nodes.flatMap { it.items }.filter { stepKind(it) != null }, Families.all.filter { it.section == ch.id })
        }
    }
    fun byId(id: String) = all().firstOrNull { it.id == id }
}

/** The kind of an item, or null if it no longer exists in the content. */
fun stepKind(id: String): String? = when {
    id.startsWith("fam:") -> "generated"
    Content.puzzle(id) != null -> "puzzle"
    Content.fix(id) != null -> "fix"
    Content.build(id) != null -> "build"
    runCatching { Content.question(id) }.isSuccess -> "question"
    else -> null
}

enum class Level(val label: String) { NEW("Not quizzed"), FEW("Just started"), WEAK("Weak"), SHAKY("Shaky"), GOOD("Good"), STRONG("Strong") }

/**
 * How well a topic (or a lesson) is known, from its answers: recent answers count most (each older answer weighs
 * 0.9 of the one after it, over the last 40), and the score is pulled towards 50% until there are 8 answers.
 */
class Mastery(val n: Int, val right: Int, val score: Float, val last: Long?, val seenItems: Int, val totalItems: Int) {
    val level: Level get() = when {
        n == 0 -> Level.NEW
        n < 3 -> Level.FEW
        score >= 0.85f && n >= 8 -> Level.STRONG
        score >= 0.68f -> Level.GOOD
        score >= 0.48f -> Level.SHAKY
        else -> Level.WEAK
    }
    val accuracy: Int get() = if (n == 0) 0 else Math.round(100f * right / n)
    /** Not quizzed for two weeks. */
    val rusty: Boolean get() = last != null && QuizLog.today() - QuizLog.dayOf(last) >= 14
    /** How much the topic needs practice, 0 to 1: weak, unknown or rusty topics come first. */
    val need: Float get() = when {
        n == 0 -> 0.75f
        else -> ((1f - score) + if (rusty) 0.25f else 0f).coerceIn(0.05f, 1f)
    }

    companion object {
        fun of(list: List<Answer>, totalItems: Int): Mastery {
            if (list.isEmpty()) return Mastery(0, 0, 0f, null, 0, totalItems)
            val recent = list.sortedBy { it.t }.takeLast(40)
            var w = 0.0; var s = 0.0
            recent.reversed().forEachIndexed { k, a -> val wk = 0.9.pow(k); w += wk; if (a.ok) s += wk }
            val raw = (s / w).toFloat()
            val conf = (list.size / 8f).coerceAtMost(1f)
            return Mastery(list.size, list.count { it.ok }, raw * conf + 0.5f * (1 - conf), list.maxOf { it.t },
                list.filter { !it.id.startsWith("fam:") }.map { it.id }.distinct().size, totalItems)
        }
    }
}

fun masteryOf(topic: Topic): Mastery = Mastery.of(QuizLog.answers.filter { it.section == topic.id }, topic.items.size)
fun masteryOfLesson(nodeId: String): Mastery = Mastery.of(QuizLog.answers.filter { it.lesson == nodeId }, Content.node(nodeId)?.items?.size ?: 0)

/** The topics to revise next: weak or rusty ones with enough answers to judge, weakest first. */
fun reviseNext(limit: Int = 3): List<Pair<Topic, Mastery>> = Topics.all().map { it to masteryOf(it) }
    .filter { (_, m) -> m.n >= 3 && (m.level == Level.WEAK || m.level == Level.SHAKY || m.rusty) }
    .sortedByDescending { it.second.need }.take(limit)

/** Where each item stands: when it was last answered and whether that answer was right. */
private class ItemState(val last: Long, val lastOk: Boolean, val wrongs: Int)

// ---------------------------------------------------------------- picking the questions

/** The section and lesson an item belongs to. */
fun placeOf(id: String): Pair<String, String?> {
    if (id.startsWith("fam:")) return (Families.all.firstOrNull { it.id == id.split(':')[1] }?.section ?: "") to null
    val node = Content.allNodes.firstOrNull { id in it.items }
    return (node?.let { Content.chapterOf(it.id)?.id } ?: "") to node?.id
}

/**
 * Builds a quiz of [count] questions from [topics]: topics that need practice are picked more often, and within a
 * topic, items never seen or last answered wrong come first, then the ones not seen for longest. Topics with
 * question families also mix in generated questions, never one already seen, so the supply never runs out.
 */
class QuizPicker(private val topics: List<Topic>, private val endless: EndlessStore, private val rnd: Random = Random(System.nanoTime())) {
    private val state: Map<String, ItemState> = QuizLog.answers.groupBy { it.id }.mapValues { (_, l) ->
        val last = l.maxBy { it.t }
        ItemState(last.t, last.ok, l.count { !it.ok })
    }
    private val generators = HashMap<String, Generator>()

    fun build(count: Int): List<Step> {
        if (topics.isEmpty()) return emptyList()
        val need = topics.associate { it.id to masteryOf(it).need }
        val used = HashSet<String>()
        val perTopic = HashMap<String, Int>()
        val out = ArrayList<Step>()
        var guard = 0
        while (out.size < count && guard++ < count * 20) {
            val weights = topics.map { t -> (0.35f + need.getValue(t.id)) / (1f + (perTopic[t.id] ?: 0) * 0.8f) }
            val topic = weighted(topics, weights) ?: break
            val step = pickIn(topic, used) ?: continue
            used += step.id
            perTopic[topic.id] = (perTopic[topic.id] ?: 0) + 1
            out += step
        }
        return out
    }

    private fun pickIn(t: Topic, used: Set<String>): Step? {
        val now = System.currentTimeMillis()
        val free = t.items.filter { it !in used }
        val unseen = free.count { it !in state }
        // generated questions: always available in topics with families, more often once the written ones are well known
        val famShare = when {
            t.families.isEmpty() -> 0f
            free.isEmpty() -> 1f
            unseen > free.size / 2 -> 0.25f
            else -> 0.45f
        }
        if (rnd.nextFloat() < famShare) generated(t)?.let { return it }
        if (free.isEmpty()) return null
        val w = free.map { id ->
            val s = state[id]
            when {
                s == null -> 3f
                !s.lastOk -> 4f + s.wrongs
                else -> 0.4f + ((now - s.last) / 86_400_000f).coerceAtMost(30f) / 5f
            }
        }
        val id = weighted(free, w) ?: return null
        return stepFor(id, rnd)
    }

    /** A generated question from one of the topic's families, shown like any multiple-choice question. */
    private fun generated(t: Topic): Step? {
        val gen = generators.getOrPut(t.id) { Generator(t.families, endless, rnd) }
        val v = runCatching { gen.next() }.getOrNull() ?: return null
        val fam = v.family
        val opts = v.options.map { showOutput(it) }
        val q = Question(QType.OUTPUT, fam.topic, fam.question, v.code, opts, v.options.indexOf(v.answer), fam.explainFor(v.set))
        val id = "fam:${fam.id}:${v.combo.joinToString(".")}:${v.set}"
        return Step.Quiz(RunQ(id, q, q.options, q.answer))
    }

    private fun <T> weighted(list: List<T>, w: List<Float>): T? {
        val total = w.sum()
        if (list.isEmpty() || total <= 0f) return null
        var r = rnd.nextFloat() * total
        list.forEachIndexed { i, x -> r -= w[i]; if (r <= 0f) return x }
        return list.last()
    }
}

// ---------------------------------------------------------------- reading an answer back

/** What a recorded answer was about: the question, its code, the right answer and the explanation. */
class AnswerView(val prompt: String, val code: String?, val right: String, val explanation: String, val kind: String)

fun viewOf(a: Answer): AnswerView? {
    val id = a.id
    return runCatching {
        when {
            id.startsWith("fam:") -> {
                val fam = Families.all.firstOrNull { it.id == id.split(':')[1] }
                val set = id.substringAfterLast(':').toIntOrNull() ?: 0
                AnswerView(fam?.question ?: "What does this print?", a.code, a.right ?: "", fam?.explainFor(set.coerceIn(0, (fam.nameSets - 1).coerceAtLeast(0))) ?: "", "Generated")
            }
            Content.puzzle(id) != null -> {
                val p = Content.puzzle(id)!!
                AnswerView("According to the C++ standard, what happens when this program runs?", p.code,
                    if (p.result == "OK") "It prints: " + p.answer.ifEmpty { "(nothing)" } else PUZZLE_RESULTS.first { it.first == p.result }.second, p.explanation, "Puzzle")
            }
            Content.fix(id) != null -> { val f = Content.fix(id)!!; AnswerView(f.prompt, f.code, f.accept.first(), f.explanation, "Fix the code") }
            Content.build(id) != null -> { val b = Content.build(id)!!; AnswerView(b.prompt, null, b.answer.joinToString(" ").replace(" ;", ";"), b.explanation, "Build") }
            else -> { val q = Content.question(id); AnswerView(q.prompt, q.code, q.options[q.answer], q.explanation, q.type.label) }
        }
    }.getOrNull()
}

/** The web course's address for a lesson, to study it on the computer. */
fun webLesson(nodeId: String) = "https://ghaith-hamdi1.github.io/cpp-training/courses.html#lesson=" + java.net.URLEncoder.encode(nodeId, "UTF-8")
