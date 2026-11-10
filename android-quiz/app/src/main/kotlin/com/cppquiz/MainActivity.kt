package com.cppquiz

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Content.load(applicationContext)
        Families.load(applicationContext)
        Content.currentCourse = CourseChoice.load(applicationContext)
        val store = Store(applicationContext)
        val fx = Fx(applicationContext)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density * UI_SCALE, d.fontScale), LocalFx provides fx) {
                    ProvideTextStyle(TextStyle(fontFamily = F.sans, color = Color.White)) {
                        Surface(Modifier.fillMaxSize(), color = C.Bg) {
                            Box(Modifier.safeDrawingPadding().background(C.Bg)) { App(store) }
                        }
                    }
                }
            }
        }
    }
}

private class Session(
    val nodeId: String?, val steps: List<Step>,
    /** Set for the placement check: each tested chapter with the question ids asked for it. */
    val placement: List<Pair<Chapter, List<String>>>? = null,
)

private fun placementSession(): Session {
    val rnd = Random(System.nanoTime())
    val parts = Placement.chapters.map { it to Placement.questionIds(it, rnd) }
    return Session(null, parts.flatMap { (_, ids) -> ids.map { stepFor(it, rnd) } }, parts)
}

private fun nodeSession(nodeId: String): Session {
    val node = Content.node(nodeId)!!
    val rnd = Random(System.nanoTime())
    val steps = if (node.steps.isNotEmpty()) {
        node.steps.map { s -> if (s.item != null) stepFor(s.item, rnd) else if (s.trace != null) Step.Walk(s.trace) else Step.Info(s.info ?: "", s.code) }
    } else {
        node.intro.map { Step.Info(it) } + node.items.map { stepFor(it, rnd) }
    }
    return Session(nodeId, steps)
}

/** A short review: missed items first, else items of lessons already finished, else anything in [fallback]. */
private fun reviewSession(store: Store, scope: List<String>, fallback: List<String>, size: Int): Session {
    val rnd = Random(System.nanoTime())
    val missed = scope.filter { it in store.missed }
    val seen = scope.filter { id -> Content.allNodes.any { it.id in store.completed && id in it.items } }
    val pool = missed.ifEmpty { seen }.ifEmpty { fallback }
    return Session(null, pool.shuffled(rnd).take(size).map { stepFor(it, rnd) })
}

@Composable
private fun App(store: Store) {
    var tab by remember { mutableIntStateOf(0) }
    var session by remember { mutableStateOf<Session?>(null) }
    var result by remember { mutableStateOf<LessonSummary?>(null) }
    var chapterDone by remember { mutableStateOf<Chapter?>(null) }
    var showChapter by remember { mutableStateOf<Chapter?>(null) }
    var deck by remember { mutableStateOf<List<RecapCard>?>(null) }
    var activity by remember { mutableStateOf(false) }
    var overview by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var placementRows by remember { mutableStateOf<List<PlacementRow>?>(null) }
    var endless by remember { mutableStateOf<String?>(null) }
    var onboarding by remember { mutableStateOf(!store.onboarded && store.activities == 0 && !store.placementDone) }
    var noHearts by remember { mutableStateOf(false) }
    var badges by remember { mutableStateOf<List<Badge>?>(null) }
    var cheat by remember { mutableStateOf(false) }
    val home = session == null && result == null && showChapter == null && endless == null && placementRows == null && deck == null && !onboarding
    LaunchedEffect(home) {
        if (home) Achievements.check(store, ctx).takeIf { it.isNotEmpty() }?.let { badges = it }
    }
    fun openNode(id: String) {
        if (store.heartsOn && id !in store.completed && store.hearts() == 0) noHearts = true else session = nodeSession(id)
    }
    fun refillReview() { noHearts = false; session = reviewSession(store, Content.allItems, Content.allItems, 8) }

    val s = session
    val r = result
    val sc = showChapter
    val dk = deck
    val pr = placementRows
    when {
        badges != null -> {
            BackHandler { badges = null }
            BadgeUnlocked(badges!!) { badges = null }
        }
        onboarding -> {
            BackHandler { }
            Onboarding(store) { placement -> onboarding = false; if (placement) session = placementSession() }
        }
        cheat -> {
            BackHandler { cheat = false }
            CheatSheet(Content.currentCourse) { cheat = false }
        }
        endless != null -> {
            BackHandler { }
            EndlessRun(endless!!) { pts -> store.addXp(pts / 10); endless = null }
        }
        pr != null -> {
            BackHandler { placementRows = null }
            PlacementResult(pr) { placementRows = null; tab = 0 }
        }
        dk != null -> {
            BackHandler { deck = null }
            CardReview(dk, onGrade = { c, good -> store.gradeCard(c.id, good) }, onClose = { deck = null })
        }
        sc != null -> {
            BackHandler { showChapter = null }
            val next = Content.chapters.getOrNull(Content.chapters.indexOf(sc) + 1)
            val nextText = next?.let { it.title + if (it.ready) "" else " (coming soon)" }
            ChapterComplete(sc.title, CHAPTER_BONUS, nextText) { showChapter = null }
        }
        r != null -> {
            BackHandler { result = null }
            LessonComplete(r) {
                result = null
                chapterDone?.let { showChapter = it; chapterDone = null }
            }
        }
        s != null -> {
            BackHandler { }
            val useHearts = remember(s) { store.heartsOn && s.placement == null && s.nodeId != null && s.nodeId !in store.completed }
            LessonRunner(
                hearts = if (useHearts) store.hearts() else null,
                onMiss = { store.loseHeart() },
                outOfHearts = { quit -> OutOfHearts(store, onPractice = { refillReview() }, onClose = quit) },
                steps = s.steps,
                onQuit = { session = null },
                allowRetry = s.placement == null,
                onDone = { res, recovered ->
                    val parts = s.placement
                    if (parts != null) {
                        // Placement: chapters passed in order are marked done; it earns no XP and no streak.
                        val right = res.toMap()
                        var passing = true
                        val rows = parts.map { (ch, ids) ->
                            val c = ids.count { right[it] == true }
                            val skip = passing && c >= Placement.PASS
                            if (!skip) passing = false
                            PlacementRow(ch, c, ids.size, skip)
                        }
                        store.markCompleted(rows.filter { it.skipped }.flatMap { r -> r.chapter.nodes.map { it.id } })
                        store.setPlacementDone()
                        session = null
                        placementRows = rows
                    } else {
                        val before = store.liveStreak
                        chapterDone = store.finish(s.nodeId, res, recovered)
                        session = null
                        val (week, todayIdx) = store.week()
                        result = LessonSummary(res, store.goal, store.doneToday, before, store.liveStreak, week, todayIdx)
                    }
                },
            )
        }
        else -> Box(Modifier.fillMaxSize()) { Column(Modifier.fillMaxSize()) {
            if (tab == 0) TopStats(store, onStreak = { activity = true })
            Box(Modifier.weight(1f)) {
                when (tab) {
                    0 -> LearnScreen(
                        store,
                        onNode = { openNode(it) },
                        onPracticeChapter = { ch ->
                            val items = ch.nodes.flatMap { it.items }
                            session = reviewSession(store, items, items, 8)
                        },
                        onPlacement = { session = placementSession() },
                        onHeader = { overview = true },
                    )
                    1 -> PracticeScreen(
                        store,
                        onStartMistakes = {
                            session = reviewSession(store, Content.allItems, Content.allItems, 10)
                        },
                        onStartNode = { openNode(it) },
                        onCheatSheet = { cheat = true },
                        onStartCards = { deck = store.dueCards().mapNotNull { Content.card(it) }.shuffled() },
                        onEndless = { endless = it },
                    )
                    else -> ProfileScreen(store, onPlacement = { tab = 0; session = placementSession() })
                }
            }
            BottomNav(tab) { tab = it }
        }
        if (noHearts) { BackHandler { noHearts = false }; OutOfHearts(store, onPractice = { refillReview() }, onClose = { noHearts = false }) }
        if (store.frozeNotice > 0) {
            val d = store.frozeNotice
            NoticeSheet(
                Icons.Rounded.AcUnit, C.Cyan, "Streak saved",
                "A streak freeze covered $d missed day${if (d == 1) "" else "s"}, so your **${store.liveStreak}-day streak** lives on. Freezes left: ${store.freezes}.",
                "Nice", { store.frozeNotice = 0 }, onSecondary = { store.frozeNotice = 0 },
            )
        }
        if (activity) { BackHandler { activity = false }; ActivitySheet(store) { activity = false } }
        if (overview) { BackHandler { overview = false }; CourseOverview(store, onClose = { overview = false }, onSwitch = { picker = true }) }
        if (picker) {
            BackHandler { picker = false }
            CoursePicker(store, onPick = { id -> Content.currentCourse = id; CourseChoice.save(ctx, id); picker = false; overview = false }, onClose = { picker = false })
        }
        }
    }
}
