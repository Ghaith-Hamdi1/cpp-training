package com.cppquiz

import android.Manifest
import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

// ---------------------------------------------------------------- shared pieces

/** A selectable answer-like card used by onboarding. */
@Composable
private fun ChoiceCard(title: String, sub: String?, selected: Boolean, onClick: () -> Unit) {
    Raised(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        face = if (selected) C.Card else C.Option, edge = C.CardEdge, shape = RoundedCornerShape(16.dp), depth = 4.dp, onClick = onClick,
    ) {
        Column(
            Modifier.fillMaxWidth().border(2.5.dp, if (selected) C.Cyan else Color.Transparent, RoundedCornerShape(16.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            if (sub != null) Text(sub, color = C.Dim, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** A sheet over the screen with an icon, a title, text and buttons. */
@Composable
fun NoticeSheet(
    icon: ImageVector, tint: Color, title: String, text: String,
    primary: String, onPrimary: () -> Unit, secondary: String? = null, onSecondary: () -> Unit = {},
    top: (@Composable () -> Unit)? = null,
) {
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onSecondary), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().background(C.Bar, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clickable(enabled = false) {}.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SheetHandle()
            Spacer(Modifier.height(14.dp))
            if (top != null) top() else BouncyIn {
                Box(Modifier.size(84.dp).background(tint.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(48.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            RichText(text, 16.sp, 23.sp, color = C.Dim)
            Spacer(Modifier.height(20.dp))
            Chunky(primary, onClick = onPrimary)
            if (secondary != null) { Spacer(Modifier.height(10.dp)); SecondaryButton(secondary, onClick = onSecondary) }
        }
    }
}

fun formatWait(ms: Long): String {
    val min = (ms / 60_000).coerceAtLeast(1)
    return if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"
}

// ---------------------------------------------------------------- onboarding

/** First launch: level, daily goal and reminder. Calls [onDone] with true when the placement check should run. */
@Composable
fun Onboarding(store: Store, onDone: (placement: Boolean) -> Unit) {
    val ctx = LocalContext.current
    var page by remember { mutableIntStateOf(0) }
    var level by remember { mutableIntStateOf(-1) }
    var goal by remember { mutableIntStateOf(1) }
    var hour by remember { mutableIntStateOf(-2) }

    fun finish() {
        store.chooseGoal(goal)
        val course = if (level == 1) "classes" else "fundamentals"
        Content.currentCourse = course
        CourseChoice.save(ctx, course)
        store.finishOnboarding()
        // the level was answered here, so the placement card on the path is not needed unless asked for
        if (level != 2) store.setPlacementDone()
        onDone(level == 2)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Reminder.save(ctx, granted, hour)
        finish()
    }
    fun lastStep() {
        when {
            hour < 0 -> { Reminder.save(ctx, false, Reminder.hour(ctx)); finish() }
            Reminder.canNotify(ctx) -> { Reminder.save(ctx, true, hour); finish() }
            Build.VERSION.SDK_INT >= 33 -> ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> { Reminder.save(ctx, true, hour); finish() }
        }
    }

    Column(Modifier.fillMaxSize().background(C.Bg)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (page > 0) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = C.Dim, modifier = Modifier.size(44.dp).clickable { page-- }.padding(8.dp))
            } else Spacer(Modifier.width(44.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) { ProgressPill(page / 3f, height = 8.dp) }
            Spacer(Modifier.width(52.dp))
        }
        AnimatedContent(
            page, label = "onboarding", modifier = Modifier.weight(1f),
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally { it * dir } + fadeIn()) togetherWith (slideOutHorizontally { -it * dir / 3 } + fadeOut())
            },
        ) { pg ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                when (pg) {
                    0 -> {
                        Spacer(Modifier.height(40.dp))
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { BouncyIn { Mascot(150.dp, Mood.HAPPY) } }
                        Spacer(Modifier.height(30.dp))
                        Text("Learn how C++ really behaves", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Short lessons, answers checked by a real compiler, animated walk-throughs, and practice that never asks the same question twice.",
                            color = C.Dim, fontSize = 17.sp, lineHeight = 25.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    1 -> {
                        Spacer(Modifier.height(18.dp))
                        Text("How well do you know C++?", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(18.dp))
                        ChoiceCard("New to C++", "Start with the fundamentals", level == 0) { level = 0 }
                        ChoiceCard("I know the basics", "Start with classes and the object model", level == 1) { level = 1 }
                        ChoiceCard("I use it every day", "Take a short placement check to skip what you know", level == 2) { level = 2 }
                    }
                    2 -> {
                        Spacer(Modifier.height(18.dp))
                        Text("Pick a daily goal", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                        Text("Meeting it keeps your streak alive.", color = C.Dim, fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp))
                        Spacer(Modifier.height(18.dp))
                        ChoiceCard("Casual", "1 lesson a day", goal == 1) { goal = 1 }
                        ChoiceCard("Regular", "2 lessons a day", goal == 2) { goal = 2 }
                        ChoiceCard("Serious", "3 lessons a day", goal == 3) { goal = 3 }
                    }
                    else -> {
                        Spacer(Modifier.height(18.dp))
                        Text("When should we remind you?", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                        Text("Only on days you have not met your goal yet.", color = C.Dim, fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp))
                        Spacer(Modifier.height(18.dp))
                        for ((h, label) in listOf(8 to "Morning", 12 to "Lunch break", 18 to "Evening", 21 to "Night")) {
                            ChoiceCard(label, "%02d:00".format(h), hour == h) { hour = h }
                        }
                        ChoiceCard("No reminders", null, hour == -1) { hour = -1 }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
        val ready = when (page) { 1 -> level >= 0; 3 -> hour != -2; else -> true }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Chunky(
                when (page) { 0 -> "Get started"; 3 -> "Let's go"; else -> "Continue" }, enabled = ready,
            ) { if (page < 3) page++ else lastStep() }
        }
    }
}

// ---------------------------------------------------------------- hearts

@Composable
fun HeartsRow(hearts: Int, size: Int = 30) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (i in 0 until MAX_HEARTS) {
            Icon(Icons.Rounded.Favorite, null, tint = if (i < hearts) C.RedStrong else C.Option, modifier = Modifier.size(size.dp))
        }
    }
}

/** Shown when a lesson needs a heart and none is left. */
@Composable
fun OutOfHearts(store: Store, onPractice: () -> Unit, onClose: () -> Unit) {
    NoticeSheet(
        Icons.Rounded.Favorite, C.RedStrong, "Out of hearts",
        "A wrong first answer in a lesson costs a heart. The next one comes back in **${formatWait(store.nextHeartIn())}**, or finish a review now to earn one.",
        "Practice to earn a heart", onPractice, "Wait", onClose,
        top = { BouncyIn { HeartsRow(store.hearts()) } },
    )
}

// ---------------------------------------------------------------- achievements

class Badge(
    val id: String, val title: String, val desc: String, val icon: ImageVector, val tint: Color,
    val progress: (Store, Context) -> Pair<Int, Int>,
)

object Achievements {
    private fun prefs(c: Context) = c.getSharedPreferences("cppquiz", Context.MODE_PRIVATE)
    private fun lessons(s: Store) = s.completed.count { id -> Content.allNodes.any { it.id == id } }
    private fun endlessBest(c: Context) = c.getSharedPreferences("endless", Context.MODE_PRIVATE).all
        .filterKeys { it.startsWith("best:") }.values.maxOfOrNull { (it as? Int) ?: 0 } ?: 0
    private fun chapter(s: Store, id: String): Pair<Int, Int> {
        val ch = Content.chapters.firstOrNull { it.id == id } ?: return 0 to 1
        return ch.nodes.count { it.id in s.completed } to ch.nodes.size
    }
    private fun bestCourse(s: Store): Pair<Int, Int> = Content.courses.map { c ->
        val nodes = c.chapterIds.flatMap { id -> Content.chapters.firstOrNull { it.id == id }?.nodes.orEmpty() }
        nodes.count { it.id in s.completed } to nodes.size
    }.filter { it.second > 0 }.maxByOrNull { it.first.toFloat() / it.second } ?: (0 to 1)

    val all = listOf(
        Badge("first", "First steps", "Finish your first lesson", Icons.Rounded.School, C.Lavender) { s, _ -> lessons(s) to 1 },
        Badge("flawless", "Flawless", "Finish a lesson without a single mistake", Icons.Rounded.Star, C.Yellow) { s, _ -> s.perfect to 1 },
        Badge("sharp", "Sharpshooter", "Finish 10 lessons without mistakes", Icons.Rounded.Verified, C.Green) { s, _ -> s.perfect to 10 },
        Badge("streak3", "Warming up", "Reach a 3-day streak", Icons.Rounded.LocalFireDepartment, C.Streak) { s, _ -> s.bestStreak to 3 },
        Badge("streak7", "Week strong", "Reach a 7-day streak", Icons.Rounded.Whatshot, C.Streak) { s, _ -> s.bestStreak to 7 },
        Badge("streak30", "Unstoppable", "Reach a 30-day streak", Icons.Rounded.LocalFireDepartment, C.RedStrong) { s, _ -> s.bestStreak to 30 },
        Badge("virtual", "Virtuoso", "Finish the inheritance and virtual chapter", Icons.Rounded.Layers, C.Purple) { s, _ -> chapter(s, "c-virtual") },
        Badge("course", "Graduate", "Finish every lesson of a course", Icons.Rounded.EmojiEvents, C.Yellow) { s, _ -> bestCourse(s) },
        Badge("xp", "Scholar", "Earn 1000 XP", Icons.Rounded.Bolt, C.Yellow) { s, _ -> s.xp to 1000 },
        Badge("endless", "Endless", "Score 1000 points in one endless run", Icons.Rounded.AllInclusive, C.Cyan) { _, c -> endlessBest(c) to 1000 },
        Badge("cards", "Recall", "Review 50 recap cards", Icons.Rounded.Style, C.Cyan) { s, _ -> s.graded to 50 },
        Badge("answers", "Answers", "Answer 500 questions", Icons.Rounded.Psychology, C.Lavender) { s, _ -> s.answered to 500 },
    )

    fun earned(c: Context): Set<String> = prefs(c).getStringSet("badges", emptySet()) ?: emptySet()

    /** Badges reached since the last check; they are saved as earned. */
    fun check(s: Store, c: Context): List<Badge> {
        val have = earned(c)
        val fresh = all.filter { it.id !in have && it.progress(s, c).let { (a, b) -> a >= b } }
        if (fresh.isNotEmpty()) prefs(c).edit().putStringSet("badges", have + fresh.map { it.id }).apply()
        return fresh
    }
}

@Composable
private fun BadgeIcon(b: Badge, earned: Boolean, size: Int) {
    Box(
        Modifier.size(size.dp).background(if (earned) b.tint else C.Option, CircleShape)
            .border(3.dp, if (earned) Color.White.copy(alpha = 0.35f) else C.CardEdge, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(b.icon, null, tint = if (earned) Color.White else C.Faint, modifier = Modifier.size((size * 0.52f).dp))
    }
}

/** The grid of badges on the Profile tab; tap one to read what it takes. */
@Composable
fun AchievementsCard(store: Store) {
    val ctx = LocalContext.current
    val have = remember(store.xp, store.activities, store.graded) { Achievements.earned(ctx) }
    var open by remember { mutableStateOf<String?>(null) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SectionTitle("Achievements", Modifier.weight(1f))
        Text("${have.size}/${Achievements.all.size}", color = C.Dim, fontFamily = F.mono, style = noLiga, fontSize = 15.sp)
    }
    Spacer(Modifier.height(12.dp))
    Raised(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
            Achievements.all.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    row.forEach { b ->
                        val earned = b.id in have
                        val (a, total) = b.progress(store, ctx)
                        Column(
                            Modifier.weight(1f).clickable { open = if (open == b.id) null else b.id }.padding(horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            BadgeIcon(b, earned, 56)
                            Spacer(Modifier.height(6.dp))
                            Text(b.title, color = if (earned) Color.White else C.Dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1)
                            if (!earned) {
                                Spacer(Modifier.height(4.dp))
                                ProgressPill(a.coerceAtMost(total) / total.toFloat(), Modifier.padding(horizontal = 14.dp), height = 5.dp)
                            }
                        }
                    }
                }
                val sel = row.firstOrNull { it.id == open }
                if (sel != null) {
                    val (a, total) = sel.progress(store, ctx)
                    Text(
                        "${sel.desc} · ${a.coerceAtMost(total)}/$total", color = C.Lavender, fontSize = 14.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

/** Full-screen celebration for newly earned badges, one at a time. */
@Composable
fun BadgeUnlocked(badges: List<Badge>, onDone: () -> Unit) {
    var i by remember { mutableIntStateOf(0) }
    val b = badges[i]
    val fx = LocalFx.current
    androidx.compose.runtime.LaunchedEffect(i) { fx?.play(Sfx.COMPLETE) }
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Overline("Achievement unlocked", C.Lavender)
            Spacer(Modifier.height(26.dp))
            androidx.compose.runtime.key(i) { BouncyIn { BadgeIcon(b, true, 140) } }
            Spacer(Modifier.height(26.dp))
            Text(b.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(b.desc, color = C.Dim, fontSize = 17.sp, textAlign = TextAlign.Center)
        }
        androidx.compose.runtime.key(i) { Confetti() }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp)) {
            Chunky("Continue") { if (i + 1 < badges.size) i++ else onDone() }
        }
    }
}

// ---------------------------------------------------------------- cheat sheet

private class Note(val chapter: String, val lesson: String, val text: String, val code: String?)

private fun notesOf(courseId: String): List<Note> = Content.chaptersOf(courseId).flatMap { ch ->
    ch.nodes.filter { !it.boss }.flatMap { n ->
        if (n.steps.isNotEmpty()) n.steps.filter { it.info != null }.map { Note(ch.title, n.title, it.info!!, it.code) }
        else n.intro.map { Note(ch.title, n.title, it, null) }
    }
}

/** Every explanation of the current course on one searchable page. */
@Composable
fun CheatSheet(courseId: String, onClose: () -> Unit) {
    val notes = remember(courseId) { notesOf(courseId) }
    var query by remember { mutableStateOf("") }
    val q = query.trim().lowercase()
    val shown = if (q.isEmpty()) notes else notes.filter { n ->
        n.text.lowercase().contains(q) || n.code?.lowercase()?.contains(q) == true || n.lesson.lowercase().contains(q)
    }
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        Row(Modifier.fillMaxWidth().background(C.Bar).padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Close, "Close", tint = C.Dim, modifier = Modifier.size(44.dp).clickable(onClick = onClose).padding(8.dp))
            Column(Modifier.weight(1f)) {
                Text("Cheat sheet", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text(Content.course(courseId)?.title ?: "", color = C.Dim, fontSize = 13.sp)
            }
        }
        Row(
            Modifier.padding(16.dp).fillMaxWidth().background(C.Option, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = C.Dim, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("Search, e.g. virtual or move", color = C.Faint, fontSize = 16.sp)
                BasicTextField(
                    query, { query = it }, singleLine = true, cursorBrush = SolidColor(C.Lavender),
                    textStyle = TextStyle(color = Color.White, fontSize = 16.sp), modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) Icon(Icons.Rounded.Close, "Clear", tint = C.Dim, modifier = Modifier.size(22.dp).clickable { query = "" })
        }
        if (shown.isEmpty()) {
            Text("Nothing matches “$query”.", color = C.Dim, fontSize = 16.sp, modifier = Modifier.padding(20.dp))
        }
        LazyColumn(Modifier.fillMaxSize()) {
            var lastChapter = ""
            var lastLesson = ""
            val rows = mutableListOf<Any>()
            shown.forEach { n ->
                if (n.chapter != lastChapter) { rows += "C:" + n.chapter; lastChapter = n.chapter; lastLesson = "" }
                if (n.lesson != lastLesson) { rows += "L:" + n.lesson; lastLesson = n.lesson }
                rows += n
            }
            items(rows) { row ->
                when {
                    row is String && row.startsWith("C:") -> Text(
                        row.drop(2), color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 4.dp),
                    )
                    row is String -> Text(
                        row.drop(2).uppercase(), color = C.Lavender, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
                    )
                    row is Note -> Column(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) {
                        Row {
                            Box(Modifier.padding(top = 9.dp).size(6.dp).background(C.Lavender, CircleShape))
                            Spacer(Modifier.width(10.dp))
                            Box(Modifier.weight(1f)) { RichText(row.text, 16.sp, 23.sp) }
                        }
                        if (row.code != null) { Spacer(Modifier.height(8.dp)); CodeBlock(row.code) }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

// ---------------------------------------------------------------- settings: hearts and backup

@Composable
private fun SettingSwitch(icon: ImageVector, title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = C.Lavender, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp)
            Text(sub, color = C.Dim, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Switch(
            checked = on, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = C.Purple, checkedThumbColor = Color.White,
                uncheckedTrackColor = C.Bar, uncheckedThumbColor = C.Dim, uncheckedBorderColor = C.CardEdge,
            ),
        )
    }
}

/** Hearts on or off, and the streak freezes in stock. */
@Composable
fun HeartsCard(store: Store) {
    Raised(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            SettingSwitch(Icons.Rounded.Favorite, "Hearts", "A wrong first answer in a lesson costs one of $MAX_HEARTS", store.heartsOn) { store.chooseHearts(it) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AcUnit, null, tint = C.Cyan, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Streak freezes: ${store.freezes}/$MAX_FREEZES", color = Color.White, fontSize = 16.sp)
                    Text("Each covers one missed day. Earn one every 7 streak days.", color = C.Dim, fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
        }
    }
}

object Backup {
    private val FILES = listOf("cppquiz", "endless")

    fun export(c: Context): String {
        val root = JSONObject().put("app", "cppquiz").put("version", 1)
        val files = JSONObject()
        for (f in FILES) {
            val o = JSONObject()
            c.getSharedPreferences(f, Context.MODE_PRIVATE).all.forEach { (k, v) ->
                o.put(k, when (v) {
                    is Boolean -> JSONObject().put("t", "b").put("v", v)
                    is Int -> JSONObject().put("t", "i").put("v", v)
                    is Long -> JSONObject().put("t", "l").put("v", v)
                    is Float -> JSONObject().put("t", "f").put("v", v.toDouble())
                    is String -> JSONObject().put("t", "s").put("v", v)
                    is Set<*> -> JSONObject().put("t", "set").put("v", JSONArray(v.map { it.toString() }))
                    else -> return@forEach
                })
            }
            files.put(f, o)
        }
        return root.put("prefs", files).toString(1)
    }

    /** Replaces all progress with the backup. Throws when the text is not a backup of this app. */
    fun import(c: Context, text: String) {
        val root = JSONObject(text)
        require(root.optString("app") == "cppquiz") { "not a C++ Quiz backup" }
        val files = root.getJSONObject("prefs")
        for (f in FILES) {
            val o = files.optJSONObject(f) ?: continue
            val e = c.getSharedPreferences(f, Context.MODE_PRIVATE).edit().clear()
            for (k in o.keys()) {
                val item = o.getJSONObject(k)
                when (item.getString("t")) {
                    "b" -> e.putBoolean(k, item.getBoolean("v"))
                    "i" -> e.putInt(k, item.getInt("v"))
                    "l" -> e.putLong(k, item.getLong("v"))
                    "f" -> e.putFloat(k, item.getDouble("v").toFloat())
                    "s" -> e.putString(k, item.getString("v"))
                    "set" -> { val a = item.getJSONArray("v"); e.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
                }
            }
            e.commit()
        }
    }
}

/** Export progress to a file, or restore it from one. */
@Composable
fun BackupCard() {
    val ctx = LocalContext.current
    var status by remember { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        status = runCatching {
            ctx.contentResolver.openOutputStream(uri)!!.use { it.write(Backup.export(ctx).toByteArray()) }
            "Progress saved."
        }.getOrElse { "Could not save: ${it.message}" }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            Backup.import(ctx, text)
            (ctx as? Activity)?.recreate()
        }.onFailure { status = "Could not restore: ${it.message}" }
    }
    Raised(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth().clickable { save.launch("cppquiz-progress.json") }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.FileUpload, null, tint = C.Lavender, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(14.dp))
                Text("Back up progress to a file", color = Color.White, fontSize = 17.sp)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(C.CardEdge))
            Row(Modifier.fillMaxWidth().clickable { open.launch(arrayOf("application/json", "text/plain", "*/*")) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.FileDownload, null, tint = C.Lavender, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(14.dp))
                Text("Restore progress from a file", color = Color.White, fontSize = 17.sp)
            }
            status?.let { Text(it, color = C.Dim, fontSize = 14.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) }
        }
    }
}
