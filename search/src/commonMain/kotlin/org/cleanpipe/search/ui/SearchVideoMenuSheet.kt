package org.cleanpipe.search.ui

import org.cleanpipe.ui.resources.Res as UiRes
import org.cleanpipe.ui.resources.ui_add_to_play_mode_queue
import org.cleanpipe.ui.resources.ui_add_to_playlist
import org.cleanpipe.ui.resources.ui_close
import org.cleanpipe.ui.resources.ui_download
import org.cleanpipe.ui.resources.ui_listen_with_screen_off
import org.cleanpipe.ui.resources.ui_mark_as_watched
import org.cleanpipe.ui.resources.ui_open_in_browser
import org.cleanpipe.ui.resources.ui_play_in_a_popup
import org.cleanpipe.ui.resources.ui_play_in_play_mode
import org.cleanpipe.ui.resources.ui_share
import org.cleanpipe.ui.resources.ui_show_channel_details
import org.cleanpipe.ui.resources.ui_video_actions

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import org.cleanpipe.ui.platform.rememberPlatformContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.ui.platform.PlatformFragment
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import org.cleanpipe.search.data.Images
import org.cleanpipe.search.ui.theme.LocalSearchColors
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.shareText
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.extractor.stream.StreamInfoItem

/** The video menu on the search screen, in the app's selected theme. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchVideoMenuSheet(
    item: StreamInfoItem?,
    videoActions: VideoActions,
    fragment: PlatformFragment,
    onDismiss: () -> Unit
) {
    if (item == null) return
    val colors = LocalSearchColors.current
    val context = rememberPlatformContext()
    val video = remember(item) { item.toVideoItem() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: (() -> Unit) -> Unit = { afterwards ->
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            afterwards()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.sheet,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 8.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.sheetHandle)
            )
        },
        tonalElevation = 0.dp
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(UiRes.string.ui_video_actions),
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                val closeInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = { close {} },
                    interactionSource = closeInteraction,
                    modifier = Modifier
                        .size(40.dp)
                        .pressScale(closeInteraction, pressedScale = 0.88f)
                ) {
                    Icon(
                        UiIcons.Close,
                        contentDescription = stringResource(UiRes.string.ui_close),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val thumbShape = RoundedCornerShape(10.dp)
                Box(
                    Modifier
                        .size(107.dp, 60.dp)
                        .clip(thumbShape)
                        .background(colors.skeleton)
                        .border(1.dp, colors.divider.copy(alpha = 0.55f), thumbShape)
                ) {
                    if (video.thumbnailUrl != null) {
                        AsyncImage(
                            model = video.thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(60.dp)
                        )
                    }
                }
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
                        Spacer(Modifier.height(3.dp))
                        Text(
                            video.channelName,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            PlayInPlayModeCard(
                accent = colors.accent,
                onAccent = colors.onAccent,
                onClick = { close { videoActions.playInPlayMode(fragment, video) } }
            )
            Spacer(Modifier.height(10.dp))

            MenuRow(UiIcons.Popup, UiRes.string.ui_play_in_a_popup) {
                close { videoActions.playInPopup(fragment, video) }
            }
            HorizontalDivider(
                color = colors.divider,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            if (!video.isLive) {
                MenuRow(UiIcons.Download, UiRes.string.ui_download) {
                    close { videoActions.download(fragment, video) }
                }
            }
            MenuRow(UiIcons.AddToQueue, UiRes.string.ui_add_to_play_mode_queue) {
                close { videoActions.addToQueue(context, video) }
            }
            MenuRow(UiIcons.Save, UiRes.string.ui_add_to_playlist) {
                close { videoActions.saveToPlaylist(fragment, video) }
            }
            MenuRow(UiIcons.Share, UiRes.string.ui_share) {
                close { shareText(context, video.title, video.url) }
            }
            MenuRow(UiIcons.ExternalLink, UiRes.string.ui_open_in_browser) {
                close { videoActions.openInBrowser(context, video) }
            }
            HorizontalDivider(
                color = colors.divider,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            if (!video.isWatched && !video.isLive) {
                MenuRow(UiIcons.Check, UiRes.string.ui_mark_as_watched) {
                    close { videoActions.markAsWatched(context, video) }
                }
            }
            if (!video.channelUrl.isNullOrEmpty()) {
                MenuRow(UiIcons.Person, UiRes.string.ui_show_channel_details) {
                    close { videoActions.openChannel(fragment, video) }
                }
            }
        }
    }
}

@Composable
private fun PlayInPlayModeCard(
    accent: Color,
    onAccent: Color,
    onClick: () -> Unit
) {
    val label = stringResource(UiRes.string.ui_play_in_play_mode)
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .pressScale(interactionSource, pressedScale = 0.97f)
            .clip(RoundedCornerShape(16.dp))
            .background(accent)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            UiIcons.Music,
            contentDescription = null,
            tint = onAccent,
            modifier = Modifier.size(24.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(
                label,
                color = onAccent,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                stringResource(UiRes.string.ui_listen_with_screen_off),
                color = onAccent.copy(alpha = 0.8f),
                fontSize = 12.5.sp,
                lineHeight = 17.sp
            )
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, label: StringResource, onClick: () -> Unit) {
    val colors = LocalSearchColors.current
    val text = stringResource(label)
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .pressScale(interactionSource, pressedScale = 0.985f)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = text,
                onClick = onClick
            )
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text,
            color = colors.textPrimary,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun StreamInfoItem.toVideoItem() = VideoItem(
    serviceId = serviceId,
    url = url,
    title = name,
    channelName = uploaderName.orEmpty(),
    channelUrl = uploaderUrl,
    channelAvatarUrl = Images.avatar(uploaderAvatars),
    thumbnailUrl = Images.thumbnail(thumbnails),
    durationSeconds = duration,
    viewCount = viewCount,
    uploadedText = textualUploadDate,
    streamType = streamType,
    isShort = isShortFormContent
)
