package org.cleanpipe.videopage.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import org.cleanpipe.videopage.PageTheme

/** The page's colors, named after where they are used in the design. */
@Immutable
internal data class PageColors(
    val isDark: Boolean,
    val page: Color,
    val card: Color,
    val tile: Color,
    val tileBorder: Color,
    val strip: Color,
    val divider: Color,
    val sheet: Color,
    val miniCard: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textBody: Color,
    val icon: Color,
    val iconSecondary: Color,
    val chip: Color,
    val chipText: Color,
    val skeleton: Color,
    val threadLine: Color,
    val link: Color,
    val accent: Color,
    val onAccent: Color,
    val playButton: Color,
    val onPlayButton: Color,
    val videoBackground: Color
)

private fun darkColors(accent: Color) = PageColors(
    isDark = true,
    page = Color(0xFF0E0E10),
    card = Color(0xFF1B1B1E),
    tile = Color(0xFF19191C),
    tileBorder = Color(0xFF242428),
    strip = Color(0xFF141416),
    divider = Color(0xFF222226),
    sheet = Color(0xFF1B1B1E),
    miniCard = Color(0xFF1F1F23),
    textPrimary = Color(0xFFF1F1F3),
    textSecondary = Color(0xFFA3A3AB),
    textBody = Color(0xFFE6E6EA),
    icon = Color(0xFFF1F1F3),
    iconSecondary = Color(0xFFB4B4BB),
    chip = Color(0xFF2C2C30),
    chipText = Color(0xFFE8E8EA),
    skeleton = Color(0xFF26262A),
    threadLine = Color(0xFF3A3A40),
    link = Color(0xFF8FB4F2),
    accent = accent,
    onAccent = Color.White,
    playButton = Color(0xFFF1F1F3),
    onPlayButton = Color(0xFF0E0E10),
    videoBackground = Color(0xFF000000)
)

private fun blackColors(accent: Color) = darkColors(accent).copy(
    page = Color(0xFF000000),
    card = Color(0xFF121214),
    tile = Color(0xFF0E0E10),
    tileBorder = Color(0xFF1C1C20),
    strip = Color(0xFF0A0A0B),
    divider = Color(0xFF1A1A1D),
    sheet = Color(0xFF121214),
    miniCard = Color(0xFF161618),
    chip = Color(0xFF232327),
    skeleton = Color(0xFF1E1E22)
)

private fun lightColors(accent: Color) = PageColors(
    isDark = false,
    page = Color(0xFFF6F6F7),
    card = Color(0xFFFFFFFF),
    tile = Color(0xFFFFFFFF),
    tileBorder = Color(0xFFE4E4E8),
    strip = Color(0xFFEDEDF0),
    divider = Color(0xFFDDDDE2),
    sheet = Color(0xFFFFFFFF),
    miniCard = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF111114),
    textSecondary = Color(0xFF5E5E66),
    textBody = Color(0xFF26262B),
    icon = Color(0xFF111114),
    iconSecondary = Color(0xFF55555C),
    chip = Color(0xFFE9E9ED),
    chipText = Color(0xFF26262B),
    skeleton = Color(0xFFE3E3E7),
    threadLine = Color(0xFFCFCFD6),
    link = Color(0xFF1F5FBF),
    accent = accent,
    onAccent = Color.White,
    playButton = Color(0xFF111114),
    onPlayButton = Color(0xFFFFFFFF),
    videoBackground = Color(0xFF000000)
)

internal val LocalPageColors = staticCompositionLocalOf { darkColors(DEFAULT_ACCENT) }

internal val DEFAULT_ACCENT = Color(0xFFCC2F2F)

@Composable
internal fun VideoPageTheme(theme: PageTheme, accent: Color, content: @Composable () -> Unit) {
    val colors = when (theme) {
        PageTheme.LIGHT -> lightColors(accent)
        PageTheme.DARK -> darkColors(accent)
        PageTheme.BLACK -> blackColors(accent)
    }
    val scheme = if (colors.isDark) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.page,
            surface = colors.sheet,
            onSurface = colors.textPrimary,
            surfaceContainer = colors.sheet
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.page,
            surface = colors.sheet,
            onSurface = colors.textPrimary,
            surfaceContainer = colors.sheet
        )
    }
    CompositionLocalProvider(LocalPageColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
