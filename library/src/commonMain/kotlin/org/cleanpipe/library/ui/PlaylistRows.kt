package org.cleanpipe.library.ui

import org.cleanpipe.library.resources.Res
import org.cleanpipe.library.resources.lb_videos

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.library.PlaylistSummary
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.components.MenuItem
import org.cleanpipe.ui.components.PlaylistCover
import org.cleanpipe.ui.theme.LocalUiColors

/** A playlist row: cover, name, size. Long press opens [menu]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlaylistRow(playlist: PlaylistSummary, onOpen: () -> Unit, menu: List<MenuItem>) {
    val colors = LocalUiColors.current
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    role = Role.Button,
                    onLongClick = { if (menu.isNotEmpty()) menuOpen = true },
                    onClick = onOpen
                )
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            PlaylistCover(playlist.thumbnailUrl, Modifier.size(width = 100.dp, height = 60.dp))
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
                        pluralStringResource(Res.plurals.lb_videos, it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), Formats.compactCount(it))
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
