package org.cleanpipe.videopage.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import org.cleanpipe.ui.components.CleanDropdownMenu
import org.cleanpipe.ui.components.InfoboxDoodle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_add_in_queue
import org.cleanpipe.videopage.resources.vp_add_to_play_mode_queue
import org.cleanpipe.videopage.resources.vp_copy_link
import org.cleanpipe.videopage.resources.vp_dislike
import org.cleanpipe.videopage.resources.vp_download
import org.cleanpipe.videopage.resources.vp_like
import org.cleanpipe.videopage.resources.vp_more
import org.cleanpipe.videopage.resources.vp_open_browser
import org.cleanpipe.videopage.resources.vp_open_popup
import org.cleanpipe.videopage.resources.vp_play_mode
import org.cleanpipe.videopage.resources.vp_save
import org.cleanpipe.videopage.resources.vp_share
import org.cleanpipe.videopage.VideoReaction
import org.cleanpipe.videopage.data.Formats
import org.cleanpipe.videopage.ui.components.Skeleton
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.cleanpipe.videopage.ui.theme.PageIcons

@Composable
internal fun ActionRail(
    model: InfoCardModel,
    actions: InfoCardActions,
    modifier: Modifier = Modifier
) {
    var moreOpen by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LaunchedEffect(model.title) { scroll.scrollTo(0) }

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scroll)
            .padding(horizontal = 16.dp)
    ) {
        LikeDislikePill(
            liked = model.reaction == VideoReaction.LIKE,
            disliked = model.reaction == VideoReaction.DISLIKE,
            likeLabel = if (model.likeCount >= 0) {
                Formats.compactCount(model.likeCount)
            } else {
                stringResource(Res.string.vp_like)
            },
            onLike = actions.onLike,
            onDislike = actions.onDislike
        )
        ActionPill(PageIcons.Share, stringResource(Res.string.vp_share), actions.onShare)
        ActionPill(PageIcons.Music, stringResource(Res.string.vp_play_mode), actions.onPlayMode)
        if (model.playModeActive) {
            ActionPill(PageIcons.PlaylistAdd, stringResource(Res.string.vp_add_in_queue), actions.onEnqueuePlayMode)
        }
        ActionPill(PageIcons.Download, stringResource(Res.string.vp_download), actions.onDownload)
        ActionPill(PageIcons.PlaylistAdd, stringResource(Res.string.vp_save), actions.onSave)
        Box {
            IconPill(PageIcons.More, stringResource(Res.string.vp_more)) { moreOpen = true }
            MoreMenu(moreOpen, { moreOpen = false }, actions, canEnqueue = model.loaded)
        }
    }
}

@Composable
internal fun ActionRailSkeleton(modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState(), enabled = false)
            .padding(horizontal = 16.dp)
    ) {
        val pillWidths = listOf(96.dp, 84.dp, 112.dp, 104.dp, 36.dp)
        pillWidths.forEach { width ->
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Skeleton(Modifier.size(width = width, height = 36.dp), RoundedCornerShape(18.dp))
            }
        }
    }
}

@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalPageColors.current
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
                .background(colors.chip)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp)
        ) {
            Icon(icon, contentDescription = null, tint = colors.chipText, modifier = Modifier.size(18.dp))
            Text(
                label,
                color = colors.chipText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun IconPill(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = LocalPageColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(colors.chip)
                .clickable(onClickLabel = description, role = Role.Button, onClick = onClick)
        ) {
            Icon(
                icon,
                contentDescription = description,
                tint = colors.chipText,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun LikeDislikePill(
    liked: Boolean,
    disliked: Boolean,
    likeLabel: String,
    onLike: () -> Unit,
    onDislike: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalPageColors.current
    val likeDescription = stringResource(Res.string.vp_like)
    val dislikeDescription = stringResource(Res.string.vp_dislike)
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
                    .clickable(onClickLabel = likeDescription, role = Role.Button, onClick = onLike)
                    .padding(start = 16.dp, end = 12.dp)
            ) {
                Icon(
                    if (liked) PageIcons.ThumbUpFilled else PageIcons.ThumbUp,
                    contentDescription = null,
                    tint = if (liked) colors.accent else colors.chipText,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    likeLabel,
                    color = if (liked) colors.accent else colors.chipText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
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
                    .clickable(onClickLabel = dislikeDescription, role = Role.Button, onClick = onDislike)
                    .padding(horizontal = 16.dp)
            ) {
                Icon(
                    if (disliked) PageIcons.ThumbDownFilled else PageIcons.ThumbDown,
                    contentDescription = dislikeDescription,
                    tint = if (disliked) colors.accent else colors.chipText,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun MoreMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    actions: InfoCardActions,
    canEnqueue: Boolean
) {
    val colors = LocalPageColors.current
    CleanDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        doodle = InfoboxDoodle.PLAYBACK,
        containerColor = colors.sheet,
        borderColor = colors.divider,
        titleColor = colors.textPrimary
    ) {
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(Res.string.vp_add_to_play_mode_queue),
                    color = colors.textPrimary,
                    fontSize = 14.sp
                )
            },
            leadingIcon = {
                Icon(
                    PageIcons.PlaylistAdd,
                    contentDescription = null,
                    tint = colors.icon,
                    modifier = Modifier.size(20.dp)
                )
            },
            enabled = canEnqueue,
            onClick = {
                onDismiss()
                actions.onEnqueuePlayMode()
            }
        )
        listOf(
            Triple(PageIcons.Popup, Res.string.vp_open_popup, actions.onPopup),
            Triple(PageIcons.OpenExternal, Res.string.vp_open_browser, actions.onOpenInBrowser),
            Triple(PageIcons.Link, Res.string.vp_copy_link, actions.onCopyLink)
        ).forEach { (icon, label, action) ->
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(label),
                        color = colors.textPrimary,
                        fontSize = 14.sp
                    )
                },
                leadingIcon = {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = colors.icon,
                        modifier = Modifier.size(20.dp)
                    )
                },
                onClick = {
                    onDismiss()
                    action()
                }
            )
        }
    }
}
