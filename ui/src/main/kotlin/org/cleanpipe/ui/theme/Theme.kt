package org.cleanpipe.ui.theme

import android.content.Context
import android.util.TypedValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.ui.R

/** Libron's four real weights and styles, shared by the app's Compose screens. */
val LibronFontFamily = FontFamily(
    Font(R.font.libron_regular, FontWeight.Normal),
    Font(R.font.libron_italic, FontWeight.Normal, androidx.compose.ui.text.font.FontStyle.Italic),
    Font(R.font.libron_bold, FontWeight.Bold),
    Font(R.font.libron_bold_italic, FontWeight.Bold, androidx.compose.ui.text.font.FontStyle.Italic)
)

/** YouTube's brand red, used by the default accent and live badges. */
val YouTubeRed = Color(0xFFFF0033)

val YouTubeDarkBackground = Color(0xFF0F0F0F)
val YouTubeLightBackground = Color(0xFFFFFFFF)
val YouTubeDarkPill = Color(0xFF272727)
val YouTubeLightPill = Color(0xFFF2F2F2)
val YouTubeDarkTextPrimary = Color(0xFFF1F1F1)
val YouTubeDarkTextSecondary = Color(0xFFAAAAAA)
val YouTubeLightTextPrimary = Color(0xFF0F0F0F)
val YouTubeLightTextSecondary = Color(0xFF606060)

/** The app themes the new screens follow. */
enum class UiTheme { LIGHT, DARK, BLACK }

/**
 * The screens' colors, named after where they are used in the designs. The dark values are the
 * designs' own; they match the video page and search, so moving between screens never changes
 * the look.
 */
@Immutable
data class UiColors(
    val isDark: Boolean,
    val page: Color,
    /** Cards, fields and the round icon backdrops of empty states and settings rows. */
    val card: Color,
    val chip: Color,
    val chipText: Color,
    val sheet: Color,
    val sheetHandle: Color,
    /** The bottom navigation and other quiet bars. */
    val bar: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    /** Chevrons and other marks that should barely show. */
    val textTertiary: Color,
    val divider: Color,
    val skeleton: Color,
    /** The stacked-card strip above playlist covers. */
    val stack: Color,
    val link: Color,
    val accent: Color,
    val onAccent: Color
)

private fun darkColors(accent: Color) = UiColors(
    isDark = true,
    page = YouTubeDarkBackground,
    card = Color(0xFF212121),
    chip = YouTubeDarkPill,
    chipText = YouTubeDarkTextPrimary,
    sheet = Color(0xFF212121),
    sheetHandle = Color(0xFF3F3F3F),
    bar = YouTubeDarkBackground,
    textPrimary = YouTubeDarkTextPrimary,
    textSecondary = YouTubeDarkTextSecondary,
    textTertiary = Color(0xFF717171),
    divider = Color(0xFF272727),
    skeleton = Color(0xFF272727),
    stack = Color(0xFF3F3F3F),
    link = Color(0xFF3EA6FF),
    accent = accent,
    onAccent = Color.White
)

private fun blackColors(accent: Color) = darkColors(accent).copy(
    page = Color(0xFF000000),
    card = Color(0xFF161616),
    sheet = Color(0xFF161616),
    bar = Color(0xFF000000),
    divider = Color(0xFF272727),
    skeleton = Color(0xFF1F1F1F),
    stack = Color(0xFF303030)
)

private fun lightColors(accent: Color) = UiColors(
    isDark = false,
    page = YouTubeLightBackground,
    card = YouTubeLightPill,
    chip = YouTubeLightPill,
    chipText = YouTubeLightTextPrimary,
    sheet = Color(0xFFFFFFFF),
    sheetHandle = Color(0xFFE5E5E5),
    bar = Color(0xFFFFFFFF),
    textPrimary = YouTubeLightTextPrimary,
    textSecondary = YouTubeLightTextSecondary,
    textTertiary = Color(0xFF909090),
    divider = Color(0xFFE5E5E5),
    skeleton = Color(0xFFE5E5E5),
    stack = Color(0xFFD9D9D9),
    link = Color(0xFF065FD4),
    accent = accent,
    onAccent = Color.White
)

/** Rounded YouTube surfaces: masonry cards, sheets, dialogs and pills. */
val YouTubeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

/** YouTube's compact Roboto type scale. */
val YouTubeTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Medium
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Medium
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    )
)

/** The current screen's colors. */
val LocalUiColors = staticCompositionLocalOf { darkColors(DEFAULT_ACCENT) }

/** YouTube red: the accent when the app theme names none. */
val DEFAULT_ACCENT = YouTubeRed

/** Red of the "LIVE" badge, the same in every theme. */
val LIVE_RED = YouTubeRed

/** Gives [content] the colors of [theme] with the app's [accent]. */
@Composable
fun UiScreenTheme(theme: UiTheme, accent: Color, content: @Composable () -> Unit) {
    val colors = when (theme) {
        UiTheme.LIGHT -> lightColors(accent)
        UiTheme.DARK -> darkColors(accent)
        UiTheme.BLACK -> blackColors(accent)
    }
    val scheme = if (colors.isDark) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.page,
            surface = colors.sheet,
            onSurface = colors.textPrimary,
            surfaceContainer = colors.sheet,
            surfaceContainerLow = colors.sheet,
            surfaceContainerHigh = colors.sheet
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.page,
            surface = colors.sheet,
            onSurface = colors.textPrimary,
            surfaceContainer = colors.sheet,
            surfaceContainerLow = colors.sheet,
            surfaceContainerHigh = colors.sheet
        )
    }
    CompositionLocalProvider(LocalUiColors provides colors) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = YouTubeShapes,
            typography = YouTubeTypography,
            content = content
        )
    }
}

/** The accent color of [context]'s theme, falling back to YouTube red. */
fun themeAccent(context: Context): Color {
    val value = TypedValue()
    val resolved = context.theme.resolveAttribute(androidx.appcompat.R.attr.colorAccent, value, true)
    return if (resolved && value.type >= TypedValue.TYPE_FIRST_COLOR_INT && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
        Color(value.data)
    } else {
        DEFAULT_ACCENT
    }
}
