package org.cleanpipe.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import coil3.compose.LocalPlatformContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.cleanpipe.ui.platform.isReducedMotionOrPowerSave
import org.cleanpipe.ui.platform.loadAmbientSamples
import org.cleanpipe.ui.platform.rememberPlatformContext

@Immutable
data class AmbientPalette(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val accent: Color
)

@Immutable
data class AnimatedColorfulPalette(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val accent: Color,
    val orb1X: Float,
    val orb1Y: Float,
    val orb2X: Float,
    val orb2Y: Float,
    val orb3X: Float,
    val orb3Y: Float
)

/**
 * Coordinates the optional "Colorful mode" setting, user customization (style, intensity,
 * and per-surface scope), and the currently active video/track palette across the app.
 */
object ColorfulMode {
    enum class MediaSource { NONE, VIDEO_PAGE, PLAY_MODE }

    enum class Style(val key: String) {
        ADAPTIVE("adaptive"),
        ACCENT("accent"),
        AURORA("aurora"),
        SUNSET("sunset"),
        OCEAN("ocean");

        companion object {
            fun fromKey(key: String?): Style = entries.firstOrNull { it.key == key } ?: ADAPTIVE
        }
    }

    enum class Intensity(val key: String, val multiplier: Float) {
        SUBTLE("subtle", 0.62f),
        BALANCED("balanced", 1.0f),
        VIVID("vivid", 1.38f);

        companion object {
            fun fromKey(key: String?): Intensity = entries.firstOrNull { it.key == key } ?: BALANCED
        }
    }

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _style = MutableStateFlow(Style.ADAPTIVE)
    val style: StateFlow<Style> = _style.asStateFlow()

    private val _intensity = MutableStateFlow(Intensity.BALANCED)
    val intensity: StateFlow<Intensity> = _intensity.asStateFlow()

    private val _videoGlowEnabled = MutableStateFlow(true)
    val videoGlowEnabled: StateFlow<Boolean> = _videoGlowEnabled.asStateFlow()

    private val _tabBackgroundEnabled = MutableStateFlow(true)
    val tabBackgroundEnabled: StateFlow<Boolean> = _tabBackgroundEnabled.asStateFlow()

    private val _surfaceTintEnabled = MutableStateFlow(true)
    val surfaceTintEnabled: StateFlow<Boolean> = _surfaceTintEnabled.asStateFlow()

    private val _activeSource = MutableStateFlow(MediaSource.NONE)
    val activeSource: StateFlow<MediaSource> = _activeSource.asStateFlow()

    private val _activeThumbnailUrl = MutableStateFlow<String?>(null)
    val activeThumbnailUrl: StateFlow<String?> = _activeThumbnailUrl.asStateFlow()

    private val _activeSeed = MutableStateFlow<String?>(null)
    val activeSeed: StateFlow<String?> = _activeSeed.asStateFlow()

    private val _palette = MutableStateFlow<AmbientPalette?>(null)
    val palette: StateFlow<AmbientPalette?> = _palette.asStateFlow()

    private val cache = LinkedHashMap<String, AmbientPalette>(32)

    fun setEnabled(enabled: Boolean) {
        _enabled.value = enabled
    }

    fun setStyle(style: Style) {
        _style.value = style
    }

    fun setStyleKey(key: String?) {
        _style.value = Style.fromKey(key)
    }

    fun setIntensity(intensity: Intensity) {
        _intensity.value = intensity
    }

    fun setIntensityKey(key: String?) {
        _intensity.value = Intensity.fromKey(key)
    }

    fun setVideoGlowEnabled(enabled: Boolean) {
        _videoGlowEnabled.value = enabled
    }

    fun setTabBackgroundEnabled(enabled: Boolean) {
        _tabBackgroundEnabled.value = enabled
    }

    fun setSurfaceTintEnabled(enabled: Boolean) {
        _surfaceTintEnabled.value = enabled
    }

    fun cachedPalette(url: String?): AmbientPalette? =
        url?.let { synchronized(cache) { cache[it] } }

    fun cachePalette(url: String, palette: AmbientPalette) {
        synchronized(cache) {
            if (cache.size >= 48) {
                val oldest = cache.entries.firstOrNull()?.key
                if (oldest != null) cache.remove(oldest)
            }
            cache[url] = palette
        }
    }

    fun setActiveMedia(
        thumbnailUrl: String?,
        palette: AmbientPalette?,
        seed: String? = thumbnailUrl,
        source: MediaSource = MediaSource.PLAY_MODE
    ) {
        _activeSource.value = source
        _activeThumbnailUrl.value = thumbnailUrl
        _activeSeed.value = seed
        _palette.value = palette ?: seed?.let(::fallbackPaletteForSeed)
    }

    fun clearActiveMedia(source: MediaSource? = null) {
        if (source != null && _activeSource.value != source) return
        _activeSource.value = MediaSource.NONE
        _activeThumbnailUrl.value = null
        _activeSeed.value = null
        _palette.value = null
    }
}

fun contrastInkFor(background: Color): Color =
    if (background.luminance() > 0.36f) Color(0xFF222225) else Color(0xFFEDEDEF)

fun accentForLightSurface(accent: Color): Color {
    if (accent.luminance() <= 0.40f) return accent
    val (h, s, v) = rgbToHsv(accent.red, accent.green, accent.blue)
    return hsvToColor(h, s.coerceAtLeast(0.58f), v.coerceAtMost(0.58f), accent.alpha)
}

@Composable
fun rememberVideoPalette(url: String?, seed: String? = url): AmbientPalette? {
    val coilContext = LocalPlatformContext.current
    var palette by remember(url, seed) {
        mutableStateOf(
            ColorfulMode.cachedPalette(url) ?: seed?.let(::fallbackPaletteForSeed)
        )
    }
    LaunchedEffect(url, seed) {
        val loaded = if (!url.isNullOrBlank()) {
            ColorfulMode.cachedPalette(url) ?: withContext(Dispatchers.Default) {
                loadAmbientSamples(coilContext, url)
                    ?.let(::extractPaletteFromArgbSamples)
                    ?.also { ColorfulMode.cachePalette(url, it) }
            }
        } else {
            null
        }
        palette = loaded ?: seed?.let(::fallbackPaletteForSeed)
    }
    return palette
}

/** Smoothly crossfades an [AmbientPalette] whenever the underlying video, channel, or mood changes. */
@Composable
fun rememberSmoothPalette(target: AmbientPalette, durationMillis: Int = 750): AmbientPalette {
    val spec = remember(durationMillis) { tween<Color>(durationMillis = durationMillis) }
    val primary by animateColorAsState(target.primary, spec, label = "ambientPrimary")
    val secondary by animateColorAsState(target.secondary, spec, label = "ambientSecondary")
    val tertiary by animateColorAsState(target.tertiary, spec, label = "ambientTertiary")
    val accent by animateColorAsState(target.accent, spec, label = "ambientAccent")
    return AmbientPalette(primary, secondary, tertiary, accent)
}

/** Resolves the ambient palette for tabs and surfaces according to the chosen [ColorfulMode.Style]. */
fun resolveTabPalette(
    style: ColorfulMode.Style,
    mediaPalette: AmbientPalette?,
    accentColor: Color,
    isDark: Boolean
): AmbientPalette = when (style) {
    ColorfulMode.Style.ADAPTIVE -> mediaPalette ?: accentHarmonyPalette(accentColor, isDark)
    ColorfulMode.Style.ACCENT -> accentHarmonyPalette(accentColor, isDark)
    ColorfulMode.Style.AURORA -> auroraPalette(isDark)
    ColorfulMode.Style.SUNSET -> sunsetPalette(isDark)
    ColorfulMode.Style.OCEAN -> oceanPalette(isDark)
}

/** Builds a calm analogous/triadic palette centered on the user's chosen app accent color. */
fun accentHarmonyPalette(accent: Color, isDark: Boolean = true): AmbientPalette {
    val (h, s, _) = rgbToHsv(accent.red, accent.green, accent.blue)
    val baseSat = s.coerceIn(0.38f, 0.62f)
    val primaryVal = if (isDark) 0.64f else 0.72f
    val secondaryVal = if (isDark) 0.58f else 0.68f
    val tertiaryVal = if (isDark) 0.52f else 0.64f
    return AmbientPalette(
        primary = hsvToColor(h, baseSat, primaryVal),
        secondary = hsvToColor((h + 38f) % 360f, (baseSat * 0.92f).coerceIn(0.32f, 0.58f), secondaryVal),
        tertiary = hsvToColor((h + 322f) % 360f, (baseSat * 0.86f).coerceIn(0.30f, 0.54f), tertiaryVal),
        accent = accent
    )
}

private fun auroraPalette(isDark: Boolean): AmbientPalette = if (isDark) {
    AmbientPalette(
        primary = Color(0xFF56B49D),
        secondary = Color(0xFF6687C9),
        tertiary = Color(0xFF8C6FB8),
        accent = Color(0xFF5FC2AC)
    )
} else {
    AmbientPalette(
        primary = Color(0xFF77C9B4),
        secondary = Color(0xFF8AA8DE),
        tertiary = Color(0xFFA791CF),
        accent = Color(0xFF4BA693)
    )
}

private fun sunsetPalette(isDark: Boolean): AmbientPalette = if (isDark) {
    AmbientPalette(
        primary = Color(0xFFC87466),
        secondary = Color(0xFFBA8B5B),
        tertiary = Color(0xFF946187),
        accent = Color(0xFFD27F6E)
    )
} else {
    AmbientPalette(
        primary = Color(0xFFDF988C),
        secondary = Color(0xFFD9AE7E),
        tertiary = Color(0xFFB88AAE),
        accent = Color(0xFFC56B5E)
    )
}

private fun oceanPalette(isDark: Boolean): AmbientPalette = if (isDark) {
    AmbientPalette(
        primary = Color(0xFF4D86B8),
        secondary = Color(0xFF479F9A),
        tertiary = Color(0xFF5A6FA8),
        accent = Color(0xFF5C9BD1)
    )
} else {
    AmbientPalette(
        primary = Color(0xFF79ABD6),
        secondary = Color(0xFF74C2BC),
        tertiary = Color(0xFF879ACA),
        accent = Color(0xFF4B79C2)
    )
}

/**
 * Battery-friendly ambient frame clock in seconds, throttled to ~[targetFps] FPS (default 28 FPS)
 * for smooth slow drifts with a fraction of 60/120Hz GPU work. Automatically settles on a calm
 * static phase when Android Power Save mode or "Remove animations" is active.
 */
@Composable
fun rememberContinuousSeconds(enabled: Boolean, targetFps: Int = 28): State<Float> {
    val platformContext = rememberPlatformContext()
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(enabled, targetFps, platformContext) {
        if (!enabled) {
            seconds.floatValue = 0f
            return@LaunchedEffect
        }
        if (isReducedMotionOrPowerSave(platformContext)) {
            seconds.floatValue = 2.4f
            return@LaunchedEffect
        }
        val minStepNanos = 1_000_000_000L / targetFps.coerceIn(12, 60)
        val startNanos = withFrameNanos { it }
        var lastEmitNanos = startNanos
        while (isActive) {
            withFrameNanos { nowNanos ->
                if (nowNanos - lastEmitNanos >= minStepNanos) {
                    lastEmitNanos = nowNanos
                    seconds.floatValue = ((nowNanos - startNanos) / 1_000_000_000f)
                }
            }
        }
    }
    return seconds
}

fun computeAnimatedPaletteAt(
    palette: AmbientPalette?,
    seed: String?,
    elapsedSeconds: Float,
    enabled: Boolean = true,
    fallbackAccent: Color = DEFAULT_ACCENT
): AnimatedColorfulPalette {
    val target = palette ?: seed?.let(::fallbackPaletteForSeed) ?: defaultAmbientPalette()
    val basePrimary = if (enabled) target.primary else Color(0xFF2B2117)
    val baseSecondary = if (enabled) target.secondary else Color(0xFF1F160E)
    val baseTertiary = if (enabled) target.tertiary else Color(0xFF140D08)
    val baseAccent = if (enabled) target.accent else fallbackAccent

    if (!enabled) {
        return AnimatedColorfulPalette(
            primary = basePrimary,
            secondary = baseSecondary,
            tertiary = baseTertiary,
            accent = baseAccent,
            orb1X = 0.28f,
            orb1Y = 0.24f,
            orb2X = 0.72f,
            orb2Y = 0.36f,
            orb3X = 0.48f,
            orb3Y = 0.68f
        )
    }

    val twoPi = (2.0 * PI).toFloat()
    val p1 = (elapsedSeconds * (twoPi / 12.5f)) % twoPi
    val p2 = (elapsedSeconds * (twoPi / 18.0f)) % twoPi
    val p3 = (elapsedSeconds * (twoPi / 24.5f)) % twoPi

    val hashOffset = ((seed?.hashCode() ?: 17) and 0xFFFF) / 65535f * twoPi
    val t1 = p1 + hashOffset
    val t2 = p2 + hashOffset * 1.7f
    val t3 = p3 + hashOffset * 2.3f

    val mix1 = (sin(t1) + 1f) * 0.5f
    val mix2 = (cos(t2) + 1f) * 0.5f
    val mix3 = (sin(t3 + 1.2f) + 1f) * 0.5f

    val livePrimary = shiftHue(lerp(basePrimary, baseSecondary, mix1 * 0.48f), sin(t2) * 16f)
    val liveSecondary = shiftHue(lerp(baseSecondary, baseTertiary, mix2 * 0.52f), cos(t3) * 18f)
    val liveTertiary = shiftHue(lerp(baseTertiary, basePrimary, mix3 * 0.46f), sin(t1) * 14f)
    val liveAccent = shiftHue(lerp(baseAccent, target.secondary, mix1 * 0.22f), cos(t1) * 10f)

    return AnimatedColorfulPalette(
        primary = livePrimary,
        secondary = liveSecondary,
        tertiary = liveTertiary,
        accent = liveAccent,
        orb1X = 0.50f + 0.38f * cos(t1),
        orb1Y = 0.24f + 0.22f * sin(t2),
        orb2X = 0.50f + 0.40f * sin(t2 + 1.1f),
        orb2Y = 0.48f + 0.24f * cos(t3),
        orb3X = 0.50f + 0.34f * cos(t3 + 2.2f),
        orb3Y = 0.72f + 0.20f * sin(t1 + 0.8f)
    )
}

@Composable
fun rememberAnimatedColorfulPalette(
    palette: AmbientPalette?,
    seed: String?,
    enabled: Boolean,
    fallbackAccent: Color = DEFAULT_ACCENT
): AnimatedColorfulPalette {
    val elapsed = rememberContinuousSeconds(enabled)
    return computeAnimatedPaletteAt(palette, seed, elapsed.value, enabled, fallbackAccent)
}

fun defaultAmbientPalette(): AmbientPalette = AmbientPalette(
    primary = Color(0xFF7B63B8),
    secondary = Color(0xFF3E9E91),
    tertiary = Color(0xFFC46476),
    accent = Color(0xFFD17A63)
)

/**
 * Draws layered, slow-drifting aurora ribbons adapted to the user's selected [ColorfulMode.Style],
 * [ColorfulMode.Intensity], and active video/channel palette. Reads the animation clock strictly
 * in the draw phase so scrolling and composition stay zero-jank.
 */
fun Modifier.colorfulSmokeBackground(
    baseColor: Color,
    isDark: Boolean = true,
    paletteOverride: AmbientPalette? = null,
    intensityScale: Float = 1f
): Modifier = composed {
    val colorfulOn by ColorfulMode.enabled.collectAsState()
    val tabBgOn by ColorfulMode.tabBackgroundEnabled.collectAsState()
    if (!colorfulOn || !tabBgOn) {
        return@composed Modifier.background(baseColor)
    }
    val style by ColorfulMode.style.collectAsState()
    val intensity by ColorfulMode.intensity.collectAsState()
    val mediaPalette by ColorfulMode.palette.collectAsState()
    val accentColor = LocalUiColors.current.accent

    val targetPalette = paletteOverride ?: resolveTabPalette(
        style = style,
        mediaPalette = mediaPalette,
        accentColor = accentColor,
        isDark = isDark
    )
    val smooth = rememberSmoothPalette(targetPalette)
    val elapsed = rememberContinuousSeconds(enabled = true)

    val isPureBlack = baseColor == Color.Black
    val baseAlpha = when {
        isPureBlack -> 0.16f
        isDark -> 0.22f
        else -> 0.19f
    } * intensity.multiplier * intensityScale
    val topWashAlpha = when {
        isPureBlack -> 0.11f
        isDark -> 0.14f
        else -> 0.10f
    } * intensity.multiplier * intensityScale

    Modifier
        .background(baseColor)
        .drawBehind {
            val s = elapsed.value
            val twoPi = (2.0 * PI).toFloat()
            val p1 = (s * (twoPi / 16.0f)) % twoPi
            val p2 = (s * (twoPi / 23.0f)) % twoPi
            val p3 = (s * (twoPi / 31.0f)) % twoPi

            val w = size.width
            val h = size.height
            val maxDim = maxOf(w, h)
            if (maxDim <= 0f) return@drawBehind

            // Gentle atmospheric top wash fading cleanly into the base color so content below stays crisp.
            drawRect(
                brush = Brush.verticalGradient(
                    0f to smooth.primary.copy(alpha = topWashAlpha.coerceIn(0f, 0.34f)),
                    0.42f to smooth.secondary.copy(alpha = (topWashAlpha * 0.45f).coerceIn(0f, 0.20f)),
                    1f to Color.Transparent
                )
            )

            val w1 = (sin(p1) + 1f) * 0.5f
            val w2 = (sin(p1 + 2.094f) + 1f) * 0.5f
            val w3 = (sin(p1 + 4.189f) + 1f) * 0.5f

            // Wide elliptical aurora ribbon 1 (upper drift)
            val x1 = w * (0.46f + 0.38f * cos(p2))
            val y1 = h * (0.20f + 0.22f * sin(p3 * 1.1f))
            scale(scaleX = 1.38f, scaleY = 0.82f, pivot = Offset(x1, y1)) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            smooth.primary.copy(alpha = (baseAlpha * (0.50f + 0.50f * w1)).coerceIn(0f, 0.42f)),
                            smooth.primary.copy(alpha = (baseAlpha * 0.20f * w1).coerceIn(0f, 0.20f)),
                            Color.Transparent
                        ),
                        center = Offset(x1, y1),
                        radius = maxDim * (0.58f + 0.12f * w1)
                    )
                )
            }

            // Wide elliptical aurora ribbon 2 (mid-diagonal counter-drift)
            val x2 = w * (0.54f + 0.40f * sin(p2 * 0.85f + 1.5f))
            val y2 = h * (0.44f + 0.26f * cos(p3 + 0.7f))
            scale(scaleX = 1.32f, scaleY = 0.88f, pivot = Offset(x2, y2)) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            smooth.secondary.copy(alpha = (baseAlpha * (0.46f + 0.54f * w2)).coerceIn(0f, 0.38f)),
                            smooth.secondary.copy(alpha = (baseAlpha * 0.18f * w2).coerceIn(0f, 0.18f)),
                            Color.Transparent
                        ),
                        center = Offset(x2, y2),
                        radius = maxDim * (0.56f + 0.12f * w2)
                    )
                )
            }

            // Soft tertiary mist plume (lower-ambient balance)
            val x3 = w * (0.50f + 0.34f * cos(p3 * 1.15f + 2.6f))
            val y3 = h * (0.68f + 0.22f * sin(p2 + 2.1f))
            scale(scaleX = 1.28f, scaleY = 0.85f, pivot = Offset(x3, y3)) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            smooth.tertiary.copy(alpha = (baseAlpha * (0.36f + 0.48f * w3)).coerceIn(0f, 0.32f)),
                            Color.Transparent
                        ),
                        center = Offset(x3, y3),
                        radius = maxDim * (0.54f + 0.10f * w3)
                    )
                )
            }

            // Subtle bottom vignette keeps lower cards, labels, and OLED black edges anchored and sharp.
            val vignetteAlpha = if (isPureBlack) 0.62f else if (isDark) 0.34f else 0.26f
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.68f to Color.Transparent,
                    1f to baseColor.copy(alpha = vignetteAlpha)
                )
            )
        }
}

fun Modifier.colorfulPageBackground(
    baseColor: Color,
    isDark: Boolean = true,
    intensity: Float = 1f
): Modifier = composed {
    val colorfulOn by ColorfulMode.enabled.collectAsState()
    val tabBgOn by ColorfulMode.tabBackgroundEnabled.collectAsState()
    if (!colorfulOn || !tabBgOn) {
        return@composed Modifier.background(baseColor)
    }
    val style by ColorfulMode.style.collectAsState()
    val intensityPref by ColorfulMode.intensity.collectAsState()
    val mediaPalette by ColorfulMode.palette.collectAsState()
    val seed by ColorfulMode.activeSeed.collectAsState()
    val accentColor = LocalUiColors.current.accent

    val targetPalette = resolveTabPalette(
        style = style,
        mediaPalette = mediaPalette,
        accentColor = accentColor,
        isDark = isDark
    )
    val smooth = rememberSmoothPalette(targetPalette)
    val effectiveSeed = seed ?: "cleanpipe_ambient"
    val elapsed = rememberContinuousSeconds(enabled = true)
    val scaleFactor = (if (mediaPalette != null) 1f else 0.80f) * intensity * intensityPref.multiplier

    Modifier
        .background(baseColor)
        .drawBehind {
            val anim = computeAnimatedPaletteAt(
                palette = smooth,
                seed = effectiveSeed,
                elapsedSeconds = elapsed.value,
                enabled = true
            )
            val topMix = (if (baseColor == Color.Black) 0.16f else if (isDark) 0.23f else 0.11f) * scaleFactor
            val bottomMix = (if (baseColor == Color.Black) 0.10f else if (isDark) 0.16f else 0.08f) * scaleFactor
            drawRect(
                brush = Brush.verticalGradient(
                    0f to lerp(baseColor, anim.primary, topMix.coerceIn(0f, 0.48f)),
                    0.5f to lerp(baseColor, anim.secondary, (topMix * 0.72f).coerceIn(0f, 0.38f)),
                    1f to lerp(baseColor, anim.tertiary, bottomMix.coerceIn(0f, 0.34f))
                )
            )
            val maxDim = maxOf(size.width, size.height)
            val orbAlpha1 = (if (baseColor == Color.Black) 0.20f else if (isDark) 0.26f else 0.17f) * scaleFactor
            val orbAlpha2 = (if (baseColor == Color.Black) 0.16f else if (isDark) 0.22f else 0.14f) * scaleFactor
            val orbAlpha3 = (if (baseColor == Color.Black) 0.12f else if (isDark) 0.18f else 0.11f) * scaleFactor
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(anim.primary.copy(alpha = orbAlpha1.coerceIn(0f, 0.40f)), Color.Transparent),
                    center = Offset(size.width * anim.orb1X, size.height * anim.orb1Y),
                    radius = maxDim * 0.78f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(anim.secondary.copy(alpha = orbAlpha2.coerceIn(0f, 0.35f)), Color.Transparent),
                    center = Offset(size.width * anim.orb2X, size.height * anim.orb2Y),
                    radius = maxDim * 0.74f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(anim.tertiary.copy(alpha = orbAlpha3.coerceIn(0f, 0.30f)), Color.Transparent),
                    center = Offset(size.width * anim.orb3X, size.height * anim.orb3Y),
                    radius = maxDim * 0.70f
                )
            )
        }
}

fun fallbackPaletteForSeed(seed: String): AmbientPalette {
    val hue = ((seed.hashCode().toLong() and 0x7FFFFFFFL) % 360L).toFloat()
    return AmbientPalette(
        primary = hsvToColor(hue, 0.52f, 0.64f),
        secondary = hsvToColor((hue + 56f) % 360f, 0.50f, 0.58f),
        tertiary = hsvToColor((hue + 302f) % 360f, 0.46f, 0.48f),
        accent = hsvToColor((hue + 14f) % 360f, 0.58f, 0.78f)
    )
}

fun extractPaletteFromArgbSamples(samples: IntArray): AmbientPalette? {
    if (samples.isEmpty()) return null
    val bucketCount = 12
    val weights = FloatArray(bucketCount)
    val hueSum = FloatArray(bucketCount)
    val satSum = FloatArray(bucketCount)
    val valSum = FloatArray(bucketCount)
    var totalWeight = 0f

    var fallbackRSum = 0f
    var fallbackGSum = 0f
    var fallbackBSum = 0f

    for (argb in samples) {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        fallbackRSum += r
        fallbackGSum += g
        fallbackBSum += b

        val (h, s, v) = rgbToHsv(r, g, b)
        // Grey/white pixels have no meaningful hue; with the old flat baseline they all voted
        // into hue bucket 0 and turned monochrome thumbnails bright red.
        if (v < 0.08f || s < 0.12f) continue
        val chromaWeight = s * s * 1.4f * (0.35f + 0.65f * v)
        val bucket = ((h / 30f).toInt()).coerceIn(0, bucketCount - 1)
        weights[bucket] += chromaWeight
        hueSum[bucket] += h * chromaWeight
        satSum[bucket] += s * chromaWeight
        valSum[bucket] += v * chromaWeight
        totalWeight += chromaWeight
    }

    if (totalWeight <= 0f) {
        val n = samples.size.toFloat().coerceAtLeast(1f)
        val (h, s, v) = rgbToHsv(fallbackRSum / n, fallbackGSum / n, fallbackBSum / n)
        return AmbientPalette(
            primary = hsvToColor(h, s.coerceIn(0.28f, 0.62f), v.coerceIn(0.36f, 0.56f)),
            secondary = hsvToColor((h + 38f) % 360f, 0.45f, 0.44f),
            tertiary = hsvToColor((h + 320f) % 360f, 0.40f, 0.34f),
            accent = hsvToColor(h, 0.65f, 0.86f)
        )
    }

    val ranked = (0 until bucketCount)
        .filter { weights[it] > 0f }
        .sortedByDescending { weights[it] }

    val picked = ArrayList<Triple<Float, Float, Float>>(3)
    for (bucket in ranked) {
        val w = weights[bucket]
        val h = hueSum[bucket] / w
        val s = satSum[bucket] / w
        val v = valSum[bucket] / w
        val farEnough = picked.all { existing ->
            val diff = abs(existing.first - h)
            val circular = minOf(diff, 360f - diff)
            circular >= 42f
        }
        if (farEnough) {
            picked.add(Triple(h, s, v))
            if (picked.size == 3) break
        }
    }

    val lead = picked.firstOrNull() ?: Triple(210f, 0.68f, 0.72f)
    val second = picked.getOrNull(1) ?: Triple((lead.first + 54f) % 360f, (lead.second * 0.94f).coerceIn(0.54f, 0.90f), (lead.third * 0.92f).coerceIn(0.50f, 0.76f))
    val third = picked.getOrNull(2) ?: Triple((lead.first + 302f) % 360f, (lead.second * 0.90f).coerceIn(0.48f, 0.86f), (lead.third * 0.84f).coerceIn(0.42f, 0.66f))

    return AmbientPalette(
        primary = hsvToColor(lead.first, lead.second.coerceIn(0.42f, 0.68f), lead.third.coerceIn(0.48f, 0.72f)),
        secondary = hsvToColor(second.first, second.second.coerceIn(0.40f, 0.64f), second.third.coerceIn(0.44f, 0.66f)),
        tertiary = hsvToColor(third.first, third.second.coerceIn(0.36f, 0.60f), third.third.coerceIn(0.38f, 0.58f)),
        accent = hsvToColor(lead.first, lead.second.coerceIn(0.46f, 0.72f), lead.third.coerceIn(0.72f, 0.84f))
    )
}

private fun shiftHue(color: Color, deltaDegrees: Float): Color {
    val (h, s, v) = rgbToHsv(color.red, color.green, color.blue)
    val nextHue = ((h + deltaDegrees) % 360f + 360f) % 360f
    return hsvToColor(nextHue, s, v, color.alpha)
}

private fun rgbToHsv(r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val h = when {
        delta == 0f -> 0f
        max == r -> 60f * (((g - b) / delta) % 6f)
        max == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val s = if (max == 0f) 0f else delta / max
    return Triple(h, s, max)
}

private fun hsvToColor(h: Float, s: Float, v: Float, alpha: Float = 1f): Color {
    val c = v * s
    val sector = (h / 60f) % 6f
    val x = c * (1f - abs((sector % 2f) - 1f))
    val m = v - c
    val (r1, g1, b1) = when (sector.toInt()) {
        0 -> Triple(c, x, 0f)
        1 -> Triple(x, c, 0f)
        2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c)
        4 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(r1 + m, g1 + m, b1 + m, alpha)
}
