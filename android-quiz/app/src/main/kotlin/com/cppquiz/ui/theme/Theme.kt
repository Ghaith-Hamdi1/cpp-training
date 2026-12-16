package com.cppquiz.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.cppquiz.R
import com.cppquiz.data.ThemeMode

/** Inter for text, JetBrains Mono for code (both SIL Open Font License). */
object Fonts {
    val sans = FontFamily(
        Font(R.font.inter_400, FontWeight.Normal), Font(R.font.inter_500, FontWeight.Medium),
        Font(R.font.inter_600, FontWeight.SemiBold), Font(R.font.inter_700, FontWeight.Bold),
    )
    val mono = FontFamily(
        Font(R.font.jetbrains_mono_400, FontWeight.Normal), Font(R.font.jetbrains_mono_700, FontWeight.Bold),
    )
}

/** Ligatures off for code: JetBrains Mono would otherwise draw `<<` or `->` as one glyph. */
const val NO_LIGATURES = "liga 0, calt 0"

private val Blue = Color(0xFF2F6FE4)

private val LightColors = lightColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9E3FF),
    onPrimaryContainer = Color(0xFF001A43),
    secondary = Color(0xFF545F71),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8E3F8),
    onSecondaryContainer = Color(0xFF111C2B),
    tertiary = Color(0xFF6D5677),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF6D9FF),
    onTertiaryContainer = Color(0xFF271430),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF9F9FF),
    onBackground = Color(0xFF191C20),
    surface = Color(0xFFF9F9FF),
    onSurface = Color(0xFF191C20),
    surfaceVariant = Color(0xFFE0E2EC),
    onSurfaceVariant = Color(0xFF44474E),
    outline = Color(0xFF74777F),
    outlineVariant = Color(0xFFC4C6D0),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF3F3FA),
    surfaceContainer = Color(0xFFEDEDF4),
    surfaceContainerHigh = Color(0xFFE7E8EE),
    surfaceContainerHighest = Color(0xFFE2E2E9),
    inverseSurface = Color(0xFF2E3036),
    inverseOnSurface = Color(0xFFF0F0F7),
    inversePrimary = Color(0xFFB0C6FF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB0C6FF),
    onPrimary = Color(0xFF002D6C),
    primaryContainer = Color(0xFF00429A),
    onPrimaryContainer = Color(0xFFD9E3FF),
    secondary = Color(0xFFBCC7DB),
    onSecondary = Color(0xFF263141),
    secondaryContainer = Color(0xFF3C4758),
    onSecondaryContainer = Color(0xFFD8E3F8),
    tertiary = Color(0xFFD9BDE3),
    onTertiary = Color(0xFF3D2946),
    tertiaryContainer = Color(0xFF553F5E),
    onTertiaryContainer = Color(0xFFF6D9FF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E2E9),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE2E2E9),
    surfaceVariant = Color(0xFF44474E),
    onSurfaceVariant = Color(0xFFC4C6D0),
    outline = Color(0xFF8E9099),
    outlineVariant = Color(0xFF44474E),
    surfaceContainerLowest = Color(0xFF0C0E13),
    surfaceContainerLow = Color(0xFF191C20),
    surfaceContainer = Color(0xFF1D2024),
    surfaceContainerHigh = Color(0xFF282A2F),
    surfaceContainerHighest = Color(0xFF33353A),
    inverseSurface = Color(0xFFE2E2E9),
    inverseOnSurface = Color(0xFF2E3036),
    inversePrimary = Blue,
)

/** Colours Material 3 has no role for: right answers, warnings, and the code editor. */
@Immutable
data class ExtraColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val streak: Color,
    val code: CodeColors,
)

@Immutable
data class CodeColors(
    val background: Color,
    val bar: Color,
    val plain: Color,
    val keyword: Color,
    val type: Color,
    val function: Color,
    val string: Color,
    val number: Color,
    val comment: Color,
    val preproc: Color,
    val lineHighlight: Color,
    val gutter: Color,
)

private val LightExtra = ExtraColors(
    success = Color(0xFF1B6C3A), onSuccess = Color.White,
    successContainer = Color(0xFFA4F4B4), onSuccessContainer = Color(0xFF00210C),
    warning = Color(0xFF8A5100), streak = Color(0xFFC2410C),
    code = CodeColors(
        background = Color(0xFFF4F5F9), bar = Color(0xFFE7E9F0), plain = Color(0xFF1F2328),
        keyword = Color(0xFF8B2FC9), type = Color(0xFF8A5100), function = Color(0xFF1F5BC6),
        string = Color(0xFF1B6C3A), number = Color(0xFFB4441E), comment = Color(0xFF6A7280),
        preproc = Color(0xFF0B6E85), lineHighlight = Color(0x332F6FE4), gutter = Color(0xFF8A8F99),
    ),
)

private val DarkExtra = ExtraColors(
    success = Color(0xFF89D89A), onSuccess = Color(0xFF00391A),
    successContainer = Color(0xFF005228), onSuccessContainer = Color(0xFFA4F4B4),
    warning = Color(0xFFFFB866), streak = Color(0xFFFF9A5C),
    code = CodeColors(
        background = Color(0xFF0D1014), bar = Color(0xFF1A1D23), plain = Color(0xFFE6E6F2),
        keyword = Color(0xFFC792EA), type = Color(0xFFFFCB6B), function = Color(0xFF82AAFF),
        string = Color(0xFFC3E88D), number = Color(0xFFF78C6C), comment = Color(0xFF8A8DB5),
        preproc = Color(0xFF89DDFF), lineHighlight = Color(0x554C8DFF), gutter = Color(0xFF5D646F),
    ),
)

val LocalExtraColors = staticCompositionLocalOf { LightExtra }

private val base = Typography()

private fun TextStyle.sans() = copy(fontFamily = Fonts.sans)

val AppTypography = Typography(
    displayLarge = base.displayLarge.sans(),
    displayMedium = base.displayMedium.sans(),
    displaySmall = base.displaySmall.sans(),
    headlineLarge = base.headlineLarge.sans().copy(fontWeight = FontWeight.SemiBold),
    headlineMedium = base.headlineMedium.sans().copy(fontWeight = FontWeight.SemiBold),
    headlineSmall = base.headlineSmall.sans().copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.sans().copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.sans().copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.sans(),
    bodyLarge = base.bodyLarge.sans().copy(lineHeight = 25.sp),
    bodyMedium = base.bodyMedium.sans().copy(lineHeight = 21.sp),
    bodySmall = base.bodySmall.sans(),
    labelLarge = base.labelLarge.sans().copy(fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.sans(),
    labelSmall = base.labelSmall.sans(),
)

/** The text style for code: monospace, no ligatures. */
val CodeStyle = TextStyle(fontFamily = Fonts.mono, fontFeatureSettings = NO_LIGATURES, fontSize = 14.sp, lineHeight = 21.sp)

@Composable
fun CppQuizTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colors: ColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
    CompositionLocalProvider(LocalExtraColors provides if (dark) DarkExtra else LightExtra) {
        MaterialTheme(colorScheme = colors, typography = AppTypography, content = content)
    }
}

/** Shorthand for the extra colours, like MaterialTheme.colorScheme. */
val extraColors: ExtraColors
    @Composable get() = LocalExtraColors.current
