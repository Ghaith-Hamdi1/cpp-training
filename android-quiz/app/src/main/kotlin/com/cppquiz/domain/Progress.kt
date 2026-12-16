package com.cppquiz.domain

import androidx.compose.runtime.Immutable
import java.util.TimeZone
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * One recorded answer. [id] is the item (a question, build, fix or puzzle id) or, for a generated question,
 * "fam:<family>:<switches>:<names>"; generated questions also keep their [code], [right] answer and [options],
 * since they exist nowhere else. The website reads and writes the same records.
 */
@Immutable
data class Answer(
    val t: Long,
    val session: Long,
    val id: String,
    val section: String,
    val lesson: String?,
    val ok: Boolean,
    val given: String,
    val ms: Long,
    val code: String? = null,
    val right: String? = null,
    val options: List<String>? = null,
)

/** One session: a quiz, or a lesson when [lesson] is set. */
@Immutable
data class QuizSession(
    val id: Long,
    val t: Long,
    val n: Int,
    val right: Int,
    val sections: List<String>,
    val lesson: String? = null,
)

/** What a quiz records when the answer is not known: it counts as a miss, so a lucky guess never inflates a score. */
const val DONT_KNOW = "Don't know"

/** Calendar days in the device's time zone. */
class Days(private val zone: TimeZone = TimeZone.getDefault(), private val clock: () -> Long = System::currentTimeMillis) {
    fun dayOf(t: Long): Long = Math.floorDiv(t + zone.getOffset(t), 86_400_000L)
    fun today(): Long = dayOf(clock())
    fun now(): Long = clock()
}

enum class Level(val label: String) {
    NEW("Not quizzed"),
    FEW("Just started"),
    WEAK("Weak"),
    SHAKY("Shaky"),
    GOOD("Good"),
    STRONG("Strong"),
}

/**
 * How well a topic or lesson is known, from its answers. Recent answers count most: each older answer weighs 0.9 of
 * the one after it, over the last 40. The score is pulled towards 50% until there are 8 answers. The website's
 * progress page uses the same numbers.
 */
@Immutable
data class Mastery(
    val n: Int,
    val right: Int,
    val score: Float,
    val last: Long?,
    val seenItems: Int,
    val totalItems: Int,
    /** Days since the last answer, or null if never answered. */
    val daysSince: Long?,
) {
    val level: Level
        get() = when {
            n == 0 -> Level.NEW
            n < 3 -> Level.FEW
            score >= 0.85f && n >= 8 -> Level.STRONG
            score >= 0.68f -> Level.GOOD
            score >= 0.48f -> Level.SHAKY
            else -> Level.WEAK
        }

    val accuracy: Int get() = if (n == 0) 0 else (100f * right / n).roundToInt()

    /** Not quizzed for two weeks. */
    val rusty: Boolean get() = daysSince != null && daysSince >= 14

    /** How much the topic needs practice, 0 to 1: weak, unknown or rusty topics come first. */
    val need: Float
        get() = if (n == 0) 0.75f else ((1f - score) + if (rusty) 0.25f else 0f).coerceIn(0.05f, 1f)

    /** The bar fill: accuracy while there are too few answers to judge, the score after. */
    val fill: Float get() = if (n == 0) 0f else if (level == Level.FEW) accuracy / 100f else score

    companion object {
        fun of(list: List<Answer>, totalItems: Int, days: Days): Mastery {
            if (list.isEmpty()) return Mastery(0, 0, 0f, null, 0, totalItems, null)
            val recent = list.sortedBy { it.t }.takeLast(40)
            var w = 0.0
            var s = 0.0
            recent.reversed().forEachIndexed { k, a ->
                val wk = 0.9.pow(k)
                w += wk
                if (a.ok) s += wk
            }
            val raw = (s / w).toFloat()
            val conf = (list.size / 8f).coerceAtMost(1f)
            val last = list.maxOf { it.t }
            return Mastery(
                list.size, list.count { it.ok }, raw * conf + 0.5f * (1 - conf), last,
                list.filter { !it.id.startsWith("fam:") }.map { it.id }.distinct().size, totalItems,
                days.today() - days.dayOf(last),
            )
        }
    }
}

/** Mastery of every topic and every lesson, computed once per change of the answer log. */
@Immutable
class Understanding(
    val byTopic: Map<String, Mastery>,
    val byLesson: Map<String, Mastery>,
    val overall: Mastery,
) {
    fun topic(id: String): Mastery = byTopic[id] ?: EMPTY
    fun lesson(id: String): Mastery = byLesson[id] ?: EMPTY

    /** The topics to revise next: weak or rusty ones with enough answers to judge, weakest first. */
    fun reviseNext(topics: List<Topic>, limit: Int = 3): List<Pair<Topic, Mastery>> =
        topics.map { it to topic(it.id) }
            .filter { (_, m) -> m.n >= 3 && (m.level == Level.WEAK || m.level == Level.SHAKY || m.rusty) }
            .sortedByDescending { it.second.need }
            .take(limit)

    companion object {
        private val EMPTY = Mastery(0, 0, 0f, null, 0, 0, null)

        fun of(answers: List<Answer>, catalog: Catalog, days: Days): Understanding {
            val bySection = answers.groupBy { it.section }
            val byLesson = answers.filter { it.lesson != null }.groupBy { it.lesson!! }
            val itemCount = catalog.topics.sumOf { it.items.size }
            return Understanding(
                catalog.topics.associate { t -> t.id to Mastery.of(bySection[t.id].orEmpty(), t.items.size, days) },
                catalog.lessons.associate { l -> l.id to Mastery.of(byLesson[l.id].orEmpty(), l.items.size, days) },
                Mastery.of(answers, itemCount, days),
            )
        }
    }
}

/** Daily goal and streak, counted in answers per day from the log. */
object Streaks {
    fun answeredOn(answers: List<Answer>, day: Long, days: Days): Int = answers.count { days.dayOf(it.t) == day }

    /** Days in a row (ending today, or yesterday if today is not done yet) with at least [goal] answers. */
    fun current(answers: List<Answer>, goal: Int, days: Days): Int {
        val perDay = answers.groupingBy { days.dayOf(it.t) }.eachCount()
        var d = days.today()
        if ((perDay[d] ?: 0) < goal) d--
        var n = 0
        while ((perDay[d] ?: 0) >= goal) { n++; d-- }
        return n
    }

    fun best(answers: List<Answer>, goal: Int, days: Days): Int {
        val met = answers.groupingBy { days.dayOf(it.t) }.eachCount().filter { it.value >= goal }.keys.sorted()
        var best = 0
        var run = 0
        var prev = Long.MIN_VALUE
        for (d in met) {
            run = if (d == prev + 1) run + 1 else 1
            best = maxOf(best, run)
            prev = d
        }
        return best
    }

    /** Answers per day over the last [n] days, oldest first. */
    fun lastDays(answers: List<Answer>, n: Int, days: Days): List<Int> {
        val perDay = answers.groupingBy { days.dayOf(it.t) }.eachCount()
        val today = days.today()
        return (n - 1 downTo 0).map { perDay[today - it] ?: 0 }
    }
}
