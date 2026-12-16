package com.cppquiz.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cppquiz.domain.Level
import com.cppquiz.domain.Mastery
import com.cppquiz.ui.theme.CodeStyle
import com.cppquiz.ui.theme.extraColors

/** How an answer option looks: plain, picked, or after checking. */
enum class OptionState { IDLE, SELECTED, CORRECT, WRONG, DIMMED }

/** An answer option. It behaves as a radio button for TalkBack, and says whether it was right once checked. */
@Composable
fun OptionCard(
    text: String,
    state: OptionState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    mono: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val ex = extraColors
    val (container, border, content) = when (state) {
        OptionState.IDLE -> Triple(cs.surfaceContainerLow, cs.outlineVariant, cs.onSurface)
        OptionState.SELECTED -> Triple(cs.primaryContainer, cs.primary, cs.onPrimaryContainer)
        OptionState.CORRECT -> Triple(ex.successContainer, ex.success, ex.onSuccessContainer)
        OptionState.WRONG -> Triple(cs.errorContainer, cs.error, cs.onErrorContainer)
        OptionState.DIMMED -> Triple(cs.surfaceContainerLow, cs.outlineVariant.copy(alpha = 0.5f), cs.onSurface.copy(alpha = 0.6f))
    }
    val status = when (state) {
        OptionState.CORRECT -> "right answer"
        OptionState.WRONG -> "your answer, wrong"
        else -> null
    }
    Surface(
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp)
            .selectable(selected = state == OptionState.SELECTED, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics { if (status != null) stateDescription = status },
        shape = RoundedCornerShape(14.dp),
        color = container,
        contentColor = content,
        border = BorderStroke(if (state == OptionState.IDLE || state == OptionState.DIMMED) 1.dp else 2.dp, border),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (mono) {
                Text(text, style = CodeStyle, modifier = Modifier.weight(1f))
            } else {
                RichText(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = content)
            }
            when (state) {
                OptionState.CORRECT -> Icon(Icons.Rounded.CheckCircle, null, tint = ex.success, modifier = Modifier.padding(start = 8.dp))
                OptionState.WRONG -> Icon(Icons.Rounded.Cancel, null, tint = cs.error, modifier = Modifier.padding(start = 8.dp))
                else -> Unit
            }
        }
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        action?.invoke()
    }
}

/** The colour of a mastery level. */
@Composable
fun levelColor(l: Level): Color = when (l) {
    Level.NEW -> MaterialTheme.colorScheme.outline
    Level.FEW -> MaterialTheme.colorScheme.secondary
    Level.WEAK -> MaterialTheme.colorScheme.error
    Level.SHAKY -> extraColors.warning
    Level.GOOD -> MaterialTheme.colorScheme.primary
    Level.STRONG -> extraColors.success
}

fun levelText(m: Mastery): String = m.level.label + if (m.rusty) ", rusty" else ""

@Composable
fun LevelChip(m: Mastery, modifier: Modifier = Modifier) {
    val c = levelColor(m.level)
    Surface(modifier, shape = RoundedCornerShape(50), color = Color.Transparent, border = BorderStroke(1.dp, c.copy(alpha = 0.7f))) {
        Text(levelText(m), style = MaterialTheme.typography.labelMedium, color = c, modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
    }
}

/** A thin bar for how well something is known. */
@Composable
fun MasteryBar(m: Mastery, modifier: Modifier = Modifier) {
    val f by animateFloatAsState(m.fill, tween(500), label = "mastery")
    LinearProgressIndicator(
        progress = { f },
        modifier = modifier.fillMaxWidth().clearAndSetSemantics {},
        color = levelColor(m.level),
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        strokeCap = StrokeCap.Round,
        drawStopIndicator = {},
    )
}

/** A ring for a fraction done, with an optional label inside. */
@Composable
fun ProgressRing(fraction: Float, modifier: Modifier = Modifier, size: Dp = 44.dp, stroke: Dp = 5.dp, color: Color = MaterialTheme.colorScheme.primary, label: String? = null, labelStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.labelSmall) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(600), label = "ring")
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = Stroke(stroke.toPx(), cap = StrokeCap.Round)
            val inset = stroke.toPx() / 2
            val arc = androidx.compose.ui.geometry.Size(this.size.width - 2 * inset, this.size.height - 2 * inset)
            val tl = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(track, 0f, 360f, false, tl, arc, style = s)
            if (f > 0f) drawArc(color, -90f, 360f * f, false, tl, arc, style = s)
        }
        if (label != null) Text(label, style = labelStyle, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** A small figure with its caption, read as one item. */
@Composable
fun StatTile(value: String, label: String, icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    Card(
        modifier.semantics(mergeDescendants = true) { contentDescription = "$label: $value" },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.size(6.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}

/** A friendly message where a list would be. */
@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) { Spacer(Modifier.width(8.dp)); action() }
    }
}
