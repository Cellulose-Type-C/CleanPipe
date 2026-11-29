package org.cleanpipe.videopage.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import org.cleanpipe.ui.platform.PlatformActivity

/** Optional host hook to sync desktop window fullscreen with the video page fullscreen state. */
val LocalDesktopFullscreenCallback = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
internal actual fun KeepScreenOn(enabled: Boolean) {
    // Desktop displays rely on OS power management; no window flag required.
}

@Composable
internal actual fun PageWindowChrome(darkStatusBar: Boolean, fullscreen: Boolean) {
    val onFullscreen = LocalDesktopFullscreenCallback.current
    LaunchedEffect(fullscreen) {
        onFullscreen(fullscreen)
    }
}

@Composable
internal actual fun rememberPlatformActivity(): PlatformActivity? = PlatformActivity.Default
