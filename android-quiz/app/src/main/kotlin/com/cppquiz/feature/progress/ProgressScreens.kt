package com.cppquiz.feature.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cppquiz.app.container
import com.cppquiz.domain.Days
import com.cppquiz.domain.Exercises
import com.cppquiz.domain.Mastery
import com.cppquiz.domain.Streaks
import com.cppquiz.ui.components.CodeBlock
import com.cppquiz.ui.components.EmptyState
import com.cppquiz.ui.components.LevelChip
import com.cppquiz.ui.components.ListScreen
import com.cppquiz.ui.components.MarkdownText
import com.cppquiz.ui.components.MasteryBar
import com.cppquiz.ui.components.ProgressRing
import com.cppquiz.ui.components.RichText
import com.cppquiz.ui.components.SectionHeader
import com.cppquiz.ui.components.StatTile
import com.cppquiz.ui.components.levelText
import com.cppquiz.ui.theme.extraColors
import java.text.DateFormat
import java.util.Date

fun ago(t: Long?, days: Days): String {
    if (t == null) return "never"
    return when (val d = days.today() - days.dayOf(t)) {
        0L -> "today"
        1L -> "yesterday"
        else -> "$d days ago"
    }
}

@Composable
fun ProgressScreen(onTopic: (String) -> Unit, onSession: (Long) -> Unit, onSettings: () -> Unit, onPractice: () -> Unit) {
    val c = LocalContext.current.container
    val catalog by c.content.catalog.collectAsStateWithLifecycle()
    val log by c.log.state.collectAsStateWithLifecycle()
    val understanding by c.understanding.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    ListScreen("Progress", onSettings = onSettings, loading = catalog == null || understanding == null || settings == null) {
        val cat = catalog!!
        val u = understanding!!
        val goal = settings!!.dailyGoal
        val answers = log.answers
        if (answers.isEmpty()) {
            item(key = "empty") {
                EmptyState(Icons.Rounded.Insights, "No answers yet", "Take a quiz or a lesson: every answer is recorded, and this page shows how well you know each topic.") {
                    Button(onPractice) { Text("Take a quiz") }
                }
            }
            return@ListScreen
        }
        item(key = "overall") {
            val m = u.overall
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    ProgressRing(
                        m.score, size = 88.dp, stroke = 9.dp, label = "${(m.score * 100).toInt()}%",
                        modifier = Modifier.semantics { contentDescription = "Overall understanding ${(m.score * 100).toInt()} percent" },
                    )
                    Spacer(Modifier.size(16.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Overall understanding", style = MaterialTheme.typography.titleMedium)
                        Text(levelText(m), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        Text("${m.n} answers, ${m.accuracy}% right", style = MaterialTheme.typography.bodyMedium)
                        Text("${m.seenItems} of ${m.totalItems} written questions seen", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item(key = "streak") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("${Streaks.current(answers, goal, c.days)}", "day streak", Icons.Rounded.LocalFireDepartment, extraColors.streak, Modifier.weight(1f))
                StatTile("${Streaks.best(answers, goal, c.days)}", "best streak", Icons.Rounded.MilitaryTech, MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
                StatTile("${log.sessions.size}", "sessions", Icons.Rounded.QuestionAnswer, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            }
        }
        item(key = "activity") { Activity(Streaks.lastDays(answers, 14, c.days), goal) }
        cat.courses.forEach { course ->
            item(key = "h-${course.id}") { SectionHeader(course.title) }
            items(course.sections, key = { "t-" + it.id }) { section ->
                TopicRow(section.name, u.topic(section.id), c.days) { onTopic(section.id) }
            }
        }
        item(key = "h-history") { SectionHeader("History") }
        items(log.sessions.sortedByDescending { it.t }.take(30), key = { "s-" + it.id + "-" + it.t }) { s ->
            val title = s.lesson?.let { cat.lesson(it)?.title?.let { t -> "Lesson: $t" } }
                ?: s.sections.mapNotNull { cat.section(it)?.name }.take(3).joinToString(", ").ifEmpty { "Quiz" }
            Card(
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Show answers") { onSession(s.id) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
                        Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(s.t)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("${s.right}/${s.n}", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun TopicRow(name: String, m: Mastery, days: Days, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Show lessons", onClick = onClick)
            .semantics(mergeDescendants = true) {},
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                LevelChip(m)
            }
            MasteryBar(m)
            Text(
                if (m.n == 0) "Not quizzed yet" else "${m.accuracy}% of ${m.n} answers · last ${ago(m.last, days)} · ${m.seenItems} of ${m.totalItems} questions seen",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Answers per day for two weeks; days that met the goal are drawn in the primary colour. */
@Composable
private fun Activity(perDay: List<Int>, goal: Int) {
    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val met = perDay.count { it >= goal }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Last 14 days", style = MaterialTheme.typography.titleSmall)
            val max = maxOf(goal, perDay.maxOrNull() ?: 0).coerceAtLeast(1)
            Canvas(
                Modifier.fillMaxWidth().height(72.dp).semantics {
                    contentDescription = "Answers per day over the last 14 days: ${perDay.joinToString(", ")}. Goal met on $met days."
                },
            ) {
                val gap = 4.dp.toPx()
                val w = (size.width - gap * (perDay.size - 1)) / perDay.size
                perDay.forEachIndexed { i, n ->
                    val x = i * (w + gap)
                    drawRoundRect(track, Offset(x, 0f), Size(w, size.height), CornerRadius(4.dp.toPx()))
                    if (n > 0) {
                        val h = size.height * n / max
                        drawRoundRect(if (n >= goal) primary else muted, Offset(x, size.height - h), Size(w, h), CornerRadius(4.dp.toPx()))
                    }
                }
                val gy = size.height * (1 - goal.toFloat() / max)
                drawLine(primary.copy(alpha = 0.6f), Offset(0f, gy), Offset(size.width, gy), 1.dp.toPx())
            }
            Text("Goal met on $met of 14 days ($goal answers a day)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun TopicScreen(id: String, onBack: () -> Unit, onQuiz: (List<String>) -> Unit, onLesson: (String) -> Unit) {
    val c = LocalContext.current.container
    val catalog by c.content.catalog.collectAsStateWithLifecycle()
    val understanding by c.understanding.collectAsStateWithLifecycle()
    val section = catalog?.section(id)
    ListScreen(section?.name ?: "Topic", onBack = onBack, loading = section == null || understanding == null) {
        val s = section!!
        val u = understanding!!
        item(key = "top") {
            val m = u.topic(id)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(catalog!!.course(s.courseId)?.title ?: "", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    LevelChip(m)
                }
                MasteryBar(m)
                if (s.description.isNotEmpty()) Text(s.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button({ onQuiz(listOf(id)) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Quiz this topic") }
            }
        }
        item(key = "h") { SectionHeader("Lessons") }
        items(s.lessons, key = { it.id }) { l ->
            TopicRow(l.title, u.lesson(l.id), c.days) { onLesson(l.id) }
        }
    }
}

@Composable
fun SessionScreen(id: Long, onBack: () -> Unit) {
    val c = LocalContext.current.container
    val catalog by c.content.catalog.collectAsStateWithLifecycle()
    val log by c.log.state.collectAsStateWithLifecycle()
    val answers = remember(log.answers.size, id) { log.answers.filter { it.session == id } }
    val session = log.sessions.lastOrNull { it.id == id }
    ListScreen(session?.let { "${it.right} of ${it.n} right" } ?: "Session", onBack = onBack, loading = catalog == null) {
        val cat = catalog!!
        if (answers.isEmpty()) item { Text("The answers of this session are not on this device.") }
        items(answers, key = { it.id + it.t }) { a ->
            val v = Exercises.review(a, cat)
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = if (a.ok) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f))) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text((if (a.ok) "Right · " else "Wrong · ") + (v?.kind ?: "Question"), style = MaterialTheme.typography.labelLarge, color = if (a.ok) extraColors.success else MaterialTheme.colorScheme.error)
                    if (v == null) {
                        Text("This question is no longer in the app.", style = MaterialTheme.typography.bodyMedium)
                        return@Column
                    }
                    RichText(v.prompt)
                    v.code?.let { CodeBlock(it) }
                    RichText("**You:** " + a.given.ifEmpty { "(nothing)" }, style = MaterialTheme.typography.bodyMedium)
                    if (!a.ok) RichText("**Answer:** " + v.right, style = MaterialTheme.typography.bodyMedium)
                    HorizontalDivider()
                    if (v.markdown) MarkdownText(v.explanation) else RichText(v.explanation, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
