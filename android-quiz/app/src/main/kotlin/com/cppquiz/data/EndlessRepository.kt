package com.cppquiz.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.cppquiz.domain.EndlessMemory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * The endless mode's memory: generated variants already shown ("seen"), mistakes per family switch
 * ("miss:<family>:<switch>") and high scores ("best:<scope>"), with the old "endless" file's keys.
 * The generator reads it synchronously, so a copy is kept in memory and every change is written behind.
 */
class EndlessRepository(private val store: DataStore<Preferences>, private val scope: CoroutineScope) : EndlessMemory {
    private val seen: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val miss = ConcurrentHashMap<String, Int>()

    suspend fun load() {
        val p = store.data.first()
        seen.clear(); miss.clear()
        p[SEEN]?.let { seen.addAll(it) }
        p.asMap().forEach { (k, v) -> if (k.name.startsWith("miss:") && v is Int) miss[k.name.removePrefix("miss:")] = v }
    }

    override fun isSeen(key: String) = key in seen

    override fun markSeen(key: String) {
        if (!seen.add(key)) return
        scope.launch { store.edit { it[SEEN] = (it[SEEN] ?: emptySet()) + key } }
    }

    override fun mistakes(familyId: String, switchIdx: Int) = miss["$familyId:$switchIdx"] ?: 0

    /** A wrong answer adds to the switch that changed; a right one takes one off. */
    fun addMistake(familyId: String, switchIdx: Int, d: Int) {
        val k = "$familyId:$switchIdx"
        val v = ((miss[k] ?: 0) + d).coerceAtLeast(0)
        miss[k] = v
        scope.launch { store.edit { it[intPreferencesKey("miss:$k")] = v } }
    }

    fun best(scope: String): Flow<Int> = store.data.map { it[intPreferencesKey("best:$scope")] ?: 0 }

    suspend fun setBest(scope: String, score: Int) {
        store.edit { p ->
            val k = intPreferencesKey("best:$scope")
            if (score > (p[k] ?: 0)) p[k] = score
        }
    }

    /** The best score over every scope. */
    val bestOverall: Flow<Int> = store.data.map { p ->
        p.asMap().filterKeys { it.name.startsWith("best:") }.values.maxOfOrNull { (it as? Int) ?: 0 } ?: 0
    }

    private companion object {
        val SEEN = stringSetPreferencesKey("seen")
    }
}
