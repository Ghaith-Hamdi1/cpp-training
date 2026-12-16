package com.cppquiz.feature.learn

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cppquiz.app.container
import com.cppquiz.domain.Catalog
import com.cppquiz.domain.Course
import com.cppquiz.domain.Lesson
import com.cppquiz.domain.LessonStep
import com.cppquiz.ui.components.LevelChip
import com.cppquiz.ui.components.ListScreen
import com.cppquiz.ui.components.ProgressRing
import com.cppquiz.ui.components.SectionHeader
import com.cppquiz.ui.theme.extraColors

/** The first lesson of a course not finished yet, or null when all are. */
private fun nextIn(course: Course, done: Set<String>): Lesson? = course.lessons.firstOrNull { it.id !in done }

private fun describe(l: Lesson): String = when {
    l.boss -> "Challenge: ${l.items.size} CppQuiz puzzles"
    else -> buildString {
        append("${l.items.size} exercises")
        if (l.steps.any { it is LessonStep.Walk }) append(", with a step-through")
    }
}

@Composable
fun CoursesScreen(onCourse: (String) -> Unit, onLesson: (String) -> Unit, onSettings: () -> Unit) {
    val c = LocalContext.current.container
    val catalog by c.content.catalog.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    ListScreen("Learn", onSettings = onSettings, loading = catalog == null || settings == null) {
        val cat: Catalog = catalog!!
        val s = settings!!
        val current = s.course?.let { cat.course(it) } ?: cat.courses.firstOrNull { nextIn(it, s.completed) != null } ?: cat.courses.first()
        val next = nextIn(current, s.completed)
        if (next != null) {
            item(key = "continue") {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (s.completed.isEmpty()) "Start here" else "Continue", style = MaterialTheme.typography.labelLarge)
                        Text(next.title, style = MaterialTheme.typography.titleLarge)
                        Text("${current.title} · ${describe(next)}", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.size(4.dp))
                        Button({ onLesson(next.id) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Start lesson") }
                    }
                }
            }
        }
        item(key = "h") { SectionHeader("Courses") }
        items(cat.courses, key = { it.id }) { course ->
            val total = course.lessons.size
            val done = course.lessons.count { it.id in s.completed }
            Card(
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open course") { onCourse(course.id) }
                    .semantics(mergeDescendants = true) {},
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    ProgressRing(
                        if (total == 0) 0f else done / total.toFloat(), size = 52.dp, label = "$done/$total",
                        modifier = Modifier.semantics { contentDescription = "$done of $total lessons done" },
                    )
                    Spacer(Modifier.size(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(course.title, style = MaterialTheme.typography.titleMedium)
                        Text(course.blurb, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun CourseScreen(id: String, onBack: () -> Unit, onLesson: (String) -> Unit) {
    val c = LocalContext.current.container
    val catalog by c.content.catalog.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val understanding by c.understanding.collectAsStateWithLifecycle()
    val course = catalog?.course(id)
    // remember the course the learner opened, for the Continue card
    LaunchedEffect(id) { c.settings.update { it.copy(course = id) } }
    ListScreen(course?.title ?: "Course", onBack = onBack, loading = course == null || settings == null || understanding == null) {
        val co = course!!
        val done = settings!!.completed
        val u = understanding!!
        item(key = "blurb") { Text(co.blurb, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        co.sections.forEach { section ->
            item(key = "h-" + section.id) {
                val n = section.lessons.count { it.id in done }
                Column(Modifier.padding(top = 8.dp)) {
                    SectionHeader(section.title) {
                        Text("$n/${section.lessons.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.semantics { contentDescription = "$n of ${section.lessons.size} lessons done" })
                    }
                    if (section.description.isNotEmpty()) Text(section.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(section.lessons, key = { it.id }) { l ->
                val finished = l.id in done
                val m = u.lesson(l.id)
                Card(
                    Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (finished) "Do again" else "Start") { onLesson(l.id) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = {
                            Icon(
                                when {
                                    finished -> Icons.Rounded.CheckCircle
                                    l.boss -> Icons.Rounded.EmojiEvents
                                    else -> Icons.Rounded.RadioButtonUnchecked
                                },
                                if (finished) "Done" else "Not done",
                                tint = if (finished) extraColors.success else if (l.boss) extraColors.warning else MaterialTheme.colorScheme.outline,
                            )
                        },
                        headlineContent = { Text(l.title) },
                        supportingContent = { Text(describe(l)) },
                        trailingContent = { if (m.n > 0) LevelChip(m) },
                    )
                }
            }
        }
    }
}
