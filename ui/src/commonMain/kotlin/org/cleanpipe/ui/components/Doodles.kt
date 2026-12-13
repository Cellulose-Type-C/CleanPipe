package org.cleanpipe.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import org.cleanpipe.ui.theme.LocalUiColors

/** Weighted duotone emblems shown in CleanPipe infoboxes, menus, and settings popups. */
enum class InfoboxDoodle {
    SIGN_IN,
    CAUTION,
    OFFLINE,
    DIAGNOSTICS,
    INFO,
    APPEARANCE,
    IMAGE_QUALITY,
    LAYOUT,
    PLAYBACK,
    DOWNLOADS,
    NOTIFICATIONS,
    HISTORY,
    BACKUP,
    LANGUAGE,
    PLAYLIST
}

/**
 * Sculpted, weighted duotone emblem rendered natively in Compose [Canvas] using the active
 * [LocalUiColors] palette so it maintains strong contrast and surface depth across Light, Dark,
 * and Black themes.
 */
@Composable
fun InfoboxDoodleArt(
    kind: InfoboxDoodle,
    modifier: Modifier = Modifier
) {
    val colors = LocalUiColors.current
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = size.minDimension
        val isDark = colors.isDark

        val ink = colors.textPrimary
        val accent = colors.accent
        val onAccent = colors.onAccent
        val tileTop = if (isDark) Color(0xFF303036) else Color(0xFFFFFFFF)
        val tileBottom = if (isDark) Color(0xFF232328) else Color(0xFFEDEEF2)
        val cutout = if (isDark) Color(0xFF1F1F24) else Color(0xFFFFFFFF)

        // Outer ambient accent halo
        drawRoundRect(
            color = accent.copy(alpha = if (isDark) 0.22f else 0.14f),
            topLeft = Offset(w * 0.03f, h * 0.03f),
            size = Size(w * 0.94f, h * 0.94f),
            cornerRadius = CornerRadius(s * 0.30f, s * 0.30f)
        )

        // Elevated sculpted squircle tile
        val tileInset = s * 0.09f
        val tileSize = Size(w - tileInset * 2f, h - tileInset * 2f)
        val tileRadius = CornerRadius(s * 0.25f, s * 0.25f)
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(tileTop, tileBottom),
                startY = tileInset,
                endY = h - tileInset
            ),
            topLeft = Offset(tileInset, tileInset),
            size = tileSize,
            cornerRadius = tileRadius
        )
        // Subtle inner rim for crisp surface separation
        drawRoundRect(
            color = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.09f),
            topLeft = Offset(tileInset, tileInset),
            size = tileSize,
            cornerRadius = tileRadius,
            style = Stroke(width = (s * 0.022f).coerceIn(1.2f, 2.4f))
        )
        // Soft radial accent wash inside the tile
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = if (isDark) 0.20f else 0.12f),
                    Color.Transparent
                ),
                center = Offset(w * 0.50f, h * 0.50f),
                radius = s * 0.38f
            ),
            radius = s * 0.38f,
            center = Offset(w * 0.50f, h * 0.50f)
        )

        val heavyStroke = Stroke(
            width = (s * 0.072f).coerceIn(3f, 7.5f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        val midStroke = Stroke(
            width = (s * 0.048f).coerceIn(2.2f, 5f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        when (kind) {
            InfoboxDoodle.SIGN_IN -> drawSignInEmblem(w, h, s, ink, accent, cutout, midStroke)
            InfoboxDoodle.CAUTION -> drawCautionEmblem(w, h, s, ink, accent, onAccent, heavyStroke)
            InfoboxDoodle.OFFLINE -> drawOfflineEmblem(w, h, s, ink, accent, cutout, heavyStroke)
            InfoboxDoodle.DIAGNOSTICS -> drawDiagnosticsEmblem(w, h, s, ink, accent, cutout, midStroke)
            InfoboxDoodle.INFO -> drawInfoEmblem(w, h, s, ink, accent, cutout, heavyStroke)
            InfoboxDoodle.APPEARANCE -> drawAppearanceEmblem(w, h, s, ink, accent, cutout)
            InfoboxDoodle.IMAGE_QUALITY -> drawImageQualityEmblem(w, h, s, ink, accent, cutout)
            InfoboxDoodle.LAYOUT -> drawLayoutEmblem(w, h, s, ink, accent, cutout)
            InfoboxDoodle.PLAYBACK -> drawPlaybackEmblem(w, h, s, ink, accent, onAccent, midStroke)
            InfoboxDoodle.DOWNLOADS -> drawDownloadsEmblem(w, h, s, ink, accent, heavyStroke)
            InfoboxDoodle.NOTIFICATIONS -> drawNotificationsEmblem(w, h, s, ink, accent, cutout)
            InfoboxDoodle.HISTORY -> drawHistoryEmblem(w, h, s, ink, accent, heavyStroke, midStroke)
            InfoboxDoodle.BACKUP -> drawBackupEmblem(w, h, s, ink, accent, cutout)
            InfoboxDoodle.LANGUAGE -> drawLanguageEmblem(w, h, s, ink, accent, cutout, midStroke)
            InfoboxDoodle.PLAYLIST -> drawPlaylistEmblem(w, h, s, ink, accent, cutout, midStroke)
        }
    }
}

private fun DrawScope.drawSignInEmblem(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    cutout: Color,
    midStroke: Stroke
) {
    // Solid identity badge card
    drawRoundRect(
        color = ink,
        topLeft = Offset(w * 0.20f, h * 0.28f),
        size = Size(w * 0.60f, h * 0.44f),
        cornerRadius = CornerRadius(s * 0.11f, s * 0.11f)
    )
    // Accent avatar head + shoulders cutout
    drawCircle(
        color = accent,
        radius = s * 0.072f,
        center = Offset(w * 0.36f, h * 0.44f)
    )
    val shoulders = Path().apply {
        moveTo(w * 0.26f, h * 0.62f)
        quadraticTo(w * 0.36f, h * 0.51f, w * 0.46f, h * 0.62f)
        close()
    }
    drawPath(shoulders, color = cutout)

    // Weighted text lines
    drawLine(
        color = cutout,
        start = Offset(w * 0.52f, h * 0.44f),
        end = Offset(w * 0.71f, h * 0.44f),
        strokeWidth = midStroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = accent,
        start = Offset(w * 0.52f, h * 0.56f),
        end = Offset(w * 0.66f, h * 0.56f),
        strokeWidth = midStroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawCautionEmblem(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    onAccent: Color,
    heavyStroke: Stroke
) {
    val shield = Path().apply {
        moveTo(w * 0.50f, h * 0.20f)
        lineTo(w * 0.75f, h * 0.30f)
        quadraticTo(w * 0.75f, h * 0.61f, w * 0.50f, h * 0.79f)
        quadraticTo(w * 0.25f, h * 0.61f, w * 0.25f, h * 0.30f)
        close()
    }
    drawPath(shield, color = accent)
    drawPath(shield, color = ink.copy(alpha = 0.22f), style = Stroke(width = (s * 0.025f).coerceIn(1.5f, 3f)))

    // Bold exclamation glyph
    drawLine(
        color = onAccent,
        start = Offset(w * 0.50f, h * 0.36f),
        end = Offset(w * 0.50f, h * 0.53f),
        strokeWidth = heavyStroke.width,
        cap = StrokeCap.Round
    )
    drawCircle(
        color = onAccent,
        radius = s * 0.038f,
        center = Offset(w * 0.50f, h * 0.64f)
    )
}

private fun DrawScope.drawOfflineEmblem(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    cutout: Color,
    heavyStroke: Stroke
) {
    // Solid cloud body
    val cloud = Path().apply {
        moveTo(w * 0.29f, h * 0.66f)
        cubicTo(w * 0.17f, h * 0.66f, w * 0.17f, h * 0.45f, w * 0.30f, h * 0.44f)
        cubicTo(w * 0.33f, h * 0.27f, w * 0.57f, h * 0.24f, w * 0.64f, h * 0.39f)
        cubicTo(w * 0.80f, h * 0.38f, w * 0.84f, h * 0.65f, w * 0.68f, h * 0.66f)
        close()
    }
    drawPath(cloud, color = ink)

    // Cutout + heavy accent slash
    drawLine(
        color = cutout,
        start = Offset(w * 0.26f, h * 0.26f),
        end = Offset(w * 0.74f, h * 0.74f),
        strokeWidth = heavyStroke.width * 1.65f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = accent,
        start = Offset(w * 0.28f, h * 0.28f),
        end = Offset(w * 0.72f, h * 0.72f),
        strokeWidth = heavyStroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawDiagnosticsEmblem(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    cutout: Color,
    midStroke: Stroke
) {
    // Solid clipboard plate
    drawRoundRect(
        color = ink,
        topLeft = Offset(w * 0.25f, h * 0.24f),
        size = Size(w * 0.50f, h * 0.56f),
        cornerRadius = CornerRadius(s * 0.10f, s * 0.10f)
    )
    // Solid accent top clip with cutout collar
    drawRoundRect(
        color = cutout,
        topLeft = Offset(w * 0.35f, h * 0.16f),
        size = Size(w * 0.30f, h * 0.13f),
        cornerRadius = CornerRadius(s * 0.06f, s * 0.06f)
    )
    drawRoundRect(
        color = accent,
        topLeft = Offset(w * 0.38f, h * 0.18f),
        size = Size(w * 0.24f, h * 0.09f),
        cornerRadius = CornerRadius(s * 0.045f, s * 0.045f)
    )
    // High-contrast diagnostic bars
    drawLine(accent, Offset(w * 0.35f, h * 0.42f), Offset(w * 0.65f, h * 0.42f), strokeWidth = midStroke.width, cap = StrokeCap.Round)
    drawLine(cutout, Offset(w * 0.35f, h * 0.54f), Offset(w * 0.61f, h * 0.54f), strokeWidth = midStroke.width, cap = StrokeCap.Round)
    drawLine(cutout, Offset(w * 0.35f, h * 0.66f), Offset(w * 0.53f, h * 0.66f), strokeWidth = midStroke.width, cap = StrokeCap.Round)
}

private fun DrawScope.drawInfoEmblem(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    cutout: Color,
    heavyStroke: Stroke
) {
    // Solid speech badge
    val bubble = Path().apply {
        moveTo(w * 0.30f, h * 0.24f)
        lineTo(w * 0.70f, h * 0.24f)
        quadraticTo(w * 0.80f, h * 0.24f, w * 0.80f, h * 0.36f)
        lineTo(w * 0.80f, h * 0.56f)
        quadraticTo(w * 0.80f, h * 0.68f, w * 0.68f, h * 0.68f)
        lineTo(w * 0.45f, h * 0.68f)
        lineTo(w * 0.29f, h * 0.79f)
        lineTo(w * 0.32f, h * 0.68f)
        quadraticTo(w * 0.20f, h * 0.68f, w * 0.20f, h * 0.56f)
        lineTo(w * 0.20f, h * 0.36f)
        quadraticTo(w * 0.20f, h * 0.24f, w * 0.30f, h * 0.24f)
        close()
    }
    drawPath(bubble, color = ink)
    drawCircle(accent, radius = s * 0.042f, center = Offset(w * 0.50f, h * 0.37f))
    drawLine(
        color = cutout,
        start = Offset(w * 0.50f, h * 0.47f),
        end = Offset(w * 0.50f, h * 0.58f),
        strokeWidth = heavyStroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawAppearanceEmblem(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    cutout: Color
) {
    // Solid weighted artist palette
    val palette = Path().apply {
        moveTo(w * 0.50f, h * 0.21f)
        cubicTo(w * 0.76f, h * 0.21f, w * 0.82f, h * 0.43f, w * 0.71f, h * 0.56f)
        cubicTo(w * 0.64f, h * 0.64f, w * 0.68f, h * 0.77f, w * 0.53f, h * 0.79f)
        cubicTo(w * 0.29f, h * 0.81f, w * 0.17f, h * 0.63f, w * 0.21f, h * 0.42f)
        cubicTo(w * 0.24f, h * 0.27f, w * 0.35f, h * 0.21f, w * 0.50f, h * 0.21f)
        close()
    }
    drawPath(palette, color = ink)

    // Vivid weighted paint wells
    drawCircle(accent, radius = s * 0.068f, center = Offset(w * 0.36f, h * 0.41f))
    drawCircle(Color(0xFF3B82F6), radius = s * 0.052f, center = Offset(w * 0.53f, h * 0.34f))
    drawCircle(Color(0xFF14B8A6), radius = s * 0.052f, center = Offset(w * 0.64f, h * 0.47f))
    drawCircle(Color(0xFFF59E0B), radius = s * 0.044f, center = Offset(w * 0.52f, h * 0.66f))

    // Clean cutout thumb hole
    drawCircle(cutout, radius = s * 0.062f, center = Offset(w * 0.35f, h * 0.61f))
}

private fun DrawScope.drawImageQualityEmblem(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    cutout: Color
) {
    // Solid framed photo canvas
    drawRoundRect(
        color = ink,
        topLeft = Offset(w * 0.19f, h * 0.24f),
        size = Size(w * 0.62f, h * 0.52f),
        cornerRadius = CornerRadius(s * 0.12f, s * 0.12f)
    )
    // Bright accent sun disc
    drawCircle(
        color = accent,
        radius = s * 0.072f,
        center = Offset(w * 0.64f, h * 0.40f)
    )
    // Bold foreground mountain peaks cut cleanly from the frame
    val peaks = Path().apply {
        moveTo(w * 0.25f, h * 0.70f)
        lineTo(w * 0.42f, h * 0.46f)
        lineTo(w * 0.54f, h * 0.60f)
        lineTo(w * 0.63f, h * 0.51f)
        lineTo(w * 0.75f, h * 0.70f)
        close()
    }
    drawPath(peaks, color = cutout)
}

private fun DrawScope.drawLayoutEmblem(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    cutout: Color
) {
    val gap = s * 0.055f
    val left = w * 0.21f
    val top = h * 0.22f
    val halfW = (w * 0.58f - gap) / 2f
    val r = CornerRadius(s * 0.08f, s * 0.08f)

    // Top wide hero card in accent
    drawRoundRect(
        color = accent,
        topLeft = Offset(left, top),
        size = Size(w * 0.58f, h * 0.24f),
        cornerRadius = r
    )
    // Two weighted bottom grid cards in ink
    val bottomTop = top + h * 0.24f + gap
    val bottomH = h * 0.27f
    drawRoundRect(
        color = ink,
        topLeft = Offset(left, bottomTop),
        size = Size(halfW, bottomH),
        cornerRadius = r
    )
    drawRoundRect(
        color = ink.copy(alpha = 0.62f),
        topLeft = Offset(left + halfW + gap, bottomTop),
        size = Size(halfW, bottomH),
        cornerRadius = r
    )
    // Subtle caption notch inside the accent hero card
    drawRoundRect(
        color = cutout.copy(alpha = 0.85f),
        topLeft = Offset(left + s * 0.06f, top + h * 0.14f),
        size = Size(w * 0.24f, h * 0.045f),
        cornerRadius = CornerRadius(s * 0.025f, s * 0.025f)
    )
}

private fun DrawScope.drawPlaybackEmblem(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    onAccent: Color,
    midStroke: Stroke
) {
    // Solid cinema player container
    drawRoundRect(
        color = ink,
        topLeft = Offset(w * 0.18f, h * 0.23f),
        size = Size(w * 0.64f, h * 0.44f),
        cornerRadius = CornerRadius(s * 0.13f, s * 0.13f)
    )
    // Vivid accent circular play badge + filled triangle
    drawCircle(
        color = accent,
        radius = s * 0.145f,
        center = Offset(w * 0.50f, h * 0.45f)
    )
    val play = Path().apply {
        moveTo(w * 0.46f, h * 0.38f)
        lineTo(w * 0.58f, h * 0.45f)
        lineTo(w * 0.46f, h * 0.52f)
        close()
    }
    drawPath(play, color = onAccent)

    // Weighted timeline scrub bar beneath
    drawLine(
        color = ink.copy(alpha = 0.32f),
        start = Offset(w * 0.22f, h * 0.77f),
        end = Offset(w * 0.78f, h * 0.77f),
        strokeWidth = midStroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = accent,
        start = Offset(w * 0.22f, h * 0.77f),
        end = Offset(w * 0.54f, h * 0.77f),
        strokeWidth = midStroke.width,
        cap = StrokeCap.Round
    )
    drawCircle(
        color = ink,
        radius = s * 0.046f,
        center = Offset(w * 0.54f, h * 0.77f)
    )
}

private fun DrawScope.drawDownloadsEmblem(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    heavyStroke: Stroke
) {
    // Heavy downward arrow stem + solid arrowhead in accent
    drawLine(
        color = accent,
        start = Offset(w * 0.50f, h * 0.22f),
        end = Offset(w * 0.50f, h * 0.50f),
        strokeWidth = heavyStroke.width * 1.15f,
        cap = StrokeCap.Round
    )
    val head = Path().apply {
        moveTo(w * 0.34f, h * 0.45f)
        lineTo(w * 0.66f, h * 0.45f)
        lineTo(w * 0.50f, h * 0.63f)
        close()
    }
    drawPath(head, color = accent)

    // Weighted solid tray base in ink
    val tray = Path().apply {
        moveTo(w * 0.23f, h * 0.60f)
        lineTo(w * 0.23f, h * 0.69f)
        quadraticTo(w * 0.23f, h * 0.77f, w * 0.33f, h * 0.77f)
        lineTo(w * 0.67f, h * 0.77f)
        quadraticTo(w * 0.77f, h * 0.77f, w * 0.77f, h * 0.69f)
        lineTo(w * 0.77f, h * 0.60f)
    }
    drawPath(tray, color = ink, style = heavyStroke)
}

private fun DrawScope.drawNotificationsEmblem(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    cutout: Color
) {
    // Solid weighted bell silhouette
    val bell = Path().apply {
        moveTo(w * 0.30f, h * 0.60f)
        lineTo(w * 0.30f, h * 0.43f)
        cubicTo(w * 0.30f, h * 0.23f, w * 0.70f, h * 0.23f, w * 0.70f, h * 0.43f)
        lineTo(w * 0.70f, h * 0.60f)
        lineTo(w * 0.77f, h * 0.69f)
        lineTo(w * 0.23f, h * 0.69f)
        close()
    }
    drawPath(bell, color = ink)

    // Accent clapper
    drawCircle(accent, radius = s * 0.062f, center = Offset(w * 0.50f, h * 0.75f))

    // Bold top-right notification badge with cutout ring
    drawCircle(cutout, radius = s * 0.105f, center = Offset(w * 0.68f, h * 0.31f))
    drawCircle(accent, radius = s * 0.072f, center = Offset(w * 0.68f, h * 0.31f))
}

private fun DrawScope.drawHistoryEmblem(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    heavyStroke: Stroke,
    midStroke: Stroke
) {
    // Heavy circular track
    drawArc(
        color = ink,
        startAngle = 220f,
        sweepAngle = 290f,
        useCenter = false,
        topLeft = Offset(w * 0.24f, h * 0.24f),
        size = Size(w * 0.52f, h * 0.52f),
        style = heavyStroke
    )
    // Solid triangular rewind head
    val arrow = Path().apply {
        moveTo(w * 0.19f, h * 0.30f)
        lineTo(w * 0.36f, h * 0.25f)
        lineTo(w * 0.27f, h * 0.43f)
        close()
    }
    drawPath(arrow, color = ink)

    // Bold accent clock hands + solid center hub
    drawLine(accent, Offset(w * 0.50f, h * 0.36f), Offset(w * 0.50f, h * 0.51f), strokeWidth = midStroke.width * 1.15f, cap = StrokeCap.Round)
    drawLine(accent, Offset(w * 0.50f, h * 0.51f), Offset(w * 0.62f, h * 0.57f), strokeWidth = midStroke.width * 1.15f, cap = StrokeCap.Round)
    drawCircle(ink, radius = s * 0.044f, center = Offset(w * 0.50f, h * 0.51f))
}

private fun DrawScope.drawBackupEmblem(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    cutout: Color
) {
    // Solid archive chest body
    drawRoundRect(
        color = ink,
        topLeft = Offset(w * 0.23f, h * 0.39f),
        size = Size(w * 0.54f, h * 0.38f),
        cornerRadius = CornerRadius(s * 0.10f, s * 0.10f)
    )
    // Crisp seam separating lid
    drawLine(
        color = cutout,
        start = Offset(w * 0.20f, h * 0.39f),
        end = Offset(w * 0.80f, h * 0.39f),
        strokeWidth = (s * 0.045f).coerceIn(2f, 4.5f)
    )
    // Heavy overhang lid
    drawRoundRect(
        color = ink,
        topLeft = Offset(w * 0.18f, h * 0.23f),
        size = Size(w * 0.64f, h * 0.15f),
        cornerRadius = CornerRadius(s * 0.07f, s * 0.07f)
    )
    // Bold accent clasp handle
    drawRoundRect(
        color = accent,
        topLeft = Offset(w * 0.39f, h * 0.52f),
        size = Size(w * 0.22f, h * 0.085f),
        cornerRadius = CornerRadius(s * 0.045f, s * 0.045f)
    )
}

private fun DrawScope.drawLanguageEmblem(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    cutout: Color,
    midStroke: Stroke
) {
    // Solid filled globe silhouette
    drawCircle(
        color = ink,
        radius = s * 0.275f,
        center = Offset(w * 0.50f, h * 0.50f)
    )
    // Crisp cutout meridian + equator lines
    drawOval(
        color = cutout,
        topLeft = Offset(w * 0.37f, h * 0.23f),
        size = Size(w * 0.26f, h * 0.54f),
        style = midStroke
    )
    drawLine(
        color = cutout,
        start = Offset(w * 0.23f, h * 0.50f),
        end = Offset(w * 0.77f, h * 0.50f),
        strokeWidth = midStroke.width,
        cap = StrokeCap.Round
    )
    // Accent location badge dot
    drawCircle(cutout, radius = s * 0.095f, center = Offset(w * 0.69f, h * 0.32f))
    drawCircle(accent, radius = s * 0.064f, center = Offset(w * 0.69f, h * 0.32f))
}

private fun DrawScope.drawPlaylistEmblem(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    cutout: Color,
    midStroke: Stroke
) {
    // Elevated back card peeking out
    drawRoundRect(
        color = ink.copy(alpha = 0.42f),
        topLeft = Offset(w * 0.29f, h * 0.20f),
        size = Size(w * 0.48f, h * 0.46f),
        cornerRadius = CornerRadius(s * 0.11f, s * 0.11f)
    )
    // Solid front card
    drawRoundRect(
        color = ink,
        topLeft = Offset(w * 0.21f, h * 0.29f),
        size = Size(w * 0.53f, h * 0.49f),
        cornerRadius = CornerRadius(s * 0.12f, s * 0.12f)
    )
    // Weighted track bars inside
    drawLine(accent, Offset(w * 0.32f, h * 0.46f), Offset(w * 0.62f, h * 0.46f), strokeWidth = midStroke.width, cap = StrokeCap.Round)
    drawLine(cutout, Offset(w * 0.32f, h * 0.58f), Offset(w * 0.54f, h * 0.58f), strokeWidth = midStroke.width, cap = StrokeCap.Round)
    drawCircle(accent, radius = s * 0.042f, center = Offset(w * 0.62f, h * 0.58f))
}
