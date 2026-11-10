package com.cppquiz

import android.content.Context
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Remembers which course the Learn tab shows. */
object CourseChoice {
    private fun p(c: Context) = c.getSharedPreferences("cppquiz", Context.MODE_PRIVATE)
    fun load(c: Context) = p(c).getString("course", "fundamentals") ?: "fundamentals"
    fun save(c: Context, id: String) = p(c).edit().putString("course", id).apply()
}

/** Fraction of a course's lessons the learner finished. */
fun courseProgress(courseId: String, store: Store): Pair<Int, Int> {
    val nodes = Content.chaptersOf(courseId).flatMap { it.nodes }
    return nodes.count { it.id in store.completed } to nodes.size
}

/** A progress ring with the percentage inside, as on the reference overview. */
@Composable
fun PercentRing(fraction: Float, size: Dp = 52.dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 4.dp.toPx()
            val tl = Offset(w / 2, w / 2)
            val sz = Size(this.size.width - w, this.size.height - w)
            drawArc(C.Card, 0f, 360f, false, tl, sz, style = Stroke(w))
            if (fraction > 0f) drawArc(C.Lavender, -90f, 360f * fraction, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round))
        }
        Text("${(fraction * 100).toInt()}%", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** The course overview: course card with progress, then a timeline of its sections. */
@Composable
fun CourseOverview(store: Store, onClose: () -> Unit, onSwitch: () -> Unit) {
    val course = Content.course(Content.currentCourse) ?: return
    val (done, total) = courseProgress(course.id, store)
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        Row(Modifier.fillMaxWidth().padding(8.dp)) {
            Icon(Icons.Rounded.Close, "Close", tint = C.Dim, modifier = Modifier.size(44.dp).clickable(onClick = onClose).padding(9.dp))
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text("Course", color = C.Dim, fontSize = 15.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(course.title, color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp, modifier = Modifier.weight(1f))
                Raised(Modifier.size(46.dp), face = C.Card, edge = C.CardEdge, shape = RoundedCornerShape(12.dp), depth = 4.dp, onClick = onSwitch) {
                    Box(Modifier.fillMaxWidth().height(42.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.SwapHoriz, "Switch course", tint = Color.White)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Column(Modifier.fillMaxWidth().border(2.dp, C.Card, RoundedCornerShape(16.dp)).padding(16.dp)) {
                Text(course.blurb, color = Color.White, fontSize = 15.sp, lineHeight = 21.sp)
                Spacer(Modifier.height(12.dp))
                ProgressPill(if (total == 0) 0f else done / total.toFloat(), height = 8.dp)
                Spacer(Modifier.height(6.dp))
                Row {
                    Text("${if (total == 0) 0 else done * 100 / total}% complete", color = C.Dim, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text("$done/$total", color = C.Dim, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(18.dp))
            val chapters = Content.chaptersOf(course.id)
            chapters.forEachIndexed { i, ch ->
                val d = ch.nodes.count { it.id in store.completed }
                val f = if (ch.nodes.isEmpty()) 0f else d / ch.nodes.size.toFloat()
                Row(Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PercentRing(f)
                        if (i < chapters.size - 1) Box(Modifier.width(3.dp).height(46.dp).background(if (f >= 1f) C.Lavender else C.Card))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f).padding(top = 4.dp, bottom = 12.dp)) {
                        Text(ch.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        if (ch.desc.isNotEmpty()) Text(ch.desc, color = C.Dim, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp))
                        Text("${ch.nodes.size} lessons", color = C.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Pick a course: every course with its progress; the current one is ticked. */
@Composable
fun CoursePicker(store: Store, onPick: (String) -> Unit, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onClose), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().background(C.Bar, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clickable(enabled = false) {}.padding(horizontal = 16.dp).padding(bottom = 18.dp),
        ) {
            SheetHandle()
            Text("Choose a course", color = Color.White, fontFamily = F.mono, style = noLiga, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Content.courses.forEach { c ->
                    val (d, t) = courseProgress(c.id, store)
                    val cur = c.id == Content.currentCourse
                    Row(
                        Modifier.fillMaxWidth().background(if (cur) C.Card else C.Option, RoundedCornerShape(16.dp))
                            .border(2.dp, if (cur) C.Lavender else Color.Transparent, RoundedCornerShape(16.dp))
                            .clickable { onPick(c.id) }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PercentRing(if (t == 0) 0f else d / t.toFloat(), 46.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(c.blurb, color = C.Dim, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2)
                        }
                        if (cur) Icon(Icons.Rounded.Check, null, tint = C.Lavender)
                    }
                }
            }
        }
    }
}

@Suppress("unused")
private val unusedRemember = 0
