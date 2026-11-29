package org.cleanpipe.subscriptions.ui

import org.cleanpipe.subscriptions.resources.Res
import org.cleanpipe.subscriptions.resources.sb_edit_group
import org.cleanpipe.subscriptions.resources.sb_groups
import org.cleanpipe.subscriptions.resources.sb_groups_title
import org.cleanpipe.subscriptions.resources.sb_new_group_entry
import org.cleanpipe.subscriptions.resources.sb_no_groups
import org.cleanpipe.subscriptions.resources.sb_notify_new_videos
import org.cleanpipe.subscriptions.resources.sb_open_channel
import org.cleanpipe.subscriptions.resources.sb_share_channel
import org.cleanpipe.subscriptions.resources.sb_subscribers
import org.cleanpipe.subscriptions.resources.sb_unsubscribe

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.cleanpipe.subscriptions.Channel
import org.cleanpipe.subscriptions.ChannelGroup
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.components.Avatar
import org.cleanpipe.ui.components.Divider
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons

/** The red of actions that remove something. */
internal val DangerColor = Color(0xFFF2706B)

/**
 * A bottom sheet in the app's style. [content] draws the rows; calling the function it gets with
 * an action closes the sheet first and runs the action once it is gone, so the dialogs and screens
 * a choice opens never appear underneath it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChannelSheet(onDismiss: () -> Unit, content: @Composable (choose: (() -> Unit) -> Unit) -> Unit) {
    val colors = LocalUiColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val choose: (() -> Unit) -> Unit = { action ->
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            action()
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.sheet,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 8.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.sheetHandle)
            )
        }
    ) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 14.dp)) {
            content(choose)
        }
    }
}

/** What can be done to one channel: open it, mute it, group it, share it, leave it. */
@Composable
internal fun ChannelOptionsSheet(
    channel: Channel,
    groups: List<ChannelGroup>,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onNotify: (Boolean) -> Unit,
    onGroups: () -> Unit,
    onShare: () -> Unit,
    onUnsubscribe: () -> Unit
) {
    val colors = LocalUiColors.current
    // The switch answers at once; the stored value follows a moment later.
    var notify by remember(channel.id) { mutableStateOf(channel.notify) }
    ChannelSheet(onDismiss) { choose ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Avatar(channel.avatarUrl, channel.name, 48.dp)
            Column(Modifier.weight(1f)) {
                Text(channel.name, color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (channel.subscriberCount >= 0) {
                    Text(
                        stringResource(Res.string.sb_subscribers, Formats.compactCount(channel.subscriberCount)),
                        color = colors.textSecondary,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(top = 1.dp)
                    )
                }
            }
        }
        Divider(Modifier.padding(bottom = 4.dp))
        SheetRow(UiIcons.Compass, stringResource(Res.string.sb_open_channel), onClick = { choose(onOpen) })
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .toggleable(value = notify, role = Role.Switch, onValueChange = {
                    notify = it
                    onNotify(it)
                })
                .padding(start = 20.dp, end = 20.dp)
        ) {
            Icon(UiIcons.Bell, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(22.dp))
            Text(stringResource(Res.string.sb_notify_new_videos), color = colors.textPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
            SwitchTrack(notify)
        }
        val groupNames = groups.filter { channel.id in it.channelIds }.joinToString(", ") { it.name }
        SheetRow(
            UiIcons.AddToQueue,
            stringResource(Res.string.sb_groups),
            onClick = { choose(onGroups) },
            value = groupNames.ifEmpty { stringResource(Res.string.sb_no_groups) }
        )
        SheetRow(UiIcons.Share, stringResource(Res.string.sb_share_channel), onClick = { choose(onShare) })
        Divider(Modifier.padding(vertical = 4.dp))
        SheetRow(UiIcons.Unsubscribe, stringResource(Res.string.sb_unsubscribe), onClick = { choose(onUnsubscribe) }, color = DangerColor, bold = true)
    }
}

/** Which groups a channel belongs to, and a way to make a new one. */
@Composable
internal fun ChannelGroupsSheet(
    channel: Channel,
    groups: List<ChannelGroup>,
    onDismiss: () -> Unit,
    onChange: (Set<Long>) -> Unit,
    onEdit: (ChannelGroup) -> Unit,
    onNewGroup: () -> Unit
) {
    val colors = LocalUiColors.current
    // Ticks answer at once; the stored groups follow a moment later.
    var selected by rememberSaveable(channel.id) {
        mutableStateOf(groups.filter { channel.id in it.channelIds }.map { it.id }.toSet().toList())
    }
    ChannelSheet(onDismiss) { choose ->
        Text(
            stringResource(Res.string.sb_groups_title, channel.name),
            color = colors.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
        )
        Divider(Modifier.padding(bottom = 4.dp))
        groups.forEach { group ->
            val checked = group.id in selected
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .toggleable(value = checked, role = Role.Checkbox, onValueChange = { on ->
                        selected = if (on) selected + group.id else selected - group.id
                        onChange(selected.toSet())
                    })
                    .padding(start = 20.dp)
            ) {
                Text(group.name, color = colors.textPrimary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                CheckBox(checked)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clickable(onClickLabel = stringResource(Res.string.sb_edit_group), role = Role.Button) { choose { onEdit(group) } }
                ) {
                    Icon(UiIcons.Edit, contentDescription = stringResource(Res.string.sb_edit_group), tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }
        if (groups.isNotEmpty()) Divider(Modifier.padding(vertical = 4.dp))
        SheetRow(UiIcons.Plus, stringResource(Res.string.sb_new_group_entry), onClick = { choose(onNewGroup) })
    }
}

@Composable
private fun SheetRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    value: String? = null,
    color: Color = LocalUiColors.current.textPrimary,
    bold: Boolean = false
) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp)
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Text(
            label,
            color = color,
            fontSize = 15.sp,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        if (value != null) {
            Text(value, color = colors.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(120.dp), textAlign = TextAlign.End)
        }
    }
}

/** The track and knob of a switch; the row around it is what the user touches. */
@Composable
internal fun SwitchTrack(on: Boolean) {
    val colors = LocalUiColors.current
    Box(
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
        modifier = Modifier
            .size(width = 44.dp, height = 26.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(if (on) colors.accent else colors.chip)
            .padding(3.dp)
    ) {
        Box(Modifier.size(20.dp).clip(RoundedCornerShape(10.dp)).background(if (on) colors.onAccent else colors.textSecondary))
    }
}

/** The 22dp checkbox of the designs: an outline, or the accent with a tick. */
@Composable
internal fun CheckBox(checked: Boolean) {
    val colors = LocalUiColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(44.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .then(
                    if (checked) {
                        Modifier.background(colors.accent)
                    } else {
                        Modifier.border(2.dp, colors.textTertiary, RoundedCornerShape(6.dp))
                    }
                )
        ) {
            if (checked) Icon(UiIcons.Check, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(14.dp))
        }
    }
}
