package org.cleanpipe.subscriptions.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import org.cleanpipe.subscriptions.Channel
import org.cleanpipe.subscriptions.ImportSource
import org.cleanpipe.subscriptions.Subscriptions
import org.cleanpipe.subscriptions.resources.Res
import org.cleanpipe.subscriptions.resources.sb_close
import org.cleanpipe.subscriptions.resources.sb_delete
import org.cleanpipe.subscriptions.resources.sb_delete_group
import org.cleanpipe.subscriptions.resources.sb_delete_group_message
import org.cleanpipe.subscriptions.resources.sb_delete_group_title
import org.cleanpipe.subscriptions.resources.sb_discard
import org.cleanpipe.subscriptions.resources.sb_discard_message
import org.cleanpipe.subscriptions.resources.sb_discard_title
import org.cleanpipe.subscriptions.resources.sb_edit_group
import org.cleanpipe.subscriptions.resources.sb_export
import org.cleanpipe.subscriptions.resources.sb_export_message
import org.cleanpipe.subscriptions.resources.sb_export_message_empty
import org.cleanpipe.subscriptions.resources.sb_export_section
import org.cleanpipe.subscriptions.resources.sb_follow
import org.cleanpipe.subscriptions.resources.sb_group_channels_selected
import org.cleanpipe.subscriptions.resources.sb_import_backup
import org.cleanpipe.subscriptions.resources.sb_import_backup_message
import org.cleanpipe.subscriptions.resources.sb_import_confirm
import org.cleanpipe.subscriptions.resources.sb_import_confirm_message
import org.cleanpipe.subscriptions.resources.sb_import_confirm_title
import org.cleanpipe.subscriptions.resources.sb_import_link
import org.cleanpipe.subscriptions.resources.sb_import_link_message
import org.cleanpipe.subscriptions.resources.sb_import_section
import org.cleanpipe.subscriptions.resources.sb_import_title
import org.cleanpipe.subscriptions.resources.sb_import_youtube
import org.cleanpipe.subscriptions.resources.sb_import_youtube_message
import org.cleanpipe.subscriptions.resources.sb_link_hint
import org.cleanpipe.subscriptions.resources.sb_link_title
import org.cleanpipe.subscriptions.resources.sb_name
import org.cleanpipe.subscriptions.resources.sb_name_hint
import org.cleanpipe.subscriptions.resources.sb_new_group
import org.cleanpipe.subscriptions.resources.sb_save
import org.cleanpipe.subscriptions.resources.sb_unsubscribe
import org.cleanpipe.subscriptions.resources.sb_unsubscribe_message
import org.cleanpipe.subscriptions.resources.sb_unsubscribe_title
import org.cleanpipe.subscriptions.resources.sb_unsubscribed
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.Avatar
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.components.Divider
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.components.ProgressLine
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.components.ScrollAwayHeader
import org.cleanpipe.ui.components.TextPromptDialog
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.menu.VideoMenuSheet
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.platform.PlatformBackHandler
import org.cleanpipe.ui.platform.PlatformFragment
import org.cleanpipe.ui.platform.rememberPlatformContext
import org.cleanpipe.ui.platform.showToast
import org.cleanpipe.ui.shareText
import org.cleanpipe.ui.theme.LibronFontFamily
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.colorfulSmokeBackground
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@Composable
fun SubscriptionsTab(
    activity: PlatformActivity,
    fragment: PlatformFragment,
    onOpenChannels: () -> Unit,
    onOpenImport: () -> Unit,
    onShownKey: Any? = Unit,
    scrollAwayHeader: Boolean = true
) {
    val viewModel: SubscriptionsViewModel = viewModel { SubscriptionsViewModel() }
    LaunchedEffect(onShownKey) {
        viewModel.refreshIfStale()
    }
    ScrollAwayHeader(scrollAwayHeader) {
        SubscriptionsTabContent(viewModel, activity, fragment, onOpenChannels, onOpenImport)
    }
}

@Composable
internal fun SubscriptionsTabContent(
    viewModel: SubscriptionsViewModel,
    activity: PlatformActivity,
    fragment: PlatformFragment,
    onOpenChannels: () -> Unit,
    onOpenImport: () -> Unit
) {
    val host = Subscriptions.host
    val context = rememberPlatformContext()
    val videoActions = host.videoActions
    val state by viewModel.state.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<VideoItem?>(null) }

    val actions = SubscriptionsActions(
        search = { host.openSearch(activity) },
        openChannels = onOpenChannels,
        openChannel = { channel ->
            viewModel.markSeen(channel)
            host.openChannel(activity, channel)
        },
        explore = { host.openExplore(activity) },
        import = onOpenImport,
        refresh = viewModel::refresh,
        videos = VideoRowActions(
            open = { videoActions.open(context, it) },
            menu = { menuFor = it },
            press = videoActions::prefetch,
            openChannel = { videoActions.openChannel(fragment, it) }
        )
    )
    SubscriptionsContent(state, actions)
    VideoMenuSheet(menuFor, fragment, videoActions, onDismiss = { menuFor = null })
}

@Composable
fun ChannelsTab(
    activity: PlatformActivity,
    onBack: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenGroup: (Long?) -> Unit,
    scrollAwayHeader: Boolean = true
) {
    val viewModel: ChannelsViewModel = viewModel {
        ChannelsViewModel(runCatching { createSavedStateHandle() }.getOrElse { SavedStateHandle() })
    }
    ScrollAwayHeader(scrollAwayHeader) {
        ChannelsTabContent(viewModel, activity, onBack, onOpenImport, onOpenGroup)
    }
}

@Composable
internal fun ChannelsTabContent(
    viewModel: ChannelsViewModel,
    activity: PlatformActivity,
    onBack: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenGroup: (Long?) -> Unit
) {
    val host = Subscriptions.host
    val context = rememberPlatformContext()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    var optionsId by rememberSaveable { mutableStateOf<Long?>(null) }
    var groupsId by rememberSaveable { mutableStateOf<Long?>(null) }
    var leaveId by rememberSaveable { mutableStateOf<Long?>(null) }
    fun channelOf(id: Long?): Channel? = id?.let { wanted -> state.all.firstOrNull { it.id == wanted } }

    val actions = ChannelsActions(
        back = onBack,
        importExport = onOpenImport,
        setFilter = viewModel::setFilter,
        setSort = viewModel::setSort,
        selectGroup = viewModel::selectGroup,
        editGroup = { onOpenGroup(it.id) },
        open = { host.openChannel(activity, it) },
        setNotifications = viewModel::setNotifications,
        options = { optionsId = it.id }
    )
    ChannelsContent(state, actions)

    channelOf(optionsId)?.let { channel ->
        ChannelOptionsSheet(
            channel = channel,
            groups = state.groups,
            onDismiss = { optionsId = null },
            onOpen = { host.openChannel(activity, channel) },
            onNotify = { viewModel.setNotifications(channel, it) },
            onGroups = { groupsId = channel.id },
            onShare = { shareText(context, channel.name, channel.url) },
            onUnsubscribe = { leaveId = channel.id }
        )
    }
    channelOf(groupsId)?.let { channel ->
        ChannelGroupsSheet(
            channel = channel,
            groups = state.groups,
            onDismiss = { groupsId = null },
            onChange = { viewModel.setGroups(channel, it) },
            onEdit = { onOpenGroup(it.id) },
            onNewGroup = { onOpenGroup(null) }
        )
    }
    channelOf(leaveId)?.let { channel ->
        ConfirmDialog(
            title = stringResource(Res.string.sb_unsubscribe_title, channel.name),
            message = stringResource(Res.string.sb_unsubscribe_message),
            confirmLabel = stringResource(Res.string.sb_unsubscribe),
            onConfirm = {
                viewModel.unsubscribe(channel)
                scope.launch {
                    showToast(context, getString(Res.string.sb_unsubscribed, channel.name))
                }
            },
            onDismiss = { leaveId = null }
        )
    }
}

@Composable
fun GroupTab(
    groupId: Long? = null,
    onClose: () -> Unit
) {
    val viewModel: GroupViewModel = viewModel(key = "group:$groupId") {
        GroupViewModel(
            SavedStateHandle(
                buildMap {
                    if (groupId != null) put(GroupViewModel.ARG_GROUP_ID, groupId)
                }
            )
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val finished by viewModel.finished.collectAsStateWithLifecycle()
    LaunchedEffect(finished) {
        if (finished) onClose()
    }
    PlatformBackHandler(enabled = state.dirty) {
        if (viewModel.requestClose()) onClose()
    }
    GroupTabContent(viewModel, onClose)
}

@Composable
internal fun GroupTabContent(
    viewModel: GroupViewModel,
    onLeave: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val asking by viewModel.askingToDiscard.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }

    if (state.loaded) {
        GroupContent(
            state = state,
            onClose = { if (viewModel.requestClose()) onLeave() },
            onSave = viewModel::save,
            onDelete = { confirmDelete = true },
            onName = viewModel::setName,
            onToggle = viewModel::toggle
        )
    }
    if (asking) {
        ConfirmDialog(
            title = stringResource(Res.string.sb_discard_title),
            message = stringResource(Res.string.sb_discard_message),
            confirmLabel = stringResource(Res.string.sb_discard),
            onConfirm = onLeave,
            onDismiss = viewModel::stopAsking
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(Res.string.sb_delete_group_title, state.name),
            message = stringResource(Res.string.sb_delete_group_message),
            confirmLabel = stringResource(Res.string.sb_delete),
            onConfirm = viewModel::delete,
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
internal fun GroupContent(
    state: GroupState,
    onClose: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onName: (String) -> Unit,
    onToggle: (Channel) -> Unit
) {
    val colors = LocalUiColors.current
    Column(Modifier.fillMaxSize().colorfulSmokeBackground(colors.page, colors.isDark).imePadding()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp)
        ) {
            IconAction(UiIcons.Close, stringResource(Res.string.sb_close), colors.textPrimary, onClose)
            Text(
                stringResource(if (state.isNew) Res.string.sb_new_group else Res.string.sb_edit_group),
                color = colors.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            )
            if (!state.isNew) {
                IconAction(UiIcons.Remove, stringResource(Res.string.sb_delete_group), colors.textSecondary, onDelete, iconSize = 22.dp)
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.height(44.dp).padding(end = 8.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(44.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(if (state.canSave) colors.accent else colors.chip)
                        .clickable(enabled = state.canSave, role = Role.Button, onClick = onSave)
                        .padding(horizontal = 20.dp)
                ) {
                    Text(
                        stringResource(Res.string.sb_save),
                        color = if (state.canSave) colors.onAccent else colors.textTertiary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        NameField(state.name, onName)
        Text(
            stringResource(Res.string.sb_group_channels_selected, state.selected.size),
            color = colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
        )
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            items(state.channels, key = { it.id }, contentType = { "channel" }) { channel ->
                val checked = channel.id in state.selected
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle(channel) })
                        .padding(start = 16.dp, end = 8.dp)
                ) {
                    Avatar(channel.avatarUrl, channel.name, 40.dp)
                    Text(
                        channel.name,
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 14.dp)
                    )
                    CheckBox(checked)
                }
            }
        }
    }
}

@Composable
private fun NameField(name: String, onName: (String) -> Unit) {
    val colors = LocalUiColors.current
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp)) {
        Text(stringResource(Res.string.sb_name), color = colors.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        BasicTextField(
            value = name,
            onValueChange = onName,
            singleLine = true,
            textStyle = TextStyle(color = colors.textPrimary, fontSize = 16.sp),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (name.isEmpty()) {
                        Text(stringResource(Res.string.sb_name_hint), color = colors.textTertiary, fontSize = 16.sp, maxLines = 1)
                    }
                    field()
                }
            },
            modifier = Modifier
                .padding(top = 6.dp)
                .fillMaxWidth()
                .height(48.dp)
                .shadow(if (focused) 6.dp else 2.dp, RoundedCornerShape(14.dp), clip = false)
                .clip(RoundedCornerShape(14.dp))
                .background(if (focused) colors.sheet else colors.card)
                .onFocusChanged { focused = it.isFocused }
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}

@Composable
fun ImportTab(
    onBack: () -> Unit,
    onPickImport: (ImportSource) -> Unit,
    onPickExport: (suggestedFileName: String) -> Unit,
    scrollAwayHeader: Boolean = true
) {
    val viewModel: ImportViewModel = viewModel { ImportViewModel() }
    ScrollAwayHeader(scrollAwayHeader) {
        ImportTabContent(
            viewModel = viewModel,
            onBack = onBack,
            onPickImport = onPickImport,
            onPickExport = { onPickExport(viewModel.exportFileName) }
        )
    }
}

@Composable
internal fun ImportTabContent(
    viewModel: ImportViewModel,
    onBack: () -> Unit,
    onPickImport: (ImportSource) -> Unit,
    onPickExport: () -> Unit
) {
    val colors = LocalUiColors.current
    val channelCount by viewModel.channelCount.collectAsStateWithLifecycle()
    val following by viewModel.following.collectAsStateWithLifecycle()
    var askLink by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().colorfulSmokeBackground(colors.page, colors.isDark)) {
        ScreenTopBar(stringResource(Res.string.sb_import_title), onBack = onBack)
        if (following) ProgressLine(null)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp)) {
            SectionLabel(stringResource(Res.string.sb_import_section), Modifier.padding(top = 8.dp, bottom = 4.dp))
            ImportRow(
                UiIcons.FileDownload,
                stringResource(Res.string.sb_import_youtube),
                stringResource(Res.string.sb_import_youtube_message)
            ) { onPickImport(ImportSource.YOUTUBE_EXPORT) }
            ImportRow(
                UiIcons.Upload,
                stringResource(Res.string.sb_import_backup),
                stringResource(Res.string.sb_import_backup_message)
            ) { onPickImport(ImportSource.BACKUP) }
            ImportRow(
                UiIcons.Link,
                stringResource(Res.string.sb_import_link),
                stringResource(Res.string.sb_import_link_message),
                enabled = !following
            ) { askLink = true }
            Divider(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
            SectionLabel(stringResource(Res.string.sb_export_section), Modifier.padding(top = 16.dp, bottom = 4.dp))
            ImportRow(
                UiIcons.Download,
                stringResource(Res.string.sb_export),
                if (channelCount > 0) stringResource(Res.string.sb_export_message, channelCount) else stringResource(Res.string.sb_export_message_empty),
                enabled = channelCount > 0
            ) { onPickExport() }
        }
    }

    if (askLink) {
        TextPromptDialog(
            title = stringResource(Res.string.sb_link_title),
            confirmLabel = stringResource(Res.string.sb_follow),
            placeholder = stringResource(Res.string.sb_link_hint),
            onConfirm = viewModel::follow,
            onDismiss = { askLink = false }
        )
    }
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = LocalUiColors.current.textSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun ImportRow(icon: ImageVector, title: String, message: String, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) {
            Icon(icon, contentDescription = null, tint = if (enabled) colors.textPrimary else colors.textTertiary, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, color = if (enabled) colors.textPrimary else colors.textTertiary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(message, fontFamily = LibronFontFamily, color = colors.textSecondary, fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 1.dp))
        }
    }
}
