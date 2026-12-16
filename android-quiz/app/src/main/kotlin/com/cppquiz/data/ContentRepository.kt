package com.cppquiz.data

import android.content.res.AssetManager
import com.cppquiz.domain.BuildExercise
import com.cppquiz.domain.Catalog
import com.cppquiz.domain.Course
import com.cppquiz.domain.Family
import com.cppquiz.domain.FamilyParam
import com.cppquiz.domain.FamilySwitch
import com.cppquiz.domain.FixExercise
import com.cppquiz.domain.Lesson
import com.cppquiz.domain.LessonStep
import com.cppquiz.domain.Puzzle
import com.cppquiz.domain.PuzzleLicense
import com.cppquiz.domain.PuzzleResult
import com.cppquiz.domain.Question
import com.cppquiz.domain.QuestionKind
import com.cppquiz.domain.ReadMore
import com.cppquiz.domain.Section
import com.cppquiz.domain.SwitchValue
import com.cppquiz.domain.Trace
import com.cppquiz.domain.TraceBox
import com.cppquiz.domain.TraceFrame
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import java.io.InputStream

val AppJson = Json {
    ignoreUnknownKeys = true
    isLenient = false
}

/** Loads the course content from the assets once, off the main thread. */
class ContentRepository(
    private val open: (String) -> InputStream,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    constructor(assets: AssetManager) : this({ name -> assets.open(name) })

    private val _catalog = MutableStateFlow<Catalog?>(null)
    val catalog: StateFlow<Catalog?> = _catalog.asStateFlow()
    private val lock = Mutex()

    suspend fun load(): Catalog = lock.withLock {
        _catalog.value ?: withContext(io) {
            coroutineScope {
                val content = async { open("content.json").use { AppJson.decodeFromStream<ContentFile>(it) } }
                val puzzles = async { open("puzzles.json").use { AppJson.decodeFromStream<PuzzleFile>(it) } }
                val families = async { open("families.json").use { AppJson.decodeFromStream<FamilyFile>(it) } }
                ContentMapper.catalog(content.await(), puzzles.await(), families.await())
            }
        }.also { _catalog.value = it }
    }
}

/** Turns the asset files into the app's immutable [Catalog]. */
object ContentMapper {
    fun catalog(c: ContentFile, p: PuzzleFile, f: FamilyFile): Catalog {
        val sectionsByCourse = c.chapters.groupBy { it.course }
        val chapterById = c.chapters.associateBy { it.id }
        val courses = c.courses.map { course ->
            val sections = course.chapters.mapNotNull { chapterById[it] }.ifEmpty { sectionsByCourse[course.id].orEmpty() }
            Course(course.id, course.title, course.blurb, sections.map { section(it, course.id) })
        }
        val books = c.readMore.books
        val readMore = c.readMore.sections.mapValues { (_, s) ->
            ReadMore(s.t, s.r.take(2).mapNotNull { row ->
                if (row.size < 3) return@mapNotNull null
                val name = (books[row[0]] ?: row[0]).substringBefore(" (")
                "$name: ${row[1]} (PDF pages ${row[2]})"
            })
        }
        return Catalog(
            courses = courses,
            questions = c.questions.map { q ->
                Question(
                    q.id, runCatching { QuestionKind.valueOf(q.type) }.getOrDefault(QuestionKind.CONCEPT), q.topic, q.prompt,
                    q.code, q.options, q.answer, q.explanation, q.sec,
                )
            },
            builds = c.builds.map { BuildExercise(it.id, it.topic, it.prompt, it.answer, it.extra, it.explanation) },
            fixes = c.fixes.map { FixExercise(it.id, it.topic, it.prompt, it.code, it.line, it.accept, it.explanation, it.hint?.ifEmpty { null }) },
            puzzles = p.puzzles.map {
                Puzzle("pz:${it.id}", it.difficulty, PuzzleResult.of(it.result), it.answer, it.code, it.hint, it.explanation)
            },
            families = f.families.map(::family),
            puzzleLicense = p.license.let { PuzzleLicense(it.name, it.url, it.credit, it.source, it.changes) },
            readMore = readMore,
        )
    }

    private fun section(ch: ChapterDto, courseId: String) = Section(
        ch.id, courseId, ch.title, ch.desc,
        ch.nodes.map { n ->
            Lesson(
                n.id, n.title, n.intro, n.items,
                n.steps.mapNotNull { s ->
                    when {
                        s.item != null -> LessonStep.Item(s.item)
                        s.trace != null -> LessonStep.Walk(trace(s.trace))
                        s.info != null || s.code != null -> LessonStep.Explain(s.info.orEmpty(), s.code)
                        else -> null
                    }
                },
                n.boss, ch.id, courseId,
            )
        },
    )

    private fun trace(t: TraceDto) = Trace(t.title, t.code, t.frames.map { f ->
        TraceFrame(f.line, f.say, f.boxes.map { TraceBox(it.g, it.l, it.v, it.to?.ifEmpty { null }) }, f.out)
    })

    private fun family(d: FamilyDto) = Family(
        d.id, d.course, d.section, d.topic, d.difficulty, d.question, d.body, d.main,
        d.switches.map { s -> FamilySwitch(s.name, s.label, s.values.map { SwitchValue(it.v, it.say) }) },
        d.names, d.explain, d.results,
        d.params.map { FamilyParam(it.name, it.values) }, d.paramSets,
    )
}
