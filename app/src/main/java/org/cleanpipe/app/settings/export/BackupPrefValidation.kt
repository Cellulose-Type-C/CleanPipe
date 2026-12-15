package org.cleanpipe.app.settings.export

import android.content.SharedPreferences

/**
 * What a restored backup may write into the default preferences: the key allowlist
 * and the expected type of every non-String preference.
 *
 * The allowlist is every `*_key` string value plus every string whose name equals its
 * value (the key schemes used in res/values), plus hardcoded default-preference keys.
 * `BackupPrefValidationTest` re-derives the resource part and fails when it drifts.
 * Restoring a backup from an older app version silently drops keys that no longer
 * exist; they are inert, as current code never reads them.
 */
internal object BackupPrefValidation {

    enum class PrefType { BOOLEAN, INT, LONG, FLOAT, STRING, STRING_SET }

    /** Hardcoded default-preference keys that are not `R.string` resources. */
    private val EXTRA_KEYS = setOf(
        "key_theme_change",
        "key_main_page_change",
        "last_preferences_version",
        "videopage_captions_enabled"
    )

    /**
     * Sensitive or device-local keys that must never be restored from a backup archive:
     * - `recaptcha_cookies_key`: legacy plaintext cookie key that `App` migrates into encrypted storage
     * - `download_path` / `download_path_audio` / `import_export_data_path`: device-specific storage URIs
     *   that could otherwise point at internal app directories via `file://` URIs.
     */
    private val EXCLUDED_KEYS = setOf(
        "recaptcha_cookies_key",
        "download_path",
        "download_path_audio",
        "import_export_data_path"
    )

    val allowedKeys: Set<String> = (
        EXTRA_KEYS + setOf(
            "accent_color",
            "add_to_playlist",
            "adjustment_step_key",
            "advanced_options_branch",
            "allow_disposed_exceptions_key",
            "allow_heap_dumping_key",
            "always_ask_player",
            "always_use_exoplayer_set_output_surface_workaround_key",
            "amber",
            "api23_requirement_dialog_shown",
            "app_language_android_13_and_up_key",
            "app_language_key",
            "audio_m4a",
            "audio_webm",
            "auto",
            "auto_device_theme",
            "auto_queue_key",
            "autoplay_always_key",
            "autoplay_key",
            "autoplay_never_key",
            "autoplay_next_video",
            "autoplay_wifi_key",
            "background_player",
            "best_resolution",
            "black_theme",
            "blue",
            "brightness_control",
            "cache_wipe_key",
            "caption_user_set_key",
            "card",
            "channel_tabs",
            "check_new_streams",
            "clear_cookie",
            "clear_play_history",
            "clear_playback_states",
            "clear_queue_confirmation_key",
            "clear_search_history",
            "colorful_mode",
            "content_country",
            "content_language",
            "country_anonymous_search",
            "country_filter_mode",
            "country_match_language",
            "country_picker_enabled",
            "crash_the_app_key",
            "create_error_notification_key",
            "dark_theme",
            "debug_pref_screen_key",
            "default_audio_format",
            "default_popup_resolution",
            "default_resolution",
            "default_video_format",
            "disable_media_tunneling_key",
            "disabled_media_tunneling_automatically_key",
            "download",
            "download_path",
            "download_path_audio",
            "downloads_queue_limit",
            "downloads_storage_ask",
            "enable_channel_hide_gesture",
            "enable_playback_resume",
            "enable_playback_state_lists",
            "enable_search_history",
            "enable_streams_notifications",
            "enable_watch_history",
            "enqueue",
            "exoplayer_settings_key",
            "export_data",
            "feed_fetch_channel_tabs",
            "feed_show_future_items",
            "feed_show_partially_watched_items",
            "feed_show_played_items",
            "feed_update_threshold_key",
            "feed_use_dedicated_fetch_method",
            "fetch_channel_tabs_courses",
            "fetch_channel_tabs_likes",
            "fetch_channel_tabs_livestreams",
            "fetch_channel_tabs_podcasts",
            "fetch_channel_tabs_shorts",
            "fetch_channel_tabs_tracks",
            "fetch_channel_tabs_videos",
            "file_rename_charset",
            "file_replacement_character",
            "grid",
            "home_feed_adaptive",
            "homeplays_cache",
            "homeplays_enabled",
            "homeplays_legacy_notice_dismissed",
            "homeplays_selections",
            "ignore_hardware_media_buttons_key",
            "image_quality_high",
            "image_quality_key",
            "image_quality_low",
            "image_quality_medium",
            "image_quality_none",
            "import_data",
            "import_export_data_path",
            "kao_last_checked",
            "last_resize_mode",
            "last_used_preferences_version",
            "left_gesture_control",
            "light_theme",
            "limit_data_usage_none",
            "limit_mobile_data_usage",
            "list",
            "list_view_mode",
            "main_page_content",
            "media_tunneling_device_blacklist_version",
            "minimize_on_exit_background_key",
            "minimize_on_exit_key",
            "minimize_on_exit_none_key",
            "minimize_on_exit_popup_key",
            "night_theme",
            "none_control",
            "notification_colorize_key",
            "notification_slot_0_key",
            "notification_slot_1_key",
            "notification_slot_2_key",
            "notification_slot_3_key",
            "notification_slot_4_key",
            "notification_slot_compact_0_key",
            "notification_slot_compact_1_key",
            "notification_slot_compact_2_key",
            "off",
            "on",
            "paused",
            "playback_adjust_by_semitones_key",
            "playback_pitch_key",
            "playback_skip_silence_key",
            "playback_speed_key",
            "playback_unhook_key",
            "player_notification_screen",
            "popup_player",
            "popup_remember_size_pos_key",
            "popup_saved_width",
            "popup_saved_x",
            "popup_saved_y",
            "prefer",
            "prefer_descriptive_audio",
            "prefer_original_audio",
            "preferred_open_action_key",
            "preferred_open_action_last_selected",
            "progressive_load_interval",
            "queued",
            "recaptcha_cookies_key",
            "recovering",
            "red",
            "reset_settings",
            "right_gesture_control",
            "scale_to_square_image_in_notifications",
            "screen_brightness_key",
            "screen_brightness_timestamp_key",
            "seek_duration",
            "seekbar_preview_thumbnail_high_quality",
            "seekbar_preview_thumbnail_key",
            "seekbar_preview_thumbnail_low_quality",
            "seekbar_preview_thumbnail_none",
            "service",
            "show_age_restricted_content",
            "show_channel_tabs_about",
            "show_channel_tabs_albums",
            "show_channel_tabs_channels",
            "show_channel_tabs_courses",
            "show_channel_tabs_likes",
            "show_channel_tabs_livestreams",
            "show_channel_tabs_playlists",
            "show_channel_tabs_podcasts",
            "show_channel_tabs_shorts",
            "show_channel_tabs_tracks",
            "show_channel_tabs_videos",
            "show_comments",
            "show_crash_the_player_key",
            "show_error_snackbar_key",
            "show_higher_resolutions",
            "show_hold_to_append",
            "show_info",
            "show_local_search_suggestions",
            "show_memory_leaks_key",
            "show_meta_info",
            "show_next_video",
            "show_original_time_ago_key",
            "show_play_with_kodi",
            "show_remote_search_suggestions",
            "show_search_as_youtube",
            "show_search_suggestions",
            "show_subscriptions_on_home",
            "show_thumbnail_key",
            "standard",
            "start_main_player_fullscreen_key",
            "storage_use_saf",
            "streams_notifications_channels",
            "streams_notifications_interval",
            "streams_notifications_network",
            "strict",
            "system",
            "tablet_mode",
            "teal",
            "theme",
            "use_exoplayer_decoder_fallback_key",
            "use_external_audio_player",
            "use_external_video_player",
            "use_inexact_seek_key",
            "video_3gp",
            "video_mp4",
            "video_player",
            "video_webm",
            "violet",
            "volume_control",
            "youtube_account_diagnostics",
            "youtube_account_sign_in",
            "youtube_account_sign_out",
            "youtube_account_status",
            "youtube_restricted_mode_enabled"
        )
        ) - EXCLUDED_KEYS

    /** Preference keys whose stored type is not String, from their call sites. */
    val typedKeys: Map<String, PrefType> = mapOf(
        "allow_disposed_exceptions_key" to PrefType.BOOLEAN,
        "allow_heap_dumping_key" to PrefType.BOOLEAN,
        "auto_queue_key" to PrefType.BOOLEAN,
        "autoplay_next_video" to PrefType.BOOLEAN,
        "channel_tabs" to PrefType.STRING_SET,
        "clear_queue_confirmation_key" to PrefType.BOOLEAN,
        "colorful_mode" to PrefType.BOOLEAN,
        "country_anonymous_search" to PrefType.BOOLEAN,
        "country_match_language" to PrefType.BOOLEAN,
        "country_picker_enabled" to PrefType.BOOLEAN,
        "cross_network_downloads" to PrefType.BOOLEAN,
        "disable_media_tunneling_key" to PrefType.BOOLEAN,
        "disabled_media_tunneling_automatically_key" to PrefType.INT,
        "downloads_queue_limit" to PrefType.BOOLEAN,
        "downloads_storage_ask" to PrefType.BOOLEAN,
        "enable_playback_resume" to PrefType.BOOLEAN,
        "enable_playback_state_lists" to PrefType.BOOLEAN,
        "enable_search_history" to PrefType.BOOLEAN,
        "enable_streams_notifications" to PrefType.BOOLEAN,
        "enable_watch_history" to PrefType.BOOLEAN,
        "feed_fetch_channel_tabs" to PrefType.STRING_SET,
        "feed_show_future_items" to PrefType.BOOLEAN,
        "feed_show_partially_watched_items" to PrefType.BOOLEAN,
        "feed_show_played_items" to PrefType.BOOLEAN,
        "feed_use_dedicated_fetch_method" to PrefType.BOOLEAN,
        "home_feed_adaptive" to PrefType.BOOLEAN,
        "homeplays_enabled" to PrefType.BOOLEAN,
        "homeplays_legacy_notice_dismissed" to PrefType.BOOLEAN,
        "ignore_hardware_media_buttons_key" to PrefType.BOOLEAN,
        "kao_last_checked" to PrefType.LONG,
        "key_main_page_change" to PrefType.BOOLEAN,
        "key_theme_change" to PrefType.BOOLEAN,
        "last_preferences_version" to PrefType.INT,
        "last_used_preferences_version" to PrefType.INT,
        "media_tunneling_device_blacklist_version" to PrefType.INT,
        "playback_speed_key" to PrefType.FLOAT,
        "prefer_descriptive_audio" to PrefType.BOOLEAN,
        "prefer_original_audio" to PrefType.BOOLEAN,
        "show_age_restricted_content" to PrefType.BOOLEAN,
        "show_comments" to PrefType.BOOLEAN,
        "show_crash_the_player_key" to PrefType.BOOLEAN,
        "show_higher_resolutions" to PrefType.BOOLEAN,
        "show_hold_to_append" to PrefType.BOOLEAN,
        "show_next_video" to PrefType.BOOLEAN,
        "show_original_time_ago_key" to PrefType.BOOLEAN,
        "show_play_with_kodi" to PrefType.BOOLEAN,
        "show_search_as_youtube" to PrefType.BOOLEAN,
        "show_search_suggestions" to PrefType.STRING_SET,
        "show_subscriptions_on_home" to PrefType.BOOLEAN,
        "start_main_player_fullscreen_key" to PrefType.BOOLEAN,
        "storage_use_saf" to PrefType.BOOLEAN,
        "use_external_audio_player" to PrefType.BOOLEAN,
        "use_external_video_player" to PrefType.BOOLEAN,
        "use_inexact_seek_key" to PrefType.BOOLEAN,
        "videopage_captions_enabled" to PrefType.BOOLEAN,
        "youtube_restricted_mode_enabled" to PrefType.BOOLEAN
    )

    /** The type [key] must have in a backup; String unless known otherwise. */
    fun expectedType(key: String, current: SharedPreferences?): PrefType {
        typedKeys[key]?.let { return it }
        return when (current?.all?.get(key)) {
            is Boolean -> PrefType.BOOLEAN
            is Int -> PrefType.INT
            is Long -> PrefType.LONG
            is Float -> PrefType.FLOAT
            is Set<*> -> PrefType.STRING_SET
            else -> PrefType.STRING
        }
    }

    /** The [PrefType] of an already-parsed backup [value], or null if unsupported. */
    fun typeOf(value: Any?): PrefType? = when (value) {
        is Boolean -> PrefType.BOOLEAN
        is Int -> PrefType.INT
        is Long -> PrefType.LONG
        is Float -> PrefType.FLOAT
        is String -> PrefType.STRING
        is Set<*> -> PrefType.STRING_SET
        else -> null
    }
}
