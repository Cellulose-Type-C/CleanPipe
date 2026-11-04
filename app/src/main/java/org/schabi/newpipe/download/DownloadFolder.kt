package org.schabi.newpipe.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.preference.PreferenceManager
import java.io.IOException
import org.schabi.newpipe.R
import org.schabi.newpipe.streams.io.StoredDirectoryHelper
import us.shandian.giga.service.DownloadManager

/**
 * The folder that downloads are saved in. It is chosen once and kept: the settings keys are the
 * ones the download manager reads, so the folder is also the one it uses to find its files.
 */
object DownloadFolder {
    private fun key(context: Context, audio: Boolean) = context.getString(if (audio) R.string.download_path_audio_key else R.string.download_path_video_key)

    private fun tag(audio: Boolean) = if (audio) DownloadManager.TAG_AUDIO else DownloadManager.TAG_VIDEO

    /** The intent that asks for the folder. */
    @JvmStatic
    fun picker(context: Context): Intent = StoredDirectoryHelper.getPicker(context)

    /**
     * The saved folder, or null when none was chosen, or when the access to it is gone, such as when
     * the user cleared it in the settings of Android. Audio can have a folder of its own, set in the
     * settings; otherwise it goes in the folder of the videos.
     */
    @JvmStatic
    fun open(context: Context, audio: Boolean): StoredDirectoryHelper? {
        // The folder is kept by the footer box, which must not hold on to a screen
        val app = context.applicationContext
        val preferences = PreferenceManager.getDefaultSharedPreferences(app)
        val saved = preferences.getString(key(app, audio), null)?.takeIf { it.isNotBlank() }
            ?: preferences.getString(key(app, false), null)?.takeIf { it.isNotBlank() }
            ?: return null
        return try {
            StoredDirectoryHelper(app, Uri.parse(saved), tag(audio))
                .takeUnless { it.isInvalidSafStorage || !it.canWrite() }
        } catch (error: IOException) {
            null
        } catch (error: SecurityException) {
            null
        }
    }

    /**
     * Keeps the folder that the picker returned, for the kind of file it was asked for, and for the
     * other kind too if that has no folder yet.
     *
     * @return the folder, or null when it cannot be written to
     */
    @JvmStatic
    fun remember(context: Context, folder: Uri, audio: Boolean): StoredDirectoryHelper? {
        val app = context.applicationContext
        val directory = try {
            // Takes the permission to the folder for good, so it still works after a restart
            StoredDirectoryHelper(app, folder, tag(audio))
        } catch (error: IOException) {
            return null
        }
        if (!directory.canWrite()) return null
        val preferences = PreferenceManager.getDefaultSharedPreferences(app)
        val editor = preferences.edit().putString(key(app, audio), folder.toString())
        if (preferences.getString(key(app, !audio), null).isNullOrBlank()) {
            editor.putString(key(app, !audio), folder.toString())
        }
        editor.apply()
        return directory
    }

    /** The name of the folder to show to people. */
    @JvmStatic
    fun displayName(context: Context, directory: StoredDirectoryHelper): String = DocumentFile.fromTreeUri(context, directory.uri)?.name
        ?: directory.uri.lastPathSegment
        ?: directory.uri.toString()
}
