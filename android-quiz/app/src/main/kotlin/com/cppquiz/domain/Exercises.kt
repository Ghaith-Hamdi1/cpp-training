package com.cppquiz.domain

import androidx.compose.runtime.Immutable
import kotlin.random.Random

/** Something to answer, ready to show: options and tiles are already shuffled for this run. */
@Immutable
sealed interface Exercise {
    val id: String

    /** A multiple-choice or true/false question. [generated] is set for a question made from a family. */
    data class Choice(
        override val id: String,
        val question: Question,
        val options: List<String>,
        val correct: Int,
        val generated: Variant? = null,
    ) : Exercise

    data class Build(override val id: String, val exercise: BuildExercise, val tiles: List<String>) : Exercise
    data class Fix(override val id: String, val exercise: FixExercise) : Exercise
    data class PuzzleQ(override val id: String, val puzzle: Puzzle) : Exercise
}

/** One screen of a lesson or quiz. [retry] marks a missed exercise asked again at the end of a lesson. */
@Immutable
sealed interface PlayStep {
    val key: String

    data class Explain(val text: String, val code: String?, override val key: String) : PlayStep
    data class Walk(val trace: Trace, override val key: String) : PlayStep
    data class Do(val exercise: Exercise, val retry: Boolean = false) : PlayStep {
        override val key: String get() = exercise.id + if (retry) "#retry" else ""
    }
}

object Exercises {
    /** The exercise for an item id, or null when the item no longer exists. */
    fun of(id: String, catalog: Catalog, rnd: Random): Exercise? {
        catalog.puzzle(id)?.let { return Exercise.PuzzleQ(id, it) }
        catalog.fix(id)?.let { return Exercise.Fix(id, it) }
        catalog.build(id)?.let { return Exercise.Build(id, it, (it.answer + it.extra).shuffled(rnd)) }
        val q = catalog.question(id) ?: return null
        return choice(q, rnd)
    }

    /** True/false keeps its order; other questions get their options shuffled. */
    fun choice(q: Question, rnd: Random): Exercise.Choice {
        if (q.kind == QuestionKind.TRUE_FALSE) return Exercise.Choice(q.id, q, q.options, q.answer)
        val order = q.options.indices.shuffled(rnd)
        return Exercise.Choice(q.id, q, order.map { q.options[it] }, order.indexOf(q.answer))
    }

    /** A generated question shown like any multiple-choice question. */
    fun generated(v: Variant): Exercise.Choice {
        val fam = v.family
        val q = Question(
            v.id, QuestionKind.OUTPUT, fam.topic, fam.question, v.code,
            v.options.map(::showOutput), v.options.indexOf(v.answer), fam.explainFor(v.set),
        )
        return Exercise.Choice(v.id, q, q.options, q.answer, v)
    }

    /** The steps of a lesson in order: explanations, step-throughs and exercises. */
    fun lessonSteps(lesson: Lesson, catalog: Catalog, rnd: Random): List<PlayStep> {
        val out = ArrayList<PlayStep>()
        lesson.intro.forEachIndexed { i, text -> out += PlayStep.Explain(text, null, "intro$i") }
        val steps = lesson.steps.ifEmpty { lesson.items.map { LessonStep.Item(it) } }
        steps.forEachIndexed { i, s ->
            when (s) {
                is LessonStep.Explain -> out += PlayStep.Explain(s.text, s.code, "explain$i")
                is LessonStep.Walk -> out += PlayStep.Walk(s.trace, "walk$i")
                is LessonStep.Item -> of(s.id, catalog, rnd)?.let { out += PlayStep.Do(it) }
            }
        }
        return out
    }

    /** What a recorded answer was about, to show it again: the question, its code, the right answer and why. */
    fun review(a: Answer, catalog: Catalog): AnswerView? {
        val id = a.id
        if (id.startsWith("fam:")) {
            val fam = catalog.family(id.split(':')[1])
            val set = id.substringAfterLast(':').toIntOrNull() ?: 0
            return AnswerView(fam?.question ?: "What does this print?", a.code, a.right ?: "", fam?.explainFor(set) ?: "", "Generated")
        }
        catalog.puzzle(id)?.let { return AnswerView("According to the C++ standard, what happens when this program runs?", it.code, it.answerText, it.explanation, "CppQuiz puzzle", markdown = true) }
        catalog.fix(id)?.let { return AnswerView(it.prompt, it.code, it.accept.first(), it.explanation, "Fix the code") }
        catalog.build(id)?.let { return AnswerView(it.prompt, null, it.answerText, it.explanation, "Build the code") }
        catalog.question(id)?.let { return AnswerView(it.prompt, it.code, it.options[it.answer], it.explanation, it.kind.label) }
        return null
    }

    /** Spacing-insensitive code comparison: a space survives only between two word characters. */
    fun normCode(s: String): String {
        val t = s.trim().replace(Regex("\\s+"), " ")
        fun w(c: Char) = c.isLetterOrDigit() || c == '_'
        val out = StringBuilder()
        t.forEachIndexed { i, c ->
            if (c != ' ') out.append(c) else if (i > 0 && i < t.length - 1 && w(t[i - 1]) && w(t[i + 1])) out.append(' ')
        }
        return out.toString()
    }

    fun fixAccepted(f: FixExercise, typed: String): Boolean = f.accept.any { normCode(it) == normCode(typed) }

    fun puzzleCorrect(p: Puzzle, result: PuzzleResult, typed: String): Boolean =
        result == p.result && (p.result != PuzzleResult.PRINTS || typed.trim() == p.answer.trim())
}

@Immutable
data class AnswerView(
    val prompt: String,
    val code: String?,
    val right: String,
    val explanation: String,
    val kind: String,
    val markdown: Boolean = false,
)

/**
 * Builds a quiz from [topics]: topics that need practice are picked more often, and within a topic, items never seen
 * or last answered wrong come first, then the ones not seen for longest. Topics with question families also mix in
 * generated questions, never one already seen, so the supply never runs out.
 */
class QuizPicker(
    private val topics: List<Topic>,
    private val catalog: Catalog,
    answers: List<Answer>,
    private val understanding: Understanding,
    private val memory: EndlessMemory,
    private val now: Long,
    private val rnd: Random,
) {
    private class ItemState(val last: Long, val lastOk: Boolean, val wrongs: Int)

    private val state: Map<String, ItemState> = answers.groupBy { it.id }.mapValues { (_, l) ->
        val last = l.maxBy { it.t }
        ItemState(last.t, last.ok, l.count { !it.ok })
    }
    private val generators = HashMap<String, Generator>()

    fun build(count: Int): List<Exercise> {
        if (topics.isEmpty()) return emptyList()
        val need = topics.associate { it.id to understanding.topic(it.id).need }
        val used = HashSet<String>()
        val perTopic = HashMap<String, Int>()
        val out = ArrayList<Exercise>()
        var guard = 0
        while (out.size < count && guard++ < count * 20) {
            val weights = topics.map { t -> (0.35f + need.getValue(t.id)) / (1f + (perTopic[t.id] ?: 0) * 0.8f) }
            val topic = weighted(topics, weights) ?: break
            val ex = pickIn(topic, used) ?: continue
            used += ex.id
            perTopic[topic.id] = (perTopic[topic.id] ?: 0) + 1
            out += ex
        }
        return out
    }

    private fun pickIn(t: Topic, used: Set<String>): Exercise? {
        val free = t.items.filter { it !in used }
        val unseen = free.count { it !in state }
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
        return Exercises.of(id, catalog, rnd)
    }

    private fun generated(t: Topic): Exercise? {
        val gen = generators.getOrPut(t.id) { Generator(t.families, memory, rnd) }
        val v = runCatching { gen.next() }.getOrNull() ?: return null
        return Exercises.generated(v)
    }

    private fun <T> weighted(list: List<T>, w: List<Float>): T? {
        val total = w.sum()
        if (list.isEmpty() || total <= 0f) return null
        var r = rnd.nextFloat() * total
        list.forEachIndexed { i, x -> r -= w[i]; if (r <= 0f) return x }
        return list.last()
    }
}

/** The answers to review: for every item whose last answer was wrong, that answer, most recent first. */
fun mistakesToReview(answers: List<Answer>, catalog: Catalog): List<Answer> =
    answers.groupBy { it.id }
        .mapNotNull { (_, l) -> l.maxBy { it.t }.takeIf { !it.ok && catalog.kindOf(it.id) != null } }
        .filter { !it.id.startsWith("fam:") || (it.code != null && it.right != null && it.options != null) }
        .sortedByDescending { it.t }

/** Asks a missed item again; a generated question comes back from what the log kept of it. */
fun retake(a: Answer, catalog: Catalog, rnd: Random): Exercise? {
    if (!a.id.startsWith("fam:")) return Exercises.of(a.id, catalog, rnd)
    val fam = catalog.family(a.id.split(':')[1]) ?: return null
    val opts = a.options ?: return null
    val right = a.right ?: return null
    val set = a.id.substringAfterLast(':').toIntOrNull() ?: 0
    val shuffled = opts.shuffled(rnd)
    val q = Question(a.id, QuestionKind.OUTPUT, fam.topic, fam.question, a.code, shuffled, shuffled.indexOf(right).coerceAtLeast(0), fam.explainFor(set))
    return Exercise.Choice(a.id, q, q.options, q.answer)
}
