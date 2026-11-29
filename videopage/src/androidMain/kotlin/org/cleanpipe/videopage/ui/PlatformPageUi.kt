package org.cleanpipe.videopage.ui

import android.app.Activity
import android.graphics.Color as AndroidColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.cleanpipe.ui.platform.PlatformActivity

@Composable
internal actual fun KeepScreenOn(enabled: Boolean) {
    val view = LocalView.current
    LaunchedEffect(enabled) { view.keepScreenOn = enabled }
}

@Composable
internal actual fun PageWindowChrome(darkStatusBar: Boolean, fullscreen: Boolean) {
    val activity = LocalContext.current as? Activity ?: return
    val saved = remember { SavedChrome() }
    SideEffect {
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (saved.statusBarColor == null) {
            @Suppress("DEPRECATION")
            saved.statusBarColor = window.statusBarColor
            saved.lightStatusBar = controller.isAppearanceLightStatusBars
        }
        @Suppress("DEPRECATION")
        if (darkStatusBar) {
            window.statusBarColor = AndroidColor.BLACK
            controller.isAppearanceLightStatusBars = false
        } else {
            window.statusBarColor = saved.statusBarColor ?: AndroidColor.BLACK
            controller.isAppearanceLightStatusBars = saved.lightStatusBar
        }
        if (fullscreen) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@Composable
internal actual fun rememberPlatformActivity(): PlatformActivity? = LocalContext.current as? Activity

private class SavedChrome {
    var statusBarColor: Int? = null
    var lightStatusBar: Boolean = false
}
