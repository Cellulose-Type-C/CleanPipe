package org.cleanpipe.subscriptions.ui

import org.cleanpipe.subscriptions.resources.Res
import org.cleanpipe.subscriptions.resources.sb_all
import org.cleanpipe.subscriptions.resources.sb_change
import org.cleanpipe.subscriptions.resources.sb_channels
import org.cleanpipe.subscriptions.resources.sb_clear_filter
import org.cleanpipe.subscriptions.resources.sb_edit_group
import org.cleanpipe.subscriptions.resources.sb_filter_hint
import org.cleanpipe.subscriptions.resources.sb_filter_label
import org.cleanpipe.subscriptions.resources.sb_group_empty_message
import org.cleanpipe.subscriptions.resources.sb_group_empty_title
import org.cleanpipe.subscriptions.resources.sb_import_export
import org.cleanpipe.subscriptions.resources.sb_more_options
import org.cleanpipe.subscriptions.resources.sb_no_matches_message
import org.cleanpipe.subscriptions.resources.sb_no_matches_title
import org.cleanpipe.subscriptions.resources.sb_notifications_for
import org.cleanpipe.subscriptions.resources.sb_sort_latest
import org.cleanpipe.subscriptions.resources.sb_sort_name
import org.cleanpipe.subscriptions.resources.sb_sort_option_latest
import org.cleanpipe.subscriptions.resources.sb_sort_option_name
import org.cleanpipe.subscriptions.resources.sb_sort_option_subscribers
import org.cleanpipe.subscriptions.resources.sb_sort_subscribers
import org.cleanpipe.subscriptions.resources.sb_sorted_by
import org.cleanpipe.subscriptions.resources.sb_subscribers

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import org.cleanpipe.ui.components.CleanDropdownMenu
import org.cleanpipe.ui.components.InfoboxDoodle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.subscriptions.Channel
import org.cleanpipe.subscriptions.ChannelGroup
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.components.Avatar
import org.cleanpipe.ui.components.EmptyState
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.components.TextAction
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.colorfulSmokeBackground

/** What the user can do on the channel list. */
internal class ChannelsActions(
    val back: () -> Unit,
    val importExport: () -> Unit,
    val setFilter: (String) -> Unit,
    val setSort: (ChannelSort) -> Unit,
    val selectGroup: (Long?) -> Unit,
    val editGroup: (ChannelGroup) -> Unit,
    val open: (Channel) -> Unit,
    val setNotifications: (Channel, Boolean) -> Unit,
    val options: (Channel) -> Unit
)

@Composable
internal fun ChannelsContent(state: ChannelsState, actions: ChannelsActions) {
    val colors = LocalUiColors.current
    Column(Modifier.fillMaxSize().colorfulSmokeBackground(colors.page, colors.isDark)) {
        ScreenTopBar(stringResource(Res.string.sb_channels), onBack = actions.back) {
            IconAction(UiIcons.ImportExport, stringResource(Res.string.sb_import_export), colors.textPrimary, actions.importExport, iconSize = 22.dp)
        }
        if (!state.loaded) return@Column
        FilterField(state, actions.setFilter)
        if (state.groups.isNotEmpty()) GroupChips(state, actions.selectGroup)
        SortRow(state, actions)
        when {
            state.channels.isEmpty() && state.filter.isNotBlank() -> EmptyState(
                icon = UiIcons.Search,
                title = stringResource(Res.string.sb_no_matches_title),
                message = stringResource(Res.string.sb_no_matches_message, state.filter.trim()),
                primaryLabel = stringResource(Res.string.sb_clear_filter),
                onPrimary = { actions.setFilter("") },
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
            state.channels.isEmpty() -> EmptyState(
                icon = UiIcons.People,
                title = stringResource(Res.string.sb_group_empty_title),
                message = stringResource(Res.string.sb_group_empty_message),
                primaryLabel = stringResource(Res.string.sb_edit_group).takeIf { state.group != null },
                onPrimary = { state.group?.let(actions.editGroup) },
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 8.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
                items(state.channels, key = { it.id }, contentType = { "channel" }) { channel ->
                    ChannelRow(channel, actions)
                }
            }
        }
    }
}

/** The pill that narrows the list to the channels whose name contains what is typed. */
@Composable
private fun FilterField(state: ChannelsState, setFilter: (String) -> Unit) {
    val colors = LocalUiColors.current
    val label = stringResource(Res.string.sb_filter_label)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .height(44.dp)
            .clip(CircleShape)
            .background(colors.card)
            .padding(start = 16.dp, end = 4.dp)
    ) {
        Icon(UiIcons.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
        BasicTextField(
            value = state.filter,
            onValueChange = setFilter,
            singleLine = true,
            textStyle = TextStyle(color = colors.textPrimary, fontSize = 15.sp),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (state.filter.isEmpty()) {
                        Text(
                            stringResource(Res.string.sb_filter_hint, state.total),
                            color = colors.textTertiary,
                            fontSize = 15.sp,
                            maxLines = 1
                        )
                    }
                    field()
                }
            },
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp)
                .semantics { contentDescription = label }
        )
        if (state.filter.isNotEmpty()) {
            IconAction(UiIcons.Close, stringResource(Res.string.sb_clear_filter), colors.textSecondary, { setFilter("") }, size = 40.dp, iconSize = 18.dp)
        }
    }
}

/** All, then a chip per group, to narrow the list. */
@Composable
private fun GroupChips(state: ChannelsState, selectGroup: (Long?) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        item(key = "all") { GroupChip(stringResource(Res.string.sb_all), selected = state.group == null) { selectGroup(null) } }
        items(state.groups, key = { it.id }) { group ->
            GroupChip(group.name, selected = state.group?.id == group.id) { selectGroup(group.id) }
        }
    }
}

@Composable
private fun GroupChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalUiColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.height(44.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .height(36.dp)
                .clip(CircleShape)
                .background(if (selected) colors.textPrimary else colors.chip)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                label,
                color = if (selected) colors.page else colors.chipText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

/** "Sorted by name  Change", with a way to edit the group the list is narrowed to. */
@Composable
private fun SortRow(state: ChannelsState, actions: ChannelsActions) {
    val colors = LocalUiColors.current
    var open by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(44.dp).padding(start = 16.dp, end = 4.dp)
    ) {
        Text(
            stringResource(Res.string.sb_sorted_by, sortName(state.sort)),
            color = colors.textSecondary,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        state.group?.let { group -> TextAction(stringResource(Res.string.sb_edit_group), { actions.editGroup(group) }) }
        Box {
            TextAction(stringResource(Res.string.sb_change), { open = true })
            CleanDropdownMenu(
                expanded = open,
                onDismissRequest = { open = false },
                doodle = InfoboxDoodle.NOTIFICATIONS
            ) {
                ChannelSort.entries.forEach { sort ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                sortOption(sort),
                                color = if (sort == state.sort) colors.accent else colors.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = if (sort == state.sort) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            open = false
                            actions.setSort(sort)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun sortName(sort: ChannelSort): String = stringResource(
    when (sort) {
        ChannelSort.NAME -> Res.string.sb_sort_name
        ChannelSort.SUBSCRIBERS -> Res.string.sb_sort_subscribers
        ChannelSort.LATEST -> Res.string.sb_sort_latest
    }
)

@Composable
private fun sortOption(sort: ChannelSort): String = stringResource(
    when (sort) {
        ChannelSort.NAME -> Res.string.sb_sort_option_name
        ChannelSort.SUBSCRIBERS -> Res.string.sb_sort_option_subscribers
        ChannelSort.LATEST -> Res.string.sb_sort_option_latest
    }
)

/** A channel: its picture and name, the bell for notifications and its options. */
@Composable
private fun ChannelRow(channel: Channel, actions: ChannelsActions) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clickable(role = Role.Button, onClick = { actions.open(channel) })
            .padding(start = 16.dp, end = 4.dp)
    ) {
        Avatar(channel.avatarUrl, channel.name, 44.dp)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(channel.name, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (channel.subscriberCount >= 0) {
                Text(
                    stringResource(Res.string.sb_subscribers, Formats.compactCount(channel.subscriberCount)),
                    color = colors.textSecondary,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 1.dp)
                )
            }
        }
        val bellLabel = stringResource(Res.string.sb_notifications_for, channel.name)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .toggleable(value = channel.notify, role = Role.Switch, onValueChange = { actions.setNotifications(channel, it) })
                .semantics { contentDescription = bellLabel }
        ) {
            Icon(
                if (channel.notify) UiIcons.BellFilled else UiIcons.Bell,
                contentDescription = null,
                tint = if (channel.notify) colors.textPrimary else colors.textTertiary,
                modifier = Modifier.size(22.dp)
            )
        }
        IconAction(
            UiIcons.More,
            stringResource(Res.string.sb_more_options),
            colors.textSecondary,
            onClick = { actions.options(channel) },
            size = 40.dp,
            iconSize = 20.dp
        )
    }
}
