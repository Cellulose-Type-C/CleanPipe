package org.cleanpipe.videopage.ui.sections

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.videopage.R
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
    /** False while only the preview from the list is known. */
    val loaded: Boolean,
    val hasChannel: Boolean
)

internal data class InfoCardActions(
    val onOpenDescription: () -> Unit,
    val onOpenChannel: () -> Unit,
    val onToggleSubscription: () -> Unit,
    val onToggleNotifications: () -> Unit,
    val onShare: () -> Unit,
    val onPlayMode: () -> Unit,
    val onDownload: () -> Unit,
    val onSave: () -> Unit,
    val onPopup: () -> Unit,
    val onOpenInBrowser: () -> Unit,
    val onCopyLink: () -> Unit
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
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp)
    ) {
        TitleRow(model.title, model.loaded, actions.onOpenDescription)
        Spacer(Modifier.height(10.dp))
        ChannelRow(model, subscription, actions)
        Spacer(Modifier.height(14.dp))
        if (model.loaded) {
            ActionRow(model, actions)
        } else {
            ActionRowSkeleton()
        }
    }
}

@Composable
private fun TitleRow(title: String, loaded: Boolean, onOpenDescription: () -> Unit) {
    val colors = LocalPageColors.current
    val label = stringResource(R.string.vp_show_description)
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
                        stringResource(R.string.vp_subscribers, Formats.compactCount(model.subscriberCount)),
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
        if (subscription.notificationsEnabled) R.string.vp_notifications_on else R.string.vp_notifications_off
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
            stringResource(if (subscription.subscribed) R.string.vp_subscribed else R.string.vp_subscribe),
            color = content,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ActionRow(model: InfoCardModel, actions: InfoCardActions) {
    var moreOpen by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth()) {
        val cell = Modifier.weight(1f)
        if (model.likeCount >= 0) {
            ActionButton(
                PageIcons.ThumbUp,
                Formats.compactCount(model.likeCount),
                cell,
                description = stringResource(R.string.vp_likes),
                onClick = null
            )
        }
        if (model.dislikeCount >= 0) {
            ActionButton(
                PageIcons.ThumbDown,
                Formats.compactCount(model.dislikeCount),
                cell,
                description = stringResource(R.string.vp_dislikes),
                onClick = null
            )
        }
        ActionButton(PageIcons.Share, stringResource(R.string.vp_share), cell, onClick = actions.onShare)
        ActionButton(PageIcons.Headphones, stringResource(R.string.vp_play_mode), cell, onClick = actions.onPlayMode)
        ActionButton(PageIcons.Download, stringResource(R.string.vp_download), cell, onClick = actions.onDownload)
        ActionButton(PageIcons.PlaylistAdd, stringResource(R.string.vp_save), cell, onClick = actions.onSave)
        Box(cell) {
            ActionButton(PageIcons.More, stringResource(R.string.vp_more), Modifier.fillMaxWidth()) { moreOpen = true }
            MoreMenu(moreOpen, { moreOpen = false }, actions)
        }
    }
}

@Composable
private fun MoreMenu(expanded: Boolean, onDismiss: () -> Unit, actions: InfoCardActions) {
    val colors = LocalPageColors.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = colors.sheet,
        shape = RoundedCornerShape(14.dp)
    ) {
        listOf(
            Triple(PageIcons.Popup, R.string.vp_open_popup, actions.onPopup),
            Triple(PageIcons.OpenExternal, R.string.vp_open_browser, actions.onOpenInBrowser),
            Triple(PageIcons.Link, R.string.vp_copy_link, actions.onCopyLink)
        ).forEach { (icon, label, action) ->
            DropdownMenuItem(
                text = { Text(stringResource(label), color = colors.textPrimary, fontSize = 14.sp) },
                leadingIcon = { Icon(icon, null, tint = colors.icon, modifier = Modifier.size(20.dp)) },
                onClick = {
                    onDismiss()
                    action()
                }
            )
        }
    }
}

@Composable
private fun ActionButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier,
    description: String = label,
    onClick: (() -> Unit)?
) {
    val colors = LocalPageColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClickLabel = description, role = Role.Button, onClick = onClick)
                } else {
                    Modifier.semantics(mergeDescendants = true) { contentDescription = "$description $label" }
                }
            )
            .padding(vertical = 6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = colors.icon, modifier = Modifier.size(22.dp))
        Text(label, color = colors.iconSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun ActionRowSkeleton() {
    Row(Modifier.fillMaxWidth()) {
        repeat(6) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .padding(vertical = 6.dp)
            ) {
                Skeleton(Modifier.size(24.dp), CircleShape)
                SkeletonLine(34.dp, 9.dp)
            }
        }
    }
}
