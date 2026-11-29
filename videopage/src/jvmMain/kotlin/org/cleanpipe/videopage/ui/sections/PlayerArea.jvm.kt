package org.cleanpipe.videopage.ui.sections

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import org.cleanpipe.videopage.playback.VideoPlaybackSession
import org.cleanpipe.videopage.playback.VlcVideoPlaybackSession

@Composable
internal actual fun VideoPlayerSurface(
    player: VideoPlaybackSession,
    modifier: Modifier,
    shutter: @Composable () -> Unit
) {
    val vlc = player as? VlcVideoPlaybackSession
    if (vlc == null) {
        shutter()
        return
    }
    val frame by vlc.videoFrame.collectAsState()
    val rendered by vlc.hasRenderedFirstFrame.collectAsState()
    val current = frame
    if (current != null && rendered) {
        Image(
            bitmap = current,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.Medium,
            modifier = modifier.background(Color.Black)
        )
    } else {
        shutter()
    }
}
