package org.cleanpipe.subscriptions.ui

import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import org.cleanpipe.subscriptions.Channel
import org.cleanpipe.subscriptions.R
import org.cleanpipe.subscriptions.Subscriptions
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.components.Avatar
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.UiTheme

/** Making a group or changing one: its name and which channels are in it. */
class GroupScreen : ComposeScreen() {
    private val viewModel: GroupViewModel by viewModels()

    /** With unsaved changes, Back asks before leaving. */
    private val askBeforeLeaving = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (viewModel.requestClose()) leave()
        }
    }

    override val theme: UiTheme
        get() = Subscriptions.host.theme

    // Its own bar handling, or a form that should stay put.
    override val hidesHeaderOnScroll: Boolean get() = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, askBeforeLeaving)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect { askBeforeLeaving.isEnabled = it.dirty } }
                launch { viewModel.finished.collect { if (it) close() } }
            }
        }
    }

    private fun leave() {
        askBeforeLeaving.isEnabled = false
        goBack()
    }

    @Composable
    override fun Content() {
        val state by viewModel.state.collectAsStateWithLifecycle()
        val asking by viewModel.askingToDiscard.collectAsStateWithLifecycle()
        var confirmDelete by remember { mutableStateOf(false) }

        if (state.loaded) {
            GroupContent(
                state = state,
                onClose = { if (viewModel.requestClose()) leave() },
                onSave = viewModel::save,
                onDelete = { confirmDelete = true },
                onName = viewModel::setName,
                onToggle = viewModel::toggle
            )
        }
        if (asking) {
            ConfirmDialog(
                title = stringResource(R.string.sb_discard_title),
                message = stringResource(R.string.sb_discard_message),
                confirmLabel = stringResource(R.string.sb_discard),
                onConfirm = ::leave,
                onDismiss = viewModel::stopAsking
            )
        }
        if (confirmDelete) {
            ConfirmDialog(
                title = stringResource(R.string.sb_delete_group_title, state.name),
                message = stringResource(R.string.sb_delete_group_message),
                confirmLabel = stringResource(R.string.sb_delete),
                onConfirm = viewModel::delete,
                onDismiss = { confirmDelete = false }
            )
        }
    }

    companion object {
        /** The editor of the group [groupId], or of a new group when it is null. */
        fun of(groupId: Long?): GroupScreen = GroupScreen().apply {
            arguments = Bundle().apply { if (groupId != null) putLong(GroupViewModel.ARG_GROUP_ID, groupId) }
        }
    }
}

@Composable
private fun GroupContent(
    state: GroupState,
    onClose: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onName: (String) -> Unit,
    onToggle: (Channel) -> Unit
) {
    val colors = LocalUiColors.current
    Column(Modifier.fillMaxSize().background(colors.page).imePadding()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp)
        ) {
            IconAction(UiIcons.Close, stringResource(R.string.sb_close), colors.textPrimary, onClose)
            Text(
                stringResource(if (state.isNew) R.string.sb_new_group else R.string.sb_edit_group),
                color = colors.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            )
            if (!state.isNew) {
                IconAction(UiIcons.Remove, stringResource(R.string.sb_delete_group), colors.textSecondary, onDelete, iconSize = 22.dp)
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.height(44.dp).padding(end = 8.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(if (state.canSave) colors.accent else colors.chip)
                        .clickable(enabled = state.canSave, role = Role.Button, onClick = onSave)
                        .padding(horizontal = 20.dp)
                ) {
                    Text(
                        stringResource(R.string.sb_save),
                        color = if (state.canSave) colors.onAccent else colors.textTertiary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        NameField(state.name, onName)
        Text(
            stringResource(R.string.sb_group_channels_selected, state.selected.size),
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
        Text(stringResource(R.string.sb_name), color = colors.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
                        Text(stringResource(R.string.sb_name_hint), color = colors.textTertiary, fontSize = 16.sp, maxLines = 1)
                    }
                    field()
                }
            },
            modifier = Modifier
                .padding(top = 6.dp)
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.card)
                .then(if (focused) Modifier.border(1.5.dp, colors.accent, RoundedCornerShape(14.dp)) else Modifier)
                .onFocusChanged { focused = it.isFocused }
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}
