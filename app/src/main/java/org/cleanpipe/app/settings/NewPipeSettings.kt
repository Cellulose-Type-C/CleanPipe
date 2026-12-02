/*
 * Created by k3b on 07.01.2016.
 *
 * Copyright (C) Christian Schabesberger 2015 <chris.schabesberger@mailbox.org>
 * NewPipeSettings.kt is part of NewPipe.
 *
 * NewPipe is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * NewPipe is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with NewPipe.  If not, see <http://www.gnu.org/licenses/>.
 */

package org.cleanpipe.app.settings

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Environment
import androidx.annotation.StringRes
import androidx.preference.PreferenceManager
import java.io.File
import org.cleanpipe.app.App
import org.cleanpipe.app.BuildConfig
import org.cleanpipe.app.R
import org.cleanpipe.app.settings.migration.MigrationManager
import org.cleanpipe.app.util.DeviceUtils
import org.cleanpipe.extractor.utils.Utils.isNullOrEmpty

/** Helper class for global settings. */
object NewPipeSettings {
    private const val LAST_PREFERENCES_VERSION_KEY = "last_preferences_version"

    @JvmStatic
    fun initSettings(context: Context) {
        // first run migrations, then setDefaultValues, since the latter requires the correct types
        MigrationManager.runMigrationsIfNeeded(context)

        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        if (prefs.getInt(LAST_PREFERENCES_VERSION_KEY, -1) != BuildConfig.VERSION_CODE) {
            prefs.edit().putInt(LAST_PREFERENCES_VERSION_KEY, BuildConfig.VERSION_CODE).apply()
        }

        saveDefaultVideoDownloadDirectory(context)
        saveDefaultAudioDownloadDirectory(context)

        disableMediaTunnelingIfNecessary(context)
    }

    @JvmStatic
    internal fun saveDefaultVideoDownloadDirectory(context: Context) {
        saveDefaultDirectory(
            context,
            R.string.download_path_video_key,
            Environment.DIRECTORY_MOVIES
        )
    }

    @JvmStatic
    internal fun saveDefaultAudioDownloadDirectory(context: Context) {
        saveDefaultDirectory(
            context,
            R.string.download_path_audio_key,
            Environment.DIRECTORY_MUSIC
        )
    }

    private fun saveDefaultDirectory(
        context: Context,
        keyID: Int,
        defaultDirectoryName: String
    ) {
        if (!useStorageAccessFramework(context)) {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val key = context.getString(keyID)
            val downloadPath = prefs.getString(key, null)
            if (!isNullOrEmpty(downloadPath)) {
                return
            }

            prefs.edit()
                .putString(key, getNewPipeChildFolderPathForDir(getDir(defaultDirectoryName)))
                .apply()
        }
    }

    @JvmStatic
    fun getDir(defaultDirectoryName: String): File = File(Environment.getExternalStorageDirectory(), defaultDirectoryName)

    private fun getNewPipeChildFolderPathForDir(dir: File): String = File(dir, "NewPipe").toURI().toString()

    @JvmStatic
    fun useStorageAccessFramework(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return true
        } else if (DeviceUtils.isFireTv()) {
            // There's a FireOS bug which prevents SAF open/close dialogs from being confirmed with
            // a remote (see #6455).
            return false
        }

        val key = context.getString(R.string.storage_use_saf)
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getBoolean(key, true)
    }

    private fun showSearchSuggestions(
        context: Context,
        sharedPreferences: SharedPreferences,
        @StringRes key: Int
    ): Boolean {
        val enabledSearchSuggestions = sharedPreferences.getStringSet(
            context.getString(R.string.show_search_suggestions_key),
            null
        )

        return if (enabledSearchSuggestions == null) {
            true // defaults to true
        } else {
            enabledSearchSuggestions.contains(context.getString(key))
        }
    }

    @JvmStatic
    fun showLocalSearchSuggestions(
        context: Context,
        sharedPreferences: SharedPreferences
    ): Boolean = showSearchSuggestions(
        context,
        sharedPreferences,
        R.string.show_local_search_suggestions_key
    )

    @JvmStatic
    fun showRemoteSearchSuggestions(
        context: Context,
        sharedPreferences: SharedPreferences
    ): Boolean = showSearchSuggestions(
        context,
        sharedPreferences,
        R.string.show_remote_search_suggestions_key
    )

    private fun disableMediaTunnelingIfNecessary(context: Context) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val disabledTunnelingKey = context.getString(R.string.disable_media_tunneling_key)
        val disabledTunnelingAutomaticallyKey =
            context.getString(R.string.disabled_media_tunneling_automatically_key)
        val blacklistVersionKey =
            context.getString(R.string.media_tunneling_device_blacklist_version)

        val lastMediaTunnelingUpdate = prefs.getInt(blacklistVersionKey, 0)
        val wasDeviceBlacklistUpdated =
            DeviceUtils.MEDIA_TUNNELING_DEVICE_BLACKLIST_VERSION != lastMediaTunnelingUpdate
        val wasMediaTunnelingEnabledByUser =
            prefs.getInt(disabledTunnelingAutomaticallyKey, -1) == 0 &&
                !prefs.getBoolean(disabledTunnelingKey, false)

        if (App.instance.isFirstRun ||
            (wasDeviceBlacklistUpdated && !wasMediaTunnelingEnabledByUser)
        ) {
            setMediaTunneling(context)
        }
    }

    /**
     * Check if device does not support media tunneling
     * and disable that exoplayer feature if necessary.
     * @see DeviceUtils.shouldSupportMediaTunneling
     */
    @JvmStatic
    fun setMediaTunneling(context: Context) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        if (!DeviceUtils.shouldSupportMediaTunneling()) {
            prefs.edit()
                .putBoolean(context.getString(R.string.disable_media_tunneling_key), true)
                .putInt(
                    context.getString(R.string.disabled_media_tunneling_automatically_key),
                    1
                )
                .putInt(
                    context.getString(R.string.media_tunneling_device_blacklist_version),
                    DeviceUtils.MEDIA_TUNNELING_DEVICE_BLACKLIST_VERSION
                )
                .apply()
        } else {
            prefs.edit()
                .putInt(
                    context.getString(R.string.media_tunneling_device_blacklist_version),
                    DeviceUtils.MEDIA_TUNNELING_DEVICE_BLACKLIST_VERSION
                )
                .apply()
        }
    }
}
