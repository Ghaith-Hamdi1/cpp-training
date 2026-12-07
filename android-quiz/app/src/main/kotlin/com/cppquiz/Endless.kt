package com.cppquiz

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONObject
import kotlin.math.abs
import kotlin.random.Random

// ---------------------------------------------------------------- the families and their verified results

data class SwitchValue(val v: String, val say: String)
data class FamilySwitch(val name: String, val label: String, val values: List<SwitchValue>)
/** Random values: {{name}} takes one of [values]; which ones go together is fixed by the family's value sets. */
data class FamilyParam(val name: String, val values: List<String>)

/** One program with switches. [results] maps "i.j.k" switch choices to the real output, or "!CE". */
class Family(
    val id: String, val course: String, val topic: String, val difficulty: Int, val question: String,
    /** The course section (quiz topic) this family belongs to. */
    val section: String,
    val body: List<String>, val main: List<String>, val switches: List<FamilySwitch>,
    val names: Map<String, List<String>>, val explain: String, val results: Map<String, String>,
    val params: List<FamilyParam> = emptyList(), val paramSets: List<List<Int>> = emptyList(),
) {
    /**
     * A combo is the switch choices and, for a family with random values, the index of its value set as one more
     * position at the end: so "only the values changed" is a neighbour like any other.
     */
    private val hasParams get() = params.isNotEmpty() && paramSets.isNotEmpty()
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
        val m = subst(main.joinToString("\n"), combo, set).lines().joinToString("\n") { it.removePrefix("    ").let { l -> "    $l" } }
        return (if (b.isBlank()) "" else "$b\n\n") + "int main() {\n$m\n}"
    }

    /** The output for name set [set]: the recorded output with set-0 names swapped. */
    fun output(combo: List<Int>, set: Int): String? {
        val r = results[keyOf(combo)] ?: return null
        if (r == "!CE") return r
        var o = r
        names.values.forEach { list -> o = o.replace(list[0], "\u0000${list[set]}\u0001") }
        return o.replace("\u0000", "").replace("\u0001", "")
    }

    fun say(k: Int, combo: List<Int>, set: Int) =
        if (k >= switches.size) "only the values in the program changed" else subst(switches[k].values[combo[k]].say, combo, set)
    fun explainFor(set: Int): String { var e = explain; names.forEach { (key, list) -> e = e.replace("{{$key}}", list[set]) }; return e }
    fun combos(): List<List<Int>> = results.keys.map { key ->
        val sw = key.substringBefore('#').split('.').filter { it.isNotEmpty() }.map { it.toInt() }
        if (key.contains('#')) sw + key.substringAfter('#').toInt() else sw
    }
}

object Families {
    var all: List<Family> = emptyList(); private set

    fun load(c: Context) {
        val root = JSONObject(c.assets.open("families.json").bufferedReader().use { it.readText() })
        val arr = root.getJSONArray("families")
        all = (0 until arr.length()).map { arr.getJSONObject(it) }.map { o ->
            val sw = o.getJSONArray("switches")
            val names = o.getJSONObject("names")
            val res = o.getJSONObject("results")
            Family(
                o.getString("id"), o.getString("course"), o.getString("topic"), o.getInt("difficulty"), o.getString("question"),
                o.optString("section"),
                o.getJSONArray("body").let { a -> (0 until a.length()).map { a.getString(it) } },
                o.getJSONArray("main").let { a -> (0 until a.length()).map { a.getString(it) } },
                (0 until sw.length()).map { sw.getJSONObject(it) }.map { s ->
                    val vs = s.getJSONArray("values")
                    FamilySwitch(s.getString("name"), s.getString("label"), (0 until vs.length()).map { vs.getJSONObject(it) }.map { SwitchValue(it.getString("v"), it.getString("say")) })
                },
                names.keys().asSequence().associateWith { k -> names.getJSONArray(k).let { a -> (0 until a.length()).map { a.getString(it) } } },
                o.getString("explain"),
                res.keys().asSequence().associateWith { res.getString(it) },
                o.optJSONArray("params")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { p ->
                    FamilyParam(p.getString("name"), p.getJSONArray("values").let { v -> (0 until v.length()).map { v.getString(it) } })
                } } ?: emptyList(),
                o.optJSONArray("paramSets")?.let { a -> (0 until a.length()).map { a.getJSONArray(it) }.map { v -> (0 until v.length()).map { v.getInt(it) } } } ?: emptyList(),
            )
        }
    }

    fun courses(): List<String> = all.map { it.course }.distinct()
}

/** Seen variants and high scores, saved on the device. */
class EndlessStore(c: Context) {
    private val p = c.getSharedPreferences("endless", Context.MODE_PRIVATE)
    private val seen = (p.getStringSet("seen", emptySet()) ?: emptySet()).toMutableSet()
    fun isSeen(key: String) = key in seen
    fun markSeen(key: String) { seen += key; p.edit().putStringSet("seen", seen).apply() }
    fun best(scope: String) = p.getInt("best:$scope", 0)
    fun setBest(scope: String, v: Int) = p.edit().putInt("best:$scope", v).apply()
    fun mistakes(familyId: String, switchIdx: Int) = p.getInt("miss:$familyId:$switchIdx", 0)
    fun addMistake(familyId: String, switchIdx: Int, d: Int) {
        val v = (mistakes(familyId, switchIdx) + d).coerceAtLeast(0)
        p.edit().putInt("miss:$familyId:$switchIdx", v).apply()
    }
}

/** One generated question. [changed] is the switch that differs from this family's previous question. */
class Variant(
    val family: Family, val combo: List<Int>, val set: Int, val code: String, val answer: String,
    val options: List<String>, val changed: Int?, val prevCode: String?,
)

/** Picks the next variant: a family (weighted by past mistakes), then a neighbour of its last combo, never one seen before. */
class Generator(private val families: List<Family>, private val store: EndlessStore, private val rnd: Random) {
    private val last = HashMap<String, Pair<List<Int>, String>>()
    private var lastFamily: String? = null

    fun next(): Variant {
        val pool = families.filter { it.id != lastFamily || families.size == 1 }
        val weights = pool.map { f -> 1.0 + f.switches.indices.sumOf { store.mistakes(f.id, it) } * 0.5 }
        var r = rnd.nextDouble() * weights.sum()
        var fam = pool.last()
        for ((i, w) in weights.withIndex()) { r -= w; if (r <= 0) { fam = pool[i]; break } }
        lastFamily = fam.id
        val combos = fam.combos()
        val prev = last[fam.id]
        fun unseen(c: List<Int>, s: Int) = !store.isSeen("${fam.id}|${c.joinToString(".")}|$s")
        val sets = (0 until fam.nameSets).shuffled(rnd)
        // neighbours of the previous combo (exactly one switch different), preferring a different answer
        val candidates = if (prev != null) {
            combos.filter { c -> c.indices.count { c[it] != prev.first[it] } == 1 }.sortedByDescending { c ->
                val k = c.indices.first { c[it] != prev.first[it] }
                (if (fam.output(c, 0) != fam.output(prev.first, 0)) 2.0 else 0.0) + store.mistakes(fam.id, k) * 0.3 + rnd.nextDouble()
            }
        } else combos.shuffled(rnd)
        var pick: Pair<List<Int>, Int>? = null
        loop@ for (c in candidates + combos.shuffled(rnd)) for (s in sets) if (unseen(c, s)) { pick = c to s; break@loop }
        val (combo, set) = pick ?: (combos.random(rnd) to sets.first())
        store.markSeen("${fam.id}|${combo.joinToString(".")}|$set")
        val answer = fam.output(combo, set)!!
        val others = combos.mapNotNull { fam.output(it, set) }.filter { it != answer }.distinct().shuffled(rnd)
        val near = combos.filter { c -> c.indices.count { c[it] != combo[it] } == 1 }.mapNotNull { fam.output(it, set) }.filter { it != answer }.distinct()
        val opts = (near + others).distinct().take(3).toMutableList()
        if (opts.size < 3 && answer != "!CE" && "!CE" !in opts) opts += "!CE"
        val options = (opts + answer).shuffled(rnd)
        val changed = prev?.first?.let { p -> combo.indices.firstOrNull { combo[it] != p[it] } }
        val code = fam.code(combo, set)
        last[fam.id] = combo to code
        return Variant(fam, combo, set, code, answer, options, changed, prev?.second)
    }
}

fun showOutput(o: String): String = when {
    o == "!CE" -> "It does not compile"
    o.isEmpty() -> "(prints nothing)"
    else -> o.replace("\n", "↵")
}

// ---------------------------------------------------------------- the endless run

const val LIVES = 3

private fun multiplier(streak: Int) = 1.0 + minOf(streak, 4) * 0.5

/** The endless practice run: questions until three mistakes; scores multiply with consecutive right answers. */
@Composable
fun EndlessRun(scope: String, onExit: (score: Int) -> Unit) {
    val ctx = LocalContext.current
    val fx = LocalFx.current
    val store = remember { EndlessStore(ctx) }
    val fams = remember { Families.all.filter { scope == "all" || it.course == scope } }
    val gen = remember { Generator(fams, store, Random(System.nanoTime())) }
    var v by remember { mutableStateOf(gen.next()) }
    var count by remember { mutableIntStateOf(0) }
    var lives by remember { mutableIntStateOf(LIVES) }
    var score by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    var picked by remember { mutableIntStateOf(-1) }
    var answered by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    var gained by remember { mutableIntStateOf(0) }

    if (over) {
        val best = store.best(scope)
        val record = score > best
        LaunchedEffect(Unit) { if (record) store.setBest(scope, score) }
        EndlessOver(score, if (record) score else best, record, count) { onExit(score) }
        return
    }
    val ok = picked >= 0 && v.options[picked] == v.answer
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        Row(Modifier.fillMaxWidth().background(C.Bar).padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Close, "End", tint = C.Dim, modifier = Modifier.size(44.dp).clickable { over = true }.padding(9.dp))
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
                repeat(LIVES) { i ->
                    Icon(if (i < lives) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, tint = if (i < lives) C.RedStrong else C.Faint, modifier = Modifier.size(26.dp).padding(horizontal = 1.dp))
                }
            }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 12.dp)) {
                Text("$score", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("x${"%.1f".format(multiplier(streak))}", color = if (streak > 0) C.Yellow else C.Dim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        AnimatedContent(count, transitionSpec = { (slideInHorizontally(tween(300)) { it } + fadeIn()) togetherWith (slideOutHorizontally(tween(300)) { -it / 3 } + fadeOut()) }, label = "q") { _ ->
            Box(Modifier.fillMaxSize()) {
                val scroll = rememberScrollState()
                LaunchedEffect(answered) { if (answered) { delay(80); scroll.animateScrollTo(scroll.maxValue) } }
                Column(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).verticalScroll(scroll).padding(bottom = if (answered) 330.dp else 12.dp)) {
                        Column(Modifier.padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("ENDLESS · ${v.family.topic.uppercase()}", color = C.Lavender, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, modifier = Modifier.weight(1f))
                                Text("#${count + 1}", color = C.Dim, fontSize = 12.sp)
                            }
                            if (v.changed != null && !answered) {
                                Spacer(Modifier.height(8.dp))
                                Text("One thing changed since the last ${v.family.topic.lowercase()} question. Spot it.", color = C.Yellow, fontSize = 14.sp, lineHeight = 20.sp)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(v.family.question, color = Color.White, fontSize = 17.sp)
                        }
                        Text("main.cpp", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth().background(C.CodeTab).padding(horizontal = 18.dp, vertical = 11.dp))
                        Box(Modifier.fillMaxWidth().background(C.Code).padding(horizontal = 4.dp, vertical = 2.dp)) {
                            DiffCode(v.code, if (answered) v.prevCode else null)
                        }
                        Spacer(Modifier.height(8.dp))
                        v.options.forEachIndexed { i, o ->
                            val border = when {
                                answered && o == v.answer -> C.Green
                                answered && i == picked -> C.Red
                                !answered && i == picked -> C.Cyan
                                else -> Color.Transparent
                            }
                            Box(
                                Modifier.padding(horizontal = 14.dp, vertical = 5.dp).fillMaxWidth()
                                    .background(if (i == picked && !answered) C.Card else C.Option, RoundedCornerShape(16.dp))
                                    .border(2.5.dp, border, RoundedCornerShape(16.dp))
                                    .clickable(enabled = !answered) { picked = i; fx?.play(Sfx.TAP) }
                                    .padding(horizontal = 18.dp, vertical = 15.dp),
                            ) {
                                Text(showOutput(o), color = Color.White, fontSize = 16.sp, fontFamily = if (o == "!CE") null else F.mono, style = noLiga)
                            }
                        }
                    }
                    if (!answered) {
                        Box(Modifier.fillMaxWidth().background(C.Bar).padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Chunky("Submit", enabled = picked >= 0) {
                                answered = true
                                val right = v.options[picked] == v.answer
                                if (right) {
                                    gained = (100 * v.family.difficulty * multiplier(streak)).toInt()
                                    score += gained; streak++
                                    v.changed?.let { store.addMistake(v.family.id, it, -1) }
                                    fx?.play(Sfx.CORRECT)
                                } else {
                                    gained = 0; streak = 0; lives--
                                    (v.changed ?: v.combo.indices.random()).let { store.addMistake(v.family.id, it, 2) }
                                    fx?.play(Sfx.WRONG)
                                }
                            }
                        }
                    }
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    androidx.compose.animation.AnimatedVisibility(visible = answered, enter = slideInVertically(tween(260)) { it } + fadeIn()) {
                        Column(Modifier.fillMaxWidth().background(C.Bar, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                            SheetHandle()
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Mascot(64.dp, if (ok) Mood.HAPPY else Mood.SAD)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(if (ok) "+$gained" else if (lives > 0) "$lives ${if (lives == 1) "life" else "lives"} left" else "Out of lives", color = if (ok) C.Green else C.Red, fontFamily = F.mono, style = noLiga, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    if (ok && streak > 1) Text("$streak in a row", color = C.Yellow, fontSize = 14.sp)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Column(Modifier.fillMaxWidth().heightIn(max = 190.dp).verticalScroll(rememberScrollState())) {
                                val ch = v.changed
                                if (ch != null) {
                                    Text(md("**What changed:** ${v.family.say(ch, v.combo, v.set)}."), color = Color.White, fontSize = 15.sp, lineHeight = 22.sp)
                                    Spacer(Modifier.height(6.dp))
                                }
                                Text(md("**Answer:** `${showOutput(v.answer)}`"), color = Color.White, fontSize = 15.sp, lineHeight = 22.sp)
                                Spacer(Modifier.height(6.dp))
                                Text(md(v.family.explainFor(v.set)), color = C.Dim, fontSize = 14.sp, lineHeight = 21.sp)
                            }
                            Spacer(Modifier.height(12.dp))
                            Chunky(if (lives > 0) "Next" else "See score") {
                                if (lives <= 0) { over = true } else {
                                    v = gen.next(); count++; picked = -1; answered = false
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Code with the lines that differ from [prev] tinted, so the change is easy to see after answering. */
@Composable
private fun DiffCode(code: String, prev: String?) {
    val lines = code.lines()
    val old = prev?.lines()?.toSet() ?: emptySet()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(14.dp)) {
        val longest = lines.maxOfOrNull { it.length }?.coerceAtLeast(1) ?: 1
        val fit = maxWidth.value / (longest * 0.64f * LocalDensity.current.fontScale)
        val size = fit.coerceIn(10f, 15f)
        Column {
            lines.forEach { l ->
                val changed = prev != null && l !in old && l.isNotBlank()
                Text(
                    highlightCpp(l.ifEmpty { " " }), fontFamily = F.mono, style = noLiga, fontSize = size.sp, lineHeight = (size * 1.5f).sp, color = Syn.Plain,
                    modifier = Modifier.fillMaxWidth().background(if (changed) C.Yellow.copy(alpha = 0.18f) else Color.Transparent),
                )
            }
        }
    }
}

@Composable
private fun EndlessOver(score: Int, best: Int, record: Boolean, answered: Int, onDone: () -> Unit) {
    val fx = LocalFx.current
    LaunchedEffect(Unit) { fx?.play(if (record) Sfx.STREAK else Sfx.COMPLETE) }
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(score.toFloat(), tween(1100)) }
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        if (record && score > 0) Confetti()
        Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            BouncyIn { Icon(Icons.Rounded.EmojiEvents, null, tint = if (record) C.Yellow else C.Faint, modifier = Modifier.size(110.dp)) }
            Spacer(Modifier.height(14.dp))
            Text(if (record) "New high score!" else "Run over", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text("${shown.value.toInt()}", color = C.Yellow, fontFamily = F.mono, style = noLiga, fontSize = 48.sp, fontWeight = FontWeight.Bold)
            Text("points from $answered questions", color = C.Dim, fontSize = 15.sp)
            Spacer(Modifier.height(18.dp))
            Row(Modifier.border(2.dp, C.Card, RoundedCornerShape(16.dp)).padding(horizontal = 22.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bolt, null, tint = C.Yellow, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(6.dp))
                Text("Best: $best", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            Chunky("Continue", onClick = onDone)
        }
    }
}

/** Practice-tab card that starts an endless run, with a scope picker and the best scores. */
@Composable
fun EndlessCard(onStart: (String) -> Unit) {
    val ctx = LocalContext.current
    val store = remember { EndlessStore(ctx) }
    var scope by remember { mutableStateOf("all") }
    val scopes = listOf("all") + Families.courses()
    Raised(Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Overline("Endless practice", C.Yellow)
                    Spacer(Modifier.height(4.dp))
                    Text("Never the same question twice", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("${Families.all.size} program families, every answer verified by a compiler. Three lives.", color = C.Dim, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp))
                }
                Icon(Icons.Rounded.EmojiEvents, null, tint = C.Yellow, modifier = Modifier.size(40.dp))
            }
            Spacer(Modifier.height(12.dp))
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(scopes.size) { i ->
                    val s = scopes[i]
                    val sel = s == scope
                    Text(
                        if (s == "all") "All topics" else Content.course(s)?.title ?: s,
                        color = if (sel) Color.White else C.Dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.background(if (sel) C.Purple else C.Option, RoundedCornerShape(50)).clickable { scope = s }.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Best score: ${store.best(scope)}", color = C.Yellow, fontFamily = F.mono, style = noLiga, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Chunky("Start a run") { onStart(scope) }
        }
    }
}

@Suppress("unused")
private fun keep() = abs(0) + buildAnnotatedString { withStyle(SpanStyle()) {} }.length + TextAlign.Center.hashCode()
