package com.cppquiz.feature.play

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cppquiz.domain.Trace
import com.cppquiz.domain.TraceBox
import com.cppquiz.ui.components.CodeBlock
import com.cppquiz.ui.components.RichText
import com.cppquiz.ui.theme.CodeStyle
import com.cppquiz.ui.theme.extraColors

/** A page of explanation with an optional code sample. */
@Composable
fun ExplainView(text: String, code: String?, onContinue: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = ReadableWidth).fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Read", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                RichText(text, style = MaterialTheme.typography.bodyLarge)
                if (code != null) CodeBlock(code)
            }
        }
        BottomButtons { Button(onContinue, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Continue") } }
    }
}

@Composable
private fun BottomButtons(content: @Composable () -> Unit) {
    Surface(tonalElevation = 3.dp) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.Center) {
            Row(Modifier.widthIn(max = ReadableWidth).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { content() }
        }
    }
}

/**
 * A step-through of a short program: the current line is highlighted, a sentence says what happens, and the memory
 * and the output so far are shown below. Pointers are written as "→ name", which TalkBack reads as well as it shows.
 */
@Composable
fun TraceView(trace: Trace, key: String, onContinue: () -> Unit) {
    var k by rememberSaveable(key) { mutableIntStateOf(0) }
    val frame = trace.frames[k]
    val last = k == trace.frames.lastIndex
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = ReadableWidth).fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Step through", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    Text("${k + 1} of ${trace.frames.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                RichText(trace.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                CodeBlock(trace.code, fileName = "main.cpp", highlightLine = frame.line)
                AnimatedContent(
                    frame.say, label = "say",
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                ) { say -> RichText("Line ${frame.line}: $say", style = MaterialTheme.typography.bodyLarge) }
                Memory(trace, k)
                Console(frame.out)
            }
        }
        BottomButtons {
            if (k > 0) OutlinedButton({ k-- }, Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Back") }
            Button({ if (last) onContinue() else k++ }, Modifier.weight(if (k > 0) 1.5f else 1f).heightIn(min = 52.dp)) {
                Text(if (last) "Continue" else "Next line")
            }
        }
    }
}

@Composable
private fun Memory(trace: Trace, k: Int) {
    val groups = remember(trace) {
        val m = LinkedHashMap<String, MutableList<String>>()
        trace.frames.forEach { f -> f.boxes.forEach { b -> m.getOrPut(b.group) { mutableListOf() }.let { if (b.label !in it) it.add(b.label) } } }
        m
    }
    if (groups.isEmpty()) return
    val now = trace.frames[k].boxes.associateBy { it.key }
    val before = trace.frames.getOrNull(k - 1)?.boxes?.associateBy { it.key }
    // stack frames, newest first, then the heap and other storage
    val order = groups.keys.filter { it.endsWith(")") }.reversed() + groups.keys.filter { !it.endsWith(")") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Memory", style = MaterialTheme.typography.titleSmall)
        val shown = order.filter { g -> groups.getValue(g).any { "$g:$it" in now } }
        if (shown.isEmpty()) Text("Nothing in memory yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        shown.forEach { g ->
            Surface(
                shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(g, style = CodeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    groups.getValue(g).mapNotNull { now["$g:$it"] }.forEach { box ->
                        MemoryRow(box, changed = before != null && before[box.key]?.let { it.value != box.value || it.to != box.to } ?: (k > 0))
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryRow(box: TraceBox, changed: Boolean) {
    val value = if (box.to != null) "→ " + box.to.substringAfter(':') + (if (box.value.isNotEmpty()) "  (${box.value})" else "") else box.value
    val spoken = box.label + if (box.to != null) " points to " + box.to.substringAfter(':') else " is " + box.value.ifEmpty { "empty" }
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = spoken + if (changed) ", changed" else "" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(box.label, style = CodeStyle, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = extraColors.code.background,
            border = BorderStroke(if (changed) 2.dp else 1.dp, if (changed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        ) {
            Text(value, style = CodeStyle, color = extraColors.code.plain, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
        }
    }
}

@Composable
private fun Console(out: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Output", style = MaterialTheme.typography.titleSmall)
        Surface(shape = RoundedCornerShape(12.dp), color = extraColors.code.background, modifier = Modifier.fillMaxWidth()) {
            Text(
                out.ifEmpty { " " }, style = CodeStyle, color = extraColors.code.plain,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    .semantics { contentDescription = if (out.isEmpty()) "No output yet" else "Output: $out" },
            )
        }
    }
}
