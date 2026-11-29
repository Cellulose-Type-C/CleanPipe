package org.cleanpipe.videopage.ui

import androidx.compose.runtime.Composable
import org.cleanpipe.ui.platform.PlatformActivity

@Composable
internal expect fun KeepScreenOn(enabled: Boolean)

@Composable
internal expect fun PageWindowChrome(darkStatusBar: Boolean, fullscreen: Boolean)

@Composable
internal expect fun rememberPlatformActivity(): PlatformActivity?
