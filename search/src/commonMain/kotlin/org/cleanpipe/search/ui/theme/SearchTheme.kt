package org.cleanpipe.search.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import org.cleanpipe.search.SearchTheme
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiColors
import org.cleanpipe.ui.theme.YouTubeShapes
import org.cleanpipe.ui.theme.cleanPipeTypography

/**
 * The screen's colors, named after where they are used in the design. The values match the video
 * page, so moving between the two never changes the look.
 */
@Immutable
internal data class SearchColors(
    val isDark: Boolean,
    val page: Color,
    /** The rounded search field. */
    val field: Color,
    val chip: Color,
    val chipText: Color,
    val chipSelected: Color,
    val onChipSelected: Color,
    val sheet: Color,
    val sheetHandle: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val placeholder: Color,
    val divider: Color,
    val skeleton: Color,
    /** The quiet card under the recent searches. */
    val hint: Color,
    val link: Color,
    val accent: Color,
    val onAccent: Color
)

private fun darkColors(accent: Color) = SearchColors(
    isDark = true,
    page = Color(0xFF0E0E10),
    field = Color(0xFF1B1B1E),
    chip = Color(0xFF2C2C30),
    chipText = Color(0xFFE8E8EA),
    chipSelected = Color(0xFFF1F1F3),
    onChipSelected = Color(0xFF0E0E10),
    sheet = Color(0xFF1B1B1E),
    sheetHandle = Color(0xFF3A3A40),
    textPrimary = Color(0xFFF1F1F3),
    textSecondary = Color(0xFFA3A3AB),
    placeholder = Color(0xFF8A8A93),
    divider = Color(0xFF222226),
    skeleton = Color(0xFF26262A),
    hint = Color(0xFF141416),
    link = Color(0xFF8FB4F2),
    accent = accent,
    onAccent = Color.White
)

private fun blackColors(accent: Color) = darkColors(accent).copy(
    page = Color(0xFF000000),
    field = Color(0xFF121214),
    chip = Color(0xFF232327),
    sheet = Color(0xFF121214),
    divider = Color(0xFF1A1A1D),
    skeleton = Color(0xFF1E1E22),
    hint = Color(0xFF0A0A0B)
)

private fun lightColors(accent: Color) = SearchColors(
    isDark = false,
    page = Color(0xFFF6F6F7),
    field = Color(0xFFE9E9ED),
    chip = Color(0xFFE9E9ED),
    chipText = Color(0xFF26262B),
    chipSelected = Color(0xFF111114),
    onChipSelected = Color(0xFFFFFFFF),
    sheet = Color(0xFFFFFFFF),
    sheetHandle = Color(0xFFCFCFD6),
    textPrimary = Color(0xFF111114),
    textSecondary = Color(0xFF5E5E66),
    placeholder = Color(0xFF6E6E76),
    divider = Color(0xFFDDDDE2),
    skeleton = Color(0xFFE3E3E7),
    hint = Color(0xFFEDEDF0),
    link = Color(0xFF1F5FBF),
    accent = accent,
    onAccent = Color.White
)

internal val LocalSearchColors = staticCompositionLocalOf { darkColors(DEFAULT_ACCENT) }

internal val DEFAULT_ACCENT = Color(0xFFCC2F2F)

/** Red of the "LIVE" badge, the same in every theme. */
internal val LIVE_RED = Color(0xFFCC2F2F)

@Composable
internal fun SearchScreenTheme(theme: SearchTheme, accent: Color, content: @Composable () -> Unit) {
    val colors = when (theme) {
        SearchTheme.LIGHT -> lightColors(accent)
        SearchTheme.DARK -> darkColors(accent)
        SearchTheme.BLACK -> blackColors(accent)
    }
    val scheme = if (colors.isDark) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.page,
            surface = colors.sheet,
            onSurface = colors.textPrimary,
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
            surfaceContainerLow = colors.sheet,
            surfaceContainerHigh = colors.sheet
        )
    }
    val uiColors = UiColors(
        isDark = colors.isDark,
        page = colors.page,
        card = colors.field,
        chip = colors.chip,
        chipText = colors.chipText,
        sheet = colors.sheet,
        sheetHandle = colors.sheetHandle,
        bar = colors.page,
        textPrimary = colors.textPrimary,
        textSecondary = colors.textSecondary,
        textTertiary = colors.placeholder,
        divider = colors.divider,
        skeleton = colors.skeleton,
        stack = colors.skeleton,
        link = colors.link,
        accent = colors.accent,
        onAccent = colors.onAccent
    )
    val typography = cleanPipeTypography()
    CompositionLocalProvider(
        LocalSearchColors provides colors,
        LocalUiColors provides uiColors
    ) {
        MaterialTheme(colorScheme = scheme, shapes = YouTubeShapes, typography = typography, content = content)
    }
}
