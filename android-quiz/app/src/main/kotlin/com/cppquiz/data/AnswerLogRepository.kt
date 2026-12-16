package com.cppquiz.data

import androidx.compose.runtime.Immutable
import com.cppquiz.domain.Answer
import com.cppquiz.domain.QuizSession
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File

@Immutable
data class LogState(val answers: List<Answer> = emptyList(), val sessions: List<QuizSession> = emptyList(), val loaded: Boolean = false)

/**
 * The answer log and the sessions, kept as JSON lines (answers.jsonl, sessions.jsonl) in the app's files. Lines are
 * only ever appended, so nothing is lost. The format is shared with the website's import and export, field for field.
 */
class AnswerLogRepository(private val dir: File, private val io: CoroutineDispatcher = Dispatchers.IO) {
    private val _state = MutableStateFlow(LogState())
    val state: StateFlow<LogState> = _state.asStateFlow()
    private val lock = Mutex()

    private fun file(name: String) = File(dir, name)

    suspend fun load() = lock.withLock {
        val s = withContext(io) { read() }
        _state.value = s
    }

    private fun read(): LogState {
        val answers = file(ANSWERS).takeIf { it.exists() }?.readLines().orEmpty().mapNotNull { parseAnswer(it) }
        val sessions = file(SESSIONS).takeIf { it.exists() }?.readLines().orEmpty().mapNotNull { parseSession(it) }
        return LogState(answers, sessions, loaded = true)
    }

    /** Appends a finished session and its answers. */
    suspend fun record(answers: List<Answer>, session: QuizSession) {
        if (answers.isEmpty()) return
        lock.withLock {
            withContext(io) {
                dir.mkdirs()
                file(ANSWERS).appendText(answers.joinToString("") { encode(it) + "\n" })
                file(SESSIONS).appendText(encode(session) + "\n")
            }
            val s = _state.value
            _state.value = s.copy(answers = s.answers + answers, sessions = s.sessions + session)
        }
    }

    /** Both files as text, for a backup. */
    suspend fun files(): Map<String, String> = lock.withLock {
        withContext(io) { listOf(ANSWERS, SESSIONS).associateWith { n -> file(n).takeIf { it.exists() }?.readText() ?: "" } }
    }

    /** Replaces both files (from a backup) and reloads them. */
    suspend fun restore(files: Map<String, String>) = lock.withLock {
        withContext(io) {
            dir.mkdirs()
            files.forEach { (n, text) -> if (n == ANSWERS || n == SESSIONS) file(n).writeText(text) }
        }
        _state.value = withContext(io) { read() }
    }

    suspend fun clear() = lock.withLock {
        withContext(io) { file(ANSWERS).delete(); file(SESSIONS).delete() }
        _state.value = LogState(loaded = true)
    }

    companion object {
        const val ANSWERS = "answers.jsonl"
        const val SESSIONS = "sessions.jsonl"

        fun encode(a: Answer): String = buildJsonObject {
            put("t", a.t); put("s", a.session); put("id", a.id); put("sec", a.section); put("ok", a.ok)
            put("a", a.given); put("ms", a.ms)
            a.lesson?.let { put("les", it) }
            a.code?.let { put("code", it) }
            a.right?.let { put("right", it) }
            a.options?.let { o -> put("opts", JsonArray(o.map(::JsonPrimitive))) }
        }.toString()

        fun encode(s: QuizSession): String = buildJsonObject {
            put("id", s.id); put("t", s.t); put("n", s.n); put("right", s.right)
            put("secs", JsonArray(s.sections.map(::JsonPrimitive)))
            s.lesson?.let { put("les", it) }
        }.toString()

        /** One line of answers.jsonl, or null if it is not an answer (a torn last line, say). */
        fun parseAnswer(line: String): Answer? = runCatching {
            val o = AppJson.parseToJsonElement(line).jsonObject
            Answer(
                t = o.getValue("t").jsonPrimitive.long,
                session = o["s"]?.jsonPrimitive?.longOrNull ?: 0L,
                id = o.str("id")!!,
                section = o.str("sec") ?: "",
                lesson = o.str("les")?.ifEmpty { null },
                ok = o.getValue("ok").jsonPrimitive.booleanOrNull!!,
                given = o.str("a") ?: "",
                ms = o["ms"]?.jsonPrimitive?.longOrNull ?: 0L,
                code = o.str("code")?.ifEmpty { null },
                right = o.str("right"),
                options = (o["opts"] as? JsonArray)?.map { it.jsonPrimitive.content },
            )
        }.getOrNull()

        fun parseSession(line: String): QuizSession? = runCatching {
            val o = AppJson.parseToJsonElement(line).jsonObject
            QuizSession(
                o.getValue("id").jsonPrimitive.long, o.getValue("t").jsonPrimitive.long,
                o.getValue("n").jsonPrimitive.int, o.getValue("right").jsonPrimitive.int,
                o["secs"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty(),
                o.str("les")?.ifEmpty { null },
            )
        }.getOrNull()

        private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
    }
}
