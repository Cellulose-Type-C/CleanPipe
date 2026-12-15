package org.cleanpipe.library.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.library.PlaylistSummary
import org.cleanpipe.library.resources.Res
import org.cleanpipe.library.resources.lb_videos
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.components.CleanDropdownMenu
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.components.MenuItem
import org.cleanpipe.ui.components.PlaylistCover
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.resources.Res as UiRes
import org.cleanpipe.ui.resources.ui_more_options
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal val LIBRARY_CARD_WIDTH = 148.dp
internal val LIBRARY_CARD_HEIGHT = 88.dp

/** A stacked-card row in the Library list (Watch later, Loved videos, Playlists, Downloads). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LibraryCollectionRow(
    title: String,
    thumbnailUrl: String?,
    onOpen: () -> Unit,
    subtitle: String? = null,
    menu: List<MenuItem> = emptyList(),
    emptyIcon: ImageVector = UiIcons.PlaylistStack,
    emptyIconSize: Dp = 26.dp,
    emptyIconTint: Color? = null,
    containerColor: Color? = null,
    stripColor: Color? = null,
    badgeIcon: ImageVector? = null
) {
    val colors = LocalUiColors.current
    var menuOpen by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.985f)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onLongClick = { if (menu.isNotEmpty()) menuOpen = true },
                onClick = onOpen
            )
            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
    ) {
        PlaylistCover(
            thumbnailUrl = thumbnailUrl,
            modifier = Modifier.size(width = LIBRARY_CARD_WIDTH, height = LIBRARY_CARD_HEIGHT),
            corner = 10.dp,
            strip = 5.dp,
            stripInset = 10.dp,
            emptyIcon = emptyIcon,
            emptyIconSize = emptyIconSize,
            emptyIconTint = emptyIconTint,
            containerColor = containerColor,
            stripColor = stripColor,
            badgeIcon = badgeIcon
        )
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = colors.textPrimary.copy(alpha = 0.90f),
                fontSize = 16.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    subtitle,
                    color = colors.textSecondary.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
        if (menu.isNotEmpty()) {
            Box {
                IconAction(
                    UiIcons.MoreHoriz,
                    stringResource(UiRes.string.ui_more_options),
                    colors.textSecondary.copy(alpha = 0.82f),
                    onClick = { menuOpen = true },
                    size = 40.dp,
                    iconSize = 20.dp
                )
                CleanDropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false }
                ) {
                    menu.forEach { item ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    item.label,
                                    color = colors.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            onClick = {
                                menuOpen = false
                                item.onClick()
                            }
                        )
                    }
                }
            }
        }
    }
}

/** A playlist row: stacked cover, name, uploader/count, and overflow menu. */
@Composable
internal fun PlaylistRow(playlist: PlaylistSummary, onOpen: () -> Unit, menu: List<MenuItem>) {
    val details = listOfNotNull(
        playlist.bookmark?.uploader?.takeIf { it.isNotBlank() },
        playlist.videoCount.takeIf { it >= 0 }?.let {
            pluralStringResource(
                Res.plurals.lb_videos,
                it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                Formats.compactCount(it)
            )
        }
    ).joinToString(" · ")
    LibraryCollectionRow(
        title = playlist.name,
        thumbnailUrl = playlist.thumbnailUrl,
        onOpen = onOpen,
        subtitle = details.ifEmpty { null },
        menu = menu,
        emptyIcon = UiIcons.PlaylistStack,
        badgeIcon = UiIcons.PlaylistStack
    )
}
