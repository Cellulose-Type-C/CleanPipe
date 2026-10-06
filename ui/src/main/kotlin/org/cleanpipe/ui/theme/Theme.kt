package org.cleanpipe.ui.theme

import android.content.Context
import android.util.TypedValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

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
    page = Color(0xFF0E0E10),
    card = Color(0xFF1B1B1E),
    chip = Color(0xFF2C2C30),
    chipText = Color(0xFFE8E8EA),
    sheet = Color(0xFF1B1B1E),
    sheetHandle = Color(0xFF3A3A40),
    bar = Color(0xFF141416),
    textPrimary = Color(0xFFF1F1F3),
    textSecondary = Color(0xFFA3A3AB),
    textTertiary = Color(0xFF6E6E76),
    divider = Color(0xFF222226),
    skeleton = Color(0xFF26262A),
    stack = Color(0xFF3A3A40),
    link = Color(0xFF8FB4F2),
    accent = accent,
    onAccent = Color.White
)

private fun blackColors(accent: Color) = darkColors(accent).copy(
    page = Color(0xFF000000),
    card = Color(0xFF121214),
    chip = Color(0xFF232327),
    sheet = Color(0xFF121214),
    bar = Color(0xFF0A0A0B),
    divider = Color(0xFF1A1A1D),
    skeleton = Color(0xFF1E1E22),
    stack = Color(0xFF2E2E33)
)

private fun lightColors(accent: Color) = UiColors(
    isDark = false,
    page = Color(0xFFF6F6F7),
    card = Color(0xFFE9E9ED),
    chip = Color(0xFFE9E9ED),
    chipText = Color(0xFF26262B),
    sheet = Color(0xFFFFFFFF),
    sheetHandle = Color(0xFFCFCFD6),
    bar = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF111114),
    textSecondary = Color(0xFF5E5E66),
    textTertiary = Color(0xFF9A9AA2),
    divider = Color(0xFFDDDDE2),
    skeleton = Color(0xFFE3E3E7),
    stack = Color(0xFFCFCFD6),
    link = Color(0xFF1F5FBF),
    accent = accent,
    onAccent = Color.White
)

/** The current screen's colors. */
val LocalUiColors = staticCompositionLocalOf { darkColors(DEFAULT_ACCENT) }

/** CleanPipe red: the accent when the app theme names none. */
val DEFAULT_ACCENT = Color(0xFFCC2F2F)

/** Red of the "LIVE" badge, the same in every theme. */
val LIVE_RED = Color(0xFFCC2F2F)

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
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** The accent color of [context]'s theme, falling back to CleanPipe red. */
fun themeAccent(context: Context): Color {
    val value = TypedValue()
    val resolved = context.theme.resolveAttribute(androidx.appcompat.R.attr.colorAccent, value, true)
    return if (resolved && value.type >= TypedValue.TYPE_FIRST_COLOR_INT && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
        Color(value.data)
    } else {
        DEFAULT_ACCENT
    }
}
