package org.cleanpipe.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.ui.resources.Res
import org.cleanpipe.ui.resources.inter_bold
import org.cleanpipe.ui.resources.inter_medium
import org.cleanpipe.ui.resources.inter_regular
import org.cleanpipe.ui.resources.inter_semibold
import org.cleanpipe.ui.resources.libron_bold
import org.cleanpipe.ui.resources.libron_bold_italic
import org.cleanpipe.ui.resources.libron_italic
import org.cleanpipe.ui.resources.libron_regular
import org.jetbrains.compose.resources.Font

/** Inter UI weights shared across CleanPipe's Compose screens, chrome, titles, and controls. */
val InterFontFamily: FontFamily
    @Composable
    get() = FontFamily(
        Font(Res.font.inter_regular, FontWeight.Normal),
        Font(Res.font.inter_medium, FontWeight.Medium),
        Font(Res.font.inter_semibold, FontWeight.SemiBold),
        Font(Res.font.inter_bold, FontWeight.Bold)
    )

/** Libron's four real weights and styles, shared by the app's Compose screens. */
val LibronFontFamily: FontFamily
    @Composable
    get() = FontFamily(
        Font(Res.font.libron_regular, FontWeight.Normal),
        Font(Res.font.libron_italic, FontWeight.Normal, FontStyle.Italic),
        Font(Res.font.libron_bold, FontWeight.Bold),
        Font(Res.font.libron_bold_italic, FontWeight.Bold, FontStyle.Italic)
    )

/** Muted crimson accent, used by the default accent and live badges. */
val YouTubeRed = Color(0xFFD24B54)

val YouTubeDarkBackground = Color(0xFF131314)
val YouTubeLightBackground = Color(0xFFF6F6F5)
val YouTubeDarkPill = Color(0xFF242426)
val YouTubeLightPill = Color(0xFFEAEAE8)
val YouTubeDarkTextPrimary = Color(0xFFDADADC)
val YouTubeDarkTextSecondary = Color(0xFF96969B)
val YouTubeLightTextPrimary = Color(0xFF2A2A2D)
val YouTubeLightTextSecondary = Color(0xFF68686E)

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
    card = Color(0xFF1D1D1F),
    chip = YouTubeDarkPill,
    chipText = YouTubeDarkTextPrimary,
    sheet = Color(0xFF1D1D1F),
    sheetHandle = Color(0xFF3A3A3D),
    bar = YouTubeDarkBackground,
    textPrimary = YouTubeDarkTextPrimary,
    textSecondary = YouTubeDarkTextSecondary,
    textTertiary = Color(0xFF68686D),
    divider = Color(0xFF242427),
    skeleton = Color(0xFF232326),
    stack = Color(0xFF323235),
    link = Color(0xFF72ACE4),
    accent = accent,
    onAccent = Color(0xFFF2F2F2)
)

private fun blackColors(accent: Color) = darkColors(accent).copy(
    page = Color(0xFF000000),
    card = Color(0xFF141416),
    sheet = Color(0xFF141416),
    bar = Color(0xFF000000),
    textPrimary = Color(0xFFD2D2D4),
    textSecondary = Color(0xFF8E8E93),
    chipText = Color(0xFFD2D2D4),
    divider = Color(0xFF202022),
    skeleton = Color(0xFF1C1C1E),
    stack = Color(0xFF2A2A2D)
)

private fun lightColors(accent: Color) = UiColors(
    isDark = false,
    page = YouTubeLightBackground,
    card = YouTubeLightPill,
    chip = YouTubeLightPill,
    chipText = YouTubeLightTextPrimary,
    sheet = Color(0xFFFAFAFA),
    sheetHandle = Color(0xFFDADAD8),
    bar = YouTubeLightBackground,
    textPrimary = YouTubeLightTextPrimary,
    textSecondary = YouTubeLightTextSecondary,
    textTertiary = Color(0xFF8C8C92),
    divider = Color(0xFFE2E2DF),
    skeleton = Color(0xFFE5E5E2),
    stack = Color(0xFFD4D4D0),
    link = Color(0xFF3A6EA8),
    accent = accent,
    onAccent = Color(0xFFF7F7F7)
)

/** Rounded YouTube surfaces: masonry cards, sheets, dialogs and pills. */
val YouTubeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

/** Builds the compact type scale backed by [fontFamily]. */
fun youTubeTypography(fontFamily: FontFamily = FontFamily.Default): Typography = Typography(
    displayLarge = TextStyle(fontFamily = fontFamily, fontSize = 57.sp, lineHeight = 64.sp, fontWeight = FontWeight.Normal),
    displayMedium = TextStyle(fontFamily = fontFamily, fontSize = 45.sp, lineHeight = 52.sp, fontWeight = FontWeight.Normal),
    displaySmall = TextStyle(fontFamily = fontFamily, fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.Normal),
    headlineLarge = TextStyle(fontFamily = fontFamily, fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontFamily = fontFamily, fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(
        fontFamily = fontFamily,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = fontFamily,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Medium
    ),
    titleMedium = TextStyle(
        fontFamily = fontFamily,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Medium
    ),
    titleSmall = TextStyle(
        fontFamily = fontFamily,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium
    ),
    bodyLarge = TextStyle(
        fontFamily = fontFamily,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontFamily = fontFamily,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontFamily = fontFamily,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontFamily = fontFamily,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium
    ),
    labelMedium = TextStyle(
        fontFamily = fontFamily,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontFamily = fontFamily,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    )
)

/** CleanPipe's Inter-backed UI typography scale. */
@Composable
fun cleanPipeTypography(): Typography = youTubeTypography(InterFontFamily)

val YouTubeTypography: Typography = youTubeTypography()

/** The current screen's colors. */
val LocalUiColors = staticCompositionLocalOf { darkColors(DEFAULT_ACCENT) }

/** YouTube red: the accent when the app theme names none. */
val DEFAULT_ACCENT = YouTubeRed

/** Red of the "LIVE" badge, the same in every theme. */
val LIVE_RED = YouTubeRed

/** Gives [content] the colors of [theme] with the app's [accent]. */
@Composable
fun UiScreenTheme(theme: UiTheme, accent: Color, content: @Composable () -> Unit) {
    val base = when (theme) {
        UiTheme.LIGHT -> lightColors(accent)
        UiTheme.DARK -> darkColors(accent)
        UiTheme.BLACK -> blackColors(accent)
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

    val cardTarget = if (!tintActive) base.card else {
        val blend = (if (base.page == Color.Black) 0.08f else if (base.isDark) 0.11f else 0.07f) * scale
        lerp(base.card, smooth.primary, blend.coerceIn(0f, 0.22f))
            .copy(alpha = if (base.isDark) 0.84f else 0.86f)
    }
    val chipTarget = if (!tintActive) base.chip else {
        val blend = (if (base.page == Color.Black) 0.09f else if (base.isDark) 0.12f else 0.08f) * scale
        lerp(base.chip, smooth.secondary, blend.coerceIn(0f, 0.24f))
            .copy(alpha = if (base.isDark) 0.80f else 0.84f)
    }
    val barTarget = if (!tintActive) base.bar else {
        val blend = (if (base.page == Color.Black) 0.06f else if (base.isDark) 0.08f else 0.05f) * scale
        lerp(base.bar, smooth.primary, blend.coerceIn(0f, 0.16f))
            .copy(alpha = if (base.page == Color.Black) 0.90f else 0.86f)
    }
    val dividerTarget = if (!tintActive) base.divider else {
        lerp(base.divider, smooth.primary, (0.12f * scale).coerceIn(0f, 0.22f))
            .copy(alpha = if (base.isDark) 0.72f else 0.78f)
    }

    val animSpec = tween<Color>(durationMillis = 550)
    val colors = base.copy(
        card = animateColorAsState(cardTarget, animSpec, label = "uiCard").value,
        chip = animateColorAsState(chipTarget, animSpec, label = "uiChip").value,
        bar = animateColorAsState(barTarget, animSpec, label = "uiBar").value,
        divider = animateColorAsState(dividerTarget, animSpec, label = "uiDivider").value
    )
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
    val typography = cleanPipeTypography()
    CompositionLocalProvider(LocalUiColors provides colors) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = YouTubeShapes,
            typography = typography,
            content = content
        )
    }
}

/** The accent color of [context]'s theme, falling back to YouTube red. */
fun themeAccent(context: PlatformContext): Color = org.cleanpipe.ui.platform.themeAccent(context)
