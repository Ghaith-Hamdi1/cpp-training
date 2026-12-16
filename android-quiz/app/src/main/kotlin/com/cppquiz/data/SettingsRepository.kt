package com.cppquiz.data

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Immutable
data class Settings(
    /** Questions a day that keep the streak going. */
    val dailyGoal: Int = 10,
    val quizLength: Int = 10,
    /** The topics last chosen for a quiz, or null for all of them. */
    val quizTopics: Set<String>? = null,
    val reminderOn: Boolean = false,
    val reminderHour: Int = 18,
    val reminderMinute: Int = 0,
    val sound: Boolean = true,
    val haptics: Boolean = true,
    val onboarded: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    /** Lessons finished at least once. */
    val completed: Set<String> = emptySet(),
    /** Items missed in a lesson and not yet answered right since. */
    val missed: Set<String> = emptySet(),
    /** The course the Learn tab opened last. */
    val course: String? = null,
)

/**
 * Settings and lesson progress in Preferences DataStore. The keys are the names the old SharedPreferences file
 * "cppquiz" used, so the migration copies them as they are and backups keep the same layout.
 */
class SettingsRepository(private val store: DataStore<Preferences>) {
    object Keys {
        val goal = intPreferencesKey("qGoal")
        val count = intPreferencesKey("qCount")
        val topics = stringSetPreferencesKey("qTopics")
        val reminderOn = booleanPreferencesKey("reminderOn")
        val reminderHour = intPreferencesKey("reminderHour")
        val reminderMinute = intPreferencesKey("reminderMinute")
        val sound = booleanPreferencesKey("soundOn")
        val haptics = booleanPreferencesKey("hapticsOn")
        val onboarded = booleanPreferencesKey("onboarded")
        val theme = stringPreferencesKey("theme")
        val dynamicColor = booleanPreferencesKey("dynamicColor")
        val completed = stringSetPreferencesKey("completed")
        val missed = stringSetPreferencesKey("missed")
        val course = stringPreferencesKey("course")

        /** The old keys that still mean something; the rest (XP, hearts, badges, placement) stay behind. */
        val migrated: Set<String> = setOf(
            "qGoal", "qCount", "qTopics", "reminderOn", "reminderHour", "soundOn", "hapticsOn",
            "onboarded", "completed", "missed", "course",
        )
    }

    val settings: Flow<Settings> = store.data.map(::read)

    suspend fun current(): Settings = settings.first()

    suspend fun update(block: (Settings) -> Settings) {
        store.edit { p ->
            val s = block(read(p))
            p[Keys.goal] = s.dailyGoal
            p[Keys.count] = s.quizLength
            if (s.quizTopics != null) p[Keys.topics] = s.quizTopics else p.remove(Keys.topics)
            p[Keys.reminderOn] = s.reminderOn
            p[Keys.reminderHour] = s.reminderHour
            p[Keys.reminderMinute] = s.reminderMinute
            p[Keys.sound] = s.sound
            p[Keys.haptics] = s.haptics
            p[Keys.onboarded] = s.onboarded
            p[Keys.theme] = s.theme.name.lowercase()
            p[Keys.dynamicColor] = s.dynamicColor
            p[Keys.completed] = s.completed
            p[Keys.missed] = s.missed
            if (s.course != null) p[Keys.course] = s.course else p.remove(Keys.course)
        }
    }

    /** Records a finished lesson: it is done, and its missed items are remembered until answered right. */
    suspend fun finishLesson(lessonId: String, results: Map<String, Boolean>) = update { s ->
        var m = s.missed
        results.forEach { (id, ok) -> m = if (ok) m - id else m + id }
        s.copy(completed = s.completed + lessonId, missed = m)
    }

    private fun read(p: Preferences) = Settings(
        dailyGoal = p[Keys.goal] ?: 10,
        quizLength = p[Keys.count] ?: 10,
        quizTopics = p[Keys.topics],
        reminderOn = p[Keys.reminderOn] ?: false,
        reminderHour = p[Keys.reminderHour] ?: 18,
        reminderMinute = p[Keys.reminderMinute] ?: 0,
        sound = p[Keys.sound] ?: true,
        haptics = p[Keys.haptics] ?: true,
        onboarded = p[Keys.onboarded] ?: false,
        theme = when (p[Keys.theme]) { "light" -> ThemeMode.LIGHT; "dark" -> ThemeMode.DARK; else -> ThemeMode.SYSTEM },
        dynamicColor = p[Keys.dynamicColor] ?: false,
        completed = p[Keys.completed] ?: emptySet(),
        missed = p[Keys.missed] ?: emptySet(),
        course = p[Keys.course],
    )
}

/** The old SharedPreferences files, moved into DataStore the first time each store is read. */
const val OLD_PREFS = "cppquiz"
const val OLD_ENDLESS = "endless"

val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    produceMigrations = { c -> listOf(SharedPreferencesMigration(c, OLD_PREFS, SettingsRepository.Keys.migrated)) },
)

val Context.endlessStore: DataStore<Preferences> by preferencesDataStore(
    name = "endless",
    produceMigrations = { c -> listOf(SharedPreferencesMigration(c, OLD_ENDLESS)) },
)
