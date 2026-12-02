package org.cleanpipe.app.settings.migration

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.preference.PreferenceManager
import org.cleanpipe.app.App
import org.cleanpipe.app.MainActivity
import org.cleanpipe.app.R
import org.cleanpipe.app.error.ErrorInfo
import org.cleanpipe.app.error.ErrorUtil
import org.cleanpipe.app.error.UserAction
import org.cleanpipe.app.util.DeviceUtils

/**
 * This class contains the code to migrate the settings from one version to another.
 * Migrations are run automatically when the app is started and the settings version changed.
 *
 * In order to add a migration, follow these steps, given `P` is the previous version:
 * - Add a new `MIGRATION_P_P+1 = Migration(P, P+1) { ... }`
 * - Add `MIGRATION_P_P+1` at the end of [SETTING_MIGRATIONS]
 * - Increment [VERSION]'s value by 1 (so it becomes `P+1`)
 */
object SettingMigrations {
    private val TAG = SettingMigrations::class.java.toString()
    private lateinit var sp: SharedPreferences

    private val MIGRATION_0_1 = object : Migration(0, 1) {
        override fun migrate(context: Context) {
            // We changed the content of the dialog which opens when sharing a link to NewPipe
            // by removing the "open detail page" option.
            // Therefore, show the dialog once again to ensure users need to choose again and are
            // aware of the changed dialog.
            sp.edit()
                .putString(
                    context.getString(R.string.preferred_open_action_key),
                    context.getString(R.string.always_ask_open_action_key)
                )
                .apply()
        }
    }

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(context: Context) {
            // The new application workflow introduced in #2907 allows minimizing videos
            // while playing to do other stuff within the app.
            // For an even better workflow, we minimize a stream when switching the app to play in
            // background.
            // Therefore, set default value to background, if it has not been changed yet.
            val minimizeOnExitKey = context.getString(R.string.minimize_on_exit_key)
            if (sp.getString(minimizeOnExitKey, "") ==
                context.getString(R.string.minimize_on_exit_none_key)
            ) {
                sp.edit()
                    .putString(
                        minimizeOnExitKey,
                        context.getString(R.string.minimize_on_exit_background_key)
                    )
                    .apply()
            }
        }
    }

    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(context: Context) {
            // Storage Access Framework implementation was improved in #5415, allowing the modern
            // and standard way to access folders and files to be used consistently everywhere.
            // We reset the setting to its default value, i.e. "use SAF", since now there are no
            // more issues with SAF and users should use that one instead of the old
            // NoNonsenseFilePicker. Also, there's a bug on FireOS in which SAF open/close
            // dialogs cannot be confirmed with a remote (see #6455).
            sp.edit()
                .putBoolean(
                    context.getString(R.string.storage_use_saf),
                    !DeviceUtils.isFireTv()
                )
                .apply()
        }
    }

    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(context: Context) {
            // Pull request #3546 added support for choosing the type of search suggestions to
            // show, replacing the on-off switch used before, so migrate the previous user choice
            val showSearchSuggestionsKey =
                context.getString(R.string.show_search_suggestions_key)

            val addAllSearchSuggestionTypes = try {
                sp.getBoolean(showSearchSuggestionsKey, true)
            } catch (_: ClassCastException) {
                // just in case it was not a boolean for some reason, let's consider it a "true"
                true
            }

            val showSearchSuggestionsValueList = HashSet<String>()
            if (addAllSearchSuggestionTypes) {
                // if the preference was true, all suggestions will be shown, otherwise none
                showSearchSuggestionsValueList.addAll(
                    context.resources.getStringArray(R.array.show_search_suggestions_value_list)
                )
            }

            sp.edit()
                .putStringSet(showSearchSuggestionsKey, showSearchSuggestionsValueList)
                .apply()
        }
    }

    private val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(context: Context) {
            val brightness = sp.getBoolean("brightness_gesture_control", true)
            val volume = sp.getBoolean("volume_gesture_control", true)

            sp.edit()
                .putString(
                    context.getString(R.string.right_gesture_control_key),
                    context.getString(
                        if (volume) R.string.volume_control_key else R.string.none_control_key
                    )
                )
                .putString(
                    context.getString(R.string.left_gesture_control_key),
                    context.getString(
                        if (brightness) R.string.brightness_control_key else R.string.none_control_key
                    )
                )
                .apply()
        }
    }

    private val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(context: Context) {
            val loadImages = sp.getBoolean("download_thumbnail_key", true)

            sp.edit()
                .putString(
                    context.getString(R.string.image_quality_key),
                    context.getString(
                        if (loadImages) R.string.image_quality_default else R.string.image_quality_none_key
                    )
                )
                .apply()
        }
    }

    // Migrations 6 -> 7 and 7 -> 8 removed kiosk tabs from the configurable main tabs. CleanPipe
    // has fixed tabs, so there is nothing left to migrate; they stay to keep the version chain.
    private val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(context: Context) = Unit
    }

    private val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(context: Context) = Unit
    }

    private val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(context: Context) {
            // Support for courses and podcasts tabs were added.
            // If the user changed the displayed tabs the new ones need to be added to the list
            // of displayed tabs.
            val key = context.getString(R.string.show_channel_tabs_key)
            val enabledTabs = sp.getStringSet(key, null)
            if (enabledTabs != null) {
                val updatedTabs = HashSet(enabledTabs)
                updatedTabs.add(context.getString(R.string.show_channel_tabs_courses))
                updatedTabs.add(context.getString(R.string.show_channel_tabs_podcasts))
                sp.edit().putStringSet(key, updatedTabs).apply()
            }
        }
    }

    private val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(context: Context) {
            // The watch page's "Autoplay" switch got its own setting; carry over what the
            // auto-enqueue switch was set to so nobody silently loses their choice.
            sp.edit()
                .putBoolean(
                    context.getString(R.string.autoplay_next_video_key),
                    sp.getBoolean(context.getString(R.string.auto_queue_key), false)
                )
                .apply()
        }
    }

    private val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(context: Context) {
            // Strict local filtering is now the default so changing Default content country
            // filters out foreign channels consistently.
            val modeKey = context.getString(R.string.country_filter_mode_key)
            val preferKey = context.getString(R.string.country_filter_mode_prefer_key)
            if (preferKey == sp.getString(modeKey, "")) {
                sp.edit()
                    .putString(modeKey, context.getString(R.string.country_filter_mode_strict_key))
                    .apply()
            }
        }
    }

    private val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(context: Context) {
            // Ensure existing installs enable the quick country picker and default to strict
            // local filtering if still on the legacy "prefer" default.
            val pickerKey = context.getString(R.string.country_picker_enabled_key)
            val modeKey = context.getString(R.string.country_filter_mode_key)
            val preferKey = context.getString(R.string.country_filter_mode_prefer_key)
            val editor = sp.edit().putBoolean(pickerKey, true)
            if (preferKey == sp.getString(modeKey, "")) {
                editor.putString(modeKey, context.getString(R.string.country_filter_mode_strict_key))
            }
            editor.apply()
            // Purge poisoned channel country cache entries stored on earlier lookup timeouts.
            context.getSharedPreferences("channel_country_cache", Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        }
    }

    private val MIGRATION_12_13 = object : Migration(12, 13) {
        override fun migrate(context: Context) {
            val autoplayKey = context.getString(R.string.autoplay_key)
            val wifiOnlyKey = context.getString(R.string.autoplay_wifi_key)
            if (wifiOnlyKey == sp.getString(autoplayKey, "")) {
                sp.edit()
                    .putString(autoplayKey, context.getString(R.string.autoplay_always_key))
                    .apply()
            }
        }
    }

    /**
     * List of all implemented migrations.
     *
     * **Append new migrations to the end of the list** to keep it sorted ascending.
     * If not sorted correctly, migrations which depend on each other may fail.
     */
    private val SETTING_MIGRATIONS = arrayOf(
        MIGRATION_0_1,
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
        MIGRATION_7_8,
        MIGRATION_8_9,
        MIGRATION_9_10,
        MIGRATION_10_11,
        MIGRATION_11_12,
        MIGRATION_12_13
    )

    /** Version number for preferences. Must be incremented every time a migration is necessary. */
    private const val VERSION = 13

    @JvmStatic
    internal fun runMigrationsIfNeeded(context: Context) {
        // setup migrations and check if there is something to do
        sp = PreferenceManager.getDefaultSharedPreferences(context)
        val lastPrefVersionKey = context.getString(R.string.last_used_preferences_version)
        val lastPrefVersion = sp.getInt(lastPrefVersionKey, 0)

        // no migration to run, already up to date
        if (App.instance.isFirstRun) {
            sp.edit().putInt(lastPrefVersionKey, VERSION).apply()
            return
        } else if (lastPrefVersion == VERSION) {
            return
        }

        // run migrations
        var currentVersion = lastPrefVersion
        for (currentMigration in SETTING_MIGRATIONS) {
            try {
                if (currentMigration.shouldMigrate(currentVersion)) {
                    if (MainActivity.DEBUG) {
                        Log.d(
                            TAG,
                            "Migrating preferences from version $currentVersion to ${currentMigration.newVersion}"
                        )
                    }
                    currentMigration.migrate(context)
                    currentVersion = currentMigration.newVersion
                }
            } catch (e: Exception) {
                // save the version with the last successful migration and report the error
                sp.edit().putInt(lastPrefVersionKey, currentVersion).apply()
                ErrorUtil.openActivity(
                    context,
                    ErrorInfo(
                        e,
                        UserAction.PREFERENCES_MIGRATION,
                        "Migrating preferences from version $lastPrefVersion to $VERSION. " +
                            "Error at $currentVersion => ${++currentVersion}"
                    )
                )
                return
            }
        }

        // store the current preferences version
        sp.edit().putInt(lastPrefVersionKey, currentVersion).apply()
    }

    internal abstract class Migration(
        val oldVersion: Int,
        val newVersion: Int
    ) {
        /**
         * Returns whether this migration should be run.
         * A migration is necessary if the old version of this migration is lower than or equal to
         * the current settings version.
         */
        fun shouldMigrate(currentVersion: Int): Boolean = oldVersion >= currentVersion

        abstract fun migrate(context: Context)
    }
}
