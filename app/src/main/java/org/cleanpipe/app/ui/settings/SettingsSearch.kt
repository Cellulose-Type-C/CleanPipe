package org.cleanpipe.app.ui.settings

import android.content.Context
import androidx.annotation.StringRes
import org.cleanpipe.app.MainActivity
import org.cleanpipe.app.R

internal enum class SettingsRoute(@StringRes val titleRes: Int) {
    MAIN(R.string.settings),
    YOUTUBE_ACCOUNT(R.string.youtube_account_settings_title),
    CONTENT(R.string.homepage_content),
    APPEARANCE(R.string.settings_category_appearance_title),
    NOTIFICATIONS(R.string.notifications),
    NOTIFICATION_CHANNELS(R.string.channels),
    VIDEO_AUDIO(R.string.settings_category_video_audio_title),
    DOWNLOADS(R.string.settings_category_downloads_title),
    HISTORY(R.string.settings_category_history_title),
    BACKUP_RESTORE(R.string.settings_category_backup_restore_title),
    ADVANCED(R.string.advanced_settings),
    DEBUG(R.string.settings_category_debug_title)
}

internal data class SettingsSearchItem(
    val route: SettingsRoute,
    val title: String,
    val summary: String?,
    val category: String
)

internal fun buildSettingsSearchIndex(context: Context): List<SettingsSearchItem> {
    fun s(@StringRes id: Int) = context.getString(id)

    /**
     * Some settings summaries end with a "— %s" placeholder for the option currently selected.
     * The index has no selection to fill it with, so drop the placeholder rather than the text.
     */
    fun plainSummary(@StringRes id: Int): String = s(id).replace(Regex("""\s*[-–—]*\s*%\d?\$?[sdf].*$"""), "").trim()

    fun item(route: SettingsRoute, @StringRes title: Int, @StringRes summary: Int? = null) = SettingsSearchItem(route, s(title), summary?.let { plainSummary(it) }, s(route.titleRes))

    return buildList {
        // YouTube Account
        add(item(SettingsRoute.YOUTUBE_ACCOUNT, R.string.youtube_account_sign_in))
        add(item(SettingsRoute.YOUTUBE_ACCOUNT, R.string.youtube_account_diagnostics_title, R.string.youtube_account_diagnostics_summary))

        // Content
        add(item(SettingsRoute.CONTENT, R.string.app_language_title))
        add(item(SettingsRoute.CONTENT, R.string.content_language_title))
        add(item(SettingsRoute.CONTENT, R.string.default_content_country_title))
        add(item(SettingsRoute.CONTENT, R.string.country_filter_mode_title))
        add(item(SettingsRoute.CONTENT, R.string.country_match_language_title, R.string.country_match_language_summary))
        add(item(SettingsRoute.CONTENT, R.string.country_anonymous_search_title, R.string.country_anonymous_search_summary))
        add(item(SettingsRoute.CONTENT, R.string.country_picker_enabled_title, R.string.country_picker_enabled_summary))
        add(item(SettingsRoute.CONTENT, R.string.homeplays_setting_title, R.string.homeplays_setting_summary))
        add(item(SettingsRoute.CONTENT, R.string.home_feed_adaptive_title, R.string.home_feed_adaptive_summary))
        add(item(SettingsRoute.CONTENT, R.string.feed_show_watched_items_title))
        add(item(SettingsRoute.CONTENT, R.string.feed_show_partially_watched_items_title))
        add(item(SettingsRoute.CONTENT, R.string.feed_show_future_items_title))
        add(item(SettingsRoute.CONTENT, R.string.feed_update_threshold_title, R.string.feed_update_threshold_summary))
        add(item(SettingsRoute.CONTENT, R.string.feed_use_dedicated_fetch_method_title, R.string.feed_use_dedicated_fetch_method_summary))
        add(item(SettingsRoute.CONTENT, R.string.feed_fetch_channel_tabs, R.string.feed_fetch_channel_tabs_summary))
        add(item(SettingsRoute.CONTENT, R.string.show_age_restricted_content_title, R.string.show_age_restricted_content_summary))
        add(item(SettingsRoute.CONTENT, R.string.youtube_restricted_mode_enabled_title, R.string.youtube_restricted_mode_enabled_summary))
        add(item(SettingsRoute.CONTENT, R.string.show_comments_title, R.string.show_comments_summary))
        add(item(SettingsRoute.CONTENT, R.string.show_next_and_similar_title))
        add(item(SettingsRoute.CONTENT, R.string.show_channel_tabs, R.string.show_channel_tabs_summary))
        add(item(SettingsRoute.CONTENT, R.string.show_search_suggestions_title, R.string.show_search_suggestions_summary))
        add(item(SettingsRoute.CONTENT, R.string.show_hold_to_append_title, R.string.show_hold_to_append_summary))

        // Appearance
        add(item(SettingsRoute.APPEARANCE, R.string.theme_title))
        add(item(SettingsRoute.APPEARANCE, R.string.night_theme_title, R.string.night_theme_summary))
        add(item(SettingsRoute.APPEARANCE, R.string.accent_color_title))
        add(item(SettingsRoute.APPEARANCE, R.string.colorful_mode_title, R.string.colorful_mode_summary))
        add(item(SettingsRoute.APPEARANCE, R.string.colorful_mode_style_title))
        add(item(SettingsRoute.APPEARANCE, R.string.colorful_mode_intensity_title))
        add(item(SettingsRoute.APPEARANCE, R.string.colorful_mode_video_glow_title, R.string.colorful_mode_video_glow_summary))
        add(item(SettingsRoute.APPEARANCE, R.string.colorful_mode_tab_bg_title, R.string.colorful_mode_tab_bg_summary))
        add(item(SettingsRoute.APPEARANCE, R.string.colorful_mode_surface_tint_title, R.string.colorful_mode_surface_tint_summary))
        add(item(SettingsRoute.APPEARANCE, R.string.image_quality_title, R.string.image_quality_summary))
        add(item(SettingsRoute.APPEARANCE, R.string.list_view_mode))
        add(item(SettingsRoute.APPEARANCE, R.string.show_search_as_youtube_title, R.string.show_search_as_youtube_summary))

        // Notifications
        add(item(SettingsRoute.NOTIFICATIONS, R.string.enable_streams_notifications_title, R.string.enable_streams_notifications_summary))
        add(item(SettingsRoute.NOTIFICATIONS, R.string.streams_notifications_interval_title))
        add(item(SettingsRoute.NOTIFICATIONS, R.string.streams_notifications_network_title))
        add(item(SettingsRoute.NOTIFICATIONS, R.string.channels))

        // Video & Audio
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.default_resolution_title))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.limit_mobile_data_usage_title))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.show_higher_resolutions_title, R.string.show_higher_resolutions_summary))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.default_video_format_title))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.seekbar_preview_thumbnail_title))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.default_audio_format_title))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.prefer_original_audio_title, R.string.prefer_original_audio_summary))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.prefer_descriptive_audio_title, R.string.prefer_descriptive_audio_summary))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.autoplay_title, R.string.autoplay_summary))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.autoplay_next_video_title, R.string.autoplay_next_video_summary))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.auto_queue_title, R.string.auto_queue_summary))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.clear_queue_confirmation_title, R.string.clear_queue_confirmation_summary))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.seek_duration_title))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.use_inexact_seek_title, R.string.use_inexact_seek_summary))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.start_main_player_fullscreen_title, R.string.start_main_player_fullscreen_summary))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.minimize_on_exit_title, R.string.minimize_on_exit_summary))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.sponsorblock_enabled_title, R.string.sponsorblock_enabled_summary))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.sponsorblock_mode_title))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.sponsorblock_categories_title, R.string.sponsorblock_categories_summary))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.show_most_replayed_heatmap_title, R.string.show_most_replayed_heatmap_summary))
        add(item(SettingsRoute.VIDEO_AUDIO, R.string.show_paid_promotion_badge_title, R.string.show_paid_promotion_badge_summary))

        // Downloads
        add(item(SettingsRoute.DOWNLOADS, R.string.download_path_title, R.string.download_path_summary))
        add(item(SettingsRoute.DOWNLOADS, R.string.download_path_audio_title, R.string.download_path_audio_summary))
        add(item(SettingsRoute.DOWNLOADS, R.string.downloads_storage_ask_title, R.string.downloads_storage_ask_summary))
        add(item(SettingsRoute.DOWNLOADS, R.string.downloads_storage_use_saf_title, R.string.downloads_storage_use_saf_summary))
        add(item(SettingsRoute.DOWNLOADS, R.string.settings_file_charset_title))
        add(item(SettingsRoute.DOWNLOADS, R.string.settings_file_replacement_character_title, R.string.settings_file_replacement_character_summary))
        add(item(SettingsRoute.DOWNLOADS, R.string.max_retry_msg, R.string.max_retry_desc))
        add(item(SettingsRoute.DOWNLOADS, R.string.pause_downloads_on_mobile, R.string.pause_downloads_on_mobile_desc))
        add(item(SettingsRoute.DOWNLOADS, R.string.enable_queue_limit, R.string.enable_queue_limit_desc))

        // History
        add(item(SettingsRoute.HISTORY, R.string.enable_watch_history_title, R.string.enable_watch_history_summary))
        add(item(SettingsRoute.HISTORY, R.string.enable_playback_resume_title, R.string.enable_playback_resume_summary))
        add(item(SettingsRoute.HISTORY, R.string.enable_search_history_title, R.string.enable_search_history_summary))
        add(item(SettingsRoute.HISTORY, R.string.enable_playback_state_lists_title, R.string.enable_playback_state_lists_summary))
        add(item(SettingsRoute.HISTORY, R.string.clear_views_history_title, R.string.clear_views_history_summary))
        add(item(SettingsRoute.HISTORY, R.string.clear_search_history_title, R.string.clear_search_history_summary))
        add(item(SettingsRoute.HISTORY, R.string.clear_playback_states_title, R.string.clear_playback_states_summary))
        add(item(SettingsRoute.HISTORY, R.string.metadata_cache_wipe_title, R.string.metadata_cache_wipe_summary))
        add(item(SettingsRoute.HISTORY, R.string.clear_cookie_title, R.string.clear_cookie_summary))

        // Backup & Restore
        add(item(SettingsRoute.BACKUP_RESTORE, R.string.import_data_title, R.string.import_data_summary))
        add(item(SettingsRoute.BACKUP_RESTORE, R.string.export_data_title, R.string.export_data_summary))
        add(item(SettingsRoute.BACKUP_RESTORE, R.string.reset_settings_title, R.string.reset_settings_summary))

        // Advanced
        add(item(SettingsRoute.ADVANCED, R.string.preferred_open_action_settings_title, R.string.preferred_open_action_settings_summary))
        add(item(SettingsRoute.ADVANCED, R.string.use_external_video_player_title, R.string.use_external_video_player_summary))
        add(item(SettingsRoute.ADVANCED, R.string.use_external_audio_player_title))
        add(item(SettingsRoute.ADVANCED, R.string.show_play_with_kodi_title, R.string.show_play_with_kodi_summary))
        add(item(SettingsRoute.ADVANCED, R.string.ignore_hardware_media_buttons_title, R.string.ignore_hardware_media_buttons_summary))

        if (MainActivity.DEBUG) {
            add(item(SettingsRoute.DEBUG, R.string.leakcanary, R.string.enable_leak_canary_summary))
            add(item(SettingsRoute.DEBUG, R.string.show_memory_leaks))
            add(item(SettingsRoute.DEBUG, R.string.enable_disposed_exceptions_title, R.string.enable_disposed_exceptions_summary))
            add(item(SettingsRoute.DEBUG, R.string.show_original_time_ago_title, R.string.show_original_time_ago_summary))
            add(item(SettingsRoute.DEBUG, R.string.show_crash_the_player_title, R.string.show_crash_the_player_summary))
            add(item(SettingsRoute.DEBUG, R.string.check_new_streams))
            add(item(SettingsRoute.DEBUG, R.string.crash_the_app))
            add(item(SettingsRoute.DEBUG, R.string.show_error_snackbar))
            add(item(SettingsRoute.DEBUG, R.string.create_error_notification))
        }
    }
}
