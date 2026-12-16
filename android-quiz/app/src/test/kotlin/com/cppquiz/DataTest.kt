package com.cppquiz

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.cppquiz.data.AnswerLogRepository
import com.cppquiz.data.BackupRepository
import com.cppquiz.data.ContentRepository
import com.cppquiz.data.EndlessRepository
import com.cppquiz.data.SettingsRepository
import com.cppquiz.domain.Answer
import com.cppquiz.domain.ItemKind
import com.cppquiz.domain.LessonStep
import com.cppquiz.domain.QuizSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** The real asset files, as the app ships them. */
val assetsDir = File("src/main/assets")

fun realContent() = ContentRepository({ File(assetsDir, it).inputStream() }, Dispatchers.Unconfined)

class ContentTest {
    @Test fun parsesTheShippedAssets() = runBlocking {
        val c = realContent().load()
        assertTrue(c.courses.size >= 5)
        assertTrue(c.lessons.size >= 50)
        assertTrue(c.families.isNotEmpty())
        // every lesson item exists, and the kinds resolve
        val missing = c.lessons.flatMap { it.items }.filter { c.kindOf(it) == null }
        assertEquals(emptyList<String>(), missing)
        assertEquals(ItemKind.QUESTION, c.kindOf("f-arith:2"))
        assertEquals(ItemKind.PUZZLE, c.kindOf("pz:24"))
        assertEquals("f-expr" to "f-arith", c.placeOf("f-arith:2"))
        // traces and explanations come through
        assertTrue(c.lessons.any { l -> l.steps.any { it is LessonStep.Walk } })
        assertTrue(c.lessons.any { it.boss })
        // every multiple-choice answer index is valid
        c.lessons.flatMap { it.items }.mapNotNull { c.question(it) }.forEach { q -> assertTrue(q.id, q.answer in q.options.indices) }
    }
}

class AnswerLogTest {
    private val a = Answer(1_700_000_000_000, 42, "fam:dispatch:1.2:0", "c-virtual", null, false, "Dog", 1234, "int main() {}", "Animal", listOf("Dog", "Animal"))

    @Test fun encodesTheSharedFieldNames() {
        val o = Json.parseToJsonElement(AnswerLogRepository.encode(a)).jsonObject
        assertEquals(setOf("t", "s", "id", "sec", "ok", "a", "ms", "code", "right", "opts"), o.keys)
        assertEquals(a, AnswerLogRepository.parseAnswer(AnswerLogRepository.encode(a)))
    }

    @Test fun readsTheOldAppsAndTheWebsitesLines() {
        val old = """{"t":1,"s":2,"id":"f-arith:2","sec":"f-expr","ok":true,"a":"3","ms":800,"les":"f-arith"}"""
        val p = AnswerLogRepository.parseAnswer(old)!!
        assertEquals("f-arith", p.lesson)
        assertNull(p.options)
        assertNull(AnswerLogRepository.parseAnswer("""{"t":1,"id":"x""""))
        val s = AnswerLogRepository.parseSession("""{"id":5,"t":6,"n":10,"right":7,"secs":["f-expr"]}""")!!
        assertEquals(QuizSession(5, 6, 10, 7, listOf("f-expr")), s)
    }

    @Test fun appendsAndReloads() = runBlocking {
        val dir = Files.createTempDirectory("log").toFile()
        val repo = AnswerLogRepository(dir, Dispatchers.Unconfined)
        repo.load()
        repo.record(listOf(a), QuizSession(42, 2, 1, 0, listOf("c-virtual")))
        val again = AnswerLogRepository(dir, Dispatchers.Unconfined).also { it.load() }
        assertEquals(listOf(a), again.state.value.answers)
        assertEquals(1, again.state.value.sessions.size)
    }
}

class BackupTest {
    private fun store(dir: File, name: String) = PreferenceDataStoreFactory.create { File(dir, "$name.preferences_pb") }

    @Test fun roundTripsAndAlwaysWritesCompleted() = runBlocking {
        val dir = Files.createTempDirectory("backup").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val settings = store(dir, "settings")
        val endlessStore = store(dir, "endless")
        val log = AnswerLogRepository(File(dir, "files"), Dispatchers.Unconfined).also { it.load() }
        val endless = EndlessRepository(endlessStore, scope)
        val backup = BackupRepository(settings, endlessStore, log, endless)
        settings.edit { it[intPreferencesKey("qGoal")] = 20 }
        endlessStore.edit { it[intPreferencesKey("best:all")] = 7 }
        log.record(listOf(Answer(1, 1, "f-arith:2", "f-expr", "f-arith", true, "3", 10)), QuizSession(1, 1, 1, 1, listOf("f-expr")))
        val text = backup.export()
        val root = Json.parseToJsonElement(text).jsonObject
        // what the website's import needs
        assertNotNull(root["prefs"]!!.jsonObject["cppquiz"]!!.jsonObject["completed"])
        assertTrue(root["files"]!!.jsonObject.containsKey("answers.jsonl"))

        // restore into empty stores
        val dir2 = Files.createTempDirectory("restore").toFile()
        val s2 = store(dir2, "settings")
        val e2 = store(dir2, "endless")
        val log2 = AnswerLogRepository(File(dir2, "files"), Dispatchers.Unconfined).also { it.load() }
        BackupRepository(s2, e2, log2, EndlessRepository(e2, scope)).import(text)
        val restored = SettingsRepository(s2).current()
        assertEquals(20, restored.dailyGoal)
        assertTrue(restored.onboarded)
        assertEquals(7, e2.data.first()[intPreferencesKey("best:all")])
        assertEquals(1, log2.state.value.answers.size)
    }

    @Test fun importsAnOldAppBackup() = runBlocking {
        val old = """{"app":"cppquiz","version":1,"prefs":{"cppquiz":{"xp":{"t":"i","v":300},"qGoal":{"t":"i","v":30},
            "completed":{"t":"set","v":["f-arith"]},"soundOn":{"t":"b","v":false}},"endless":{"seen":{"t":"set","v":["a|0|0"]}}},
            "files":{"answers.jsonl":"","sessions.jsonl":""}}"""
        val dir = Files.createTempDirectory("old").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val s = store(dir, "settings")
        val e = store(dir, "endless")
        val log = AnswerLogRepository(File(dir, "files"), Dispatchers.Unconfined).also { it.load() }
        val endless = EndlessRepository(e, scope)
        BackupRepository(s, e, log, endless).import(old)
        val st = SettingsRepository(s).current()
        assertEquals(30, st.dailyGoal)
        assertEquals(setOf("f-arith"), st.completed)
        assertEquals(false, st.sound)
        // dropped features are not carried over
        assertNull(s.data.first()[intPreferencesKey("xp")])
        assertTrue(endless.isSeen("a|0|0"))
        assertEquals(setOf("a|0|0"), e.data.first()[stringSetPreferencesKey("seen")])
        assertEquals(true, s.data.first()[booleanPreferencesKey("onboarded")])
    }
}
