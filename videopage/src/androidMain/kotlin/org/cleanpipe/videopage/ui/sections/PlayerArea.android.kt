package org.cleanpipe.videopage.ui.sections

import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import org.cleanpipe.videopage.playback.AndroidVideoPlaybackSession
import org.cleanpipe.videopage.playback.VideoPlaybackSession

@OptIn(UnstableApi::class)
@Composable
internal actual fun VideoPlayerSurface(
    player: VideoPlaybackSession,
    modifier: Modifier,
    shutter: @Composable () -> Unit
) {
    val exo = (player as? AndroidVideoPlaybackSession)?.exoPlayer
    if (exo != null) {
        ContentFrame(
            player = exo,
            modifier = modifier,
            surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
            contentScale = ContentScale.Fit,
            keepContentOnReset = false,
            shutter = shutter
        )
    } else {
        shutter()
    }
}
