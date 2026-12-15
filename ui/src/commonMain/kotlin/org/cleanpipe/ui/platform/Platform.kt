package org.cleanpipe.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import coil3.Image
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

expect abstract class PlatformContext

expect open class PlatformActivity

expect open class PlatformFragment {
    final override fun equals(other: Any?): Boolean
    final override fun hashCode(): Int
}

expect open class PlatformFragmentActivity

expect open class PlatformIntent

@Composable
expect fun rememberPlatformContext(): PlatformContext

@Composable
expect fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit)

expect fun onlineFlow(context: PlatformContext): Flow<Boolean>

expect fun shareText(context: PlatformContext, subject: String, text: String, chooserTitle: String)

expect fun openWebLink(context: PlatformContext, url: String)

expect fun copyToClipboard(context: PlatformContext, label: String, text: String)

expect fun showToast(context: PlatformContext, message: String, long: Boolean = false)

expect object PlatformLog {
    fun d(tag: String, message: String)
    fun w(tag: String, message: String, throwable: Throwable? = null)
}

expect object PlatformDateFormats {
    fun clockTime(context: PlatformContext, instant: Instant): String
    fun shortDate(context: PlatformContext, date: LocalDate): String
}

expect fun themeAccent(context: PlatformContext): Color

expect suspend fun loadAmbientColor(coilContext: coil3.PlatformContext, url: String): Color?

expect suspend fun loadAmbientSamples(coilContext: coil3.PlatformContext, url: String): IntArray?

expect fun isReducedMotionOrPowerSave(context: PlatformContext): Boolean
