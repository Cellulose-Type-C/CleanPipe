package org.cleanpipe.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlin.math.abs
import org.cleanpipe.ui.theme.LocalUiColors

/** A soft light band that sweeps across a placeholder while content loads. */
fun Modifier.shimmer(): Modifier = composed {
    val colors = LocalUiColors.current
    val highlight = if (colors.isDark) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.6f)
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerProgress"
    )
    background(colors.skeleton).drawWithCache {
        val band = size.width * 0.6f
        onDrawBehind {
            val start = -band + (size.width + 2 * band) * progress
            drawRect(
                Brush.linearGradient(
                    colors = listOf(Color.Transparent, highlight, Color.Transparent),
                    start = Offset(start, 0f),
                    end = Offset(start + band, 0f)
                )
            )
        }
    }
}

/** A placeholder block with the shimmer. */
@Composable
fun Skeleton(modifier: Modifier, shape: Shape = RoundedCornerShape(6.dp)) {
    Box(modifier.clip(shape).shimmer())
}

/** A round icon button (48dp by default) with tactile GPU press feedback. */
@Composable
fun IconAction(
    icon: ImageVector,
    description: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    iconSize: Dp = 24.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .pressScale(interactionSource, pressedScale = 0.90f)
            .size(size)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClickLabel = description,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = tint.copy(alpha = tint.alpha * 0.84f),
            modifier = Modifier.size(iconSize)
        )
    }
}

/** A text-only action in the link color ("View all", "Retry"), in a 44dp touch target. */
@Composable
fun TextAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, fontSize: Int = 14) {
    val colors = LocalUiColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .pressScale(interactionSource, pressedScale = 0.95f)
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp)
    ) {
        Text(label, color = colors.link, fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * A 38dp pill inside a 44dp touch target: "Play all" in the accent, "Shuffle" in the chip color.
 */
@Composable
fun ActionPill(
    label: String,
    icon: ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = if (primary) 16.dp else 18.dp
) {
    val colors = LocalUiColors.current
    val content = if (primary) colors.onAccent else colors.chipText
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 44.dp)
            .padding(horizontal = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .pressScale(interactionSource, pressedScale = 0.95f)
                .height(38.dp)
                .clip(CircleShape)
                .background(if (primary) colors.accent else colors.chip)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick
                )
                .padding(start = 14.dp, end = 18.dp)
        ) {
            Icon(icon, contentDescription = null, tint = content.copy(alpha = 0.88f), modifier = Modifier.size(iconSize))
            Text(
                label,
                color = content,
                fontSize = 14.sp,
                fontWeight = if (primary) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

/** A round avatar showing the name's initials on a stable color until (or instead of) the image. */
@Composable
fun Avatar(url: String?, name: String, size: Dp, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size).clip(CircleShape).background(avatarColor(name))
    ) {
        Text(
            initialsOf(name),
            color = Color.White.copy(alpha = 0.92f),
            fontSize = (size.value * 0.36f).sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        }
    }
}

private fun initialsOf(name: String): String = name.removePrefix("@")
    .split(' ', '-', '_')
    .filter { it.isNotEmpty() }
    .take(2)
    .joinToString("") { it.first().uppercase() }
    .ifEmpty { "?" }

private val AVATAR_COLORS = listOf(
    Color(0xFF3E6B5A), Color(0xFF7A5A8C), Color(0xFF4F6A3A), Color(0xFF8C5A3E),
    Color(0xFF3E5E8C), Color(0xFF6B6B3A), Color(0xFF5A4A7A), Color(0xFF7A4A55)
)

private fun avatarColor(name: String) = AVATAR_COLORS[abs(name.hashCode() % AVATAR_COLORS.size)]
