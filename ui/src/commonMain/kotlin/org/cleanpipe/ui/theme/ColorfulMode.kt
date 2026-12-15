package org.cleanpipe.ui.theme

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
import org.cleanpipe.ui.platform.loadAmbientSamples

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
 * Coordinates the optional "Colorful mode" setting and the currently active video/track palette
 * across the app, video page, and Play Mode screens.
 */
object ColorfulMode {
    enum class MediaSource { NONE, VIDEO_PAGE, PLAY_MODE }

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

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

/**
 * Continuous frame clock in seconds driven by Choreographer VSYNC via [withFrameNanos].
 * Intentionally ignores system `MotionDurationScale` so Colorful mode continues animating
 * even when Android's "Remove animations" accessibility option is enabled.
 */
@Composable
fun rememberContinuousSeconds(enabled: Boolean): State<Float> {
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(enabled) {
        if (!enabled) {
            seconds.floatValue = 0f
            return@LaunchedEffect
        }
        val startNanos = withFrameNanos { it }
        while (isActive) {
            withFrameNanos { nowNanos ->
                seconds.floatValue = ((nowNanos - startNanos) / 1_000_000_000f)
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
    val p1 = (elapsedSeconds * (twoPi / 7.5f)) % twoPi
    val p2 = (elapsedSeconds * (twoPi / 11.0f)) % twoPi
    val p3 = (elapsedSeconds * (twoPi / 14.5f)) % twoPi

    val hashOffset = ((seed?.hashCode() ?: 17) and 0xFFFF) / 65535f * twoPi
    val t1 = p1 + hashOffset
    val t2 = p2 + hashOffset * 1.7f
    val t3 = p3 + hashOffset * 2.3f

    val mix1 = (sin(t1) + 1f) * 0.5f
    val mix2 = (cos(t2) + 1f) * 0.5f
    val mix3 = (sin(t3 + 1.2f) + 1f) * 0.5f

    val livePrimary = shiftHue(lerp(basePrimary, baseSecondary, mix1 * 0.58f), sin(t2) * 26f)
    val liveSecondary = shiftHue(lerp(baseSecondary, baseTertiary, mix2 * 0.62f), cos(t3) * 32f)
    val liveTertiary = shiftHue(lerp(baseTertiary, basePrimary, mix3 * 0.56f), sin(t1) * 24f)
    val liveAccent = shiftHue(lerp(baseAccent, target.secondary, mix1 * 0.28f), cos(t1) * 14f)

    return AnimatedColorfulPalette(
        primary = livePrimary,
        secondary = liveSecondary,
        tertiary = liveTertiary,
        accent = liveAccent,
        orb1X = 0.50f + 0.42f * cos(t1),
        orb1Y = 0.24f + 0.24f * sin(t2),
        orb2X = 0.50f + 0.44f * sin(t2 + 1.1f),
        orb2Y = 0.48f + 0.28f * cos(t3),
        orb3X = 0.50f + 0.38f * cos(t3 + 2.2f),
        orb3Y = 0.74f + 0.24f * sin(t1 + 0.8f)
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

fun Modifier.colorfulSmokeBackground(
    baseColor: Color,
    isDark: Boolean = true
): Modifier = composed {
    val colorfulOn by ColorfulMode.enabled.collectAsState()
    if (!colorfulOn) {
        return@composed Modifier.background(baseColor)
    }
    val elapsed = rememberContinuousSeconds(enabled = true)

    val lightGreen = if (isDark) Color(0xFF7EC9A8) else Color(0xFF9CD9B4)
    val lightBlue = if (isDark) Color(0xFF88BBD6) else Color(0xFFA3C2E3)
    val lightRed = if (isDark) Color(0xFFD99EA6) else Color(0xFFE0A8A8)
    val maxAlpha = if (baseColor == Color.Black) 0.21f else if (isDark) 0.24f else 0.22f

    Modifier
        .background(baseColor)
        .drawBehind {
            val s = elapsed.value
            val twoPi = (2.0 * PI).toFloat()
            val p1 = (s * (twoPi / 12.0f)) % twoPi
            val p2 = (s * (twoPi / 17.0f)) % twoPi
            val p3 = (s * (twoPi / 23.0f)) % twoPi

            val w = size.width
            val h = size.height
            val maxDim = maxOf(w, h)

            // Three overlapping smoke plumes that wax, wane, and drift across the screen
            // so lighter green, blue, and red swap dominance fluidly like moving smoke.
            val greenWave = (sin(p1) + 1f) * 0.5f
            val blueWave = (sin(p1 + 2.094f) + 1f) * 0.5f
            val redWave = (sin(p1 + 4.189f) + 1f) * 0.5f

            val gx = 0.50f + 0.42f * cos(p2)
            val gy = 0.42f + 0.34f * sin(p3 * 1.1f)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        lightGreen.copy(alpha = maxAlpha * (0.40f + 0.60f * greenWave)),
                        lightGreen.copy(alpha = maxAlpha * 0.22f * greenWave),
                        Color.Transparent
                    ),
                    center = Offset(w * gx, h * gy),
                    radius = maxDim * (0.66f + 0.14f * greenWave)
                )
            )

            val bx = 0.50f + 0.44f * sin(p2 * 0.9f + 1.4f)
            val by = 0.48f + 0.36f * cos(p3 + 0.7f)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        lightBlue.copy(alpha = maxAlpha * (0.40f + 0.60f * blueWave)),
                        lightBlue.copy(alpha = maxAlpha * 0.22f * blueWave),
                        Color.Transparent
                    ),
                    center = Offset(w * bx, h * by),
                    radius = maxDim * (0.68f + 0.14f * blueWave)
                )
            )

            val rx = 0.50f + 0.40f * cos(p3 * 1.2f + 2.6f)
            val ry = 0.54f + 0.34f * sin(p2 + 2.1f)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        lightRed.copy(alpha = maxAlpha * (0.40f + 0.60f * redWave)),
                        lightRed.copy(alpha = maxAlpha * 0.22f * redWave),
                        Color.Transparent
                    ),
                    center = Offset(w * rx, h * ry),
                    radius = maxDim * (0.64f + 0.14f * redWave)
                )
            )

            // Secondary wispy drift cycling opposite phase for layered smoke depth.
            val secondaryMix = (cos(p3) + 1f) * 0.5f
            val wispColor = lerp(
                lerp(lightGreen, lightBlue, secondaryMix),
                lightRed,
                (sin(p2) + 1f) * 0.35f
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        wispColor.copy(alpha = maxAlpha * 0.68f),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.50f - 0.36f * sin(p1)), h * (0.50f + 0.32f * cos(p2))),
                    radius = maxDim * 0.62f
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
    if (!colorfulOn) {
        return@composed Modifier.background(baseColor)
    }
    val mediaPalette by ColorfulMode.palette.collectAsState()
    val seed by ColorfulMode.activeSeed.collectAsState()
    val hasMedia = mediaPalette != null
    val effectivePalette = mediaPalette ?: defaultAmbientPalette()
    val effectiveSeed = seed ?: "cleanpipe_ambient"
    val anim = rememberAnimatedColorfulPalette(
        palette = effectivePalette,
        seed = effectiveSeed,
        enabled = true
    )
    val scale = (if (hasMedia) 1f else 0.72f) * intensity
    Modifier
        .background(baseColor)
        .drawBehind {
            val topMix = (if (baseColor == Color.Black) 0.19f else if (isDark) 0.27f else 0.12f) * scale
            val bottomMix = (if (baseColor == Color.Black) 0.13f else if (isDark) 0.20f else 0.09f) * scale
            drawRect(
                brush = Brush.verticalGradient(
                    0f to lerp(baseColor, anim.primary, topMix.coerceIn(0f, 0.55f)),
                    0.5f to lerp(baseColor, anim.secondary, (topMix * 0.75f).coerceIn(0f, 0.45f)),
                    1f to lerp(baseColor, anim.tertiary, bottomMix.coerceIn(0f, 0.40f))
                )
            )
            val maxDim = maxOf(size.width, size.height)
            val orbAlpha1 = (if (baseColor == Color.Black) 0.25f else if (isDark) 0.33f else 0.20f) * scale
            val orbAlpha2 = (if (baseColor == Color.Black) 0.20f else if (isDark) 0.28f else 0.17f) * scale
            val orbAlpha3 = (if (baseColor == Color.Black) 0.16f else if (isDark) 0.23f else 0.14f) * scale
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(anim.primary.copy(alpha = orbAlpha1), Color.Transparent),
                    center = Offset(size.width * anim.orb1X, size.height * anim.orb1Y),
                    radius = maxDim * 0.78f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(anim.secondary.copy(alpha = orbAlpha2), Color.Transparent),
                    center = Offset(size.width * anim.orb2X, size.height * anim.orb2Y),
                    radius = maxDim * 0.74f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(anim.tertiary.copy(alpha = orbAlpha3), Color.Transparent),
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
