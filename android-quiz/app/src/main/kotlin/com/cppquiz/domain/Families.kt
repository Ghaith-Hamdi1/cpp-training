package com.cppquiz.domain

import androidx.compose.runtime.Immutable
import kotlin.random.Random

@Immutable
data class SwitchValue(val v: String, val say: String)

@Immutable
data class FamilySwitch(val name: String, val label: String, val values: List<SwitchValue>)

/** Random values: {{name}} takes one of [values]; which ones go together is fixed by the family's value sets. */
@Immutable
data class FamilyParam(val name: String, val values: List<String>)

/**
 * One program with switches, from which questions are generated. [results] maps the switch choices
 * ("i.j.k", plus "#n" for the value set) to the real output, checked by a compiler, or "!CE".
 */
@Immutable
class Family(
    val id: String,
    val course: String,
    val section: String,
    val topic: String,
    val difficulty: Int,
    val question: String,
    val body: List<String>,
    val main: List<String>,
    val switches: List<FamilySwitch>,
    val names: Map<String, List<String>>,
    val explain: String,
    val results: Map<String, String>,
    val params: List<FamilyParam> = emptyList(),
    val paramSets: List<List<Int>> = emptyList(),
) {
    private val hasParams get() = params.isNotEmpty() && paramSets.isNotEmpty()

    /** A combo is the switch choices plus, for a family with random values, the index of its value set. */
    fun keyOf(combo: List<Int>): String =
        if (hasParams) combo.dropLast(1).joinToString(".") + "#" + combo.last() else combo.joinToString(".")

    val nameSets: Int get() = names.values.firstOrNull()?.size ?: 1

    private fun subst(text: String, combo: List<Int>, set: Int): String {
        var t = text
        // switch values may contain name placeholders, so switches go first
        switches.forEachIndexed { k, s -> t = t.replace("{{${s.name}}}", s.values[combo[k]].v) }
        if (hasParams) {
            val vs = paramSets[combo.last()]
            params.forEachIndexed { i, p -> t = t.replace("{{${p.name}}}", p.values[vs[i]]) }
        }
        names.forEach { (key, list) -> t = t.replace("{{$key}}", list[set]) }
        return t
    }

    /** The program as shown: the body, then main. */
    fun code(combo: List<Int>, set: Int): String {
        val b = subst(body.joinToString("\n"), combo, set)
        val m = subst(main.joinToString("\n"), combo, set).lines().joinToString("\n") { "    " + it.removePrefix("    ") }
        return (if (b.isBlank()) "" else "$b\n\n") + "int main() {\n$m\n}"
    }

    /** The output for name set [set]: the recorded output with the set-0 names swapped. */
    fun output(combo: List<Int>, set: Int): String? {
        val r = results[keyOf(combo)] ?: return null
        if (r == COMPILE_ERROR) return r
        var o = r
        names.values.forEach { list -> o = o.replace(list[0], "\u0000${list[set]}\u0001") }
        return o.replace("\u0000", "").replace("\u0001", "")
    }

    fun explainFor(set: Int): String {
        var e = explain
        val s = set.coerceIn(0, (nameSets - 1).coerceAtLeast(0))
        names.forEach { (key, list) -> e = e.replace("{{$key}}", list[s]) }
        return e
    }

    fun combos(): List<List<Int>> = results.keys.map { key ->
        val sw = key.substringBefore('#').split('.').filter { it.isNotEmpty() }.map { it.toInt() }
        if ('#' in key) sw + key.substringAfter('#').toInt() else sw
    }

    companion object {
        const val COMPILE_ERROR = "!CE"
    }
}

/** What the generator remembers between runs: which variants were shown, and mistakes per switch. */
interface EndlessMemory {
    fun isSeen(key: String): Boolean
    fun markSeen(key: String)
    fun mistakes(familyId: String, switchIdx: Int): Int
}

/** A memory that forgets everything, for tests and previews. */
class InMemoryEndless : EndlessMemory {
    val seen = HashSet<String>()
    val miss = HashMap<String, Int>()
    override fun isSeen(key: String) = key in seen
    override fun markSeen(key: String) { seen += key }
    override fun mistakes(familyId: String, switchIdx: Int) = miss["$familyId:$switchIdx"] ?: 0
}

/** One generated question. [changed] is the switch that differs from this family's previous question. */
@Immutable
class Variant(
    val family: Family,
    val combo: List<Int>,
    val set: Int,
    val code: String,
    val answer: String,
    val options: List<String>,
    val changed: Int?,
    val prevCode: String?,
) {
    /** The id the answer log uses for a generated question. */
    val id: String get() = "fam:${family.id}:${combo.joinToString(".")}:$set"
}

/** Picks the next variant: a family (weighted by past mistakes), then a neighbour of its last combo, never one seen before. */
class Generator(private val families: List<Family>, private val memory: EndlessMemory, private val rnd: Random) {
    private val last = HashMap<String, Pair<List<Int>, String>>()
    private var lastFamily: String? = null

    fun next(): Variant {
        require(families.isNotEmpty()) { "no question families" }
        val pool = families.filter { it.id != lastFamily || families.size == 1 }
        val weights = pool.map { f -> 1.0 + f.switches.indices.sumOf { memory.mistakes(f.id, it) } * 0.5 }
        var r = rnd.nextDouble() * weights.sum()
        var fam = pool.last()
        for ((i, w) in weights.withIndex()) { r -= w; if (r <= 0) { fam = pool[i]; break } }
        lastFamily = fam.id
        val combos = fam.combos()
        val prev = last[fam.id]
        fun key(c: List<Int>, s: Int) = "${fam.id}|${c.joinToString(".")}|$s"
        val sets = (0 until fam.nameSets).shuffled(rnd)
        // neighbours of the previous combo (exactly one switch different), preferring a different answer
        val candidates = if (prev != null) {
            // each key is computed once: a random part recomputed per comparison would break the sort's contract
            combos.filter { c -> c.indices.count { c[it] != prev.first[it] } == 1 }.map { c ->
                val k = c.indices.first { c[it] != prev.first[it] }
                c to (if (fam.output(c, 0) != fam.output(prev.first, 0)) 2.0 else 0.0) + memory.mistakes(fam.id, k) * 0.3 + rnd.nextDouble()
            }.sortedByDescending { it.second }.map { it.first }
        } else combos.shuffled(rnd)
        var pick: Pair<List<Int>, Int>? = null
        loop@ for (c in candidates + combos.shuffled(rnd)) for (s in sets) if (!memory.isSeen(key(c, s))) { pick = c to s; break@loop }
        val (combo, set) = pick ?: (combos.random(rnd) to sets.first())
        memory.markSeen(key(combo, set))
        val answer = fam.output(combo, set)!!
        val others = combos.mapNotNull { fam.output(it, set) }.filter { it != answer }.distinct().shuffled(rnd)
        val near = combos.filter { c -> c.indices.count { c[it] != combo[it] } == 1 }.mapNotNull { fam.output(it, set) }.filter { it != answer }.distinct()
        val opts = (near + others).distinct().take(3).toMutableList()
        if (opts.size < 3 && answer != Family.COMPILE_ERROR && Family.COMPILE_ERROR !in opts) opts += Family.COMPILE_ERROR
        val options = (opts + answer).shuffled(rnd)
        val changed = prev?.first?.let { p -> combo.indices.firstOrNull { combo[it] != p[it] } }
        val code = fam.code(combo, set)
        last[fam.id] = combo to code
        return Variant(fam, combo, set, code, answer, options, changed, prev?.second)
    }
}

/** Rebuilds a generated question from its log id ("fam:<family>:<switches>:<names>"), with fresh options. */
fun variantFromId(id: String, families: (String) -> Family?, rnd: Random): Variant? {
    val parts = id.split(':')
    if (parts.size != 4 || parts[0] != "fam") return null
    val fam = families(parts[1]) ?: return null
    val combo = parts[2].split('.').filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: return null }
    val set = parts[3].toIntOrNull() ?: return null
    val answer = fam.output(combo, set) ?: return null
    val combos = fam.combos()
    val near = combos.filter { c -> c.size == combo.size && c.indices.count { c[it] != combo[it] } == 1 }.mapNotNull { fam.output(it, set) }.filter { it != answer }.distinct()
    val others = combos.mapNotNull { fam.output(it, set) }.filter { it != answer }.distinct().shuffled(rnd)
    val opts = (near + others).distinct().take(3).toMutableList()
    if (opts.size < 3 && answer != Family.COMPILE_ERROR && Family.COMPILE_ERROR !in opts) opts += Family.COMPILE_ERROR
    return Variant(fam, combo, set, fam.code(combo, set), answer, (opts + answer).shuffled(rnd), null, null)
}

/** An output as an answer option: a compile error in words, nothing as "(prints nothing)", newlines as ↵. */
fun showOutput(o: String): String = when {
    o == Family.COMPILE_ERROR -> "It does not compile"
    o.isEmpty() -> "(prints nothing)"
    else -> o.replace("\n", "↵")
}
