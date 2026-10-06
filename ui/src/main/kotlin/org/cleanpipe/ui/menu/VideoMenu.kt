package org.cleanpipe.ui.menu

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import kotlinx.coroutines.launch
import org.cleanpipe.ui.R
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.shareText
import org.cleanpipe.ui.components.Avatar
import org.cleanpipe.ui.components.Divider
import org.cleanpipe.ui.components.VideoThumbnail
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons

/** An entry a screen adds to the video menu for its own list, such as "Remove from history". */
class VideoMenuEntry(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/**
 * The menu of a video, as a bottom sheet: which video it is for, the ways to play or keep it, and
 * its channel. Screens add their own [extraEntries] at the top. Shown while [video] is not null.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoMenuSheet(
    video: VideoItem?,
    fragment: Fragment,
    actions: VideoActions,
    onDismiss: () -> Unit,
    extraEntries: @Composable (VideoItem) -> List<VideoMenuEntry> = { emptyList() }
) {
    if (video == null) return
    val colors = LocalUiColors.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    // Dialogs a choice opens (playlists, download) appear once the sheet is gone.
    fun choose(action: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            action()
        }
    }

    val entries = buildList {
        addAll(extraEntries(video))
        add(VideoMenuEntry(UiIcons.Background, stringResource(R.string.ui_play_in_background)) { actions.playInBackground(fragment, video) })
        add(VideoMenuEntry(UiIcons.Popup, stringResource(R.string.ui_play_in_popup)) { actions.playInPopup(fragment, video) })
        add(VideoMenuEntry(UiIcons.AddToQueue, stringResource(R.string.ui_add_to_queue)) { actions.addToQueue(context, video) })
        add(VideoMenuEntry(UiIcons.Save, stringResource(R.string.ui_save_to_playlist)) { actions.saveToPlaylist(fragment, video) })
        if (!video.isLive) {
            add(VideoMenuEntry(UiIcons.Download, stringResource(R.string.ui_download)) { actions.download(fragment, video) })
        }
        add(VideoMenuEntry(UiIcons.Share, stringResource(R.string.ui_share)) { shareText(context, video.title, video.url) })
        if (!video.isWatched && !video.isLive) {
            add(VideoMenuEntry(UiIcons.Check, stringResource(R.string.ui_mark_as_watched)) { actions.markAsWatched(context, video) })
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
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                VideoThumbnail(video.copy(progress = 0f), Modifier.size(107.dp, 60.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        video.title,
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (video.channelName.isNotBlank()) {
                        Text(
                            video.channelName,
                            color = colors.textSecondary,
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
            Divider(Modifier.padding(bottom = 4.dp))
            entries.forEach { entry ->
                MenuRow(entry.label, onClick = { choose(entry.onClick) }) {
                    Icon(entry.icon, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(22.dp))
                }
            }
            if (!video.channelUrl.isNullOrEmpty()) {
                Divider(Modifier.padding(vertical = 4.dp))
                MenuRow(stringResource(R.string.ui_go_to_channel), onClick = { choose { actions.openChannel(fragment, video) } }) {
                    Avatar(video.channelAvatarUrl, video.channelName, 22.dp)
                }
            }
        }
    }
}

@Composable
private fun MenuRow(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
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
        icon()
        Text(label, color = colors.textPrimary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
