package org.cleanpipe.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okio.Path.Companion.toOkioPath
import org.cleanpipe.desktop.data.DesktopPaths
import org.cleanpipe.desktop.network.DesktopDownloader
import org.cleanpipe.desktop.ui.DesktopAppShell
import org.cleanpipe.ui.platform.DesktopBackDispatcher
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.playback.PlaybackEngine

fun main() {
    val services = DesktopAppServices.instance
    services.init()

    SingletonImageLoader.setSafe { context ->
        ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { DesktopDownloader.client }))
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(DesktopPaths.imageCacheDir.toOkioPath())
                    .maxSizeBytes(128L * 1024 * 1024)
                    .build()
            }
            .build()
    }

    application {
        var isFullscreen by remember { mutableStateOf(false) }
        val windowState = rememberWindowState(width = 1280.dp, height = 840.dp)
        val placement = if (isFullscreen) WindowPlacement.Fullscreen else WindowPlacement.Floating

        if (windowState.placement != placement) {
            windowState.placement = placement
        }

        DisposableEffect(Unit) {
            onDispose { services.shutdown() }
        }

        Window(
            onCloseRequest = {
                services.shutdown()
                exitApplication()
            },
            state = windowState,
            title = "CleanPipe",
            onKeyEvent = { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    if (isFullscreen) {
                        isFullscreen = false
                        VideoPage.handleBack()
                        true
                    } else if (DesktopBackDispatcher.dispatchBack()) {
                        true
                    } else if (VideoPage.handleBack()) {
                        true
                    } else {
                        services.navigator.pop()
                    }
                } else if (event.type == KeyEventType.KeyDown &&
                    event.key == Key.MediaPlayPause
                ) {
                    val session = PlaybackEngine.existingSession()
                    if (session != null) {
                        if (session.playWhenReady) session.pause() else session.play()
                        true
                    } else false
                } else {
                    false
                }
            }
        ) {
            DesktopAppShell(
                services = services,
                onFullscreenChanged = { fs -> isFullscreen = fs }
            )
        }
    }
}
