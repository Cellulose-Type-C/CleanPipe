package org.cleanpipe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
    stripInset: Dp = 8.dp,
    emptyIcon: ImageVector = UiIcons.PlaylistStack,
    emptyIconSize: Dp = 24.dp,
    emptyIconTint: Color? = null,
    containerColor: Color? = null,
    stripColor: Color? = null,
    badgeIcon: ImageVector? = null
) {
    val colors = LocalUiColors.current
    Column(modifier) {
        Box(
            Modifier
                .padding(horizontal = stripInset)
                .fillMaxWidth()
                .height(strip)
                .clip(RoundedCornerShape(topStart = corner, topEnd = corner))
                .background(stripColor ?: colors.stack)
        )
        Spacer(Modifier.height(1.5.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(corner))
                .background(containerColor ?: colors.skeleton)
        ) {
            if (thumbnailUrl != null) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (badgeIcon != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.62f))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            badgeIcon,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.86f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            } else {
                Icon(
                    emptyIcon,
                    contentDescription = null,
                    tint = emptyIconTint ?: colors.textSecondary.copy(alpha = 0.78f),
                    modifier = Modifier.size(emptyIconSize)
                )
            }
        }
    }
}
