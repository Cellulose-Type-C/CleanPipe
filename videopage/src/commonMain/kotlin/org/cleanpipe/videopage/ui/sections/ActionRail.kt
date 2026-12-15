package org.cleanpipe.videopage.ui.sections

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import org.cleanpipe.ui.components.MotionSpecs
import org.cleanpipe.ui.components.SingleChoiceBoxDialog
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.components.springPop
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_add_in_queue
import org.cleanpipe.videopage.resources.vp_add_to_play_mode_queue
import org.cleanpipe.videopage.resources.vp_ambient_mode
import org.cleanpipe.videopage.resources.vp_copy_link
import org.cleanpipe.videopage.resources.vp_dislike
import org.cleanpipe.videopage.resources.vp_download
import org.cleanpipe.videopage.resources.vp_like
import org.cleanpipe.videopage.resources.vp_loop
import org.cleanpipe.videopage.resources.vp_more
import org.cleanpipe.videopage.resources.vp_off
import org.cleanpipe.videopage.resources.vp_on
import org.cleanpipe.videopage.resources.vp_open_browser
import org.cleanpipe.videopage.resources.vp_open_popup
import org.cleanpipe.videopage.resources.vp_play_mode
import org.cleanpipe.videopage.resources.vp_save
import org.cleanpipe.videopage.resources.vp_share
import org.cleanpipe.videopage.resources.vp_sleep_timer
import org.cleanpipe.videopage.resources.vp_sleep_timer_end_of_video
import org.cleanpipe.videopage.resources.vp_sleep_timer_minutes
import org.cleanpipe.videopage.resources.vp_sleep_timer_off
import org.cleanpipe.videopage.resources.vp_sleep_timer_short_minutes
import org.cleanpipe.videopage.resources.vp_stable_volume
import org.cleanpipe.videopage.VideoReaction
import org.cleanpipe.videopage.data.Formats
import org.cleanpipe.videopage.playback.PlaybackConsts
import org.cleanpipe.videopage.playback.PlaybackEngine
import org.cleanpipe.videopage.playback.SleepTimerOption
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
            dislikeLabel = if (model.dislikeCount >= 0) {
                Formats.compactCount(model.dislikeCount)
            } else {
                null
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
            MoreMenu(
                expanded = moreOpen,
                onDismiss = { moreOpen = false },
                actions = actions,
                canEnqueue = model.loaded,
                ambientMode = model.ambientMode
            )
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
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .pressScale(interactionSource, pressedScale = 0.94f)
                .height(36.dp)
                .clip(CircleShape)
                .background(colors.chip)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick
                )
                .padding(horizontal = 16.dp)
        ) {
            Icon(icon, contentDescription = null, tint = colors.chipText.copy(alpha = 0.86f), modifier = Modifier.size(18.dp))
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
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .pressScale(interactionSource, pressedScale = 0.92f)
                .size(36.dp)
                .clip(CircleShape)
                .background(colors.chip)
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
                tint = colors.chipText.copy(alpha = 0.86f),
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
    dislikeLabel: String?,
    onLike: () -> Unit,
    onDislike: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalPageColors.current
    val likeDescription = stringResource(Res.string.vp_like)
    val dislikeDescription = stringResource(Res.string.vp_dislike)
    val likeTint by animateColorAsState(
        if (liked) colors.accent else colors.chipText.copy(alpha = 0.86f),
        MotionSpecs.stateFade(160),
        label = "vpLikeTint"
    )
    val dislikeTint by animateColorAsState(
        if (disliked) colors.accent else colors.chipText.copy(alpha = 0.86f),
        MotionSpecs.stateFade(160),
        label = "vpDislikeTint"
    )
    val likeInteraction = remember { MutableInteractionSource() }
    val dislikeInteraction = remember { MutableInteractionSource() }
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
                    .pressScale(likeInteraction, pressedScale = 0.94f)
                    .clickable(
                        interactionSource = likeInteraction,
                        indication = LocalIndication.current,
                        onClickLabel = likeDescription,
                        role = Role.Button,
                        onClick = onLike
                    )
                    .padding(start = 16.dp, end = 12.dp)
            ) {
                Icon(
                    if (liked) PageIcons.ThumbUpFilled else PageIcons.ThumbUp,
                    contentDescription = null,
                    tint = likeTint,
                    modifier = Modifier.size(18.dp).springPop(liked)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    likeLabel,
                    color = likeTint,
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxHeight()
                    .pressScale(dislikeInteraction, pressedScale = 0.94f)
                    .clickable(
                        interactionSource = dislikeInteraction,
                        indication = LocalIndication.current,
                        onClickLabel = dislikeDescription,
                        role = Role.Button,
                        onClick = onDislike
                    )
                    .padding(start = if (dislikeLabel != null) 12.dp else 16.dp, end = 16.dp)
            ) {
                Icon(
                    if (disliked) PageIcons.ThumbDownFilled else PageIcons.ThumbDown,
                    contentDescription = dislikeDescription,
                    tint = dislikeTint,
                    modifier = Modifier.size(18.dp).springPop(disliked)
                )
                if (dislikeLabel != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        dislikeLabel,
                        color = dislikeTint,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun MoreMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    actions: InfoCardActions,
    canEnqueue: Boolean,
    ambientMode: Boolean
) {
    val colors = LocalPageColors.current
    val repeatMode by PlaybackEngine.repeatModeFlow.collectAsState()
    val loopEnabled = repeatMode == PlaybackConsts.REPEAT_MODE_ONE
    val stableVolume by PlaybackEngine.stableVolumeEnabled.collectAsState()
    val sleepTimer by PlaybackEngine.sleepTimerState.collectAsState()
    var moreSubmenuOpen by remember { mutableStateOf(false) }
    var sleepTimerDialogOpen by remember { mutableStateOf(false) }

    val sleepStatus = when (sleepTimer.option) {
        SleepTimerOption.OFF -> stringResource(Res.string.vp_off)
        SleepTimerOption.END_OF_VIDEO -> stringResource(Res.string.vp_sleep_timer_end_of_video)
        else -> {
            val mins = PlaybackEngine.remainingSleepMinutes()
            if (mins != null) stringResource(Res.string.vp_sleep_timer_short_minutes, mins)
            else stringResource(Res.string.vp_on)
        }
    }

    CleanDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = if (colors.isDark) Color(0xFF212121) else colors.sheet,
        titleColor = colors.textPrimary
    ) {
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(Res.string.vp_add_to_play_mode_queue),
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            },
            leadingIcon = {
                Icon(
                    PageIcons.PlaylistAdd,
                    contentDescription = null,
                    tint = colors.icon,
                    modifier = Modifier.size(22.dp)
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
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                leadingIcon = {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = colors.icon,
                        modifier = Modifier.size(22.dp)
                    )
                },
                onClick = {
                    onDismiss()
                    action()
                }
            )
        }
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(Res.string.vp_more),
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            },
            leadingIcon = {
                Icon(
                    PageIcons.Gear,
                    contentDescription = null,
                    tint = colors.icon,
                    modifier = Modifier.size(22.dp)
                )
            },
            trailingIcon = {
                Icon(
                    PageIcons.ChevronRight,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            },
            onClick = {
                onDismiss()
                moreSubmenuOpen = true
            }
        )
    }

    CleanDropdownMenu(
        expanded = moreSubmenuOpen,
        onDismissRequest = { moreSubmenuOpen = false },
        containerColor = if (colors.isDark) Color(0xFF212121) else colors.sheet,
        titleColor = colors.textPrimary
    ) {
        MoreToggleMenuItem(
            icon = PageIcons.Loop,
            label = stringResource(Res.string.vp_loop),
            status = stringResource(if (loopEnabled) Res.string.vp_on else Res.string.vp_off),
            active = loopEnabled,
            onClick = {
                moreSubmenuOpen = false
                PlaybackEngine.setRepeatMode(
                    if (loopEnabled) PlaybackConsts.REPEAT_MODE_OFF else PlaybackConsts.REPEAT_MODE_ONE
                )
            }
        )
        MoreToggleMenuItem(
            icon = PageIcons.Ambient,
            label = stringResource(Res.string.vp_ambient_mode),
            status = stringResource(if (ambientMode) Res.string.vp_on else Res.string.vp_off),
            active = ambientMode,
            onClick = {
                moreSubmenuOpen = false
                actions.onToggleAmbientMode()
            }
        )
        MoreToggleMenuItem(
            icon = PageIcons.StableVolume,
            label = stringResource(Res.string.vp_stable_volume),
            status = stringResource(if (stableVolume) Res.string.vp_on else Res.string.vp_off),
            active = stableVolume,
            onClick = {
                moreSubmenuOpen = false
                PlaybackEngine.setStableVolumeEnabled(!stableVolume)
            }
        )
        MoreToggleMenuItem(
            icon = PageIcons.SleepTimer,
            label = stringResource(Res.string.vp_sleep_timer),
            status = sleepStatus,
            active = sleepTimer.option != SleepTimerOption.OFF,
            onClick = {
                moreSubmenuOpen = false
                sleepTimerDialogOpen = true
            }
        )
    }

    if (sleepTimerDialogOpen) {
        val options = SleepTimerOption.entries
        val labels = options.map { opt ->
            when (opt) {
                SleepTimerOption.OFF -> stringResource(Res.string.vp_sleep_timer_off)
                SleepTimerOption.MINUTES_10 -> stringResource(Res.string.vp_sleep_timer_minutes, 10)
                SleepTimerOption.MINUTES_15 -> stringResource(Res.string.vp_sleep_timer_minutes, 15)
                SleepTimerOption.MINUTES_20 -> stringResource(Res.string.vp_sleep_timer_minutes, 20)
                SleepTimerOption.MINUTES_30 -> stringResource(Res.string.vp_sleep_timer_minutes, 30)
                SleepTimerOption.MINUTES_45 -> stringResource(Res.string.vp_sleep_timer_minutes, 45)
                SleepTimerOption.MINUTES_60 -> stringResource(Res.string.vp_sleep_timer_minutes, 60)
                SleepTimerOption.END_OF_VIDEO -> stringResource(Res.string.vp_sleep_timer_end_of_video)
            }
        }
        SingleChoiceBoxDialog(
            title = stringResource(Res.string.vp_sleep_timer),
            options = labels,
            selectedIndex = options.indexOf(sleepTimer.option),
            onSelect = { idx ->
                options.getOrNull(idx)?.let(PlaybackEngine::setSleepTimer)
            },
            onDismiss = { sleepTimerDialogOpen = false }
        )
    }
}

@Composable
private fun MoreToggleMenuItem(
    icon: ImageVector,
    label: String,
    status: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalPageColors.current
    DropdownMenuItem(
        text = {
            Text(
                label,
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        },
        leadingIcon = {
            Icon(
                icon,
                contentDescription = null,
                tint = colors.icon,
                modifier = Modifier.size(22.dp)
            )
        },
        trailingIcon = {
            Text(
                status,
                color = if (active) colors.textPrimary else colors.textSecondary,
                fontSize = 13.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
            )
        },
        onClick = onClick
    )
}
