package org.cleanpipe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.resources.Res
import org.cleanpipe.ui.resources.ui_dislike
import org.cleanpipe.ui.resources.ui_like
import org.cleanpipe.ui.resources.ui_subscribe
import org.cleanpipe.ui.resources.ui_subscribed
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.jetbrains.compose.resources.stringResource

@Composable
fun YouTubeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null
) {
    val colors = LocalUiColors.current
    val container = if (selected) colors.textPrimary else colors.chip
    val content = if (selected) colors.page else colors.chipText
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.heightIn(min = 44.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .height(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(container)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 12.dp)
        ) {
            leadingIcon?.let {
                Icon(it, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
            }
            Text(label, color = content, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
fun YouTubeActionPill(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false
) {
    val colors = LocalUiColors.current
    val container = if (active) colors.textPrimary else colors.chip
    val content = if (active) colors.page else colors.chipText
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .height(36.dp)
                .clip(CircleShape)
                .background(container)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp)
        ) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            Text(label, color = content, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
fun YouTubeSegmentedLikeDislikePill(
    isLiked: Boolean,
    isDisliked: Boolean,
    onLikeClick: () -> Unit,
    onDislikeClick: () -> Unit,
    modifier: Modifier = Modifier,
    likeCount: Long? = null
) {
    val colors = LocalUiColors.current
    val likeDescription = stringResource(Res.string.ui_like)
    val dislikeDescription = stringResource(Res.string.ui_dislike)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .height(36.dp)
                .clip(CircleShape)
                .background(colors.chip)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxHeight()
                    .clickable(onClickLabel = likeDescription, role = Role.Button, onClick = onLikeClick)
                    .padding(start = 16.dp, end = 12.dp)
            ) {
                Icon(
                    if (isLiked) UiIcons.ThumbUpFilled else UiIcons.ThumbUp,
                    contentDescription = likeDescription,
                    tint = if (isLiked) colors.accent else colors.chipText,
                    modifier = Modifier.size(18.dp)
                )
                if (likeCount != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        Formats.compactCount(likeCount),
                        color = colors.chipText,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }
            Box(
                Modifier
                    .width(1.dp)
                    .height(20.dp)
                    .background(colors.chipText.copy(alpha = 0.24f))
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxHeight()
                    .clickable(onClickLabel = dislikeDescription, role = Role.Button, onClick = onDislikeClick)
                    .padding(horizontal = 16.dp)
            ) {
                Icon(
                    if (isDisliked) UiIcons.ThumbDownFilled else UiIcons.ThumbDown,
                    contentDescription = dislikeDescription,
                    tint = if (isDisliked) colors.accent else colors.chipText,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun YouTubeSubscribeButton(
    subscribed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    notificationsEnabled: Boolean = false
) {
    val colors = LocalUiColors.current
    val container = if (subscribed) colors.chip else colors.textPrimary
    val content = if (subscribed) colors.chipText else colors.page
    val label = stringResource(if (subscribed) Res.string.ui_subscribed else Res.string.ui_subscribe)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.heightIn(min = 44.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .height(36.dp)
                .clip(CircleShape)
                .background(container)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp)
        ) {
            if (subscribed) {
                Icon(
                    if (notificationsEnabled) UiIcons.BellFilled else UiIcons.Bell,
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(label, color = content, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}
