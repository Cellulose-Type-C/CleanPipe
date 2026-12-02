package org.cleanpipe.app.util.external_communication

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.text.TextUtils
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.toBitmap
import java.nio.file.Files
import org.cleanpipe.app.BuildConfig
import org.cleanpipe.app.R
import org.cleanpipe.app.RouterActivity
import org.cleanpipe.app.util.image.ImageStrategy
import org.cleanpipe.extractor.Image

object ShareUtils {
    private val TAG = ShareUtils::class.java.simpleName

    /**
     * Whether the url is an ordinary web one. Urls which come from the server, such as ones in
     * descriptions and comments, can carry any scheme, so only http and https urls are opened:
     * anything planted in a page — another app's deep link, tel:, sms:, market:// — stays closed.
     *
     * @param url the url to check
     * @return whether the url may be handed to [Intent.ACTION_VIEW]
     */
    private fun isWebUrl(url: String?): Boolean {
        if (url == null) {
            return false
        }
        val scheme = Uri.parse(url).scheme
        return "http".equals(scheme, ignoreCase = true) ||
            "https".equals(scheme, ignoreCase = true)
    }

    /**
     * Open an Intent to install an app.
     *
     * This method tries to open the default app market with the package id passed as the
     * second param (a system chooser will be opened if there are multiple markets and no default)
     * and falls back to Google Play Store web URL if no app to handle the market scheme was found.
     *
     * @param context   the context to use
     * @param packageId the package id of the app to be installed
     */
    @JvmStatic
    fun installApp(context: Context, packageId: String) {
        // Try market scheme
        val marketSchemeIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=$packageId")
        ).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!tryOpenIntentInApp(context, marketSchemeIntent)) {
            // Fall back to Google Play Store Web URL (F-Droid can handle it)
            openUrlInApp(context, "https://play.google.com/store/apps/details?id=$packageId")
        }
    }

    /**
     * Open the url with the system default browser. If no browser is installed, falls back to
     * [openAppChooser] (for displaying that no apps are available to handle the action, or
     * possible OEM-related edge cases).
     *
     * @param context the context to use
     * @param url     the url to browse
     */
    @JvmStatic
    fun openUrlInBrowser(context: Context, url: String?) {
        if (!isWebUrl(url)) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Not opening a non-web url: $url")
            }
            return
        }
        // Target a generic http://, so we are sure to get a browser and not e.g. the yt app.
        // Note that this requires the `http` schema to be added to `<queries>` in the manifest.
        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("http://"))

        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        // See https://stackoverflow.com/a/58801285 and `setSelector` documentation
        intent.setSelector(browserIntent)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // No browser is available.
            // Note: there are some situations where modified OEM ROMs have apps that appear
            // to be browsers but are actually app choosers. If starting the Activity fails
            // related to this, opening the system app chooser is still the correct behavior.
            intent.setSelector(null)
            openAppChooser(context, intent, true)
        }
    }

    /**
     * Open a url with the system default app using [Intent.ACTION_VIEW], showing a toast in
     * case of failure.
     *
     * @param context the context to use
     * @param url     the url to open
     */
    @JvmStatic
    fun openUrlInApp(context: Context, url: String?) {
        if (!isWebUrl(url)) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Not opening a non-web url: $url")
            }
            return
        }
        openIntentInApp(
            context,
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /**
     * Open an intent with the system default app.
     *
     * Use [openIntentInApp] to show a toast in case of failure.
     *
     * @param context the context to use
     * @param intent  the intent to open
     * @return true if the intent could be opened successfully, false otherwise
     */
    @JvmStatic
    fun tryOpenIntentInApp(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /**
     * Open an intent with the system default app, showing a toast in case of failure.
     *
     * @param context the context to use
     * @param intent  the intent to open
     */
    @JvmStatic
    fun openIntentInApp(context: Context, intent: Intent) {
        if (!tryOpenIntentInApp(context, intent)) {
            Toast.makeText(context, R.string.no_app_to_open_intent, Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Open the system chooser to launch an intent.
     *
     * @param context         the context to use
     * @param intent          the intent to open
     * @param setTitleChooser set the title "Open with" to the chooser if true, else not
     */
    private fun openAppChooser(
        context: Context,
        intent: Intent,
        setTitleChooser: Boolean
    ) {
        val chooserIntent = Intent(Intent.ACTION_CHOOSER)
        chooserIntent.putExtra(Intent.EXTRA_INTENT, intent)
        chooserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (setTitleChooser) {
            chooserIntent.putExtra(Intent.EXTRA_TITLE, context.getString(R.string.open_with))
        }

        // Avoid opening in NewPipe
        // (Implementation note: if the URL is one for which NewPipe itself
        // is set as handler on Android >= 12, we actually remove the only eligible app
        // for this link, and browsers will not be offered to the user. For that, use
        // `openUrlInBrowser`.)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            chooserIntent.putExtra(
                Intent.EXTRA_EXCLUDE_COMPONENTS,
                arrayOf(ComponentName(context, RouterActivity::class.java))
            )
        }

        // Migrate any clip data and flags from the original intent.
        val permFlags = intent.flags and (
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
            )
        if (permFlags != 0) {
            var targetClipData = intent.clipData
            if (targetClipData == null && intent.data != null) {
                val item = ClipData.Item(intent.data)
                val mimeTypes = if (intent.type != null) {
                    arrayOf(intent.type)
                } else {
                    emptyArray()
                }
                targetClipData = ClipData(null, mimeTypes, item)
            }
            if (targetClipData != null) {
                chooserIntent.clipData = targetClipData
                chooserIntent.addFlags(permFlags)
            }
        }

        try {
            context.startActivity(chooserIntent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.no_app_to_open_intent, Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Open the android share sheet to share a content.
     *
     * @param context         the context to use
     * @param title           the title of the content
     * @param content         the content to share
     * @param imagePreviewUrl the image of the subject
     */
    @JvmStatic
    fun shareText(
        context: Context,
        title: String,
        content: String?,
        imagePreviewUrl: String?
    ) {
        val shareIntent = Intent(Intent.ACTION_SEND)
        shareIntent.type = "text/plain"
        shareIntent.putExtra(Intent.EXTRA_TEXT, content)
        if (!TextUtils.isEmpty(title)) {
            shareIntent.putExtra(Intent.EXTRA_TITLE, title)
            shareIntent.putExtra(Intent.EXTRA_SUBJECT, title)
        }

        // Content preview in the share sheet has been added in Android 10, so it's not needed to
        // set a content preview which will be never displayed
        // See https://developer.android.com/training/sharing/send#adding-rich-content-previews
        // If loading of images has been disabled, don't try to generate a content preview
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            !imagePreviewUrl.isNullOrEmpty() &&
            ImageStrategy.shouldLoadImages()
        ) {
            val clipData = generateClipDataForImagePreview(context, imagePreviewUrl)
            if (clipData != null) {
                shareIntent.clipData = clipData
                shareIntent.flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
        }

        openAppChooser(context, shareIntent, false)
    }

    /**
     * Open the android share sheet to share a content.
     *
     * @param context the context to use
     * @param title   the title of the content
     * @param content the content to share
     * @param images  a set of possible [Image]s of the subject
     */
    @JvmStatic
    fun shareText(
        context: Context,
        title: String,
        content: String?,
        images: List<Image>?
    ) {
        shareText(
            context,
            title,
            content,
            ImageStrategy.choosePreferredImage(images ?: emptyList())
        )
    }

    /**
     * Open the android share sheet to share a content.
     *
     * @param context the context to use
     * @param title   the title of the content
     * @param content the content to share
     */
    @JvmStatic
    fun shareText(context: Context, title: String, content: String?) {
        shareText(context, title, content, "")
    }

    /**
     * Copy the text to clipboard, and indicate to the user whether the operation was completed
     * successfully using a Toast.
     *
     * @param context the context to use
     * @param text    the text to copy
     */
    @JvmStatic
    fun copyToClipboard(context: Context, text: String?) {
        val clipboardManager = ContextCompat.getSystemService(context, ClipboardManager::class.java)

        if (clipboardManager == null) {
            Toast.makeText(context, R.string.permission_denied, Toast.LENGTH_LONG).show()
            return
        }

        try {
            clipboardManager.setPrimaryClip(ClipData.newPlainText(null, text))
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                // Android 13 has its own "copied to clipboard" dialog
                Toast.makeText(context, R.string.msg_copied, Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error when trying to copy text to clipboard", e)
            Toast.makeText(context, R.string.msg_failed_to_copy, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Generate a [ClipData] with the image of the content shared, if it's in the app cache.
     */
    private fun generateClipDataForImagePreview(
        context: Context,
        thumbnailUrl: String
    ): ClipData? {
        return try {
            // Save the image in memory to the application's cache because we need a URI to the
            // image to generate a ClipData which will show the share sheet, and so an image file
            val applicationContext = context.applicationContext
            val loader = SingletonImageLoader.get(context)
            val value = loader.memoryCache?.get(MemoryCache.Key(thumbnailUrl, emptyMap()))

            val cachedBitmap: Bitmap? = if (value != null) {
                value.image.toBitmap()
            } else {
                loader.diskCache?.openSnapshot(thumbnailUrl)?.use { snapshot ->
                    BitmapFactory.decodeFile(snapshot.data.toString())
                }
            }

            if (cachedBitmap == null) {
                return null
            }

            val path = applicationContext.cacheDir.toPath()
                .resolve("android_share_sheet_image_preview.jpg")
            // Any existing file will be overwritten
            Files.newOutputStream(path).use { outputStream ->
                cachedBitmap.compress(Bitmap.CompressFormat.JPEG, 90, outputStream)
            }

            val clipData = ClipData.newUri(
                applicationContext.contentResolver,
                "",
                FileProvider.getUriForFile(
                    applicationContext,
                    "${BuildConfig.APPLICATION_ID}.provider",
                    path.toFile()
                )
            )

            if (BuildConfig.DEBUG) {
                Log.d(TAG, "ClipData successfully generated for Android share sheet: $clipData")
            }
            clipData
        } catch (e: Exception) {
            Log.w(TAG, "Error when setting preview image for share sheet", e)
            null
        }
    }
}
