package com.cppquiz

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** One lesson node on the path: info slides first, then the items (question or build exercise ids). */
data class Node(
    val id: String, val title: String, val intro: List<String>, val items: List<String>,
    val cardIds: List<String> = emptyList(),
    /** For authored lessons: explain steps and items in their order. Empty means intro, then items. */
    val steps: List<NodeStep> = emptyList(),
    val boss: Boolean = false,
)

/** One step of an authored lesson: an explanation (with optional code) or an item id. */
data class NodeStep(val info: String? = null, val code: String? = null, val item: String? = null, val trace: Trace? = null)

/** Fix the code: [line] (0-based) of [code] is typed in again; any of [accept] is right (spacing is ignored). */
data class FixExercise(
    val topic: String, val prompt: String, val code: String, val line: Int,
    val accept: List<String>, val explanation: String, val hint: String?,
)

/** A course: an ordered list of chapters (its sections). */
data class Course(val id: String, val title: String, val blurb: String, val chapterIds: List<String>)

/** A CppQuiz.org puzzle: [result] is OK (it prints [answer]), CE, UD (undefined) or US (unspecified). */
data class Puzzle(
    val id: String, val difficulty: Int, val result: String, val answer: String,
    val code: String, val hint: String, val explanation: String,
)

/** The licence under which the puzzles are used. */
data class PuzzleLicense(val name: String, val url: String, val credit: String, val source: String, val changes: String)

/** A book section to read for a lesson section the learner got wrong. */
data class Deeper(val title: String, val rows: List<String>)

/** A recap flashcard from a lesson's cheat sheet. */
data class RecapCard(val id: String, val question: String, val answer: String)

data class Chapter(val id: String, val title: String, val nodes: List<Node>, val ready: Boolean, val course: String = "", val desc: String = "")

/**
 * The course. Chapters, nodes and questions come from assets/content.json, generated from the site by
 * tools/export-android-content.mjs. The hand-written chapter on virtual functions is added as the last
 * nodes of the OOP chapter.
 */
object Content {
    var chapters: List<Chapter> = emptyList(); private set
    private var questionById: Map<String, Question> = emptyMap()
    private var buildById: Map<String, BuildExercise> = emptyMap()
    private var fixById: Map<String, FixExercise> = emptyMap()
    private var cardById: Map<String, RecapCard> = emptyMap()
    private var books: Map<String, String> = emptyMap()
    private var puzzleById: Map<String, Puzzle> = emptyMap()
    var puzzleLicense = PuzzleLicense("", "", "", "", ""); private set
    private var sections: Map<String, Pair<String, List<Triple<String, String, String>>>> = emptyMap()

    var courses: List<Course> = emptyList(); private set

    /** The course the Learn tab shows; set by MainActivity from the saved choice. */
    var currentCourse by androidx.compose.runtime.mutableStateOf("fundamentals")

    fun course(id: String): Course? = courses.firstOrNull { it.id == id }
    fun chaptersOf(courseId: String): List<Chapter> = chapters.filter { it.course == courseId }
    fun courseOf(nodeId: String): String? = chapterOf(nodeId)?.course

    /** The chapters of the current course. */
    val readyChapters: List<Chapter> get() = chaptersOf(currentCourse).ifEmpty { chapters.filter { it.ready } }
    /** Every node of every course, for practice and reviews. */
    val allNodes: List<Node> get() = chapters.flatMap { it.nodes }
    val readyNodes: List<Node> get() = readyChapters.flatMap { it.nodes }
    val allItems: List<String> get() = allNodes.flatMap { it.items }

    fun question(id: String): Question = questionById.getValue(id)
    fun build(id: String): BuildExercise? = buildById[id]
    fun fix(id: String): FixExercise? = fixById[id]
    fun card(id: String): RecapCard? = cardById[id]
    fun allCards(): List<RecapCard> = cardById.values.toList()
    fun puzzle(id: String): Puzzle? = puzzleById[id]
    fun chapterOf(nodeId: String): Chapter? = chapters.firstOrNull { c -> c.nodes.any { it.id == nodeId } }
    fun node(nodeId: String): Node? = chapters.firstNotNullOfOrNull { c -> c.nodes.firstOrNull { it.id == nodeId } }

    fun load(context: Context) {
        val text = context.assets.open("content.json").bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        val qs = HashMap<String, Question>()
        val arr = root.getJSONArray("questions")
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            qs[o.getString("id")] = Question(
                type = QType.valueOf(o.getString("type")),
                topic = o.getString("topic"),
                prompt = o.getString("prompt"),
                code = if (o.has("code")) o.getString("code") else null,
                options = o.getJSONArray("options").strings(),
                answer = o.getInt("answer"),
                explanation = o.getString("explanation"),
                sec = if (o.has("sec")) o.getString("sec") else null,
            )
        }
        questionById = qs
        val bs = HashMap<String, BuildExercise>()
        val barr = root.getJSONArray("builds")
        for (i in 0 until barr.length()) {
            val o = barr.getJSONObject(i)
            bs[o.getString("id")] = BuildExercise(
                o.getString("topic"), o.getString("prompt"),
                o.getJSONArray("answer").strings(), o.getJSONArray("extra").strings(), o.getString("explanation"),
            )
        }
        buildById = bs
        val farr = root.optJSONArray("fixes")
        fixById = if (farr == null) emptyMap() else (0 until farr.length()).map { farr.getJSONObject(it) }.associate { o ->
            o.getString("id") to FixExercise(
                o.getString("topic"), o.getString("prompt"), o.getString("code"), o.getInt("line"),
                o.getJSONArray("accept").strings(), o.getString("explanation"), o.optString("hint").ifEmpty { null },
            )
        }
        val carr = root.getJSONArray("cards")
        cardById = (0 until carr.length()).map { carr.getJSONObject(it) }.associate {
            it.getString("id") to RecapCard(it.getString("id"), it.getString("q"), it.getString("a"))
        }

        val pz = JSONObject(context.assets.open("puzzles.json").bufferedReader().use { it.readText() })
        val lic = pz.getJSONObject("license")
        puzzleLicense = PuzzleLicense(
            lic.getString("name"), lic.getString("url"), lic.getString("credit"),
            lic.getString("source"), lic.getString("changes"),
        )
        val parr = pz.getJSONArray("puzzles")
        puzzleById = (0 until parr.length()).map { parr.getJSONObject(it) }.associate {
            val id = "pz:" + it.getInt("id")
            id to Puzzle(
                id, it.getInt("difficulty"), it.getString("result"), it.getString("answer"),
                it.getString("code"), it.getString("hint"), it.getString("explanation"),
            )
        }

        val rm = root.getJSONObject("readMore")
        val bk = rm.getJSONObject("books")
        books = bk.keys().asSequence().associateWith { bk.getString(it) }
        val sec = rm.getJSONObject("sections")
        sections = sec.keys().asSequence().associateWith { key ->
            val o = sec.getJSONObject(key)
            val rows = o.getJSONArray("r")
            o.getString("t") to (0 until rows.length()).map { i ->
                val r = rows.getJSONArray(i)
                Triple(r.getString(0), r.getString(1), r.getString(2))
            }
        }

        val chs = root.getJSONArray("chapters")
        chapters = (0 until chs.length()).map { ci ->
            val c = chs.getJSONObject(ci)
            val nodes = c.getJSONArray("nodes")
            var list = (0 until nodes.length()).map { ni ->
                val n = nodes.getJSONObject(ni)
                val st = n.optJSONArray("steps")
                Node(
                    n.getString("id"), n.getString("title"), n.getJSONArray("intro").strings(),
                    n.getJSONArray("items").strings(), n.getJSONArray("cards").strings(),
                    steps = if (st == null) emptyList() else (0 until st.length()).map { k ->
                        val o = st.getJSONObject(k)
                        NodeStep(o.optString("info").ifEmpty { null }, o.optString("code").ifEmpty { null }, o.optString("item").ifEmpty { null }, o.optJSONObject("trace")?.let { Trace.parse(it) })
                    },
                    boss = n.optBoolean("boss"),
                )
            }
            Chapter(c.getString("id"), c.getString("title"), list, c.getBoolean("ready"), c.optString("course"), c.optString("desc"))
        }
        val cs = root.getJSONArray("courses")
        courses = (0 until cs.length()).map { cs.getJSONObject(it) }.map { o ->
            val ids = o.getJSONArray("chapters").strings()
            Course(o.getString("id"), o.getString("title"), o.getString("blurb"), ids)
        }
    }

    /** Book sections for the lesson sections behind the wrongly answered items, at most [limit]. */
    fun deeper(wrongIds: List<String>, limit: Int = 3): List<Deeper> {
        val keys = wrongIds.mapNotNull { id ->
            val s = questionById[id]?.sec ?: return@mapNotNull null
            id.substringBefore(":") + ":" + s
        }.distinct().filter { it in sections }.take(limit)
        return keys.map { k ->
            val (title, rows) = sections.getValue(k)
            Deeper(title, rows.take(2).map { (book, label, pages) ->
                val name = (books[book] ?: book).substringBefore(" (")
                "$name: $label (PDF pages $pages)"
            })
        }
    }

    private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
}

