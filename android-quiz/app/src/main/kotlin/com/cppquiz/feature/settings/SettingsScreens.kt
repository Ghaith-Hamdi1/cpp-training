package com.cppquiz.feature.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cppquiz.app.container
import com.cppquiz.data.Settings
import com.cppquiz.data.ThemeMode
import com.cppquiz.ui.components.ListScreen
import com.cppquiz.ui.components.SectionHeader
import com.cppquiz.ui.theme.CodeStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val GOALS = listOf(5, 10, 20, 30, 50)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onLicenses: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val settings by c.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    var status by rememberSaveable { mutableStateOf<String?>(null) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf<String?>(null) }

    fun update(block: (Settings) -> Settings) = scope.launch {
        c.settings.update(block)
        c.reminders.schedule(c.settings.current())
    }

    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        update { it.copy(reminderOn = granted) }
        if (!granted) status = "Reminders need the notification permission. You can allow it in the system settings."
    }
    fun setReminder(on: Boolean) {
        if (on && !c.reminders.canNotify()) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        else update { it.copy(reminderOn = on) }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            status = runCatching {
                val text = c.backup.export()
                ctx.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) }
                "Progress saved to the file."
            }.getOrElse { "Could not save: ${it.message}" }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        confirmRestore = runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }
            .getOrElse { status = "Could not read the file: ${it.message}"; null }
    }

    ListScreen("Settings", onBack = onBack, loading = settings == null) {
        val s = settings!!
        item { SectionHeader("Daily goal") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Answers a day that keep your streak going.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GOALS.forEach { g -> FilterChip(s.dailyGoal == g, { update { it.copy(dailyGoal = g) } }, { Text("$g") }) }
                }
            }
        }
        item { SectionHeader("Reminder") }
        item {
            SwitchRow("Daily reminder", "Only on days you have not met your goal yet.", s.reminderOn, ::setReminder)
            ListItem(
                headlineContent = { Text("Time") },
                trailingContent = { TextButton({ pickTime = true }, enabled = s.reminderOn) { Text("%02d:%02d".format(s.reminderHour, s.reminderMinute)) } },
            )
        }
        item { SectionHeader("Appearance") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Theme", style = MaterialTheme.typography.bodyLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val modes = listOf(ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark")
                    modes.forEachIndexed { i, (m, label) ->
                        SegmentedButton(s.theme == m, { update { it.copy(theme = m) } }, SegmentedButtonDefaults.itemShape(i, modes.size)) { Text(label) }
                    }
                }
                if (Build.VERSION.SDK_INT >= 31) {
                    SwitchRow("Colours from my wallpaper", "Material You dynamic colour.", s.dynamicColor) { on -> update { it.copy(dynamicColor = on) } }
                }
            }
        }
        item { SectionHeader("Sound and touch") }
        item {
            SwitchRow("Sound effects", null, s.sound) { on -> update { it.copy(sound = on) } }
            SwitchRow("Vibration", null, s.haptics) { on -> update { it.copy(haptics = on) } }
        }
        item { SectionHeader("Backup") }
        item {
            Text(
                "Your answers stay on this phone. A backup file also opens on the website's App courses page, and back here.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ListItem(
                modifier = Modifier.toggleable(false, role = Role.Button) { save.launch("cppquiz-progress.json") },
                leadingContent = { Icon(Icons.Rounded.FileUpload, null) },
                headlineContent = { Text("Back up progress to a file") },
            )
            ListItem(
                modifier = Modifier.toggleable(false, role = Role.Button) { open.launch(arrayOf("application/json", "text/plain", "*/*")) },
                leadingContent = { Icon(Icons.Rounded.FileDownload, null) },
                headlineContent = { Text("Restore progress from a file") },
            )
            status?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp)) }
        }
        item { SectionHeader("About") }
        item {
            ListItem(
                modifier = Modifier.toggleable(false, role = Role.Button) { onLicenses() },
                leadingContent = { Icon(Icons.Rounded.Gavel, null) },
                headlineContent = { Text("Licences") },
                supportingContent = { Text("Puzzles, fonts and libraries") },
            )
        }
    }

    if (pickTime && settings != null) {
        val state = rememberTimePickerState(settings!!.reminderHour, settings!!.reminderMinute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            title = { Text("Reminder time") },
            text = { TimePicker(state) },
            confirmButton = { TextButton({ pickTime = false; update { it.copy(reminderHour = state.hour, reminderMinute = state.minute) } }) { Text("Set") } },
            dismissButton = { TextButton({ pickTime = false }) { Text("Cancel") } },
        )
    }
    confirmRestore?.let { text ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text("Replace your progress?") },
            text = { Text("Everything on this phone (answers, lessons done, settings) is replaced by the backup. This cannot be undone.") },
            confirmButton = {
                TextButton({
                    confirmRestore = null
                    scope.launch {
                        status = runCatching { c.backup.import(text); c.reminders.schedule(c.settings.current()); "Progress restored." }
                            .getOrElse { "Could not restore: ${it.message}" }
                    }
                }) { Text("Replace") }
            },
            dismissButton = { TextButton({ confirmRestore = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SwitchRow(title: String, sub: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        modifier = Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange),
        headlineContent = { Text(title) },
        supportingContent = sub?.let { { Text(it) } },
        trailingContent = { Switch(on, null) },
    )
}

@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val c = LocalContext.current.container
    val catalog by c.content.catalog.collectAsStateWithLifecycle()
    ListScreen("Licences", onBack = onBack) {
        item { SectionHeader("CppQuiz puzzles") }
        item {
            val l = catalog?.puzzleLicense
            if (l != null) {
                Text("${l.credit}\n${l.source}\nLicence: ${l.name} (${l.url})\nChanges: ${l.changes}", style = MaterialTheme.typography.bodyMedium)
            }
        }
        item { SectionHeader("Fonts") }
        item { Text("Inter and JetBrains Mono, under the SIL Open Font License 1.1.", style = MaterialTheme.typography.bodyMedium) }
        item { SectionHeader("Libraries") }
        item {
            Text(
                "AndroidX, Jetpack Compose, Material 3, Kotlin and kotlinx.serialization, under the Apache License 2.0.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** First run: what the app does, a daily goal, and an optional reminder. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var goal by rememberSaveable { mutableIntStateOf(10) }
    var reminder by rememberSaveable { mutableStateOf(true) }

    fun finish(remind: Boolean) = scope.launch {
        c.settings.update { it.copy(onboarded = true, dailyGoal = goal, reminderOn = remind) }
        c.reminders.schedule(c.settings.current())
        withContext(Dispatchers.Main.immediate) { onDone() } // navigation must run on the main thread
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> finish(granted) }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Spacer(Modifier.size(24.dp))
            Text("{ ++ }", style = CodeStyle.copy(fontSize = MaterialTheme.typography.displayMedium.fontSize), color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Text("Learn and quiz yourself on C++", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { heading() })
            Text(
                "Lessons teach one rule at a time, with code you step through. Quizzes mix every topic you choose. Every answer is recorded, so the app knows what to revise next.",
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            )
            Text("Daily goal: answers a day", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GOALS.forEach { g -> FilterChip(goal == g, { goal = g }, { Text("$g") }) }
            }
            ListItem(
                modifier = Modifier.toggleable(reminder, role = Role.Switch) { reminder = it },
                headlineContent = { Text("Remind me at 18:00") },
                supportingContent = { Text("Only on days the goal is not met. You can change the time in Settings.") },
                trailingContent = { Switch(reminder, null) },
            )
            Button(
                {
                    when {
                        !reminder -> finish(false)
                        c.reminders.canNotify() -> finish(true) // always true before Android 13
                        else -> ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text("Get started") }
        }
    }
}
