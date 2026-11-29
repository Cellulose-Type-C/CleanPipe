package org.cleanpipe.ui.menu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.AppSheet
import org.cleanpipe.ui.components.Avatar
import org.cleanpipe.ui.components.Divider
import org.cleanpipe.ui.components.VideoThumbnail
import org.cleanpipe.ui.platform.PlatformFragment
import org.cleanpipe.ui.platform.rememberPlatformContext
import org.cleanpipe.ui.resources.Res
import org.cleanpipe.ui.resources.ui_add_to_play_mode_queue
import org.cleanpipe.ui.resources.ui_download
import org.cleanpipe.ui.resources.ui_go_to_channel
import org.cleanpipe.ui.resources.ui_mark_as_watched
import org.cleanpipe.ui.resources.ui_play_in_play_mode
import org.cleanpipe.ui.resources.ui_play_in_popup
import org.cleanpipe.ui.resources.ui_save_to_playlist
import org.cleanpipe.ui.resources.ui_share
import org.cleanpipe.ui.shareText
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.jetbrains.compose.resources.stringResource

/** An entry a screen adds to the video menu for its own list, such as "Remove from history". */
class VideoMenuEntry(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/**
 * The menu of a video, as a bottom sheet: which video it is for, the ways to play or keep it, and
 * its channel. Screens add their own [extraEntries] at the top. Shown while [video] is not null.
 */
@Composable
fun VideoMenuSheet(
    video: VideoItem?,
    fragment: PlatformFragment,
    actions: VideoActions,
    onDismiss: () -> Unit,
    extraEntries: @Composable (VideoItem) -> List<VideoMenuEntry> = { emptyList() }
) {
    if (video == null) return
    val colors = LocalUiColors.current
    val context = rememberPlatformContext()
    val entries = buildList {
        addAll(extraEntries(video))
        add(VideoMenuEntry(UiIcons.Background, stringResource(Res.string.ui_play_in_play_mode)) { actions.playInPlayMode(fragment, video) })
        add(VideoMenuEntry(UiIcons.Popup, stringResource(Res.string.ui_play_in_popup)) { actions.playInPopup(fragment, video) })
        add(VideoMenuEntry(UiIcons.AddToQueue, stringResource(Res.string.ui_add_to_play_mode_queue)) { actions.addToQueue(context, video) })
        add(VideoMenuEntry(UiIcons.Save, stringResource(Res.string.ui_save_to_playlist)) { actions.saveToPlaylist(fragment, video) })
        if (!video.isLive) {
            add(VideoMenuEntry(UiIcons.Download, stringResource(Res.string.ui_download)) { actions.download(fragment, video) })
        }
        add(VideoMenuEntry(UiIcons.Share, stringResource(Res.string.ui_share)) { shareText(context, video.title, video.url) })
        if (!video.isWatched && !video.isLive) {
            add(VideoMenuEntry(UiIcons.Check, stringResource(Res.string.ui_mark_as_watched)) { actions.markAsWatched(context, video) })
        }
    }

    AppSheet(onDismiss) { choose ->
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
            MenuRow(stringResource(Res.string.ui_go_to_channel), onClick = { choose { actions.openChannel(fragment, video) } }) {
                Avatar(video.channelAvatarUrl, video.channelName, 22.dp)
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
