package org.cleanpipe.videopage.ui.sections

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_notifications_off
import org.cleanpipe.videopage.resources.vp_notifications_on
import org.cleanpipe.videopage.resources.vp_show_description
import org.cleanpipe.videopage.resources.vp_subscribe
import org.cleanpipe.videopage.resources.vp_subscribed
import org.cleanpipe.videopage.resources.vp_subscribers
import org.cleanpipe.videopage.VideoReaction
import org.cleanpipe.videopage.data.Formats
import org.cleanpipe.videopage.ui.SubscriptionUi
import org.cleanpipe.videopage.ui.components.Avatar
import org.cleanpipe.videopage.ui.components.Skeleton
import org.cleanpipe.videopage.ui.components.SkeletonLine
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.cleanpipe.videopage.ui.theme.PageIcons

/** Everything about the current video: title, channel and actions, on one rounded card. */
internal data class InfoCardModel(
    val title: String,
    val channelName: String,
    val channelAvatarUrl: String?,
    /** Null while unknown (still loading, or the service doesn't report it). */
    val subscriberCount: Long?,
    val likeCount: Long,
    val dislikeCount: Long,
    val reaction: VideoReaction,
    /** False while only the preview from the list is known. */
    val loaded: Boolean,
    val hasChannel: Boolean,
    /** True while Play mode plays its own queue, so the rail offers to add the video to it. */
    val playModeActive: Boolean = false,
    val ambientMode: Boolean = false
)

internal data class InfoCardActions(
    val onOpenDescription: () -> Unit,
    val onOpenChannel: () -> Unit,
    val onToggleSubscription: () -> Unit,
    val onToggleNotifications: () -> Unit,
    val onLike: () -> Unit,
    val onDislike: () -> Unit,
    val onShare: () -> Unit,
    val onPlayMode: () -> Unit,
    val onEnqueuePlayMode: () -> Unit,
    val onDownload: () -> Unit,
    val onSave: () -> Unit,
    val onPopup: () -> Unit,
    val onOpenInBrowser: () -> Unit,
    val onCopyLink: () -> Unit,
    val onToggleAmbientMode: () -> Unit = {}
)

@Composable
internal fun InfoCard(
    model: InfoCardModel,
    subscription: SubscriptionUi,
    actions: InfoCardActions,
    modifier: Modifier = Modifier
) {
    val colors = LocalPageColors.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
            .background(colors.card)
            .padding(top = 14.dp, bottom = 10.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            TitleRow(model.title, model.loaded, actions.onOpenDescription)
            Spacer(Modifier.height(10.dp))
            ChannelRow(model, subscription, actions)
        }
        Spacer(Modifier.height(12.dp))
        if (model.loaded) {
            ActionRail(model, actions)
        } else {
            ActionRailSkeleton()
        }
    }
}

@Composable
private fun TitleRow(title: String, loaded: Boolean, onOpenDescription: () -> Unit) {
    val colors = LocalPageColors.current
    val label = stringResource(Res.string.vp_show_description)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = loaded, onClickLabel = label, role = Role.Button, onClick = onOpenDescription)
    ) {
        Text(
            title,
            color = colors.textPrimary,
            fontSize = 17.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            Icon(
                PageIcons.ChevronDown,
                contentDescription = null,
                tint = if (loaded) colors.textSecondary else colors.skeleton,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ChannelRow(model: InfoCardModel, subscription: SubscriptionUi, actions: InfoCardActions) {
    val colors = LocalPageColors.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(20.dp))
                .clickable(enabled = model.hasChannel, role = Role.Button, onClick = actions.onOpenChannel)
        ) {
            Avatar(model.channelAvatarUrl, model.channelName, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    model.channelName,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                when {
                    model.subscriberCount != null && model.subscriberCount >= 0 -> Text(
                        stringResource(Res.string.vp_subscribers, Formats.compactCount(model.subscriberCount)),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 1
                    )
                    !model.loaded -> SkeletonLine(92.dp, 11.dp, Modifier.padding(top = 4.dp))
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        if (!model.loaded || (model.hasChannel && !subscription.known)) {
            Skeleton(Modifier.size(width = 104.dp, height = 36.dp), RoundedCornerShape(18.dp))
        } else if (model.hasChannel) {
            AnimatedVisibility(
                visible = subscription.subscribed,
                enter = fadeIn() + expandHorizontally(expandFrom = Alignment.End),
                exit = fadeOut() + shrinkHorizontally(shrinkTowards = Alignment.End)
            ) {
                BellButton(subscription, actions.onToggleNotifications)
            }
            SubscribeButton(subscription, actions.onToggleSubscription)
        }
    }
}

@Composable
private fun BellButton(subscription: SubscriptionUi, onClick: () -> Unit) {
    val colors = LocalPageColors.current
    val label = stringResource(
        if (subscription.notificationsEnabled) Res.string.vp_notifications_on else Res.string.vp_notifications_off
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(end = 8.dp)
            .size(36.dp)
            .clip(CircleShape)
            .background(colors.chip)
            .clickable(enabled = !subscription.busy, onClickLabel = label, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
    ) {
        Icon(
            if (subscription.notificationsEnabled) PageIcons.Bell else PageIcons.BellOff,
            contentDescription = null,
            tint = colors.chipText,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun SubscribeButton(subscription: SubscriptionUi, onClick: () -> Unit) {
    val colors = LocalPageColors.current
    val background by animateColorAsState(if (subscription.subscribed) colors.chip else colors.accent, label = "subBg")
    val content by animateColorAsState(if (subscription.subscribed) colors.chipText else colors.onAccent, label = "subFg")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(background)
            .clickable(enabled = !subscription.busy, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            stringResource(if (subscription.subscribed) Res.string.vp_subscribed else Res.string.vp_subscribe),
            color = content,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
