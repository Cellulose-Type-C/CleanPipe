package org.cleanpipe.search.ui.theme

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
import org.cleanpipe.search.SearchTheme
import org.cleanpipe.ui.theme.ColorfulMode
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiColors
import org.cleanpipe.ui.theme.YouTubeShapes
import org.cleanpipe.ui.theme.cleanPipeTypography
import org.cleanpipe.ui.theme.defaultAmbientPalette
import org.cleanpipe.ui.theme.rememberSmoothPalette
import org.cleanpipe.ui.theme.resolveTabPalette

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
    page = Color(0xFF121215),
    field = Color(0xFF1D1D21),
    chip = Color(0xFF2B2B30),
    chipText = Color(0xFFDADADE),
    chipSelected = Color(0xFFE2E2E6),
    onChipSelected = Color(0xFF16161A),
    sheet = Color(0xFF1C1C20),
    sheetHandle = Color(0xFF3E3E45),
    textPrimary = Color(0xFFE6E6E9),
    textSecondary = Color(0xFFA0A0A8),
    placeholder = Color(0xFF888891),
    divider = Color(0xFF26262B),
    skeleton = Color(0xFF28282D),
    hint = Color(0xFF17171A),
    link = Color(0xFF83A4DA),
    accent = accent,
    onAccent = Color(0xFFFAF9FA)
)

private fun blackColors(accent: Color) = darkColors(accent).copy(
    page = Color(0xFF000000),
    field = Color(0xFF141417),
    chip = Color(0xFF222226),
    sheet = Color(0xFF141417),
    textPrimary = Color(0xFFE2E2E6),
    textSecondary = Color(0xFF9C9CA4),
    divider = Color(0xFF1D1D21),
    skeleton = Color(0xFF202024),
    hint = Color(0xFF0C0C0E)
)

private fun lightColors(accent: Color) = SearchColors(
    isDark = false,
    page = Color(0xFFF3F3F5),
    field = Color(0xFFE7E7EB),
    chip = Color(0xFFE7E7EB),
    chipText = Color(0xFF2E2E34),
    chipSelected = Color(0xFF25252A),
    onChipSelected = Color(0xFFF6F6F7),
    sheet = Color(0xFFF8F8FA),
    sheetHandle = Color(0xFFC8C8D0),
    textPrimary = Color(0xFF1F1F24),
    textSecondary = Color(0xFF63636B),
    placeholder = Color(0xFF74747D),
    divider = Color(0xFFDDDDE2),
    skeleton = Color(0xFFE2E2E7),
    hint = Color(0xFFECECEF),
    link = Color(0xFF396BB5),
    accent = accent,
    onAccent = Color(0xFFFAF9FA)
)

internal val LocalSearchColors = staticCompositionLocalOf { darkColors(DEFAULT_ACCENT) }

internal val DEFAULT_ACCENT = Color(0xFFD24B54)

/** Red of the "LIVE" badge, the same in every theme. */
internal val LIVE_RED = Color(0xFFD24B54)

@Composable
internal fun SearchScreenTheme(theme: SearchTheme, accent: Color, content: @Composable () -> Unit) {
    val base = when (theme) {
        SearchTheme.LIGHT -> lightColors(accent)
        SearchTheme.DARK -> darkColors(accent)
        SearchTheme.BLACK -> blackColors(accent)
    }
    val colorfulOn by ColorfulMode.enabled.collectAsState()
    val tabBgOn by ColorfulMode.tabBackgroundEnabled.collectAsState()
    val surfaceTintOn by ColorfulMode.surfaceTintEnabled.collectAsState()
    val style by ColorfulMode.style.collectAsState()
    val intensity by ColorfulMode.intensity.collectAsState()
    val mediaPalette by ColorfulMode.palette.collectAsState()

    val tintActive = colorfulOn && tabBgOn && surfaceTintOn
    val resolvedPalette = if (tintActive) {
        resolveTabPalette(style, mediaPalette, accent, base.isDark)
    } else {
        defaultAmbientPalette()
    }
    val smooth = rememberSmoothPalette(resolvedPalette)
    val scale = intensity.multiplier.coerceIn(0.55f, 1.38f)

    val fieldTarget = if (!tintActive) base.field else {
        val blend = (if (base.page == Color.Black) 0.08f else if (base.isDark) 0.11f else 0.07f) * scale
        lerp(base.field, smooth.primary, blend.coerceIn(0f, 0.22f))
            .copy(alpha = if (base.isDark) 0.84f else 0.86f)
    }
    val chipTarget = if (!tintActive) base.chip else {
        val blend = (if (base.page == Color.Black) 0.09f else if (base.isDark) 0.12f else 0.08f) * scale
        lerp(base.chip, smooth.secondary, blend.coerceIn(0f, 0.24f))
            .copy(alpha = if (base.isDark) 0.80f else 0.84f)
    }
    val dividerTarget = if (!tintActive) base.divider else {
        lerp(base.divider, smooth.primary, (0.12f * scale).coerceIn(0f, 0.22f))
            .copy(alpha = if (base.isDark) 0.72f else 0.78f)
    }
    val animSpec = tween<Color>(durationMillis = 550)
    val colors = base.copy(
        field = animateColorAsState(fieldTarget, animSpec, label = "spField").value,
        chip = animateColorAsState(chipTarget, animSpec, label = "spChip").value,
        divider = animateColorAsState(dividerTarget, animSpec, label = "spDivider").value
    )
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
