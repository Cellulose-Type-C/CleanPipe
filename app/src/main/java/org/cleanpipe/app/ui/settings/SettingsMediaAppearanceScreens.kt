package org.cleanpipe.app.ui.settings

import android.app.Activity
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.os.LocaleListCompat
import coil3.SingletonImageLoader
import org.cleanpipe.app.DownloaderImpl
import org.cleanpipe.app.R
import org.cleanpipe.app.localization.CountryLocationManager
import org.cleanpipe.app.playmode.PlayerHelper
import org.cleanpipe.app.util.KEY_THEME_CHANGE
import org.cleanpipe.app.util.ListHelper
import org.cleanpipe.app.util.ThemeHelper
import org.cleanpipe.app.util.image.ImageStrategy
import org.cleanpipe.app.util.image.PreferredImageQuality
import org.cleanpipe.ui.components.InfoboxDoodle
import org.cleanpipe.ui.theme.ColorfulMode

@Composable
internal fun VideoAudioSettingsScreen(store: PreferenceStore) {
    val context = store.context
    val resources = context.resources

    val showHigherResolutions = store.getBoolean(R.string.show_higher_resolutions_key, false)
    val inexactSeek = store.getBoolean(R.string.use_inexact_seek_key, false)

    val resolutionDescriptions = remember(showHigherResolutions) {
        ListHelper.getSortedResolutionList(
            resources,
            R.array.resolution_list_description,
            R.array.high_resolution_list_descriptions,
            showHigherResolutions
        )
    }
    val resolutionValues = remember(showHigherResolutions) {
        ListHelper.getSortedResolutionList(
            resources,
            R.array.resolution_list_values,
            R.array.high_resolution_list_values,
            showHigherResolutions
        )
    }
    val limitDataDescriptions = remember(showHigherResolutions) {
        ListHelper.getSortedResolutionList(
            resources,
            R.array.limit_data_usage_description_list,
            R.array.high_resolution_list_descriptions,
            showHigherResolutions
        )
    }
    val limitDataValues = remember(showHigherResolutions) {
        ListHelper.getSortedResolutionList(
            resources,
            R.array.limit_data_usage_values_list,
            R.array.high_resolution_limit_data_usage_values_list,
            showHigherResolutions
        )
    }

    val (seekDescriptions, seekValues) = remember(inexactSeek) {
        val rawValues = resources.getStringArray(R.array.seek_duration_value)
        val vals = mutableListOf<String>()
        val descs = mutableListOf<String>()
        for (raw in rawValues) {
            val seconds = raw.toInt() / DateUtils.SECOND_IN_MILLIS.toInt()
            if (inexactSeek && seconds % 10 == 5) continue
            vals.add(raw)
            val label = try {
                String.format(resources.getQuantityString(R.plurals.seconds, seconds), seconds)
            } catch (_: Resources.NotFoundException) {
                "$seconds s"
            }
            descs.add(label)
        }
        descs to vals
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        SettingsCategoryHeader(stringResource(R.string.video))

        SettingsSingleChoiceRow(
            title = stringResource(R.string.default_resolution_title),
            entries = resolutionDescriptions,
            values = resolutionValues,
            selectedValue = store.getString(R.string.default_resolution_key, R.string.default_resolution_value),
            doodle = InfoboxDoodle.PLAYBACK,
            onValueSelected = { store.putString(R.string.default_resolution_key, it) }
        )
        SettingsSingleChoiceRow(
            title = stringResource(R.string.limit_mobile_data_usage_title),
            entries = limitDataDescriptions,
            values = limitDataValues,
            selectedValue = store.getString(R.string.limit_mobile_data_usage_key, R.string.limit_mobile_data_usage_value),
            doodle = InfoboxDoodle.PLAYBACK,
            onValueSelected = { store.putString(R.string.limit_mobile_data_usage_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.show_higher_resolutions_title),
            summary = stringResource(R.string.show_higher_resolutions_summary),
            checked = showHigherResolutions,
            onCheckedChange = { enabled ->
                store.putBoolean(R.string.show_higher_resolutions_key, enabled)
                if (!enabled) {
                    val defRes = store.getString(R.string.default_resolution_key, R.string.default_resolution_value)
                    if (ListHelper.isHighResolutionSelected(defRes, R.array.high_resolution_list_values, resources)) {
                        store.putString(R.string.default_resolution_key, resolutionValues.firstOrNull())
                    }
                    val limRes = store.getString(R.string.limit_mobile_data_usage_key, R.string.limit_mobile_data_usage_value)
                    if (ListHelper.isHighResolutionSelected(limRes, R.array.high_resolution_limit_data_usage_values_list, resources)) {
                        store.putString(R.string.limit_mobile_data_usage_key, limitDataValues.firstOrNull())
                    }
                }
            }
        )
        SettingsSingleChoiceRow(
            title = stringResource(R.string.default_video_format_title),
            entries = stringArrayResource(R.array.video_format_description_list).toList(),
            values = stringArrayResource(R.array.video_format_values_list).toList(),
            selectedValue = store.getString(R.string.default_video_format_key, R.string.default_video_format_value),
            doodle = InfoboxDoodle.PLAYBACK,
            onValueSelected = { store.putString(R.string.default_video_format_key, it) }
        )
        SettingsSingleChoiceRow(
            title = stringResource(R.string.seekbar_preview_thumbnail_title),
            entries = stringArrayResource(R.array.seekbar_preview_thumbnail_type_description).toList(),
            values = stringArrayResource(R.array.seekbar_preview_thumbnail_type_key).toList(),
            selectedValue = store.getString(R.string.seekbar_preview_thumbnail_key, R.string.seekbar_preview_thumbnail_high_quality),
            doodle = InfoboxDoodle.IMAGE_QUALITY,
            onValueSelected = { store.putString(R.string.seekbar_preview_thumbnail_key, it) }
        )

        SettingsCategoryHeader(stringResource(R.string.audio))

        SettingsSingleChoiceRow(
            title = stringResource(R.string.default_audio_format_title),
            entries = stringArrayResource(R.array.audio_format_description_list).toList(),
            values = stringArrayResource(R.array.audio_format_values_list).toList(),
            selectedValue = store.getString(R.string.default_audio_format_key, R.string.default_audio_format_value),
            doodle = InfoboxDoodle.PLAYBACK,
            onValueSelected = { store.putString(R.string.default_audio_format_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.prefer_original_audio_title),
            summary = stringResource(R.string.prefer_original_audio_summary),
            checked = store.getBoolean(R.string.prefer_original_audio_key, true),
            onCheckedChange = { store.putBoolean(R.string.prefer_original_audio_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.prefer_descriptive_audio_title),
            summary = stringResource(R.string.prefer_descriptive_audio_summary),
            checked = store.getBoolean(R.string.prefer_descriptive_audio_key, false),
            onCheckedChange = { store.putBoolean(R.string.prefer_descriptive_audio_key, it) }
        )

        SettingsCategoryHeader(stringResource(R.string.settings_category_autoplay_queue_title))

        SettingsSingleChoiceRow(
            title = stringResource(R.string.autoplay_title),
            summary = stringResource(R.string.autoplay_summary),
            entries = stringArrayResource(R.array.autoplay_type_description).toList(),
            values = stringArrayResource(R.array.autoplay_type_key).toList(),
            selectedValue = store.getString(R.string.autoplay_key, R.string.autoplay_value),
            useSelectedSummary = false,
            doodle = InfoboxDoodle.PLAYBACK,
            onValueSelected = { store.putString(R.string.autoplay_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.autoplay_next_video_title),
            summary = stringResource(R.string.autoplay_next_video_summary),
            checked = store.getBoolean(R.string.autoplay_next_video_key, false),
            onCheckedChange = { store.putBoolean(R.string.autoplay_next_video_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.auto_queue_title),
            summary = stringResource(R.string.auto_queue_summary),
            checked = store.getBoolean(R.string.auto_queue_key, false),
            onCheckedChange = { store.putBoolean(R.string.auto_queue_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.clear_queue_confirmation_title),
            summary = stringResource(R.string.clear_queue_confirmation_summary),
            checked = store.getBoolean(R.string.clear_queue_confirmation_key, false),
            onCheckedChange = { store.putBoolean(R.string.clear_queue_confirmation_key, it) }
        )

        SettingsCategoryHeader(stringResource(R.string.settings_category_player_behavior_title))

        SettingsSingleChoiceRow(
            title = stringResource(R.string.seek_duration_title),
            entries = seekDescriptions,
            values = seekValues,
            selectedValue = store.getString(R.string.seek_duration_key, R.string.seek_duration_default_value),
            doodle = InfoboxDoodle.PLAYBACK,
            onValueSelected = { store.putString(R.string.seek_duration_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.use_inexact_seek_title),
            summary = stringResource(R.string.use_inexact_seek_summary),
            checked = inexactSeek,
            onCheckedChange = { enabled ->
                store.putBoolean(R.string.use_inexact_seek_key, enabled)
                if (enabled) {
                    val currentMs = store.getString(R.string.seek_duration_key, R.string.seek_duration_default_value)
                        .toIntOrNull() ?: 0
                    val seconds = currentMs / DateUtils.SECOND_IN_MILLIS.toInt()
                    if (seconds % 10 == 5) {
                        val newDuration = seconds + 5
                        store.putString(
                            R.string.seek_duration_key,
                            (newDuration * DateUtils.SECOND_IN_MILLIS.toInt()).toString()
                        )
                        Toast.makeText(
                            context,
                            context.getString(R.string.new_seek_duration_toast, newDuration),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.start_main_player_fullscreen_title),
            summary = stringResource(R.string.start_main_player_fullscreen_summary),
            checked = store.getBoolean(R.string.start_main_player_fullscreen_key, false),
            onCheckedChange = { store.putBoolean(R.string.start_main_player_fullscreen_key, it) }
        )
        SettingsSingleChoiceRow(
            title = stringResource(R.string.minimize_on_exit_title),
            summary = stringResource(R.string.minimize_on_exit_summary),
            entries = stringArrayResource(R.array.minimize_on_exit_action_description).toList(),
            values = stringArrayResource(R.array.minimize_on_exit_action_key).toList(),
            selectedValue = store.getString(R.string.minimize_on_exit_key, R.string.minimize_on_exit_value),
            useSelectedSummary = false,
            doodle = InfoboxDoodle.PLAYBACK,
            onValueSelected = { store.putString(R.string.minimize_on_exit_key, it) }
        )

        SettingsCategoryHeader(stringResource(R.string.settings_category_sponsorblock_title))

        val sponsorBlockEnabled = store.getBoolean(R.string.sponsorblock_enabled_key, true)
        SettingsSwitchRow(
            title = stringResource(R.string.sponsorblock_enabled_title),
            summary = stringResource(R.string.sponsorblock_enabled_summary),
            checked = sponsorBlockEnabled,
            onCheckedChange = { store.putBoolean(R.string.sponsorblock_enabled_key, it) }
        )
        SettingsSingleChoiceRow(
            title = stringResource(R.string.sponsorblock_mode_title),
            entries = stringArrayResource(R.array.sponsorblock_mode_names).toList(),
            values = stringArrayResource(R.array.sponsorblock_mode_values).toList(),
            selectedValue = store.getString(R.string.sponsorblock_mode_key, R.string.sponsorblock_mode_default),
            enabled = sponsorBlockEnabled,
            doodle = InfoboxDoodle.PLAYBACK,
            onValueSelected = { store.putString(R.string.sponsorblock_mode_key, it) }
        )
        SettingsMultiChoiceRow(
            title = stringResource(R.string.sponsorblock_categories_title),
            summary = stringResource(R.string.sponsorblock_categories_summary),
            entries = stringArrayResource(R.array.sponsorblock_categories_names).toList(),
            values = stringArrayResource(R.array.sponsorblock_categories_values).toList(),
            selectedValues = store.getStringSet(
                R.string.sponsorblock_categories_key,
                R.array.sponsorblock_categories_default_values
            ),
            enabled = sponsorBlockEnabled,
            doodle = InfoboxDoodle.PLAYBACK,
            onValuesSelected = { store.putStringSet(R.string.sponsorblock_categories_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.show_most_replayed_heatmap_title),
            summary = stringResource(R.string.show_most_replayed_heatmap_summary),
            checked = store.getBoolean(R.string.show_most_replayed_heatmap_key, true),
            onCheckedChange = { store.putBoolean(R.string.show_most_replayed_heatmap_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.show_paid_promotion_badge_title),
            summary = stringResource(R.string.show_paid_promotion_badge_summary),
            checked = store.getBoolean(R.string.show_paid_promotion_badge_key, true),
            onCheckedChange = { store.putBoolean(R.string.show_paid_promotion_badge_key, it) }
        )

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
internal fun AppearanceSettingsScreen(
    store: PreferenceStore,
    activity: Activity?
) {
    val context = store.context
    val autoDeviceThemeKey = stringResource(R.string.auto_device_theme_key)
    val currentTheme = store.getString(R.string.theme_key, R.string.default_theme_value)
    val currentNightTheme = store.getString(R.string.night_theme_key, R.string.default_night_theme_value)
    val isNightThemeEnabled = currentTheme == autoDeviceThemeKey

    val themeValues = stringArrayResource(R.array.theme_values_list).toList()
    val themeSwatches = remember(themeValues, context) {
        val lightKey = context.getString(R.string.light_theme_key)
        val darkKey = context.getString(R.string.dark_theme_key)
        val blackKey = context.getString(R.string.black_theme_key)
        themeValues.map { key ->
            when (key) {
                lightKey -> Color(0xFFF5F5F7)
                darkKey -> Color(0xFF28282E)
                blackKey -> Color(0xFF050507)
                else -> Color(0xFF7B8190)
            }
        }
    }
    val nightThemeValues = stringArrayResource(R.array.night_theme_values_list).toList()
    val nightThemeSwatches = remember(nightThemeValues, context) {
        val blackKey = context.getString(R.string.black_theme_key)
        nightThemeValues.map { key ->
            if (key == blackKey) Color(0xFF050507) else Color(0xFF28282E)
        }
    }
    val accentValues = stringArrayResource(R.array.accent_color_values).toList()
    val accentSwatches = remember(accentValues, context) {
        val redKey = context.getString(R.string.accent_red_key)
        val blueKey = context.getString(R.string.accent_blue_key)
        val tealKey = context.getString(R.string.accent_teal_key)
        val violetKey = context.getString(R.string.accent_violet_key)
        val amberKey = context.getString(R.string.accent_amber_key)
        accentValues.map { key ->
            when (key) {
                redKey -> Color(0xFFD24B54)
                blueKey -> Color(0xFF4B79C2)
                tealKey -> Color(0xFF2F8076)
                violetKey -> Color(0xFF7254AD)
                amberKey -> Color(0xFFA87432)
                else -> null
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        SettingsCategoryHeader(stringResource(R.string.settings_category_theme_title))

        SettingsSingleChoiceRow(
            title = stringResource(R.string.theme_title),
            entries = stringArrayResource(R.array.theme_description_list).toList(),
            values = themeValues,
            selectedValue = currentTheme,
            doodle = InfoboxDoodle.APPEARANCE,
            optionColors = themeSwatches,
            onValueSelected = { newValue ->
                if (newValue == autoDeviceThemeKey) {
                    Toast.makeText(context, R.string.select_night_theme_toast, Toast.LENGTH_LONG).show()
                }
                store.putBoolean(KEY_THEME_CHANGE, true)
                store.putString(R.string.theme_key, newValue)
                ThemeHelper.setDayNightMode(context, newValue)
                if (newValue != currentTheme && activity != null) {
                    ActivityCompat.recreate(activity)
                }
            }
        )
        SettingsSingleChoiceRow(
            title = stringResource(R.string.night_theme_title),
            summary = if (isNightThemeEnabled) {
                stringResource(R.string.night_theme_summary)
            } else {
                stringResource(R.string.night_theme_available, stringResource(R.string.auto_device_theme_title))
            },
            entries = stringArrayResource(R.array.night_theme_description_list).toList(),
            values = nightThemeValues,
            selectedValue = currentNightTheme,
            enabled = isNightThemeEnabled,
            useSelectedSummary = false,
            doodle = InfoboxDoodle.APPEARANCE,
            optionColors = nightThemeSwatches,
            onValueSelected = { newValue ->
                store.putBoolean(KEY_THEME_CHANGE, true)
                store.putString(R.string.night_theme_key, newValue)
                ThemeHelper.setDayNightMode(context, newValue)
                if (newValue != currentNightTheme && activity != null) {
                    ActivityCompat.recreate(activity)
                }
            }
        )
        SettingsSingleChoiceRow(
            title = stringResource(R.string.accent_color_title),
            entries = stringArrayResource(R.array.accent_color_descriptions).toList(),
            values = accentValues,
            selectedValue = store.getString(R.string.accent_color_key, R.string.default_accent_color_value),
            doodle = InfoboxDoodle.APPEARANCE,
            optionColors = accentSwatches,
            onValueSelected = { newValue ->
                store.putString(R.string.accent_color_key, newValue)
                store.putBoolean(KEY_THEME_CHANGE, true)
                if (activity != null) {
                    ActivityCompat.recreate(activity)
                }
            }
        )
        val colorfulEnabled = store.getBoolean(R.string.colorful_mode_key, false)
        SettingsSwitchRow(
            title = stringResource(R.string.colorful_mode_title),
            summary = stringResource(R.string.colorful_mode_summary),
            checked = colorfulEnabled,
            onCheckedChange = { enabled ->
                store.putBoolean(R.string.colorful_mode_key, enabled)
                ColorfulMode.setEnabled(enabled)
            }
        )
        AnimatedVisibility(visible = colorfulEnabled) {
            val styleSwatches = remember {
                listOf(
                    Color(0xFF7B63B8), // Adaptive
                    Color(0xFFD24B54), // Accent
                    Color(0xFF56B49D), // Aurora
                    Color(0xFFC87466), // Sunset
                    Color(0xFF4D86B8)  // Ocean
                )
            }
            Column {
                SettingsSingleChoiceRow(
                    title = stringResource(R.string.colorful_mode_style_title),
                    entries = stringArrayResource(R.array.colorful_mode_style_descriptions).toList(),
                    values = stringArrayResource(R.array.colorful_mode_style_values).toList(),
                    selectedValue = store.getString(R.string.colorful_mode_style_key, R.string.colorful_mode_style_default),
                    doodle = InfoboxDoodle.APPEARANCE,
                    optionColors = styleSwatches,
                    onValueSelected = { newValue ->
                        store.putString(R.string.colorful_mode_style_key, newValue)
                        ColorfulMode.setStyleKey(newValue)
                    }
                )
                SettingsSingleChoiceRow(
                    title = stringResource(R.string.colorful_mode_intensity_title),
                    entries = stringArrayResource(R.array.colorful_mode_intensity_descriptions).toList(),
                    values = stringArrayResource(R.array.colorful_mode_intensity_values).toList(),
                    selectedValue = store.getString(R.string.colorful_mode_intensity_key, R.string.colorful_mode_intensity_default),
                    doodle = InfoboxDoodle.APPEARANCE,
                    onValueSelected = { newValue ->
                        store.putString(R.string.colorful_mode_intensity_key, newValue)
                        ColorfulMode.setIntensityKey(newValue)
                    }
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.colorful_mode_video_glow_title),
                    summary = stringResource(R.string.colorful_mode_video_glow_summary),
                    checked = store.getBoolean(R.string.colorful_mode_video_glow_key, true),
                    onCheckedChange = { enabled ->
                        store.putBoolean(R.string.colorful_mode_video_glow_key, enabled)
                        ColorfulMode.setVideoGlowEnabled(enabled)
                    }
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.colorful_mode_tab_bg_title),
                    summary = stringResource(R.string.colorful_mode_tab_bg_summary),
                    checked = store.getBoolean(R.string.colorful_mode_tab_bg_key, true),
                    onCheckedChange = { enabled ->
                        store.putBoolean(R.string.colorful_mode_tab_bg_key, enabled)
                        ColorfulMode.setTabBackgroundEnabled(enabled)
                    }
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.colorful_mode_surface_tint_title),
                    summary = stringResource(R.string.colorful_mode_surface_tint_summary),
                    checked = store.getBoolean(R.string.colorful_mode_surface_tint_key, true),
                    onCheckedChange = { enabled ->
                        store.putBoolean(R.string.colorful_mode_surface_tint_key, enabled)
                        ColorfulMode.setSurfaceTintEnabled(enabled)
                    }
                )
            }
        }

        SettingsCategoryHeader(stringResource(R.string.settings_category_thumbnails_layout_title))

        SettingsSingleChoiceRow(
            title = stringResource(R.string.image_quality_title),
            summary = stringResource(R.string.image_quality_summary),
            entries = stringArrayResource(R.array.image_quality_description).toList(),
            values = stringArrayResource(R.array.image_quality_values).toList(),
            selectedValue = store.getString(R.string.image_quality_key, R.string.image_quality_default),
            doodle = InfoboxDoodle.IMAGE_QUALITY,
            onValueSelected = { newValue ->
                store.putString(R.string.image_quality_key, newValue)
                ImageStrategy.setPreferredImageQuality(
                    PreferredImageQuality.fromPreferenceKey(context, newValue)
                )
                val loader = SingletonImageLoader.get(context)
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
                Toast.makeText(context, R.string.thumbnail_cache_wipe_complete_notice, Toast.LENGTH_SHORT).show()
            }
        )
        SettingsSingleChoiceRow(
            title = stringResource(R.string.list_view_mode),
            entries = stringArrayResource(R.array.list_view_mode_description).toList(),
            values = stringArrayResource(R.array.list_view_mode_values).toList(),
            selectedValue = store.getString(R.string.list_view_mode_key, R.string.list_view_mode_value),
            doodle = InfoboxDoodle.LAYOUT,
            onValueSelected = { store.putString(R.string.list_view_mode_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.show_search_as_youtube_title),
            summary = stringResource(R.string.show_search_as_youtube_summary),
            checked = store.getBoolean(R.string.show_search_as_youtube_key, false),
            onCheckedChange = { store.putBoolean(R.string.show_search_as_youtube_key, it) }
        )

        Spacer(Modifier.height(24.dp))
    }
}

private fun PreferenceStore.putBoolean(key: String, value: Boolean) {
    prefs.edit().putBoolean(key, value).apply()
}

@Composable
internal fun ContentSettingsScreen(store: PreferenceStore) {
    val context = store.context
    val systemKey = stringResource(R.string.default_localization_key)

    DisposableEffect(context) {
        onDispose {
            CountryLocationManager.syncFromPreferences(context)
            PlayerHelper.resetFormat()
        }
    }

    val countryOptions = remember(context) {
        CountryLocationManager.getInstance(context).countryState.value.options
    }
    val (countryEntries, countryValues) = remember(countryOptions) {
        if (countryOptions.isEmpty()) {
            context.resources.getStringArray(R.array.country_names).toList() to
                context.resources.getStringArray(R.array.country_codes).toList()
        } else {
            countryOptions.map { option ->
                if (option.isSystem) {
                    context.getString(R.string.country_system_default, option.name)
                } else {
                    option.name
                }
            } to countryOptions.map { option ->
                if (option.isSystem) systemKey else option.code
            }
        }
    }

    val (feedThresholdEntries, feedThresholdValues) = remember(context) {
        durationEntries(context, R.array.feed_update_threshold_options, R.array.feed_update_threshold_values)
    }

    val homeplaysEnabled = store.getBoolean(R.string.homeplays_enabled_key, false)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        SettingsCategoryHeader(stringResource(R.string.settings_category_language_region_title))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val currentLocale = AppCompatDelegate.getApplicationLocales()[0]?.displayName
                ?: stringResource(R.string.systems_language)
            SettingsActionRow(
                title = stringResource(R.string.app_language_title),
                summary = currentLocale,
                onClick = {
                    val intent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS)
                        .setData(Uri.fromParts("package", context.packageName, null))
                    context.startActivity(intent)
                }
            )
        } else {
            SettingsSingleChoiceRow(
                title = stringResource(R.string.app_language_title),
                entries = stringArrayResource(R.array.app_language_name).toList(),
                values = stringArrayResource(R.array.app_language_code).toList(),
                selectedValue = store.getString(R.string.app_language_key, systemKey),
                doodle = InfoboxDoodle.LANGUAGE,
                onValueSelected = { lang ->
                    store.putString(R.string.app_language_key, lang)
                    val tag = if (lang == systemKey) null else lang
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                }
            )
        }

        SettingsSingleChoiceRow(
            title = stringResource(R.string.content_language_title),
            entries = stringArrayResource(R.array.language_names).toList(),
            values = stringArrayResource(R.array.language_codes).toList(),
            selectedValue = store.getString(R.string.content_language_key, systemKey),
            doodle = InfoboxDoodle.LANGUAGE,
            onValueSelected = {
                store.putString(R.string.content_language_key, it)
                CountryLocationManager.getInstance(context).onPreferencesChanged(true)
            }
        )
        SettingsSingleChoiceRow(
            title = stringResource(R.string.default_content_country_title),
            entries = countryEntries,
            values = countryValues,
            selectedValue = store.getString(R.string.content_country_key, systemKey),
            doodle = InfoboxDoodle.LANGUAGE,
            onValueSelected = {
                store.putString(R.string.content_country_key, it)
                CountryLocationManager.getInstance(context).onPreferencesChanged(true)
            }
        )
        SettingsSingleChoiceRow(
            title = stringResource(R.string.country_filter_mode_title),
            entries = stringArrayResource(R.array.country_filter_mode_names).toList(),
            values = stringArrayResource(R.array.country_filter_mode_values).toList(),
            selectedValue = store.getString(R.string.country_filter_mode_key, R.string.country_filter_mode_default),
            doodle = InfoboxDoodle.LANGUAGE,
            onValueSelected = {
                store.putString(R.string.country_filter_mode_key, it)
                CountryLocationManager.getInstance(context).onPreferencesChanged(false)
            }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.country_match_language_title),
            summary = stringResource(R.string.country_match_language_summary),
            checked = store.getBoolean(R.string.country_match_language_key, true),
            onCheckedChange = {
                store.putBoolean(R.string.country_match_language_key, it)
                CountryLocationManager.getInstance(context).onPreferencesChanged(true)
            }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.country_anonymous_search_title),
            summary = stringResource(R.string.country_anonymous_search_summary),
            checked = store.getBoolean(R.string.country_anonymous_search_key, true),
            onCheckedChange = {
                store.putBoolean(R.string.country_anonymous_search_key, it)
                CountryLocationManager.getInstance(context).onPreferencesChanged(true)
            }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.country_picker_enabled_title),
            summary = stringResource(R.string.country_picker_enabled_summary),
            checked = store.getBoolean(R.string.country_picker_enabled_key, true),
            onCheckedChange = {
                store.putBoolean(R.string.country_picker_enabled_key, it)
                CountryLocationManager.getInstance(context).onPreferencesChanged(true)
            }
        )

        SettingsCategoryHeader(stringResource(R.string.home_page))

        SettingsSwitchRow(
            title = stringResource(R.string.homeplays_setting_title),
            summary = stringResource(R.string.homeplays_setting_summary),
            checked = homeplaysEnabled,
            onCheckedChange = { store.putBoolean(R.string.homeplays_enabled_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.home_feed_adaptive_title),
            summary = stringResource(R.string.home_feed_adaptive_summary),
            checked = store.getBoolean(R.string.home_feed_adaptive_key, true),
            enabled = homeplaysEnabled,
            onCheckedChange = { store.putBoolean(R.string.home_feed_adaptive_key, it) }
        )

        SettingsCategoryHeader(stringResource(R.string.tab_subscriptions))

        SettingsSwitchRow(
            title = stringResource(R.string.feed_show_watched_items_title),
            checked = store.getBoolean(R.string.feed_show_watched_items_key, true),
            onCheckedChange = { store.putBoolean(R.string.feed_show_watched_items_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.feed_show_partially_watched_items_title),
            checked = store.getBoolean(R.string.feed_show_partially_watched_items_key, true),
            onCheckedChange = { store.putBoolean(R.string.feed_show_partially_watched_items_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.feed_show_future_items_title),
            checked = store.getBoolean(R.string.feed_show_future_items_key, true),
            onCheckedChange = { store.putBoolean(R.string.feed_show_future_items_key, it) }
        )
        SettingsSingleChoiceRow(
            title = stringResource(R.string.feed_update_threshold_title),
            summary = stringResource(R.string.feed_update_threshold_summary),
            entries = feedThresholdEntries,
            values = feedThresholdValues,
            selectedValue = store.getString(R.string.feed_update_threshold_key, R.string.feed_update_threshold_default_value),
            useSelectedSummary = false,
            doodle = InfoboxDoodle.NOTIFICATIONS,
            onValueSelected = { store.putString(R.string.feed_update_threshold_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.feed_use_dedicated_fetch_method_title),
            summary = stringResource(R.string.feed_use_dedicated_fetch_method_summary),
            checked = store.getBoolean(R.string.feed_use_dedicated_fetch_method_key, false),
            onCheckedChange = { store.putBoolean(R.string.feed_use_dedicated_fetch_method_key, it) }
        )
        SettingsMultiChoiceRow(
            title = stringResource(R.string.feed_fetch_channel_tabs),
            summary = stringResource(R.string.feed_fetch_channel_tabs_summary),
            entries = stringArrayResource(R.array.feed_fetch_channel_tabs_description_list).toList(),
            values = stringArrayResource(R.array.feed_fetch_channel_tabs_value_list).toList(),
            selectedValues = store.getStringSet(R.string.feed_fetch_channel_tabs_key, R.array.feed_fetch_channel_tabs_value_list),
            doodle = InfoboxDoodle.NOTIFICATIONS,
            onValuesSelected = { store.putStringSet(R.string.feed_fetch_channel_tabs_key, it) }
        )

        SettingsCategoryHeader(stringResource(R.string.settings_category_browsing_title))

        SettingsSwitchRow(
            title = stringResource(R.string.show_age_restricted_content_title),
            summary = stringResource(R.string.show_age_restricted_content_summary),
            checked = store.getBoolean(R.string.show_age_restricted_content, false),
            onCheckedChange = { store.putBoolean(R.string.show_age_restricted_content, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.youtube_restricted_mode_enabled_title),
            summary = stringResource(R.string.youtube_restricted_mode_enabled_summary),
            checked = store.getBoolean(R.string.youtube_restricted_mode_enabled, false),
            onCheckedChange = {
                store.putBoolean(R.string.youtube_restricted_mode_enabled, it)
                DownloaderImpl.getInstance().updateYoutubeRestrictedModeCookies(context)
            }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.show_comments_title),
            summary = stringResource(R.string.show_comments_summary),
            checked = store.getBoolean(R.string.show_comments_key, true),
            onCheckedChange = { store.putBoolean(R.string.show_comments_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.show_next_and_similar_title),
            checked = store.getBoolean(R.string.show_next_video_key, true),
            onCheckedChange = { store.putBoolean(R.string.show_next_video_key, it) }
        )
        SettingsMultiChoiceRow(
            title = stringResource(R.string.show_channel_tabs),
            summary = stringResource(R.string.show_channel_tabs_summary),
            entries = stringArrayResource(R.array.show_channel_tabs_description_list).toList(),
            values = stringArrayResource(R.array.show_channel_tabs_value_list).toList(),
            selectedValues = store.getStringSet(R.string.show_channel_tabs_key, R.array.show_channel_tabs_value_list),
            doodle = InfoboxDoodle.LAYOUT,
            onValuesSelected = { store.putStringSet(R.string.show_channel_tabs_key, it) }
        )
        SettingsMultiChoiceRow(
            title = stringResource(R.string.show_search_suggestions_title),
            summary = stringResource(R.string.show_search_suggestions_summary),
            entries = stringArrayResource(R.array.show_search_suggestions_description_list).toList(),
            values = stringArrayResource(R.array.show_search_suggestions_value_list).toList(),
            selectedValues = store.getStringSet(R.string.show_search_suggestions_key, R.array.show_search_suggestions_value_list),
            doodle = InfoboxDoodle.INFO,
            onValuesSelected = { store.putStringSet(R.string.show_search_suggestions_key, it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.show_hold_to_append_title),
            summary = stringResource(R.string.show_hold_to_append_summary),
            checked = store.getBoolean(R.string.show_hold_to_append_key, true),
            onCheckedChange = { store.putBoolean(R.string.show_hold_to_append_key, it) }
        )

        Spacer(Modifier.height(24.dp))
    }
}
