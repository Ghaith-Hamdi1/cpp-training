package com.cppquiz.feature.play

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cppquiz.app.AppContainer
import com.cppquiz.data.AnswerLogRepository
import com.cppquiz.domain.Answer
import com.cppquiz.domain.Catalog
import com.cppquiz.domain.Exercise
import com.cppquiz.domain.Exercises
import com.cppquiz.domain.ItemKind
import com.cppquiz.domain.PlayStep
import com.cppquiz.domain.QuizPicker
import com.cppquiz.domain.QuizSession
import com.cppquiz.domain.ReadMore
import com.cppquiz.domain.mistakesToReview
import com.cppquiz.domain.retake
import com.cppquiz.domain.variantFromId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

/** What a session plays. */
sealed interface PlaySource {
    data class Lesson(val lessonId: String) : PlaySource
    data class Quiz(val topics: List<String>, val count: Int) : PlaySource
    data class Mistakes(val limit: Int) : PlaySource
    data class Puzzles(val count: Int) : PlaySource
}

@Immutable
data class Summary(
    val total: Int,
    val right: Int,
    val wrong: List<Answer>,
    val readMore: List<ReadMore>,
    val seconds: Long,
    /** For a lesson: the next lesson in its course, if any. */
    val nextLessonId: String? = null,
    val nextLessonTitle: String? = null,
)

@Immutable
data class PlayState(
    val loading: Boolean = true,
    val title: String = "",
    val steps: List<PlayStep> = emptyList(),
    val index: Int = 0,
    val summary: Summary? = null,
    /** Nothing to play: no items match (an empty mistakes list, say). */
    val empty: Boolean = false,
) {
    val step: PlayStep? get() = steps.getOrNull(index)
    val progress: Float get() = if (steps.isEmpty()) 0f else index / steps.size.toFloat()
    /** Exercises answered so far and in total, not counting reading steps. */
    val exerciseCount: Int get() = steps.count { it is PlayStep.Do }
}

/**
 * Runs a lesson or a quiz. The seed, the position, the items and the answers live in [SavedStateHandle], so the
 * session comes back as it was after rotation or process death, with the same shuffles.
 */
class PlayViewModel(
    private val c: AppContainer,
    private val handle: SavedStateHandle,
    val source: PlaySource,
) : ViewModel() {
    val mode: PlayMode = if (source is PlaySource.Lesson) PlayMode.LESSON else PlayMode.QUIZ

    private val _state = MutableStateFlow(PlayState())
    val state: StateFlow<PlayState> = _state.asStateFlow()

    private val seed: Long = handle.get<Long>(SEED) ?: Random.nextLong().also { handle[SEED] = it }
    private val sessionId: Long = handle.get<Long>(SESSION) ?: System.currentTimeMillis().also { handle[SESSION] = it }
    private val answers = ArrayList<Answer>(handle.get<ArrayList<String>>(ANSWERS).orEmpty().mapNotNull(AnswerLogRepository::parseAnswer))
    private val results = LinkedHashMap<String, Boolean>().apply {
        handle.get<ArrayList<String>>(RESULTS).orEmpty().forEach { put(it.substringBeforeLast('|'), it.endsWith("|1")) }
    }
    private var retriesAdded: Boolean = handle[RETRIES] ?: false
    private var stepShownAt = System.currentTimeMillis()
    private lateinit var catalog: Catalog

    init {
        viewModelScope.launch { start() }
    }

    private suspend fun start() {
        c.awaitReady()
        catalog = c.catalog()
        val rnd = Random(seed)
        val (title, base) = when (source) {
            is PlaySource.Lesson -> {
                val lesson = catalog.lesson(source.lessonId)
                (lesson?.title ?: "Lesson") to (lesson?.let { Exercises.lessonSteps(it, catalog, rnd) } ?: emptyList())
            }
            else -> titleOf(source) to itemIds(rnd).mapNotNull { exerciseFor(it, rnd) }.map<Exercise, PlayStep> { PlayStep.Do(it) }
        }
        // the retries a lesson had already added before the process was stopped
        val retries = if (retriesAdded) retrySteps(base, rnd) else emptyList()
        val steps = base + retries
        val index = (handle.get<Int>(INDEX) ?: 0).coerceIn(0, (steps.size - 1).coerceAtLeast(0))
        _state.value = PlayState(
            loading = false, title = title, steps = steps, index = index, empty = steps.none { it is PlayStep.Do } && source !is PlaySource.Lesson,
            summary = if (handle.get<Boolean>(DONE) == true) summary() else null,
        )
        stepShownAt = System.currentTimeMillis()
    }

    private fun titleOf(s: PlaySource) = when (s) {
        is PlaySource.Quiz -> "Quiz"
        is PlaySource.Mistakes -> "Review mistakes"
        is PlaySource.Puzzles -> "CppQuiz puzzles"
        is PlaySource.Lesson -> "Lesson"
    }

    /** The items of a quiz, picked once and then kept in the saved state. */
    private suspend fun itemIds(rnd: Random): List<String> {
        handle.get<ArrayList<String>>(IDS)?.let { return it }
        val log = c.log.state.value.answers
        val understanding = c.understanding.filterNotNull().first()
        val ids = when (source) {
            is PlaySource.Quiz -> {
                val topics = catalog.topics.filter { it.id in source.topics }.ifEmpty { catalog.topics }
                QuizPicker(topics, catalog, log, understanding, c.endless, c.days.now(), rnd).build(source.count).map { it.id }
            }
            is PlaySource.Mistakes -> mistakesToReview(log, catalog).take(source.limit).map { it.id }
            is PlaySource.Puzzles -> {
                val seen = log.filter { it.id.startsWith("pz:") }.groupBy { it.id }.mapValues { (_, l) -> l.maxBy { it.t } }
                // never-tried puzzles first, then the ones last missed
                catalog.lessons.flatMap { it.items }.filter { it.startsWith("pz:") }.distinct()
                    .sortedBy { id -> seen[id]?.let { if (it.ok) 2 else 1 } ?: 0 }
                    .let { list -> list.groupBy { seen[it]?.let { a -> if (a.ok) 2 else 1 } ?: 0 }.toSortedMap().values.flatMap { it.shuffled(rnd) } }
                    .take(source.count)
            }
            is PlaySource.Lesson -> emptyList()
        }
        handle[IDS] = ArrayList(ids)
        return ids
    }

    private fun exerciseFor(id: String, rnd: Random): Exercise? {
        if (id.startsWith("fam:")) {
            val last = c.log.state.value.answers.lastOrNull { it.id == id && it.options != null }
            if (last != null) return retake(last, catalog, rnd)
            return variantFromId(id, catalog::family, rnd)?.let(Exercises::generated)
        }
        return Exercises.of(id, catalog, rnd)
    }

    private fun retrySteps(base: List<PlayStep>, rnd: Random): List<PlayStep> =
        base.filterIsInstance<PlayStep.Do>()
            .filter { results[it.exercise.id] == false && it.exercise !is Exercise.PuzzleQ }
            .mapNotNull { exerciseFor(it.exercise.id, rnd) }
            .map { PlayStep.Do(it, retry = true) }

    /** The learner answered an exercise for the first time: keep it for the log. */
    fun attempt(step: PlayStep.Do, a: Attempt) {
        if (step.retry) return
        val ex = step.exercise
        val (section, lesson) = catalog.placeOf(ex.id)
        val gen = (ex as? Exercise.Choice)?.generated
        val now = System.currentTimeMillis()
        val answer = Answer(
            t = now, session = sessionId, id = ex.id,
            section = section.ifEmpty { gen?.family?.section ?: "" },
            lesson = (source as? PlaySource.Lesson)?.lessonId ?: lesson,
            ok = a.ok, given = a.given, ms = now - stepShownAt,
            code = if (gen != null) ex.question.code else null,
            right = if (gen != null) ex.options[ex.correct] else null,
            options = if (gen != null) ex.options else null,
        )
        answers.removeAll { it.id == ex.id }
        answers += answer
        handle[ANSWERS] = ArrayList(answers.map(AnswerLogRepository::encode))
    }

    /** Continue from the current step. [firstOk] is the first try's result for an exercise. */
    fun next(firstOk: Boolean? = null) {
        val s = _state.value
        val step = s.step
        if (step is PlayStep.Do && firstOk != null) {
            val id = step.exercise.id
            results[id] = if (step.retry) (results[id] == true || firstOk) else firstOk
            handle[RESULTS] = ArrayList(results.map { (k, v) -> k + "|" + if (v) "1" else "0" })
        }
        var steps = s.steps
        if (mode == PlayMode.LESSON && s.index + 1 >= steps.size && !retriesAdded) {
            retriesAdded = true
            handle[RETRIES] = true
            steps = steps + retrySteps(steps, Random(seed + 1))
        }
        if (s.index + 1 < steps.size) {
            handle[INDEX] = s.index + 1
            stepShownAt = System.currentTimeMillis()
            _state.update { it.copy(steps = steps, index = s.index + 1) }
        } else {
            finish()
        }
    }

    private fun finish() {
        if (handle.get<Boolean>(DONE) == true) return
        handle[DONE] = true
        val list = answers.toList()
        viewModelScope.launch {
            if (list.isNotEmpty()) {
                val session = QuizSession(
                    sessionId, System.currentTimeMillis(), list.size, list.count { it.ok },
                    list.map { it.section }.filter { it.isNotEmpty() }.distinct(),
                    (source as? PlaySource.Lesson)?.lessonId,
                )
                c.record(list, session)
            }
            if (source is PlaySource.Lesson) {
                c.settings.finishLesson(source.lessonId, results.filterKeys { catalog.kindOf(it) != ItemKind.PUZZLE })
            }
            _state.update { it.copy(summary = summary()) }
        }
    }

    private fun summary(): Summary {
        val wrong = answers.filter { !it.ok }
        val next = (source as? PlaySource.Lesson)?.let { src ->
            val lesson = catalog.lesson(src.lessonId)
            val all = lesson?.let { catalog.course(it.courseId)?.lessons }.orEmpty()
            all.getOrNull(all.indexOfFirst { it.id == src.lessonId } + 1)
        }
        return Summary(
            total = answers.size, right = answers.count { it.ok }, wrong = wrong,
            readMore = catalog.readMoreFor(wrong.map { it.id }),
            seconds = ((answers.maxOfOrNull { it.t } ?: sessionId) - sessionId).coerceAtLeast(0) / 1000,
            nextLessonId = next?.id, nextLessonTitle = next?.title,
        )
    }

    private companion object {
        const val SEED = "seed"
        const val SESSION = "session"
        const val INDEX = "index"
        const val ANSWERS = "answers"
        const val RESULTS = "results"
        const val RETRIES = "retries"
        const val IDS = "ids"
        const val DONE = "done"
    }
}
