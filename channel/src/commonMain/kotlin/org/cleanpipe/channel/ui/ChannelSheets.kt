package org.cleanpipe.channel.ui

import org.cleanpipe.channel.resources.Res
import org.cleanpipe.channel.resources.ch_add_to_group
import org.cleanpipe.channel.resources.ch_groups_title
import org.cleanpipe.channel.resources.ch_no_groups
import org.cleanpipe.channel.resources.ch_notifications_title
import org.cleanpipe.channel.resources.ch_notify_new_videos
import org.cleanpipe.channel.resources.ch_notify_new_videos_hint
import org.cleanpipe.channel.resources.ch_notify_off
import org.cleanpipe.channel.resources.ch_share_channel
import org.cleanpipe.channel.resources.ch_unsubscribe

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.channel.GroupChoice
import org.cleanpipe.ui.components.AppSheet
import org.cleanpipe.ui.components.Divider
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons

/** What the user can do about a channel they follow: notifications, groups, sharing, unsubscribing. */
@Composable
internal fun SubscriptionSheet(
    channelName: String,
    notify: Boolean,
    onNotify: (Boolean) -> Unit,
    onGroups: () -> Unit,
    onShare: () -> Unit,
    onUnsubscribe: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalUiColors.current
    AppSheet(onDismiss) { close ->
        Text(
            stringResource(Res.string.ch_notifications_title, channelName),
            color = colors.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp)
        )
        ChoiceRow(
            title = stringResource(Res.string.ch_notify_new_videos),
            hint = stringResource(Res.string.ch_notify_new_videos_hint),
            selected = notify,
            onClick = { onNotify(true) }
        )
        ChoiceRow(
            title = stringResource(Res.string.ch_notify_off),
            hint = null,
            selected = !notify,
            onClick = { onNotify(false) }
        )
        Divider(Modifier.padding(vertical = 4.dp))
        ActionRow(UiIcons.People, stringResource(Res.string.ch_add_to_group)) { close(onGroups) }
        ActionRow(UiIcons.Share, stringResource(Res.string.ch_share_channel)) { close(onShare) }
        ActionRow(UiIcons.Unsubscribe, stringResource(Res.string.ch_unsubscribe), colors.accent) { close(onUnsubscribe) }
    }
}

/** Puts the channel in or out of the user's groups. */
@Composable
internal fun GroupsSheet(groups: List<GroupChoice>, onToggle: (groupId: Long, isMember: Boolean) -> Unit, onDismiss: () -> Unit) {
    val colors = LocalUiColors.current
    AppSheet(onDismiss) {
        Text(
            stringResource(Res.string.ch_groups_title),
            color = colors.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp)
        )
        if (groups.isEmpty()) {
            Text(
                stringResource(Res.string.ch_no_groups),
                color = colors.textSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
        }
        groups.forEach { group ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(role = Role.Checkbox) { onToggle(group.id, !group.isMember) }
                    .semantics { selected = group.isMember }
                    .padding(horizontal = 20.dp)
            ) {
                Text(
                    group.name,
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (group.isMember) {
                    Icon(UiIcons.Check, contentDescription = null, tint = colors.accent, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

/** A radio row: [title], an optional [hint] under it, and the radio button at the end. */
@Composable
private fun ChoiceRow(title: String, hint: String?, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(start = 20.dp, end = 8.dp)
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(title, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (hint != null) {
                Text(hint, color = colors.textSecondary, fontSize = 12.5.sp, lineHeight = 17.sp)
            }
        }
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = colors.accent, unselectedColor = colors.textTertiary),
            modifier = Modifier.padding(12.dp)
        )
    }
}

@Composable
private fun ActionRow(icon: ImageVector, label: String, tint: Color = LocalUiColors.current.textPrimary, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(label, color = tint, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
