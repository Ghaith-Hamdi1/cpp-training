package com.cppquiz.domain

import androidx.compose.runtime.Immutable

enum class QuestionKind(val label: String) {
    OUTPUT("Guess the output"),
    CONCEPT("Concept"),
    BUG("Spot the bug"),
    TRUE_FALSE("True or false"),
    COMPILE("Will it compile?"),
}

/** A multiple-choice question. [options] are in authoring order and [answer] indexes into them. */
@Immutable
data class Question(
    val id: String,
    val kind: QuestionKind,
    val topic: String,
    val prompt: String,
    val code: String?,
    val options: List<String>,
    val answer: Int,
    val explanation: String,
    val sec: String? = null,
)

/** Tap the code snippets in order. [extra] are the decoys. */
@Immutable
data class BuildExercise(
    val id: String,
    val topic: String,
    val prompt: String,
    val answer: List<String>,
    val extra: List<String>,
    val explanation: String,
) {
    val answerText: String get() = answer.joinToString(" ").replace(" ;", ";")
}

/** One line of a program is wrong: type it again. [line] is 0-based. */
@Immutable
data class FixExercise(
    val id: String,
    val topic: String,
    val prompt: String,
    val code: String,
    val line: Int,
    val accept: List<String>,
    val explanation: String,
    val hint: String?,
)

/** What a CppQuiz puzzle program does, by the standard. */
enum class PuzzleResult(val code: String, val label: String) {
    PRINTS("OK", "It prints:"),
    COMPILE_ERROR("CE", "It does not compile"),
    UNDEFINED("UD", "Undefined behavior"),
    UNSPECIFIED("US", "Unspecified or implementation-defined");

    companion object {
        fun of(code: String) = entries.firstOrNull { it.code == code } ?: PRINTS
    }
}

@Immutable
data class Puzzle(
    val id: String,
    val difficulty: Int,
    val result: PuzzleResult,
    val answer: String,
    val code: String,
    val hint: String,
    val explanation: String,
) {
    /** The right answer in words, as the answer log records it. */
    val answerText: String
        get() = if (result == PuzzleResult.PRINTS) "It prints: " + answer.ifEmpty { "(nothing)" } else result.label
}

@Immutable
data class PuzzleLicense(val name: String, val url: String, val credit: String, val source: String, val changes: String)

/** One box of memory in a step-through: a variable in a frame ("main()") or an object elsewhere ("heap"). */
@Immutable
data class TraceBox(val group: String, val label: String, val value: String, val to: String?) {
    val key: String get() = "$group:$label"
}

@Immutable
data class TraceFrame(val line: Int, val say: String, val boxes: List<TraceBox>, val out: String)

@Immutable
data class Trace(val title: String, val code: String, val frames: List<TraceFrame>)

/** One step of a lesson as authored: text to read, an exercise, or a step-through. */
@Immutable
sealed interface LessonStep {
    data class Explain(val text: String, val code: String?) : LessonStep
    data class Item(val id: String) : LessonStep
    data class Walk(val trace: Trace) : LessonStep
}

@Immutable
data class Lesson(
    val id: String,
    val title: String,
    val intro: List<String>,
    /** The exercises of the lesson, in order. */
    val items: List<String>,
    val steps: List<LessonStep>,
    /** A challenge lesson made of CppQuiz puzzles. */
    val boss: Boolean,
    val sectionId: String,
    val courseId: String,
)

/** A section of a course (a "chapter" in the asset file); it is also a quiz topic. */
@Immutable
data class Section(
    val id: String,
    val courseId: String,
    val title: String,
    val description: String,
    val lessons: List<Lesson>,
) {
    /** The title without its "3. " number. */
    val name: String get() = title.replace(NUMBER_PREFIX, "")
}

private val NUMBER_PREFIX = Regex("""^\d+\.\s*""")

@Immutable
data class Course(val id: String, val title: String, val blurb: String, val sections: List<Section>) {
    val lessons: List<Lesson> get() = sections.flatMap { it.lessons }
}

/** Book pages for a lesson section, shown after a wrong answer. */
@Immutable
data class ReadMore(val title: String, val refs: List<String>)

enum class ItemKind { QUESTION, BUILD, FIX, PUZZLE, GENERATED }

/** Everything the app teaches, loaded once from the assets and never changed. */
@Immutable
class Catalog(
    val courses: List<Course>,
    questions: List<Question>,
    builds: List<BuildExercise>,
    fixes: List<FixExercise>,
    puzzles: List<Puzzle>,
    val families: List<Family>,
    val puzzleLicense: PuzzleLicense,
    private val readMore: Map<String, ReadMore> = emptyMap(),
) {
    private val questionById = questions.associateBy { it.id }
    private val buildById = builds.associateBy { it.id }
    private val fixById = fixes.associateBy { it.id }
    private val puzzleById = puzzles.associateBy { it.id }
    private val courseById = courses.associateBy { it.id }
    val sections: List<Section> = courses.flatMap { it.sections }
    private val sectionById = sections.associateBy { it.id }
    val lessons: List<Lesson> = sections.flatMap { it.lessons }
    private val lessonById = lessons.associateBy { it.id }
    private val lessonOfItem: Map<String, Lesson> = buildMap { lessons.forEach { l -> l.items.forEach { putIfAbsent(it, l) } } }
    private val familyById = families.associateBy { it.id }

    fun question(id: String): Question? = questionById[id]
    fun build(id: String): BuildExercise? = buildById[id]
    fun fix(id: String): FixExercise? = fixById[id]
    fun puzzle(id: String): Puzzle? = puzzleById[id]
    fun course(id: String): Course? = courseById[id]
    fun section(id: String): Section? = sectionById[id]
    fun lesson(id: String): Lesson? = lessonById[id]
    fun family(id: String): Family? = familyById[id]
    fun lessonOf(itemId: String): Lesson? = lessonOfItem[itemId]

    fun kindOf(id: String): ItemKind? = when {
        id.startsWith("fam:") -> if (family(id.split(':').getOrNull(1) ?: "") != null) ItemKind.GENERATED else null
        id in puzzleById -> ItemKind.PUZZLE
        id in fixById -> ItemKind.FIX
        id in buildById -> ItemKind.BUILD
        id in questionById -> ItemKind.QUESTION
        else -> null
    }

    /** The section and lesson an item belongs to, as the answer log records them. */
    fun placeOf(id: String): Pair<String, String?> {
        if (id.startsWith("fam:")) return (family(id.split(':')[1])?.section ?: "") to null
        val lesson = lessonOf(id)
        return (lesson?.sectionId ?: "") to lesson?.id
    }

    /** Every section as a quiz topic: its items that still exist, and its question families. */
    val topics: List<Topic> by lazy {
        courses.flatMap { c ->
            c.sections.map { s ->
                Topic(
                    s.id, c.id, c.title, s.title,
                    s.lessons.flatMap { it.items }.filter { kindOf(it) != null }.distinct(),
                    families.filter { it.section == s.id },
                )
            }
        }
    }

    fun topic(id: String): Topic? = topics.firstOrNull { it.id == id }

    /** Book sections behind the wrongly answered questions, at most [limit]. */
    fun readMoreFor(wrongIds: List<String>, limit: Int = 3): List<ReadMore> =
        wrongIds.mapNotNull { id -> question(id)?.sec?.let { id.substringBefore(":") + ":" + it } }
            .distinct().mapNotNull { readMore[it] }.take(limit)
}

/** A quiz topic: one section of a course, with its items and its question families. */
@Immutable
data class Topic(
    val id: String,
    val courseId: String,
    val courseTitle: String,
    val title: String,
    val items: List<String>,
    val families: List<Family>,
) {
    val name: String get() = title.replace(NUMBER_PREFIX, "")
}
