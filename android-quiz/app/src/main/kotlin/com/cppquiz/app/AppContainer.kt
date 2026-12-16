package com.cppquiz.app

import android.app.Application
import android.content.Context
import com.cppquiz.data.AnswerLogRepository
import com.cppquiz.data.BackupRepository
import com.cppquiz.data.ContentRepository
import com.cppquiz.data.EndlessRepository
import com.cppquiz.data.SettingsRepository
import com.cppquiz.data.endlessStore
import com.cppquiz.data.settingsStore
import com.cppquiz.domain.Answer
import com.cppquiz.domain.Catalog
import com.cppquiz.domain.Days
import com.cppquiz.domain.QuizSession
import com.cppquiz.domain.Understanding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The app's single object graph, built by hand: there are few enough pieces that a DI framework would only add weight. */
class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val days = Days()
    val content = ContentRepository(context.assets)
    val log = AnswerLogRepository(context.filesDir)
    val settings = SettingsRepository(context.settingsStore)
    val endless = EndlessRepository(context.endlessStore, scope)
    val backup = BackupRepository(context.settingsStore, context.endlessStore, log, endless)
    val sounds = Sounds(context)
    val reminders = Reminders(context)

    /** True once content, the log, the settings and the endless memory are all loaded. */
    private val ready = kotlinx.coroutines.CompletableDeferred<Unit>()

    init {
        scope.launch {
            val c = async { content.load() }
            val l = async { log.load() }
            val e = async { endless.load() }
            val s = async { settings.current() }
            c.await(); l.await(); e.await()
            ready.complete(Unit)
            // the old app used alarms, which are gone: (re)schedule the reminder from the settings at each start
            reminders.schedule(s.await())
        }
        // keep sound and haptics in step with the settings
        scope.launch { settings.settings.collect { sounds.enabled(it.sound, it.haptics) } }
    }

    suspend fun awaitReady() = ready.await()
    val isReady: Boolean get() = ready.isCompleted

    suspend fun catalog(): Catalog = content.catalog.filterNotNull().first()

    /** Mastery of every topic and lesson, recomputed only when the log changes. */
    val understanding: StateFlow<Understanding?> = combine(content.catalog.filterNotNull(), log.state) { c, l ->
        if (!l.loaded) null else Understanding.of(l.answers, c, days)
    }.stateIn(scope, SharingStarted.Eagerly, null)

    /** Records a finished quiz or lesson. */
    suspend fun record(answers: List<Answer>, session: QuizSession) = log.record(answers, session)
}

class CppQuizApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

val Context.container: AppContainer get() = (applicationContext as CppQuizApp).container
