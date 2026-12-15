package org.cleanpipe.videopage.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import org.cleanpipe.ui.theme.ColorfulMode
import org.cleanpipe.ui.theme.YouTubeShapes
import org.cleanpipe.ui.theme.accentForLightSurface
import org.cleanpipe.ui.theme.cleanPipeTypography
import org.cleanpipe.ui.theme.contrastInkFor
import org.cleanpipe.ui.theme.defaultAmbientPalette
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
    page = Color(0xFF131315),
    card = Color(0xFF1C1C1F),
    tile = Color(0xFF1A1A1D),
    tileBorder = Color(0xFF252529),
    strip = Color(0xFF161619),
    divider = Color(0xFF232327),
    sheet = Color(0xFF1C1C1F),
    miniCard = Color(0xFF202024),
    textPrimary = Color(0xFFDADADD),
    textSecondary = Color(0xFF96969E),
    textBody = Color(0xFFCCCCD1),
    icon = Color(0xFFC2C2C7),
    iconSecondary = Color(0xFF9898A0),
    chip = Color(0xFF26262A),
    chipText = Color(0xFFD2D2D6),
    skeleton = Color(0xFF242428),
    threadLine = Color(0xFF35353B),
    link = Color(0xFF7EA6DC),
    accent = accent,
    onAccent = Color(0xFFF2F2F2),
    playButton = Color(0xFFD6D6DA),
    onPlayButton = Color(0xFF131315),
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
    textPrimary = Color(0xFFD2D2D5),
    textSecondary = Color(0xFF8E8E96),
    textBody = Color(0xFFC4C4C9),
    icon = Color(0xFFBABAC0),
    chip = Color(0xFF202024),
    chipText = Color(0xFFCACACF),
    skeleton = Color(0xFF1C1C20),
    playButton = Color(0xFFCECED3)
)

private fun lightColors(accent: Color) = PageColors(
    isDark = false,
    page = Color(0xFFF4F4F5),
    card = Color(0xFFFAFAFA),
    tile = Color(0xFFFAFAFA),
    tileBorder = Color(0xFFE3E3E6),
    strip = Color(0xFFECECEF),
    divider = Color(0xFFDDDDE1),
    sheet = Color(0xFFFAFAFA),
    miniCard = Color(0xFFFAFAFA),
    textPrimary = Color(0xFF28282C),
    textSecondary = Color(0xFF66666E),
    textBody = Color(0xFF38383E),
    icon = Color(0xFF424248),
    iconSecondary = Color(0xFF6E6E76),
    chip = Color(0xFFE7E7EA),
    chipText = Color(0xFF34343A),
    skeleton = Color(0xFFE2E2E6),
    threadLine = Color(0xFFCECED4),
    link = Color(0xFF3D6EAA),
    accent = accent,
    onAccent = Color(0xFFF7F7F7),
    playButton = Color(0xFF2C2C30),
    onPlayButton = Color(0xFFF7F7F7),
    videoBackground = Color(0xFF000000)
)

internal val LocalPageColors = staticCompositionLocalOf { darkColors(DEFAULT_ACCENT) }

internal val DEFAULT_ACCENT = Color(0xFFC24D52)

@Composable
internal fun VideoPageTheme(theme: PageTheme, accent: Color, content: @Composable () -> Unit) {
    val colorfulOn by ColorfulMode.enabled.collectAsState()
    val videoGlowOn by ColorfulMode.videoGlowEnabled.collectAsState()
    val surfaceTintOn by ColorfulMode.surfaceTintEnabled.collectAsState()
    val intensity by ColorfulMode.intensity.collectAsState()
    val mediaPalette by ColorfulMode.palette.collectAsState()
    val effectivePalette = if (colorfulOn && videoGlowOn) (mediaPalette ?: defaultAmbientPalette()) else null
    val base = when (theme) {
        PageTheme.LIGHT -> lightColors(accent)
        PageTheme.DARK -> darkColors(accent)
        PageTheme.BLACK -> blackColors(accent)
    }
    val tintActive = colorfulOn && videoGlowOn && surfaceTintOn && effectivePalette != null
    val scale = intensity.multiplier.coerceIn(0.6f, 1.38f)
    // Only colorize the area right near the video playback (ControlStrip and upper InfoCard);
    // keep the rest of the page, comments, sheets, and Up Next clean.
    val cardTarget = if (!tintActive) base.card else {
        lerp(base.card, effectivePalette.primary, ((if (base.isDark) 0.28f else 0.16f) * scale).coerceIn(0f, 0.44f))
            .copy(alpha = if (base.isDark) 0.62f else 0.74f)
    }
    val stripTarget = if (!tintActive) base.strip else {
        lerp(base.strip, effectivePalette.primary, ((if (base.isDark) 0.38f else 0.22f) * scale).coerceIn(0f, 0.56f))
            .copy(alpha = if (base.isDark) 0.66f else 0.76f)
    }

    val animSpec = tween<Color>(durationMillis = 650)
    val colors = base.copy(
        card = animateColorAsState(cardTarget, animSpec, label = "vpCard").value,
        strip = animateColorAsState(stripTarget, animSpec, label = "vpStrip").value
    )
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
    val typography = cleanPipeTypography()
    CompositionLocalProvider(LocalPageColors provides colors) {
        MaterialTheme(colorScheme = scheme, shapes = YouTubeShapes, typography = typography, content = content)
    }
}
