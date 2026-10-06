package org.cleanpipe.library.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import org.cleanpipe.library.PlaylistSummary
import org.cleanpipe.library.R
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.components.MenuItem
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons

/**
 * A playlist's cover with a second card peeking out above it, so it reads as a stack of videos.
 * [modifier] sizes the cover itself; the strip adds [strip] on top.
 */
@Composable
internal fun PlaylistCover(
    thumbnailUrl: String?,
    modifier: Modifier,
    corner: Dp = 8.dp,
    strip: Dp = 5.dp,
    stripInset: Dp = 8.dp
) {
    val colors = LocalUiColors.current
    Column(modifier) {
        Box(
            Modifier
                .padding(horizontal = stripInset)
                .fillMaxWidth()
                .height(strip)
                .clip(RoundedCornerShape(topStart = corner, topEnd = corner))
                .background(colors.stack)
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(corner)).background(colors.skeleton)
        ) {
            if (thumbnailUrl != null) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(UiIcons.PlaylistStack, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(24.dp))
            }
        }
    }
}

/**
 * A playlist in the Library: its cover, name and size. A long press offers [menu].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlaylistRow(playlist: PlaylistSummary, onOpen: () -> Unit, menu: List<MenuItem>) {
    val colors = LocalUiColors.current
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    role = Role.Button,
                    onLongClick = { if (menu.isNotEmpty()) menuOpen = true },
                    onClick = onOpen
                )
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            PlaylistCover(playlist.thumbnailUrl, Modifier.size(width = 107.dp, height = 65.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    playlist.name,
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val details = listOfNotNull(
                    playlist.bookmark?.uploader?.takeIf { it.isNotBlank() },
                    playlist.videoCount.takeIf { it >= 0 }?.let {
                        pluralStringResource(R.plurals.lb_videos, it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), Formats.compactCount(it))
                    }
                ).joinToString(" · ")
                if (details.isNotEmpty()) {
                    Text(
                        details,
                        color = colors.textSecondary,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            containerColor = colors.sheet,
            shape = RoundedCornerShape(12.dp)
        ) {
            menu.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.label, color = colors.textPrimary, fontSize = 15.sp) },
                    onClick = {
                        menuOpen = false
                        item.onClick()
                    }
                )
            }
        }
    }
}
