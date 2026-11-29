package org.cleanpipe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons

/**
 * A playlist's cover with a second card peeking out above it, so it reads as a stack of videos.
 * [modifier] sizes the cover itself; the strip adds [strip] on top.
 */
@Composable
fun PlaylistCover(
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
