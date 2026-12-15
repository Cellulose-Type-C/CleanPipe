package org.cleanpipe.ui.platform

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.util.Log
import android.util.TypedValue
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import org.cleanpipe.ui.isWebUri
import org.cleanpipe.ui.theme.DEFAULT_ACCENT

actual typealias PlatformContext = Context
actual typealias PlatformActivity = Activity
actual typealias PlatformFragment = Fragment
actual typealias PlatformFragmentActivity = FragmentActivity
actual typealias PlatformIntent = Intent

@Composable
actual fun rememberPlatformContext(): PlatformContext = LocalContext.current

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

actual fun onlineFlow(context: PlatformContext): Flow<Boolean> = callbackFlow {
    val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java)
    if (manager == null) {
        trySend(true)
        awaitClose()
        return@callbackFlow
    }
    fun isOnline(): Boolean {
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            trySend(isOnline())
        }

        override fun onLost(network: Network) {
            trySend(isOnline())
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            trySend(isOnline())
        }
    }
    trySend(isOnline())
    val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
    manager.registerNetworkCallback(request, callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
}.distinctUntilChanged()

actual fun shareText(context: PlatformContext, subject: String, text: String, chooserTitle: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .putExtra(Intent.EXTRA_TEXT, text)
    val chooser = Intent.createChooser(send, chooserTitle)
    if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(chooser)
}

actual fun openWebLink(context: PlatformContext, url: String) {
    if (!isWebUri(url)) return
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

actual fun copyToClipboard(context: PlatformContext, label: String, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

actual fun showToast(context: PlatformContext, message: String, long: Boolean) {
    Toast.makeText(context, message, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
}

actual object PlatformLog {
    actual fun d(tag: String, message: String) {
        Log.d(tag, message)
    }

    actual fun w(tag: String, message: String, throwable: Throwable?) {
        if (throwable != null) Log.w(tag, message, throwable) else Log.w(tag, message)
    }
}

actual object PlatformDateFormats {
    actual fun clockTime(context: PlatformContext, instant: Instant): String =
        DateFormat.getTimeFormat(context).format(Date.from(instant))

    actual fun shortDate(context: PlatformContext, date: LocalDate): String {
        val millis = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or
            if (date.year == LocalDate.now().year) DateUtils.FORMAT_NO_YEAR else DateUtils.FORMAT_SHOW_YEAR
        return DateUtils.formatDateTime(context, millis, flags)
    }
}

actual fun themeAccent(context: PlatformContext): Color {
    val value = TypedValue()
    val resolved = context.theme.resolveAttribute(androidx.appcompat.R.attr.colorAccent, value, true)
    return if (resolved && value.type >= TypedValue.TYPE_FIRST_COLOR_INT && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
        Color(value.data)
    } else {
        DEFAULT_ACCENT
    }
}

actual suspend fun loadAmbientColor(coilContext: coil3.PlatformContext, url: String): Color? {
    val result = runCatching {
        SingletonImageLoader.get(coilContext).execute(
            ImageRequest.Builder(coilContext)
                .data(url)
                .allowHardware(false)
                .size(48, 48)
                .build()
        ).image
    }.getOrNull() ?: return null
    val bitmap = result.toBitmap()
    if (bitmap.width <= 0 || bitmap.height <= 0) return null
    val pixel = Bitmap.createScaledBitmap(bitmap, 1, 1, true).getPixel(0, 0)
    val hsv = floatArrayOf(0f, 0f, 0f)
    android.graphics.Color.colorToHSV(pixel, hsv)
    hsv[1] = hsv[1].coerceIn(0.10f, 0.42f)
    hsv[2] = hsv[2].coerceIn(0.16f, 0.50f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

actual suspend fun loadAmbientSamples(coilContext: coil3.PlatformContext, url: String): IntArray? {
    val result = runCatching {
        SingletonImageLoader.get(coilContext).execute(
            ImageRequest.Builder(coilContext)
                .data(url)
                .allowHardware(false)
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
            val pixel = bitmap.getPixel(x, y)
            samples.add(pixel)
            // Weight the bottom half of the thumbnail 2x so Video Page ambient light
            // naturally matches colors bleeding out from the lower edge of the player.
            if (nearBottomEdge) samples.add(pixel)
            x += stepX
        }
        y += stepY
    }
    return samples.toIntArray()
}

actual fun isReducedMotionOrPowerSave(context: PlatformContext): Boolean {
    val powerSave = runCatching {
        context.applicationContext.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
    }.getOrDefault(false)
    if (powerSave) return true
    val animatorScale = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }.getOrDefault(1f)
    return animatorScale == 0f
}
