package org.cleanpipe.app.download

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.documentfile.provider.DocumentFile
import androidx.preference.PreferenceManager
import java.io.File
import java.io.IOException
import java.net.URI
import org.cleanpipe.app.R
import org.cleanpipe.app.streams.io.StoredDirectoryHelper

/**
 * The folder that downloads are saved in. It is chosen once and kept: the settings keys are the
 * ones the download manager reads, so the folder is also the one it uses to find its files.
 */
object DownloadFolder {
    private fun key(context: Context, audio: Boolean) = context.getString(if (audio) R.string.download_path_audio_key else R.string.download_path_video_key)

    private fun tag(audio: Boolean) = if (audio) DownloadCoordinator.TAG_AUDIO else DownloadCoordinator.TAG_VIDEO

    /**
     * Rejects `file://` URIs that resolve inside the app's private data directories
     * (`dataDir`, `filesDir`, `cacheDir`, `noBackupFilesDir`, `codeCacheDir`).
     */
    private fun isPrivateAppFileUri(context: Context, uri: Uri): Boolean {
        if (!ContentResolver.SCHEME_FILE.equals(uri.scheme, ignoreCase = true)) {
            return false
        }
        val targetPath = runCatching {
            File(URI.create(uri.toString())).canonicalPath
        }.getOrElse {
            return true
        }
        val privateRoots = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                add(context.dataDir)
            } else {
                context.filesDir.parentFile?.let { add(it) }
            }
            add(context.filesDir)
            add(context.cacheDir)
            add(context.noBackupFilesDir)
            add(context.codeCacheDir)
        }.mapNotNull { runCatching { it.canonicalPath }.getOrNull() }

        return privateRoots.any { root ->
            targetPath == root || targetPath.startsWith("$root${File.separator}")
        }
    }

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
        val uri = Uri.parse(saved)
        if (isPrivateAppFileUri(app, uri)) return null
        return try {
            StoredDirectoryHelper(app, uri, tag(audio))
                .takeUnless { it.isInvalidSafStorage || !it.canWrite() }
        } catch (error: IOException) {
            null
        } catch (error: SecurityException) {
            null
        } catch (error: IllegalArgumentException) {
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
        if (isPrivateAppFileUri(app, folder)) return null
        val directory = try {
            // Takes the permission to the folder for good, so it still works after a restart
            StoredDirectoryHelper(app, folder, tag(audio))
        } catch (error: IOException) {
            return null
        } catch (error: IllegalArgumentException) {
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
