package com.cppquiz

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Compares code ignoring spacing that does not matter: a space survives only between two word characters. */
fun normCode(s: String): String {
    val t = s.trim().replace(Regex("\\s+"), " ")
    fun w(c: Char) = c.isLetterOrDigit() || c == '_'
    val out = StringBuilder()
    t.forEachIndexed { i, c ->
        if (c != ' ') out.append(c) else if (i > 0 && i < t.length - 1 && w(t[i - 1]) && w(t[i + 1])) out.append(' ')
    }
    return out.toString()
}

/** Symbols that are slow to reach on a phone keyboard. */
private val SYMBOLS = listOf(";", "{", "}", "(", ")", "<", ">", "&", "*", "::", ":", "=", "\"", "'", "[", "]", ",", ".", "->", "~", "!", "+", "-", "_")

/** One line of a program is wrong; type it again. A C++ symbol bar sits above the keyboard. */
@Composable
internal fun FixStep(id: String, f: FixExercise, retry: Boolean, fx: Fx?, onFinished: (Boolean) -> Unit, onNext: () -> Unit) {
    val lines = remember(f) { f.code.lines() }
    val indent = remember(f) { lines[f.line].takeWhile { it == ' ' } }
    val start = remember(f) { lines[f.line].trim() }
    var value by remember { mutableStateOf(TextFieldValue(start, TextRange(start.length))) }
    var phase by remember { mutableStateOf(Phase.ANSWER) }
    var tries by remember { mutableIntStateOf(0) }
    var gotIt by remember { mutableStateOf(false) }
    var missed by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val quiz = LocalQuiz.current

    fun check() {
        keyboard?.hide()
        val ok = f.accept.any { normCode(it) == normCode(value.text) }
        quiz?.report(id, value.text.trim(), ok)
        if (ok) {
            fx?.play(Sfx.CORRECT); gotIt = true; phase = Phase.DONE; onFinished(tries == 0)
        } else if (quiz != null) {
            fx?.play(Sfx.WRONG); missed = true; gotIt = false; phase = Phase.DONE; onFinished(false)
        } else {
            fx?.play(Sfx.WRONG); tries++; phase = Phase.WRONG
        }
    }

    fun insert(sym: String) {
        val t = value.text
        val a = value.selection.min
        val b = value.selection.max
        value = TextFieldValue(t.substring(0, a) + sym + t.substring(b), TextRange(a + sym.length))
        runCatching { focus.requestFocus() }
    }

    Box(Modifier.fillMaxSize().background(C.Bg)) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = if (phase == Phase.ANSWER) 0.dp else 300.dp)) {
                PromptBand(f.prompt, "Fix the code", retry)
                Text(
                    "main.cpp", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.fillMaxWidth().background(C.CodeTab).padding(horizontal = 18.dp, vertical = 11.dp),
                )
                BoxWithConstraints(Modifier.fillMaxWidth().background(C.Code).padding(horizontal = 14.dp, vertical = 14.dp)) {
                    val longest = (lines.map { it.length } + (indent.length + maxOf(value.text.length, f.accept.first().length) + 3)).max().coerceAtLeast(1)
                    val fontScale = LocalDensity.current.fontScale
                    val size = (maxWidth.value / (longest * 0.64f * fontScale)).coerceIn(10f, 16f)
                    val style = noLiga.copy(fontFamily = F.mono, fontSize = size.sp, lineHeight = (size * 1.5f).sp, color = Syn.Plain)
                    val border = when {
                        phase == Phase.WRONG -> C.Red
                        phase == Phase.DONE && gotIt -> C.Green
                        phase == Phase.DONE -> C.Lavender
                        else -> C.Cyan
                    }
                    Column {
                        lines.forEachIndexed { k, l ->
                            if (k != f.line) {
                                Text(highlightCpp(l), style = style, softWrap = false)
                            } else {
                                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(indent, style = style)
                                    val box = Modifier.background(C.Blank, RoundedCornerShape(6.dp)).border(2.dp, border, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                    if (phase == Phase.DONE && !gotIt) {
                                        Text(highlightCpp(f.accept.first()), style = style, softWrap = false, modifier = Modifier.weight(1f).then(box))
                                    } else {
                                        BasicTextField(
                                            value, { if (phase == Phase.ANSWER) value = it }, singleLine = true, textStyle = style,
                                            readOnly = phase != Phase.ANSWER, cursorBrush = SolidColor(Color(0xFF7FB7FF)),
                                            visualTransformation = { t -> TransformedText(highlightCpp(t.text), OffsetMapping.Identity) },
                                            keyboardOptions = KeyboardOptions(
                                                capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false,
                                                keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done,
                                            ),
                                            keyboardActions = KeyboardActions(onDone = { check() }),
                                            modifier = Modifier.weight(1f).focusRequester(focus).then(box),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Text(
                    "Edit the highlighted line. Spacing does not matter.", color = C.Dim, fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
            if (phase == Phase.ANSWER) {
                Column(Modifier.fillMaxWidth().background(C.Bar)) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SYMBOLS.forEach { sym ->
                            Raised(face = C.Option, edge = C.CardEdge, shape = RoundedCornerShape(10.dp), depth = 3.dp, onClick = { insert(sym) }, wrap = true) {
                                Text(
                                    sym, fontFamily = F.mono, style = noLiga, fontSize = 17.sp, color = Color.White, textAlign = TextAlign.Center,
                                    modifier = Modifier.widthIn(min = 38.dp).padding(horizontal = 8.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        ToolIcon(Icons.Rounded.RestartAlt, "Reset", enabled = value.text != start) { value = TextFieldValue(start, TextRange(start.length)) }
                        Spacer(Modifier.weight(1f))
                        if (quiz != null) {
                            Text(
                                "Don't know", color = C.Lavender, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable {
                                    keyboard?.hide(); quiz.report(id, DONT_KNOW, false); gotIt = false; phase = Phase.DONE; onFinished(false)
                                }.padding(horizontal = 12.dp, vertical = 12.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        val can = value.text.isNotBlank()
                        Raised(
                            Modifier.size(52.dp), face = if (can) C.Purple else C.Disabled, edge = if (can) C.PurpleEdge else C.Disabled,
                            shape = RoundedCornerShape(14.dp), depth = 4.dp, onClick = if (can) ::check else null,
                        ) {
                            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Check, "Check", tint = if (can) Color.White else Color(0xFF8E88B8), modifier = Modifier.size(30.dp))
                            }
                        }
                    }
                }
            }
        }
        SheetHost(phase != Phase.ANSWER) {
            AnswerSheet(
                state = if (phase == Phase.WRONG) Sheet.WRONG else if (gotIt) Sheet.RIGHT else if (missed) Sheet.MISSED else Sheet.REVEALED,
                seed = id, hint = f.hint ?: "Compare the line with what the rest of the program needs.",
                onContinue = onNext,
                onTryAgain = { phase = Phase.ANSWER },
                onSkip = { gotIt = false; phase = Phase.DONE; onFinished(false) },
            ) {
                if (!gotIt) { CodeBlock(f.accept.first()); Spacer(Modifier.height(10.dp)) }
                RichText(f.explanation, 16.sp, 24.sp)
            }
        }
    }
}
