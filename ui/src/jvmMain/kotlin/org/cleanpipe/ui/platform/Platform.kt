package org.cleanpipe.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.toBitmap
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import org.cleanpipe.ui.isWebUri
import org.cleanpipe.ui.theme.DEFAULT_ACCENT

actual abstract class PlatformContext {
    companion object Default : PlatformContext()
}

actual open class PlatformActivity {
    companion object Default : PlatformActivity()
}

actual open class PlatformFragment {
    actual final override fun equals(other: Any?): Boolean = super.equals(other)
    actual final override fun hashCode(): Int = super.hashCode()
    companion object Default : PlatformFragment()
}

actual open class PlatformFragmentActivity {
    companion object Default : PlatformFragmentActivity()
}

actual open class PlatformIntent(
    val action: String = "",
    val url: String? = null,
    val extras: Map<String, String> = emptyMap()
)

object DesktopNotifications {
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    fun emit(message: String) {
        _messages.tryEmit(message)
    }
}

object DesktopBackDispatcher {
    private val handlers = CopyOnWriteArrayList<() -> Unit>()

    fun register(handler: () -> Unit): () -> Unit {
        handlers.add(handler)
        return { handlers.remove(handler) }
    }

    fun dispatchBack(): Boolean {
        val last = handlers.lastOrNull() ?: return false
        last()
        return true
    }
}

@Composable
actual fun rememberPlatformContext(): PlatformContext = PlatformContext.Default

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    DisposableEffect(enabled, onBack) {
        val unregister = if (enabled) DesktopBackDispatcher.register(onBack) else null
        onDispose { unregister?.invoke() }
    }
}

actual fun onlineFlow(context: PlatformContext): Flow<Boolean> = flow {
    emit(true)
    while (currentCoroutineContext().isActive) {
        val reachable = runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress("www.youtube.com", 443), 2500)
                true
            }
        }.getOrDefault(false)
        emit(reachable)
        delay(15_000L)
    }
}.distinctUntilChanged().flowOn(Dispatchers.IO)

actual fun shareText(context: PlatformContext, subject: String, text: String, chooserTitle: String) {
    copyToClipboard(context, subject, text)
    DesktopNotifications.emit("Copied link to clipboard")
}

actual fun openWebLink(context: PlatformContext, url: String) {
    if (!isWebUri(url)) return
    val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return
    val desktopOpened = runCatching {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(uri)
            true
        } else {
            false
        }
    }.getOrDefault(false)
    if (!desktopOpened) {
        runCatching { ProcessBuilder("xdg-open", uri.toString()).start() }
    }
}

actual fun copyToClipboard(context: PlatformContext, label: String, text: String) {
    runCatching {
        val clipboard = Toolkit.getDefaultToolkit().systemClipboard
        clipboard.setContents(StringSelection(text), null)
    }
}

actual fun showToast(context: PlatformContext, message: String, long: Boolean) {
    DesktopNotifications.emit(message)
}

actual object PlatformLog {
    actual fun d(tag: String, message: String) {
        println("[$tag] $message")
    }

    actual fun w(tag: String, message: String, throwable: Throwable?) {
        System.err.println("[$tag] $message")
        throwable?.printStackTrace(System.err)
    }
}

actual object PlatformDateFormats {
    private val timeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    private val thisYearFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    private val otherYearFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

    actual fun clockTime(context: PlatformContext, instant: Instant): String =
        timeFormatter.withZone(ZoneId.systemDefault()).format(instant)

    actual fun shortDate(context: PlatformContext, date: LocalDate): String {
        val formatter = if (date.year == LocalDate.now().year) thisYearFormatter else otherYearFormatter
        return formatter.format(date)
    }
}

actual fun themeAccent(context: PlatformContext): Color = DEFAULT_ACCENT

actual suspend fun loadAmbientColor(coilContext: coil3.PlatformContext, url: String): Color? {
    val result = runCatching {
        SingletonImageLoader.get(coilContext).execute(
            ImageRequest.Builder(coilContext)
                .data(url)
                .size(48, 48)
                .build()
        ).image
    }.getOrNull() ?: return null
    val bitmap = result.toBitmap()
    if (bitmap.width <= 0 || bitmap.height <= 0) return null
    var rSum = 0L
    var gSum = 0L
    var bSum = 0L
    var count = 0L
    val stepX = (bitmap.width / 8).coerceAtLeast(1)
    val stepY = (bitmap.height / 8).coerceAtLeast(1)
    var y = 0
    while (y < bitmap.height) {
        var x = 0
        while (x < bitmap.width) {
            val argb = bitmap.getColor(x, y)
            rSum += (argb ushr 16) and 0xFF
            gSum += (argb ushr 8) and 0xFF
            bSum += argb and 0xFF
            count++
            x += stepX
        }
        y += stepY
    }
    if (count == 0L) return null
    val r = (rSum / count) / 255f
    val g = (gSum / count) / 255f
    val b = (bSum / count) / 255f
    val hsv = java.awt.Color.RGBtoHSB((r * 255).toInt(), (g * 255).toInt(), (b * 255).toInt(), null)
    val s = hsv[1].coerceIn(0.10f, 0.42f)
    val v = hsv[2].coerceIn(0.16f, 0.50f)
    val rgb = java.awt.Color.HSBtoRGB(hsv[0], s, v)
    return Color(rgb)
}

actual suspend fun loadAmbientSamples(coilContext: coil3.PlatformContext, url: String): IntArray? {
    val result = runCatching {
        SingletonImageLoader.get(coilContext).execute(
            ImageRequest.Builder(coilContext)
                .data(url)
                .size(48, 48)
                .build()
        ).image
    }.getOrNull() ?: return null
    val bitmap = result.toBitmap()
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return null
    val stepX = (width / 10).coerceAtLeast(1)
    val stepY = (height / 10).coerceAtLeast(1)
    val bottomEdgeStart = (height * 0.55f).toInt()
    val samples = ArrayList<Int>(180)
    var y = 0
    while (y < height) {
        val nearBottomEdge = y >= bottomEdgeStart
        var x = 0
        while (x < width) {
            val pixel = bitmap.getColor(x, y)
            samples.add(pixel)
            // Weight the bottom of the thumbnail like Android does, so the ambient light matches
            // the colours bleeding out from the lower edge of the player.
            if (nearBottomEdge) samples.add(pixel)
            x += stepX
        }
        y += stepY
    }
    return samples.toIntArray()
}

/**
 * Desktop has no power-save mode or animator duration scale to read, so ambient motion is never
 * reduced here.
 */
actual fun isReducedMotionOrPowerSave(context: PlatformContext): Boolean = false
