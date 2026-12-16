package com.cppquiz.feature.practice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cppquiz.app.container
import com.cppquiz.data.Settings
import com.cppquiz.domain.Streaks
import com.cppquiz.domain.mistakesToReview
import com.cppquiz.ui.components.LevelChip
import com.cppquiz.ui.components.ListScreen
import com.cppquiz.ui.components.SectionHeader
import com.cppquiz.ui.components.StatTile
import com.cppquiz.ui.theme.extraColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PracticeScreen(
    onQuiz: (topics: List<String>, count: Int) -> Unit,
    onMistakes: () -> Unit,
    onEndless: (String) -> Unit,
    onPuzzles: () -> Unit,
    onSettings: () -> Unit,
) {
    val c = LocalContext.current.container
    val catalog by c.content.catalog.collectAsStateWithLifecycle()
    val log by c.log.state.collectAsStateWithLifecycle()
    val understanding by c.understanding.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    val cat = catalog
    val u = understanding
    val s: Settings? = settings

    ListScreen("Practice", onSettings = onSettings, loading = cat == null || u == null || s == null) {
        cat!!; u!!; s!!
        val answers = log.answers
        val today = Streaks.answeredOn(answers, c.days.today(), c.days)
        val streak = Streaks.current(answers, s.dailyGoal, c.days)
        item(key = "stats") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("$streak", if (streak == 1) "day streak" else "days streak", Icons.Rounded.LocalFireDepartment, if (streak > 0) extraColors.streak else MaterialTheme.colorScheme.outline, Modifier.weight(1f))
                StatTile("$today/${s.dailyGoal}", "today", Icons.Rounded.TrackChanges, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                StatTile(if (answers.isEmpty()) "–" else "${u.overall.accuracy}%", "right overall", Icons.Rounded.CheckCircle, extraColors.success, Modifier.weight(1f))
            }
        }
        val revise = u.reviseNext(cat.topics)
        if (revise.isNotEmpty()) {
            item(key = "revise") {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Revise next", style = MaterialTheme.typography.titleMedium)
                        revise.forEach { (t, m) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(t.name, style = MaterialTheme.typography.bodyLarge)
                                    Text("${t.courseTitle} · ${m.accuracy}% of ${m.n}", style = MaterialTheme.typography.bodySmall)
                                }
                                LevelChip(m)
                            }
                        }
                        Button({ onQuiz(revise.map { it.first.id }, s.quizLength) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Quiz my weak topics") }
                    }
                }
            }
        }
        item(key = "quiz") {
            QuickQuiz(cat.topics, u, s, onStart = { topics, n ->
                scope.launch { c.settings.update { it.copy(quizLength = n, quizTopics = topics.toSet().takeIf { t -> t.size < cat.topics.size }) } }
                onQuiz(topics, n)
            })
        }
        item(key = "more") { SectionHeader("More ways to practise") }
        item(key = "mistakes") {
            val n = remember(answers.size) { mistakesToReview(answers, cat).size }
            ModeCard(
                Icons.Rounded.Replay, "Review my mistakes",
                if (n == 0) "Nothing to review: every missed question was answered right since." else "$n question${if (n == 1) "" else "s"} you last got wrong",
                enabled = n > 0, action = "Review", onClick = onMistakes,
            )
        }
        item(key = "endless") { EndlessCard(cat.families.map { it.course }.distinct().mapNotNull { id -> cat.course(id) }.map { it.id to it.title }, onEndless) }
        item(key = "puzzles") {
            val total = remember(cat) { cat.lessons.flatMap { it.items }.filter { it.startsWith("pz:") }.distinct().size }
            val solved = remember(answers.size) { answers.filter { it.id.startsWith("pz:") && it.ok }.map { it.id }.distinct().size }
            ModeCard(Icons.Rounded.EmojiEvents, "CppQuiz puzzles", "Hard questions on the letter of the standard. $solved of $total solved.", action = "Start", onClick = onPuzzles)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickQuiz(
    topics: List<com.cppquiz.domain.Topic>,
    u: com.cppquiz.domain.Understanding,
    s: Settings,
    onStart: (List<String>, Int) -> Unit,
) {
    var count by rememberSaveable { mutableIntStateOf(s.quizLength) }
    var chosen by rememberSaveable { mutableStateOf((s.quizTopics?.filter { id -> topics.any { it.id == id } } ?: topics.map { it.id }).toList()) }
    var open by rememberSaveable { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Quick quiz", style = MaterialTheme.typography.titleMedium)
            Text("One try per question. Weak and unseen topics come up more often.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Questions", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 20, 30, 50).forEach { n -> FilterChip(count == n, { count = n }, { Text("$n") }) }
            }
            Text("Topics", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(chosen.size == topics.size, { chosen = topics.map { it.id } }, { Text("All") })
                FilterChip(false, { chosen = topics.sortedByDescending { u.topic(it.id).need }.take(4).map { it.id } }, { Text("Weakest") })
                FilterChip(false, {
                    val fresh = topics.filter { u.topic(it.id).n == 0 }.map { it.id }
                    if (fresh.isNotEmpty()) chosen = fresh
                }, { Text("Not quizzed") })
            }
            TextButton({ open = !open }, Modifier.semantics { stateDescription = if (open) "expanded" else "collapsed" }) {
                Text("${chosen.size} of ${topics.size} topics chosen")
                Spacer(Modifier.size(4.dp))
                Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
            }
            if (open) {
                topics.groupBy { it.courseTitle }.forEach { (course, list) ->
                    Text(course, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        list.forEach { t ->
                            FilterChip(t.id in chosen, { chosen = if (t.id in chosen) chosen - t.id else chosen + t.id }, { Text(t.name) })
                        }
                    }
                }
            }
            Button({ onStart(chosen, count) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = chosen.isNotEmpty()) { Text("Start $count questions") }
        }
    }
}

@Composable
private fun ModeCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String, action: String, enabled: Boolean = true, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
            headlineContent = { Text(title) },
            supportingContent = { Text(text) },
            trailingContent = { FilledTonalButton(onClick, enabled = enabled, modifier = Modifier.semantics { contentDescription = "$action: $title" }) { Text(action) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EndlessCard(courses: List<Pair<String, String>>, onEndless: (String) -> Unit) {
    val c = LocalContext.current.container
    val scopes = listOf("all" to "All courses") + courses
    var scope by rememberSaveable { mutableStateOf("all") }
    var open by remember { mutableStateOf(false) }
    val best by c.endless.best(scope).collectAsStateWithLifecycle(0)
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AllInclusive, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Endless", style = MaterialTheme.typography.bodyLarge)
                    Text("Generated programs, never the same twice, until three mistakes. Best: $best.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Box {
                OutlinedButton({ open = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { contentDescription = "Questions from " + scopes.first { it.first == scope }.second + ", change" }) {
                    Text("From: " + scopes.first { it.first == scope }.second, Modifier.weight(1f))
                    Icon(Icons.Rounded.ExpandMore, null)
                }
                DropdownMenu(open, { open = false }) {
                    scopes.forEach { (id, title) -> DropdownMenuItem({ Text(title) }, { scope = id; open = false }) }
                }
            }
            Button({ onEndless(scope) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Start a run") }
        }
    }
}
