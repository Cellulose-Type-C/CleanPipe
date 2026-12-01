package org.cleanpipe.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import org.cleanpipe.ui.theme.LocalUiColors

/** Expressive minimalist doodle topics shown in CleanPipe infoboxes, menus, and settings popups. */
enum class InfoboxDoodle {
    SIGN_IN,
    CAUTION,
    OFFLINE,
    DIAGNOSTICS,
    INFO,
    APPEARANCE,
    PLAYBACK,
    DOWNLOADS,
    NOTIFICATIONS,
    HISTORY,
    BACKUP,
    LANGUAGE,
    PLAYLIST
}

/**
 * Hand-drawn style vector doodle rendered natively in Compose [Canvas] using the active
 * [LocalUiColors] palette so it adapts across Light, Dark, and Black themes.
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
        val stroke = Stroke(
            width = (s * 0.036f).coerceIn(2f, 5f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        val thinStroke = Stroke(
            width = (s * 0.024f).coerceIn(1.5f, 3.5f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        // Soft organic backdrop blob
        drawCircle(
            color = colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.11f),
            radius = s * 0.42f,
            center = Offset(w * 0.49f, h * 0.52f)
        )
        rotate(degrees = -12f, pivot = Offset(w * 0.54f, h * 0.48f)) {
            drawRoundRect(
                color = colors.chip.copy(alpha = if (colors.isDark) 0.55f else 0.85f),
                topLeft = Offset(w * 0.18f, h * 0.18f),
                size = Size(w * 0.68f, h * 0.60f),
                cornerRadius = CornerRadius(s * 0.20f, s * 0.20f)
            )
        }

        when (kind) {
            InfoboxDoodle.SIGN_IN -> drawSignInDoodle(w, h, s, colors.textPrimary, colors.accent, stroke, thinStroke)
            InfoboxDoodle.CAUTION -> drawCautionDoodle(w, h, s, colors.textPrimary, colors.accent, stroke, thinStroke)
            InfoboxDoodle.OFFLINE -> drawOfflineDoodle(w, h, s, colors.textPrimary, colors.accent, stroke, thinStroke)
            InfoboxDoodle.DIAGNOSTICS -> drawDiagnosticsDoodle(w, h, s, colors.textPrimary, colors.accent, stroke, thinStroke)
            InfoboxDoodle.INFO -> drawInfoDoodle(w, h, s, colors.textPrimary, colors.accent, stroke, thinStroke)
            InfoboxDoodle.APPEARANCE -> drawAppearanceDoodle(w, h, s, colors.textPrimary, colors.accent, stroke, thinStroke)
            InfoboxDoodle.PLAYBACK -> drawPlaybackDoodle(w, h, s, colors.textPrimary, colors.accent, stroke, thinStroke)
            InfoboxDoodle.DOWNLOADS -> drawDownloadsDoodle(w, h, s, colors.textPrimary, colors.accent, stroke, thinStroke)
            InfoboxDoodle.NOTIFICATIONS -> drawNotificationsDoodle(w, h, s, colors.textPrimary, colors.accent, stroke, thinStroke)
            InfoboxDoodle.HISTORY -> drawHistoryDoodle(w, h, s, colors.textPrimary, colors.accent, stroke, thinStroke)
            InfoboxDoodle.BACKUP -> drawBackupDoodle(w, h, s, colors.textPrimary, colors.accent, stroke, thinStroke)
            InfoboxDoodle.LANGUAGE -> drawLanguageDoodle(w, h, s, colors.textPrimary, colors.accent, stroke, thinStroke)
            InfoboxDoodle.PLAYLIST -> drawPlaylistDoodle(w, h, s, colors.textPrimary, colors.accent, stroke, thinStroke)
        }
    }
}

private fun DrawScope.drawSignInDoodle(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    stroke: Stroke,
    thin: Stroke
) {
    drawRoundRect(
        color = ink,
        topLeft = Offset(w * 0.16f, h * 0.26f),
        size = Size(w * 0.66f, h * 0.48f),
        cornerRadius = CornerRadius(s * 0.13f, s * 0.13f),
        style = stroke
    )
    drawCircle(
        color = accent,
        radius = s * 0.085f,
        center = Offset(w * 0.34f, h * 0.44f),
        style = stroke
    )
    val shoulders = Path().apply {
        moveTo(w * 0.24f, h * 0.64f)
        quadraticTo(w * 0.34f, h * 0.54f, w * 0.44f, h * 0.64f)
    }
    drawPath(shoulders, color = ink, style = stroke)

    drawLine(ink, Offset(w * 0.52f, h * 0.42f), Offset(w * 0.72f, h * 0.42f), strokeWidth = stroke.width, cap = StrokeCap.Round)
    drawLine(accent, Offset(w * 0.52f, h * 0.53f), Offset(w * 0.66f, h * 0.53f), strokeWidth = stroke.width, cap = StrokeCap.Round)
    drawCircle(accent, radius = s * 0.025f, center = Offset(w * 0.72f, h * 0.53f))

    drawSparkle(Offset(w * 0.82f, h * 0.22f), s * 0.06f, accent, thin)
    drawSparkle(Offset(w * 0.16f, h * 0.19f), s * 0.04f, ink.copy(alpha = 0.7f), thin)
}

private fun DrawScope.drawCautionDoodle(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    stroke: Stroke,
    thin: Stroke
) {
    val shield = Path().apply {
        moveTo(w * 0.50f, h * 0.18f)
        lineTo(w * 0.77f, h * 0.29f)
        quadraticTo(w * 0.77f, h * 0.62f, w * 0.50f, h * 0.80f)
        quadraticTo(w * 0.23f, h * 0.62f, w * 0.23f, h * 0.29f)
        close()
    }
    drawPath(shield, color = accent.copy(alpha = 0.14f))
    drawPath(shield, color = ink, style = stroke)

    drawLine(
        color = accent,
        start = Offset(w * 0.50f, h * 0.36f),
        end = Offset(w * 0.50f, h * 0.54f),
        strokeWidth = stroke.width * 1.15f,
        cap = StrokeCap.Round
    )
    drawCircle(
        color = accent,
        radius = s * 0.028f,
        center = Offset(w * 0.50f, h * 0.64f)
    )

    drawSparkle(Offset(w * 0.82f, h * 0.21f), s * 0.055f, accent, thin)
    drawLine(ink.copy(alpha = 0.7f), Offset(w * 0.15f, h * 0.23f), Offset(w * 0.20f, h * 0.26f), strokeWidth = thin.width, cap = StrokeCap.Round)
    drawLine(ink.copy(alpha = 0.7f), Offset(w * 0.14f, h * 0.34f), Offset(w * 0.19f, h * 0.35f), strokeWidth = thin.width, cap = StrokeCap.Round)
}

private fun DrawScope.drawOfflineDoodle(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    stroke: Stroke,
    thin: Stroke
) {
    val cloud = Path().apply {
        moveTo(w * 0.28f, h * 0.66f)
        cubicTo(w * 0.16f, h * 0.66f, w * 0.16f, h * 0.45f, w * 0.29f, h * 0.44f)
        cubicTo(w * 0.32f, h * 0.27f, w * 0.56f, h * 0.24f, w * 0.63f, h * 0.39f)
        cubicTo(w * 0.79f, h * 0.38f, w * 0.84f, h * 0.65f, w * 0.68f, h * 0.66f)
        close()
    }
    drawPath(cloud, color = ink, style = stroke)

    val squiggle = Path().apply {
        moveTo(w * 0.42f, h * 0.74f)
        lineTo(w * 0.49f, h * 0.79f)
        lineTo(w * 0.55f, h * 0.72f)
        lineTo(w * 0.62f, h * 0.77f)
    }
    drawPath(squiggle, color = accent, style = stroke)
    drawSparkle(Offset(w * 0.79f, h * 0.28f), s * 0.05f, accent, thin)
    drawCircle(ink.copy(alpha = 0.65f), radius = s * 0.02f, center = Offset(w * 0.20f, h * 0.29f))
}

private fun DrawScope.drawDiagnosticsDoodle(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    stroke: Stroke,
    thin: Stroke
) {
    drawRoundRect(
        color = ink,
        topLeft = Offset(w * 0.24f, h * 0.20f),
        size = Size(w * 0.52f, h * 0.60f),
        cornerRadius = CornerRadius(s * 0.11f, s * 0.11f),
        style = stroke
    )
    drawRoundRect(
        color = accent,
        topLeft = Offset(w * 0.37f, h * 0.15f),
        size = Size(w * 0.26f, h * 0.09f),
        cornerRadius = CornerRadius(s * 0.045f, s * 0.045f)
    )
    drawLine(accent, Offset(w * 0.34f, h * 0.38f), Offset(w * 0.66f, h * 0.38f), strokeWidth = stroke.width, cap = StrokeCap.Round)
    drawLine(ink, Offset(w * 0.34f, h * 0.50f), Offset(w * 0.60f, h * 0.50f), strokeWidth = stroke.width, cap = StrokeCap.Round)
    drawLine(ink, Offset(w * 0.34f, h * 0.62f), Offset(w * 0.54f, h * 0.62f), strokeWidth = stroke.width, cap = StrokeCap.Round)
    drawSparkle(Offset(w * 0.83f, h * 0.27f), s * 0.05f, accent, thin)
}

private fun DrawScope.drawInfoDoodle(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    stroke: Stroke,
    thin: Stroke
) {
    val bubble = Path().apply {
        moveTo(w * 0.30f, h * 0.26f)
        lineTo(w * 0.70f, h * 0.26f)
        quadraticTo(w * 0.80f, h * 0.26f, w * 0.80f, h * 0.38f)
        lineTo(w * 0.80f, h * 0.56f)
        quadraticTo(w * 0.80f, h * 0.68f, w * 0.68f, h * 0.68f)
        lineTo(w * 0.44f, h * 0.68f)
        lineTo(w * 0.30f, h * 0.78f)
        lineTo(w * 0.32f, h * 0.68f)
        quadraticTo(w * 0.20f, h * 0.68f, w * 0.20f, h * 0.56f)
        lineTo(w * 0.20f, h * 0.38f)
        quadraticTo(w * 0.20f, h * 0.26f, w * 0.30f, h * 0.26f)
        close()
    }
    drawPath(bubble, color = ink, style = stroke)
    drawCircle(accent, radius = s * 0.028f, center = Offset(w * 0.50f, h * 0.39f))
    drawLine(accent, Offset(w * 0.50f, h * 0.47f), Offset(w * 0.50f, h * 0.57f), strokeWidth = stroke.width * 1.1f, cap = StrokeCap.Round)
    drawSparkle(Offset(w * 0.83f, h * 0.20f), s * 0.05f, accent, thin)
}

private fun DrawScope.drawAppearanceDoodle(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    stroke: Stroke,
    thin: Stroke
) {
    // Organic painter palette
    val palette = Path().apply {
        moveTo(w * 0.50f, h * 0.22f)
        cubicTo(w * 0.75f, h * 0.22f, w * 0.80f, h * 0.44f, w * 0.70f, h * 0.56f)
        cubicTo(w * 0.63f, h * 0.64f, w * 0.68f, h * 0.76f, w * 0.54f, h * 0.78f)
        cubicTo(w * 0.30f, h * 0.80f, w * 0.18f, h * 0.62f, w * 0.22f, h * 0.42f)
        cubicTo(w * 0.25f, h * 0.28f, w * 0.36f, h * 0.22f, w * 0.50f, h * 0.22f)
        close()
    }
    drawPath(palette, color = ink, style = stroke)
    drawCircle(accent, radius = s * 0.048f, center = Offset(w * 0.37f, h * 0.40f))
    drawCircle(ink.copy(alpha = 0.75f), radius = s * 0.036f, center = Offset(w * 0.53f, h * 0.35f))
    drawCircle(accent.copy(alpha = 0.65f), radius = s * 0.036f, center = Offset(w * 0.61f, h * 0.49f))
    drawCircle(ink, radius = s * 0.045f, center = Offset(w * 0.36f, h * 0.61f), style = thin)
    drawSparkle(Offset(w * 0.82f, h * 0.22f), s * 0.055f, accent, thin)
}

private fun DrawScope.drawPlaybackDoodle(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    stroke: Stroke,
    thin: Stroke
) {
    drawRoundRect(
        color = ink,
        topLeft = Offset(w * 0.17f, h * 0.25f),
        size = Size(w * 0.66f, h * 0.50f),
        cornerRadius = CornerRadius(s * 0.14f, s * 0.14f),
        style = stroke
    )
    val play = Path().apply {
        moveTo(w * 0.43f, h * 0.38f)
        lineTo(w * 0.62f, h * 0.50f)
        lineTo(w * 0.43f, h * 0.62f)
        close()
    }
    drawPath(play, color = accent.copy(alpha = 0.22f))
    drawPath(play, color = accent, style = stroke)
    drawSparkle(Offset(w * 0.84f, h * 0.22f), s * 0.05f, accent, thin)
    drawLine(ink.copy(alpha = 0.7f), Offset(w * 0.29f, h * 0.82f), Offset(w * 0.71f, h * 0.82f), strokeWidth = thin.width, cap = StrokeCap.Round)
    drawCircle(accent, radius = s * 0.032f, center = Offset(w * 0.46f, h * 0.82f))
}

private fun DrawScope.drawDownloadsDoodle(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    stroke: Stroke,
    thin: Stroke
) {
    // Arrow down
    drawLine(accent, Offset(w * 0.50f, h * 0.22f), Offset(w * 0.50f, h * 0.57f), strokeWidth = stroke.width * 1.15f, cap = StrokeCap.Round)
    val head = Path().apply {
        moveTo(w * 0.36f, h * 0.45f)
        lineTo(w * 0.50f, h * 0.59f)
        lineTo(w * 0.64f, h * 0.45f)
    }
    drawPath(head, color = accent, style = stroke)

    // Rounded tray
    val tray = Path().apply {
        moveTo(w * 0.22f, h * 0.58f)
        lineTo(w * 0.22f, h * 0.70f)
        quadraticTo(w * 0.22f, h * 0.78f, w * 0.32f, h * 0.78f)
        lineTo(w * 0.68f, h * 0.78f)
        quadraticTo(w * 0.78f, h * 0.78f, w * 0.78f, h * 0.70f)
        lineTo(w * 0.78f, h * 0.58f)
    }
    drawPath(tray, color = ink, style = stroke)
    drawSparkle(Offset(w * 0.78f, h * 0.26f), s * 0.05f, accent, thin)
}

private fun DrawScope.drawNotificationsDoodle(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    stroke: Stroke,
    thin: Stroke
) {
    val bell = Path().apply {
        moveTo(w * 0.32f, h * 0.62f)
        lineTo(w * 0.32f, h * 0.44f)
        cubicTo(w * 0.32f, h * 0.25f, w * 0.68f, h * 0.25f, w * 0.68f, h * 0.44f)
        lineTo(w * 0.68f, h * 0.62f)
        lineTo(w * 0.75f, h * 0.69f)
        lineTo(w * 0.25f, h * 0.69f)
        close()
    }
    drawPath(bell, color = accent.copy(alpha = 0.14f))
    drawPath(bell, color = ink, style = stroke)
    drawCircle(accent, radius = s * 0.042f, center = Offset(w * 0.50f, h * 0.77f))
    // Ringing waves
    drawLine(accent, Offset(w * 0.77f, h * 0.34f), Offset(w * 0.83f, h * 0.30f), strokeWidth = thin.width, cap = StrokeCap.Round)
    drawLine(accent, Offset(w * 0.78f, h * 0.44f), Offset(w * 0.85f, h * 0.44f), strokeWidth = thin.width, cap = StrokeCap.Round)
    drawSparkle(Offset(w * 0.20f, h * 0.25f), s * 0.045f, accent, thin)
}

private fun DrawScope.drawHistoryDoodle(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    stroke: Stroke,
    thin: Stroke
) {
    drawArc(
        color = ink,
        startAngle = 215f,
        sweepAngle = 290f,
        useCenter = false,
        topLeft = Offset(w * 0.23f, h * 0.23f),
        size = Size(w * 0.54f, h * 0.54f),
        style = stroke
    )
    // Rewind arrow tip
    val arrow = Path().apply {
        moveTo(w * 0.21f, h * 0.29f)
        lineTo(w * 0.24f, h * 0.42f)
        lineTo(w * 0.36f, h * 0.38f)
    }
    drawPath(arrow, color = ink, style = stroke)
    // Clock hands in accent
    drawLine(accent, Offset(w * 0.50f, h * 0.38f), Offset(w * 0.50f, h * 0.51f), strokeWidth = stroke.width, cap = StrokeCap.Round)
    drawLine(accent, Offset(w * 0.50f, h * 0.51f), Offset(w * 0.60f, h * 0.57f), strokeWidth = stroke.width, cap = StrokeCap.Round)
    drawSparkle(Offset(w * 0.83f, h * 0.22f), s * 0.05f, accent, thin)
}

private fun DrawScope.drawBackupDoodle(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    stroke: Stroke,
    thin: Stroke
) {
    // Archive box
    drawRoundRect(
        color = ink,
        topLeft = Offset(w * 0.22f, h * 0.36f),
        size = Size(w * 0.56f, h * 0.42f),
        cornerRadius = CornerRadius(s * 0.10f, s * 0.10f),
        style = stroke
    )
    drawRoundRect(
        color = ink,
        topLeft = Offset(w * 0.18f, h * 0.25f),
        size = Size(w * 0.64f, h * 0.13f),
        cornerRadius = CornerRadius(s * 0.06f, s * 0.06f),
        style = stroke
    )
    drawLine(accent, Offset(w * 0.42f, h * 0.54f), Offset(w * 0.58f, h * 0.54f), strokeWidth = stroke.width * 1.15f, cap = StrokeCap.Round)
    drawSparkle(Offset(w * 0.83f, h * 0.20f), s * 0.05f, accent, thin)
}

private fun DrawScope.drawLanguageDoodle(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    stroke: Stroke,
    thin: Stroke
) {
    drawCircle(ink, radius = s * 0.27f, center = Offset(w * 0.50f, h * 0.50f), style = stroke)
    drawOval(
        color = accent,
        topLeft = Offset(w * 0.37f, h * 0.23f),
        size = Size(w * 0.26f, h * 0.54f),
        style = thin
    )
    drawLine(ink, Offset(w * 0.24f, h * 0.50f), Offset(w * 0.76f, h * 0.50f), strokeWidth = thin.width, cap = StrokeCap.Round)
    drawSparkle(Offset(w * 0.82f, h * 0.23f), s * 0.05f, accent, thin)
}

private fun DrawScope.drawPlaylistDoodle(
    w: Float,
    h: Float,
    s: Float,
    ink: Color,
    accent: Color,
    stroke: Stroke,
    thin: Stroke
) {
    drawRoundRect(
        color = ink.copy(alpha = 0.5f),
        topLeft = Offset(w * 0.26f, h * 0.20f),
        size = Size(w * 0.52f, h * 0.50f),
        cornerRadius = CornerRadius(s * 0.11f, s * 0.11f),
        style = thin
    )
    drawRoundRect(
        color = ink,
        topLeft = Offset(w * 0.20f, h * 0.28f),
        size = Size(w * 0.54f, h * 0.50f),
        cornerRadius = CornerRadius(s * 0.12f, s * 0.12f),
        style = stroke
    )
    drawLine(accent, Offset(w * 0.32f, h * 0.45f), Offset(w * 0.62f, h * 0.45f), strokeWidth = stroke.width, cap = StrokeCap.Round)
    drawLine(ink, Offset(w * 0.32f, h * 0.57f), Offset(w * 0.54f, h * 0.57f), strokeWidth = stroke.width, cap = StrokeCap.Round)
    drawSparkle(Offset(w * 0.84f, h * 0.24f), s * 0.05f, accent, thin)
}

private fun DrawScope.drawSparkle(center: Offset, radius: Float, color: Color, stroke: Stroke) {
    drawLine(
        color = color,
        start = Offset(center.x - radius, center.y),
        end = Offset(center.x + radius, center.y),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = color,
        start = Offset(center.x, center.y - radius),
        end = Offset(center.x, center.y + radius),
        strokeWidth = stroke.width,
        cap = StrokeCap.Round
    )
}
