package org.cleanpipe.search.ui.components

import org.cleanpipe.search.resources.Res
import org.cleanpipe.search.resources.sp_filter_all
import org.cleanpipe.search.resources.sp_filter_channels
import org.cleanpipe.search.resources.sp_filter_music_albums
import org.cleanpipe.search.resources.sp_filter_music_artists
import org.cleanpipe.search.resources.sp_filter_music_playlists
import org.cleanpipe.search.resources.sp_filter_music_songs
import org.cleanpipe.search.resources.sp_filter_music_videos
import org.cleanpipe.search.resources.sp_filter_playlists
import org.cleanpipe.search.resources.sp_filter_videos

import org.jetbrains.compose.resources.StringResource
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.search.data.ContentFilters
import org.cleanpipe.search.ui.theme.LocalSearchColors
import org.cleanpipe.ui.components.MotionSpecs
import org.cleanpipe.ui.components.pressScale

/** A soft light band that sweeps across a placeholder while content loads. */
internal fun Modifier.shimmer(): Modifier = composed {
    val colors = LocalSearchColors.current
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
internal fun Skeleton(modifier: Modifier, shape: Shape = RoundedCornerShape(6.dp)) {
    Box(modifier.clip(shape).shimmer())
}

/**
 * A 34dp pill inside a 44dp touch target, as in the design: the result-type chips, the filter
 * options and the Subscribe button all use it.
 */
@Composable
internal fun Pill(
    onClick: () -> Unit,
    background: Color,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    description: String? = null,
    role: Role = Role.Button,
    horizontalPadding: Dp = 14.dp,
    borderColor: Color? = null,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val animatedBg by animateColorAsState(background, MotionSpecs.stateFade(160), label = "pillBg")
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 44.dp)
            .pressScale(interactionSource, pressedScale = 0.94f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = role,
                onClick = onClick
            )
            .semantics {
                if (selected != null) this.selected = selected
                if (description != null) contentDescription = description
            }
            .padding(horizontal = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .height(34.dp)
                .clip(CircleShape)
                .background(animatedBg)
                .then(if (borderColor != null) Modifier.border(1.dp, borderColor, CircleShape) else Modifier)
                .padding(horizontal = horizontalPadding),
            content = content
        )
    }
}

/** A text chip that is either selected (light on dark) or not. */
@Composable
internal fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSearchColors.current
    val textColor by animateColorAsState(
        if (selected) colors.onChipSelected else colors.chipText,
        MotionSpecs.stateFade(160),
        label = "chipText"
    )
    Pill(
        onClick = onClick,
        background = if (selected) colors.chipSelected else colors.chip,
        selected = selected,
        role = Role.RadioButton,
        borderColor = if (selected) null else colors.divider,
        modifier = modifier
    ) {
        Text(
            label,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** A round 48dp icon button with a quiet press feedback. */
@Composable
internal fun IconAction(
    icon: ImageVector,
    description: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    iconSize: Dp = 22.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .pressScale(interactionSource, pressedScale = 0.88f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClickLabel = description,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** The label of a content filter, as the extractor names it ("videos", "music_songs", …). */
internal fun filterLabel(filter: String?): StringResource? = when (filter) {
    null -> Res.string.sp_filter_all
    "videos" -> Res.string.sp_filter_videos
    "channels" -> Res.string.sp_filter_channels
    "playlists" -> Res.string.sp_filter_playlists
    "${ContentFilters.MUSIC_PREFIX}songs" -> Res.string.sp_filter_music_songs
    "${ContentFilters.MUSIC_PREFIX}videos" -> Res.string.sp_filter_music_videos
    "${ContentFilters.MUSIC_PREFIX}albums" -> Res.string.sp_filter_music_albums
    "${ContentFilters.MUSIC_PREFIX}playlists" -> Res.string.sp_filter_music_playlists
    "${ContentFilters.MUSIC_PREFIX}artists" -> Res.string.sp_filter_music_artists
    else -> null
}

/** [filterLabel] with a readable fallback for filters this screen doesn't know yet. */
@Composable
internal fun filterText(filter: String?): String {
    val res = filterLabel(filter)
    return if (res != null) {
        stringResource(res)
    } else {
        filter.orEmpty().removePrefix(ContentFilters.MUSIC_PREFIX).replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}
