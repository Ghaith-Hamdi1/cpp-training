package com.cppquiz.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put

/**
 * Progress backups: `{app: "cppquiz", version: 1, prefs: {cppquiz: {key: {t, v}}, endless: {...}}, files: {...}}`.
 * The layout is the old app's, which the website's App courses page also reads and writes; the website needs
 * `prefs.cppquiz.completed`, so it is always written.
 */
class BackupRepository(
    private val settings: DataStore<Preferences>,
    private val endless: DataStore<Preferences>,
    private val log: AnswerLogRepository,
    private val endlessMemory: EndlessRepository,
) {
    suspend fun export(): String {
        val root = buildJsonObject {
            put("app", "cppquiz")
            put("version", 1)
            put("prefs", buildJsonObject {
                put(OLD_PREFS, prefsJson(settings.data.first(), alwaysSets = setOf("completed", "missed")))
                put(OLD_ENDLESS, prefsJson(endless.data.first()))
            })
            put("files", JsonObject(log.files().mapValues { JsonPrimitive(it.value) }))
        }
        return pretty.encodeToString(JsonElement.serializer(), root)
    }

    /** Replaces all progress with the backup. Throws when the text is not a C++ Quiz backup. */
    suspend fun import(text: String) {
        val root = AppJson.parseToJsonElement(text).jsonObject
        require((root["app"] as? JsonPrimitive)?.contentOrNull == "cppquiz") { "This is not a C++ Quiz backup." }
        val prefs = root["prefs"] as? JsonObject ?: JsonObject(emptyMap())
        (prefs[OLD_PREFS] as? JsonObject)?.let { o ->
            settings.edit { p ->
                p.clear()
                o.forEach { (k, v) -> if (k in SettingsRepository.Keys.migrated || k in NEW_KEYS) put(p, k, v) }
                // a backup of the old app was made after its onboarding
                p[booleanPreferencesKey("onboarded")] = true
            }
        }
        (prefs[OLD_ENDLESS] as? JsonObject)?.let { o -> endless.edit { p -> p.clear(); o.forEach { (k, v) -> put(p, k, v) } } }
        (root["files"] as? JsonObject)?.let { f -> log.restore(f.mapValues { (it.value as? JsonPrimitive)?.contentOrNull ?: "" }) }
        endlessMemory.load()
    }

    private fun prefsJson(p: Preferences, alwaysSets: Set<String> = emptySet()): JsonObject {
        val map = LinkedHashMap<String, JsonElement>()
        alwaysSets.forEach { map[it] = typed("set", JsonArray(emptyList())) }
        p.asMap().forEach { (k, v) ->
            val e = when (v) {
                is Boolean -> typed("b", JsonPrimitive(v))
                is Int -> typed("i", JsonPrimitive(v))
                is Long -> typed("l", JsonPrimitive(v))
                is Float -> typed("f", JsonPrimitive(v.toDouble()))
                is Double -> typed("f", JsonPrimitive(v))
                is String -> typed("s", JsonPrimitive(v))
                is Set<*> -> typed("set", JsonArray(v.map { JsonPrimitive(it.toString()) }))
                else -> null
            }
            if (e != null) map[k.name] = e
        }
        return JsonObject(map)
    }

    private fun typed(t: String, v: JsonElement) = JsonObject(mapOf("t" to JsonPrimitive(t), "v" to v))

    private fun put(p: MutablePreferences, k: String, item: JsonElement) {
        val o = item as? JsonObject ?: return
        val v = o["v"] ?: return
        runCatching {
            when ((o["t"] as? JsonPrimitive)?.contentOrNull) {
                "b" -> p[booleanPreferencesKey(k)] = v.jsonPrimitive.boolean
                "i" -> p[intPreferencesKey(k)] = v.jsonPrimitive.int
                "l" -> p[longPreferencesKey(k)] = v.jsonPrimitive.long
                "f" -> p[floatPreferencesKey(k)] = v.jsonPrimitive.double.toFloat()
                "d" -> p[doublePreferencesKey(k)] = v.jsonPrimitive.double
                "s" -> p[stringPreferencesKey(k)] = v.jsonPrimitive.content
                "set" -> p[stringSetPreferencesKey(k)] = (v as JsonArray).map { it.jsonPrimitive.content }.toSet()
            }
        }
    }

    private companion object {
        /** Keys only the new app writes; an old backup simply lacks them. */
        val NEW_KEYS = setOf("reminderMinute", "theme", "dynamicColor")
        val pretty = kotlinx.serialization.json.Json { prettyPrint = true; prettyPrintIndent = " " }
    }
}
