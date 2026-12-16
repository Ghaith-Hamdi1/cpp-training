package com.cppquiz

import com.cppquiz.domain.Answer
import com.cppquiz.domain.Days
import com.cppquiz.domain.Exercise
import com.cppquiz.domain.Exercises
import com.cppquiz.domain.Family
import com.cppquiz.domain.Generator
import com.cppquiz.domain.InMemoryEndless
import com.cppquiz.domain.Level
import com.cppquiz.domain.Mastery
import com.cppquiz.domain.PuzzleResult
import com.cppquiz.domain.QuizPicker
import com.cppquiz.domain.Streaks
import com.cppquiz.domain.Understanding
import com.cppquiz.domain.mistakesToReview
import com.cppquiz.domain.retake
import com.cppquiz.domain.variantFromId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone
import kotlin.random.Random

private const val DAY = 86_400_000L
private val UTC = TimeZone.getTimeZone("UTC")
private const val NOW = 20_000 * DAY + 12 * 3_600_000L
private val days = Days(UTC) { NOW }

private fun ans(id: String, ok: Boolean, t: Long = NOW, sec: String = "f-expr") = Answer(t, 1, id, sec, null, ok, "", 0)

class MasteryTest {
    @Test fun emptyIsNew() {
        val m = Mastery.of(emptyList(), 5, days)
        assertEquals(Level.NEW, m.level)
        assertEquals(0.75f, m.need, 0f)
    }

    @Test fun fewAnswersAreJustStarted() {
        assertEquals(Level.FEW, Mastery.of(listOf(ans("a", true), ans("b", true)), 5, days).level)
    }

    @Test fun scoreIsPulledToHalfUntilEightAnswers() {
        // four right answers: raw 1.0, confidence 0.5, so 0.75
        val m = Mastery.of(List(4) { ans("a$it", true, NOW - it) }, 10, days)
        assertEquals(0.75f, m.score, 1e-4f)
        assertEquals(Level.GOOD, m.level)
    }

    @Test fun strongNeedsEightAnswers() {
        val m = Mastery.of(List(10) { ans("a$it", true, NOW - it) }, 10, days)
        assertEquals(Level.STRONG, m.level)
        assertEquals(100, m.accuracy)
    }

    @Test fun recentAnswersWeighMore() {
        val oldWrongNewRight = List(8) { ans("a$it", it < 4, NOW - it * 1000L) }
        val oldRightNewWrong = List(8) { ans("a$it", it >= 4, NOW - it * 1000L) }
        assertTrue(Mastery.of(oldWrongNewRight, 8, days).score > Mastery.of(oldRightNewWrong, 8, days).score)
    }

    @Test fun twoWeeksMakesItRusty() {
        val m = Mastery.of(List(5) { ans("a$it", true, NOW - 15 * DAY) }, 5, days)
        assertTrue(m.rusty)
        assertFalse(Mastery.of(List(5) { ans("a$it", true, NOW - 3 * DAY) }, 5, days).rusty)
    }
}

class StreakTest {
    private fun on(day: Int, n: Int) = List(n) { ans("x$day$it", true, NOW - day * DAY) }

    @Test fun countsDaysThatMetTheGoal() {
        val log = on(0, 10) + on(1, 10) + on(2, 10) + on(4, 10)
        assertEquals(3, Streaks.current(log, 10, days))
        assertEquals(3, Streaks.best(log, 10, days))
    }

    @Test fun todayNotDoneYetKeepsYesterdaysStreak() {
        val log = on(0, 3) + on(1, 10) + on(2, 10)
        assertEquals(2, Streaks.current(log, 10, days))
        assertEquals(3, Streaks.answeredOn(log, days.today(), days))
    }

    @Test fun lastDaysOldestFirst() {
        assertEquals(listOf(2, 0, 5), Streaks.lastDays(on(2, 2) + on(0, 5), 3, days))
    }
}

class GeneratorTest {
    @Test fun neverRepeatsAndEveryAnswerIsAnOption() = runBlocking {
        val c = realContent().load()
        val mem = InMemoryEndless()
        val gen = Generator(c.families, mem, Random(1))
        val ids = HashSet<String>()
        repeat(60) {
            val v = gen.next()
            assertTrue(v.answer in v.options)
            assertEquals(v.options.size, v.options.distinct().size)
            assertTrue("repeated ${v.id}", ids.add(v.id + v.family.id))
            assertEquals(v.answer, v.family.output(v.combo, v.set))
        }
    }

    @Test fun rebuildsAVariantFromItsId() = runBlocking {
        val c = realContent().load()
        val v = Generator(c.families, InMemoryEndless(), Random(3)).next()
        val again = variantFromId(v.id, c::family, Random(9))!!
        assertEquals(v.code, again.code)
        assertEquals(v.answer, again.answer)
        assertTrue(again.answer in again.options)
    }

    @Test fun compileErrorIsShownInWords() {
        assertEquals("It does not compile", com.cppquiz.domain.showOutput(Family.COMPILE_ERROR))
        assertEquals("(prints nothing)", com.cppquiz.domain.showOutput(""))
        assertEquals("1↵2", com.cppquiz.domain.showOutput("1\n2"))
    }
}

class PickerTest {
    @Test fun buildsTheRequestedCountWithoutRepeats() = runBlocking {
        val c = realContent().load()
        val u = Understanding.of(emptyList(), c, days)
        val quiz = QuizPicker(c.topics, c, emptyList(), u, InMemoryEndless(), NOW, Random(5)).build(30)
        assertEquals(30, quiz.size)
        assertEquals(30, quiz.map { it.id }.distinct().size)
    }

    @Test fun staysInTheChosenTopics() = runBlocking {
        val c = realContent().load()
        val topic = c.topic("f-expr")!!
        val u = Understanding.of(emptyList(), c, days)
        val quiz = QuizPicker(listOf(topic), c, emptyList(), u, InMemoryEndless(), NOW, Random(5)).build(10)
        quiz.forEach { ex ->
            val sec = if (ex.id.startsWith("fam:")) c.family(ex.id.split(':')[1])!!.section else c.placeOf(ex.id).first
            assertEquals("f-expr", sec)
        }
    }

    @Test fun wrongAnswersComeBackForReview() = runBlocking {
        val c = realContent().load()
        val log = listOf(ans("f-arith:2", false, NOW - 10), ans("f-arith:3", false, NOW - 5), ans("f-arith:3", true, NOW))
        assertEquals(listOf("f-arith:2"), mistakesToReview(log, c).map { it.id })
        val ex = retake(log[0], c, Random(1)) as Exercise.Choice
        assertEquals(ex.question.options[ex.question.answer], ex.options[ex.correct])
    }
}

class ExerciseRulesTest {
    @Test fun fixIgnoresSpacingThatDoesNotMatter() {
        assertEquals("int x=a+b;", Exercises.normCode("  int   x = a + b ;"))
        assertEquals("unsigned int", Exercises.normCode("unsigned   int"))
    }

    @Test fun puzzleNeedsTheExactOutput() = runBlocking {
        val c = realContent().load()
        val p = c.puzzle("pz:24")!!
        assertTrue(Exercises.puzzleCorrect(p, PuzzleResult.PRINTS, " 0 "))
        assertFalse(Exercises.puzzleCorrect(p, PuzzleResult.PRINTS, "1"))
        assertFalse(Exercises.puzzleCorrect(p, PuzzleResult.UNDEFINED, ""))
    }

    @Test fun lessonStepsKeepTheAuthoredOrder() = runBlocking {
        val c = realContent().load()
        val l = c.lesson("f-arith")!!
        val steps = Exercises.lessonSteps(l, c, Random(1))
        assertNotNull(steps.firstOrNull())
        assertEquals(l.items, steps.filterIsInstance<com.cppquiz.domain.PlayStep.Do>().map { it.exercise.id })
    }
}
