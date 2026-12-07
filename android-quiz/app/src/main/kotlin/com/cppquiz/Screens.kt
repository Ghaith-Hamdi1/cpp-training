package com.cppquiz

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ---------------------------------------------------------------- top bar of the Learn tab

@Composable
private fun StatChip(icon: ImageVector, tint: Color, value: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Row(
        modifier.background(C.Bg.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(8.dp))
        Text(value, color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 19.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun TopStats(store: Store, onStreak: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(C.Bar).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        StatChip(Icons.Rounded.Bolt, C.Yellow, "${store.xp}", Modifier.weight(1f))
        StatChip(Icons.Rounded.CheckCircle, C.Green, "${store.completed.size}", Modifier.weight(1f))
        val streak = store.liveStreak
        StatChip(Icons.Rounded.LocalFireDepartment, if (streak > 0) C.Streak else C.FlameOff, "$streak", Modifier.weight(1f), onClick = onStreak)
    }
}

// ---------------------------------------------------------------- the lesson path

private enum class NodeKind { DONE, OPEN, LOCKED, PRACTICE }

private val NODE = 100.dp

@Composable
private fun PathNode(kind: NodeKind, current: Boolean, onClick: () -> Unit) {
    val face = when (kind) {
        NodeKind.DONE -> C.Purple
        NodeKind.LOCKED -> C.Locked
        else -> C.Card
    }
    val edge = when (kind) {
        NodeKind.DONE -> C.PurpleEdge
        NodeKind.LOCKED -> C.LockedEdge
        else -> C.CardEdge
    }
    val shape = if (kind == NodeKind.PRACTICE) CircleShape else RoundedCornerShape(28.dp)
    Box(
        Modifier.size(NODE).drawBehind {
            if (current) {
                val r = 12.dp.toPx()
                drawRoundRect(
                    Color(0xFF7D68B8), Offset(-r, -r), Size(size.width + 2 * r, size.height + 2 * r),
                    CornerRadius(38.dp.toPx()), style = Stroke(4.dp.toPx()),
                )
            }
        },
    ) {
        Raised(
            Modifier.size(NODE), face = face, edge = edge, shape = shape, depth = 8.dp,
            onClick = if (kind == NodeKind.LOCKED) null else onClick,
        ) {
            Box(Modifier.fillMaxWidth().height(NODE - 8.dp), contentAlignment = Alignment.Center) {
                when (kind) {
                    NodeKind.DONE -> Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(54.dp))
                    NodeKind.LOCKED -> Icon(Icons.Rounded.Lock, null, tint = C.Faint, modifier = Modifier.size(38.dp))
                    NodeKind.PRACTICE -> Icon(Icons.Rounded.Bolt, null, tint = Color.White, modifier = Modifier.size(50.dp))
                    NodeKind.OPEN -> Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(64.dp))
                }
            }
        }
    }
}

private val nodeFractions = floatArrayOf(0.5f, 1f, 0.5f, 0f)

@Composable
private fun ChapterPath(
    chapter: Chapter, store: Store, firstOpen: String?, onNode: (String) -> Unit, onPractice: () -> Unit,
) {
    val nodeCount = chapter.nodes.size + 1
    val step = 150.dp
    BoxWithConstraints(Modifier.fillMaxWidth().height(step * (nodeCount - 1) + NODE + 64.dp)) {
        val density = LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }
        val nodePx = with(density) { NODE.toPx() }
        val margin = with(density) { 22.dp.toPx() }
        val stepPx = with(density) { step.toPx() }
        val topPx = with(density) { 34.dp.toPx() }
        val left = margin + nodePx / 2
        val right = wPx - margin - nodePx / 2
        fun cx(i: Int) = left + (right - left) * nodeFractions[i % nodeFractions.size]
        fun cy(i: Int) = topPx + nodePx / 2 + stepPx * i

        Canvas(Modifier.fillMaxSize()) {
            val gap = size.width / 5f
            var y = gap / 2
            while (y < size.height) {
                var x = gap / 2
                while (x < size.width) { drawCircle(C.Dot, 7.dp.toPx(), Offset(x, y)); x += gap }
                y += gap
            }
            val stroke = Stroke(
                11.dp.toPx(), cap = StrokeCap.Butt, join = StrokeJoin.Round,
                pathEffect = PathEffect.cornerPathEffect(56.dp.toPx()),
            )
            for (i in 0 until nodeCount - 1) {
                val a = Offset(cx(i), cy(i)); val b = Offset(cx(i + 1), cy(i + 1))
                val path = Path().apply {
                    moveTo(a.x, a.y)
                    if (i % 2 == 0) lineTo(b.x, a.y) else lineTo(a.x, b.y)
                    lineTo(b.x, b.y)
                }
                drawPath(path, C.Path, style = stroke)
            }
        }
        for (i in 0 until nodeCount) {
            val isPractice = i == chapter.nodes.size
            val node = chapter.nodes.getOrNull(i)
            val kind = when {
                isPractice -> NodeKind.PRACTICE
                node!!.id in store.completed -> NodeKind.DONE
                node.id == firstOpen -> NodeKind.OPEN
                else -> NodeKind.LOCKED
            }
            Box(Modifier.offset { IntOffset((cx(i) - nodePx / 2).roundToInt(), (cy(i) - nodePx / 2).roundToInt()) }) {
                PathNode(kind, current = node != null && node.id == firstOpen, onClick = { if (node == null) onPractice() else onNode(node.id) })
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LearnScreen(store: Store, onNode: (String) -> Unit, onPracticeChapter: (Chapter) -> Unit, onPlacement: () -> Unit, onHeader: () -> Unit = {}) {
    var sheet by remember { mutableStateOf<Chapter?>(null) }
    val firstOpen = Content.readyNodes.firstOrNull { it.id !in store.completed }?.id
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        LazyColumn(Modifier.fillMaxSize()) {
            if (!store.placementDone && store.completed.isEmpty()) {
                item(key = "placement") { PlacementBanner(onStart = onPlacement, onDismiss = { store.setPlacementDone() }) }
            }
            item(key = "goal") { DailyGoalCard(store) }
            for (ch in Content.readyChapters) {
                stickyHeader(key = "h-" + ch.id) {
                    val done = ch.nodes.count { it.id in store.completed }
                    ChapterHeader(Content.course(Content.currentCourse)?.title ?: "C++", ch.title, done / ch.nodes.size.toFloat(), onHeader)
                }
                item(key = "p-" + ch.id) {
                    ChapterPath(ch, store, firstOpen, onNode, onPractice = { sheet = ch })
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
        sheet?.let { ch ->
            val done = ch.nodes.count { it.id in store.completed }
            Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { sheet = null }) {
                Column(
                    Modifier.align(Alignment.Center).padding(24.dp).fillMaxWidth()
                        .background(Color(0xFF1C1F3B), RoundedCornerShape(28.dp))
                        .border(2.dp, C.Card, RoundedCornerShape(28.dp))
                        .clickable(enabled = false) {}
                        .padding(24.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("PRACTICE OPTIONAL", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.Bolt, null, tint = C.Yellow, modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(ch.title.substringAfter(". "), color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp)
                    Spacer(Modifier.height(18.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("CHAPTER", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("$done/${ch.nodes.size}", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    ProgressPill(done / ch.nodes.size.toFloat(), track = C.Bar)
                    Spacer(Modifier.height(22.dp))
                    Chunky("Start practicing", onClick = { sheet = null; onPracticeChapter(ch) })
                }
            }
        }
    }
}

@Composable
private fun ChapterHeader(course: String, title: String, progress: Float, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().background(C.Bg).padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 6.dp)) {
        Raised(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), depth = 7.dp, onClick = onClick) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp)) {
                Text(course, color = C.Dim, fontSize = 15.sp)
                Spacer(Modifier.height(4.dp))
                Text(title, color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 19.sp, fontWeight = FontWeight.Bold, lineHeight = 25.sp)
                Spacer(Modifier.height(16.dp))
                ProgressPill(progress, height = 8.dp)
            }
        }
    }
}

/** The ring for today's lessons against the daily goal, with the streak it protects. */
@Composable
private fun DailyGoalCard(store: Store) {
    val goal = store.goal
    val done = minOf(store.doneToday, goal)
    val met = done >= goal
    Raised(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), shape = RoundedCornerShape(24.dp)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(62.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = 7.dp.toPx()
                    val tl = Offset(w / 2, w / 2)
                    val sz = Size(size.width - w, size.height - w)
                    drawArc(C.Track, 0f, 360f, false, tl, sz, style = Stroke(w))
                    if (done > 0) drawArc(if (met) C.Green else C.Lavender, -90f, 360f * done / goal, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round))
                }
                if (met) Icon(Icons.Rounded.Check, null, tint = C.Green, modifier = Modifier.size(30.dp))
                else Text("$done/$goal", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Daily goal", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (met) "Goal met. Your streak is safe today."
                    else "Finish ${goal - done} more lesson${if (goal - done == 1) "" else "s"} to keep your streak",
                    color = C.Dim, fontSize = 15.sp, lineHeight = 21.sp,
                )
            }
            Icon(
                Icons.Rounded.LocalFireDepartment, null, tint = if (store.liveStreak > 0) C.Flame else C.FlameOff,
                modifier = Modifier.size(26.dp),
            )
            Text("${store.liveStreak}", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ---------------------------------------------------------------- Practice tab

@Composable
fun PracticeScreen(
    store: Store, onStartMistakes: () -> Unit, onStartNode: (String) -> Unit, onStartCards: () -> Unit,
    onEndless: (String) -> Unit = {},
    onCheatSheet: () -> Unit = {},
) {
    val n = store.missed.size
    val due = store.dueCards().size
    val done = Content.allNodes.filter { it.id in store.completed }
    Column(Modifier.fillMaxSize().background(C.Bg).verticalScroll(rememberScrollState())) {
        // Daily review header on a light lavender band, like the reference app.
        Box(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xFFEDE3FF), Color(0xFFDCCBFF))))
                .padding(20.dp),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    "DAILY REVIEW", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp,
                    modifier = Modifier.background(C.Bar, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 7.dp),
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (n > 0) "Fix $n missed question${if (n == 1) "" else "s"}" else "Mixed review",
                            color = C.Ink, fontFamily = F.mono, style = noLiga, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Bolt, null, tint = C.Ink, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("${if (n > 0) minOf(n, 10) else 10} questions", color = C.Ink, fontSize = 16.sp)
                        }
                    }
                    Mascot(92.dp, Mood.NEUTRAL)
                }
                Spacer(Modifier.height(16.dp))
                Chunky("Start now", onClick = onStartMistakes)
            }
        }
        Spacer(Modifier.height(22.dp))
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ModeCard(
                Icons.Rounded.Style, C.Cyan, "Recap cards",
                if (due > 0) "$due due today" else "None due", Modifier.weight(1f),
                onClick = if (due > 0) onStartCards else null,
            )
            ModeCard(
                Icons.AutoMirrored.Rounded.MenuBook, C.Lavender, "Cheat sheet",
                Content.course(Content.currentCourse)?.title ?: "", Modifier.weight(1f), onClick = onCheatSheet,
            )
        }
        Spacer(Modifier.height(26.dp))
        EndlessCard(onStart = onEndless)
        Spacer(Modifier.height(26.dp))
        SectionTitle("Practice past topics", Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(12.dp))
        if (done.isEmpty()) {
            Text("Finish a lesson to unlock it here.", color = C.Dim, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 20.dp))
        } else {
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(done, key = { it.id }) { node ->
                    Raised(Modifier.width(172.dp), shape = RoundedCornerShape(24.dp), onClick = { onStartNode(node.id) }) {
                        Column(Modifier.fillMaxWidth().height(150.dp).padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Bolt, null, tint = C.Yellow, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("${node.items.size} questions", color = Color.White, fontSize = 14.sp)
                            }
                            Text(node.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 23.sp)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(26.dp))
        SectionTitle("Your practice progress", Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.padding(horizontal = 20.dp).fillMaxWidth().border(2.dp, C.Card, RoundedCornerShape(18.dp)).padding(vertical = 18.dp),
        ) {
            ProgressNumber("${store.activities}", "Activities done", Color(0xFF7FB7FF), Modifier.weight(1f))
            Box(Modifier.width(2.dp).height(60.dp).background(C.Card))
            ProgressNumber("${store.answered}", "Questions answered", C.Lavender, Modifier.weight(1f))
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun ModeCard(icon: ImageVector, tint: Color, title: String, sub: String, modifier: Modifier, onClick: (() -> Unit)?) {
    Raised(modifier, shape = RoundedCornerShape(22.dp), onClick = onClick) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(30.dp))
            Spacer(Modifier.height(12.dp))
            Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = C.Dim, fontSize = 14.sp)
        }
    }
}

@Composable
private fun ProgressNumber(value: String, label: String, color: Color, modifier: Modifier) {
    Column(modifier.padding(horizontal = 18.dp)) {
        Text(value, color = color, fontFamily = F.mono, style = noLiga, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Color.White, fontSize = 15.sp)
    }
}

// ---------------------------------------------------------------- Profile tab

@Composable
fun ProfileScreen(store: Store, onPlacement: () -> Unit) {
    var armed by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        Row(Modifier.fillMaxWidth().background(C.Bar).padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Profile", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Icon(
                Icons.Rounded.Settings, "Settings", tint = Color.White,
                modifier = Modifier.size(28.dp).clickable { scope.launch { scroll.animateScrollTo(scroll.maxValue) } },
            )
        }
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(6.dp))
            Box(contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.padding(bottom = 12.dp).size(124.dp).background(Color(0xFFC2185B), CircleShape), contentAlignment = Alignment.Center) {
                    Text("C", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 60.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    "LVL ${store.xp / 100 + 1}", color = C.Ink, fontFamily = F.mono, style = noLiga, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.background(Color.White, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text("C++ learner", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(22.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val streak = store.liveStreak
                ProfileStat(Icons.Rounded.LocalFireDepartment, if (streak > 0) C.Flame else C.FlameOff, "$streak", "DAYS STREAK", Modifier.weight(1f))
                ProfileStat(Icons.Rounded.Bolt, C.Yellow, "${store.xp}", "XP", Modifier.weight(1f))
                ProfileStat(Icons.Rounded.School, C.Lavender, "${store.completed.count { id -> Content.allNodes.any { it.id == id } }}/${Content.allNodes.size}", "LESSONS", Modifier.weight(1f))
            }
            Spacer(Modifier.height(28.dp))
            AchievementsCard(store)
            Spacer(Modifier.height(28.dp))
            SectionTitle("Settings", Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Raised(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Overline("Daily goal")
                    Text("Lessons to finish each day", color = Color.White, fontSize = 17.sp, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (g in 1..3) {
                            val on = store.goal == g
                            Raised(
                                Modifier.weight(1f), face = if (on) C.Purple else C.Option, edge = if (on) C.PurpleEdge else C.CardEdge,
                                shape = RoundedCornerShape(14.dp), depth = 4.dp, onClick = { store.chooseGoal(g) },
                            ) {
                                Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                    Text("$g", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            SoundCard()
            Spacer(Modifier.height(14.dp))
            HeartsCard(store)
            Spacer(Modifier.height(14.dp))
            BackupCard()
            Spacer(Modifier.height(14.dp))
            ReminderCard()
            Spacer(Modifier.height(14.dp))
            Raised(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth()) {
                    SettingsRow(Icons.Rounded.Flag, "Take the placement check", onPlacement)
                    Box(Modifier.fillMaxWidth().height(1.dp).background(C.CardEdge))
                    SettingsRow(
                        Icons.Rounded.Refresh, if (armed) "Tap again to erase all progress" else "Reset progress",
                        onClick = { if (armed) { store.reset(); armed = false } else armed = true },
                        color = if (armed) C.Red else Color.White,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            ReportsCard()
            Spacer(Modifier.height(14.dp))
            About()
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingsRow(icon: ImageVector, label: String, onClick: () -> Unit, color: Color = Color.White) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = C.Lavender, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, color = color, fontSize = 17.sp, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = C.Dim)
    }
}

/** Credit for the CppQuiz.org puzzles (CC BY-SA 4.0) and the fonts (SIL Open Font License). */
@Composable
internal fun About() {
    val uri = LocalUriHandler.current
    val lic = Content.puzzleLicense
    @Composable
    fun Link(label: String, url: String) {
        Text(
            label, color = C.Lavender, fontSize = 15.sp, textDecoration = TextDecoration.Underline,
            modifier = Modifier.clickable { uri.openUri(url) }.padding(vertical = 6.dp),
        )
    }
    Raised(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Overline("About and licences")
            Spacer(Modifier.height(8.dp))
            Text(
                lic.credit + " They are licensed under " + lic.name + ". " + lic.changes,
                color = Color.White, fontSize = 15.sp, lineHeight = 22.sp,
            )
            Link("cppquiz.org", "https://cppquiz.org")
            Link(lic.name + " licence", lic.url)
            Link("Source of the questions", lic.source)
            Spacer(Modifier.height(8.dp))
            Text(
                "Fonts: Inter and JetBrains Mono, both under the SIL Open Font License 1.1.",
                color = C.Dim, fontSize = 14.sp, lineHeight = 20.sp,
            )
            Link("SIL Open Font License", "https://openfontlicense.org")
        }
    }
}

@Composable
internal fun ProfileStat(icon: ImageVector, tint: Color, value: String, label: String, modifier: Modifier) {
    Raised(modifier, shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(34.dp))
            Spacer(Modifier.height(6.dp))
            Text(value, color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
        }
    }
}

// ---------------------------------------------------------------- bottom navigation

@Composable
fun BottomNav(
    tab: Int, onTab: (Int) -> Unit,
    items: List<Triple<ImageVector, ImageVector, String>> = listOf(
        Triple(Icons.Rounded.School, Icons.Outlined.School, "Learn"),
        Triple(Icons.Rounded.Bolt, Icons.Outlined.Bolt, "Practice"),
        Triple(Icons.Rounded.AccountCircle, Icons.Outlined.AccountCircle, "Profile"),
    ),
) {
    Row(Modifier.fillMaxWidth().background(C.Bar).padding(top = 10.dp, bottom = 8.dp)) {
        items.forEachIndexed { i, (on, off, label) ->
            val sel = i == tab
            Column(
                Modifier.weight(1f).clickable { onTab(i) }.padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(if (sel) on else off, label, tint = if (sel) Color.White else C.Dim, modifier = Modifier.size(30.dp))
                Spacer(Modifier.height(2.dp))
                Text(
                    label, fontSize = 14.sp, color = if (sel) Color.White else C.Dim,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}

/** Switch and time for the daily reminder; asks for the notification permission when it is needed. */
@Composable
internal fun ReminderCard() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Reminder.enabled(ctx) && Reminder.canNotify(ctx)) }
    var hour by remember { mutableStateOf(Reminder.hour(ctx)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        on = granted
        Reminder.save(ctx, granted, hour)
    }
    Raised(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Overline("Daily reminder")
                    Text("A nudge until you meet the goal", color = Color.White, fontSize = 17.sp, modifier = Modifier.padding(top = 4.dp))
                }
                Switch(
                    checked = on,
                    onCheckedChange = { want ->
                        if (!want) {
                            on = false; Reminder.save(ctx, false, hour)
                        } else if (Reminder.canNotify(ctx)) {
                            on = true; Reminder.save(ctx, true, hour)
                        } else if (Build.VERSION.SDK_INT >= 33) {
                            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = C.Purple, checkedThumbColor = Color.White,
                        uncheckedTrackColor = C.Bar, uncheckedThumbColor = C.Dim, uncheckedBorderColor = C.CardEdge,
                    ),
                )
            }
            if (on) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (h in listOf(8, 12, 18, 20)) {
                        val sel = hour == h
                        Raised(
                            Modifier.weight(1f), face = if (sel) C.Purple else C.Option, edge = if (sel) C.PurpleEdge else C.CardEdge,
                            shape = RoundedCornerShape(12.dp), depth = 4.dp, onClick = { hour = h; Reminder.save(ctx, true, h) },
                        ) {
                            Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                Text("%02d:00".format(h), color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A row of three equal stat cards, used by result screens. */
@Composable
fun StatRow(vararg stats: Triple<ImageVector, Color, Pair<String, String>>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        stats.forEach { (icon, tint, vl) ->
            ProfileStat(icon, tint, vl.first, vl.second, Modifier.weight(1f))
        }
    }
}


@Composable
private fun SwitchRow(icon: ImageVector, label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = C.Lavender, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = on, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = C.Purple, checkedThumbColor = Color.White,
                uncheckedTrackColor = C.Bar, uncheckedThumbColor = C.Dim, uncheckedBorderColor = C.CardEdge,
            ),
        )
    }
}

/** Sound effects and vibration switches. */
@Composable
internal fun SoundCard() {
    val fx = LocalFx.current ?: return
    Raised(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            SwitchRow(Icons.AutoMirrored.Rounded.VolumeUp, "Sound effects", fx.soundOn) { fx.setSound(it) }
            SwitchRow(Icons.Rounded.Vibration, "Vibration", fx.hapticsOn) { fx.setHaptics(it) }
        }
    }
}

/** Exercises reported from a lesson's flag button, so they can be fixed. */
@Composable
private fun ReportsCard() {
    val ctx = LocalContext.current
    var list by remember { mutableStateOf(Reports.all(ctx)) }
    Raised(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Overline("Reported exercises")
            Spacer(Modifier.height(6.dp))
            if (list.isEmpty()) {
                Text("None yet. Use the flag in a lesson when a question looks wrong.", color = C.Dim, fontSize = 15.sp, lineHeight = 21.sp)
            } else {
                list.forEach { (id, why) ->
                    Text("$id \u00b7 $why", color = Color.White, fontSize = 14.sp, fontFamily = F.mono, style = noLiga, modifier = Modifier.padding(vertical = 3.dp))
                }
                Text(
                    "Clear the list", color = C.Lavender, fontSize = 15.sp,
                    modifier = Modifier.clickable { Reports.clear(ctx); list = emptyList() }.padding(top = 8.dp),
                )
            }
        }
    }
}

/** The streak calendar: this month, streak days filled, today ringed, and three stat tiles. */
@Composable
fun ActivitySheet(store: Store, onClose: () -> Unit) {
    val cal = java.util.Calendar.getInstance()
    val today = cal.get(java.util.Calendar.DAY_OF_MONTH)
    val monthName = java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.getDefault()).format(cal.time)
    cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
    val firstIdx = (cal.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7
    val daysInMonth = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
    val streak = store.liveStreak
    val metToday = store.doneToday >= store.goal
    val lastStreakDay = if (metToday) today else today - 1
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onClose), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().background(C.Bar, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clickable(enabled = false) {}.padding(horizontal = 16.dp).padding(bottom = 18.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Close, "Close", tint = C.Dim, modifier = Modifier.size(36.dp).clickable(onClick = onClose).padding(6.dp))
                Text("Activity", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(36.dp))
            }
            Text(monthName, color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                    Text(it, color = C.Dim, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(8.dp))
            val cells = firstIdx + daysInMonth
            for (row in 0 until (cells + 6) / 7) {
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    for (col in 0..6) {
                        val day = row * 7 + col - firstIdx + 1
                        Box(Modifier.weight(1f).height(38.dp), contentAlignment = Alignment.Center) {
                            if (day in 1..daysInMonth) {
                                val inStreak = streak > 0 && day <= lastStreakDay && day > lastStreakDay - streak
                                Box(
                                    Modifier.size(34.dp)
                                        .background(if (inStreak) C.Streak else Color.Transparent, CircleShape)
                                        .border(if (day == today) 2.dp else 0.dp, if (day == today) C.Lavender else Color.Transparent, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("$day", color = if (day > today) C.Faint else Color.White, fontSize = 14.sp, fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfileStat(Icons.Rounded.LocalFireDepartment, C.Streak, "$streak", "DAY STREAK", Modifier.weight(1f))
                ProfileStat(Icons.Rounded.Bolt, C.Yellow, "${store.doneToday}/${store.goal}", "LESSONS TODAY", Modifier.weight(1f))
                ProfileStat(Icons.Rounded.School, C.Lavender, "${store.xp}", "TOTAL XP", Modifier.weight(1f))
            }
        }
    }
}
