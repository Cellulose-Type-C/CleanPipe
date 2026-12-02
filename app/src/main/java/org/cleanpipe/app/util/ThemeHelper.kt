/*
 * Copyright 2018 Mauricio Colli <mauriciocolli@outlook.com>
 * ThemeHelper.kt is part of NewPipe
 *
 * License: GPL-3.0+
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package org.cleanpipe.app.util

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.Drawable
import android.util.TypedValue
import androidx.annotation.AttrRes
import androidx.annotation.StyleRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import kotlin.math.max
import org.cleanpipe.app.R
import org.cleanpipe.extractor.NewPipe
import org.cleanpipe.extractor.exceptions.ExtractionException

object ThemeHelper {
    /**
     * Apply the selected theme (on NewPipe settings) in the context
     * with the default style (see [setTheme]).
     *
     * ThemeHelper.setDayNightMode should be called before
     * applying the theme for the first time in session.
     *
     * @param context context that the theme will be applied
     */
    @JvmStatic
    fun setTheme(context: Context) {
        setTheme(context, -1)
    }

    /**
     * Apply the selected theme (on NewPipe settings) in the context,
     * themed according with the styles defined for the service.
     *
     * ThemeHelper.setDayNightMode should be called before
     * applying the theme for the first time in session.
     *
     * @param context   context that the theme will be applied
     * @param serviceId the theme will be styled to the service with this id,
     *                  pass -1 to get the default style
     */
    @JvmStatic
    fun setTheme(context: Context, serviceId: Int) {
        context.setTheme(getThemeForService(context, serviceId))
        applyAccent(context)
    }

    /**
     * Apply the user's accent overlay after the base/service theme has been selected.
     *
     * @param context context that the accent overlay will be applied to
     */
    @JvmStatic
    fun applyAccent(context: Context) {
        val accentKey = context.getString(R.string.accent_color_key)
        val defaultAccent = context.getString(R.string.default_accent_color_value)
        val selectedAccent = PreferenceManager.getDefaultSharedPreferences(context)
            .getString(accentKey, defaultAccent) ?: defaultAccent
        val accentStyle = when (selectedAccent) {
            context.getString(R.string.accent_blue_key) -> R.style.AccentBlue
            context.getString(R.string.accent_teal_key) -> R.style.AccentTeal
            context.getString(R.string.accent_violet_key) -> R.style.AccentViolet
            context.getString(R.string.accent_amber_key) -> R.style.AccentAmber
            else -> R.style.AccentRed
        }
        context.theme.applyStyle(accentStyle, true)
    }

    /**
     * Return true if the selected theme (on NewPipe settings) is the Light theme.
     *
     * @param context context to get the preference
     * @return whether the light theme is selected
     */
    @JvmStatic
    fun isLightThemeSelected(context: Context): Boolean {
        val selectedThemeKey = getSelectedThemeKey(context)
        val res = context.resources

        return selectedThemeKey == res.getString(R.string.light_theme_key) ||
            (
                selectedThemeKey == res.getString(R.string.auto_device_theme_key) &&
                    !isDeviceDarkThemeEnabled(context)
                )
    }

    private fun isBlackThemeSelected(context: Context): Boolean {
        val res = context.resources
        return getSelectedThemeKey(context) == res.getString(R.string.black_theme_key)
    }

    /**
     * Return a dialog theme styled according to the (default) selected theme.
     *
     * @param context context to get the selected theme
     * @return the dialog style (the default one)
     */
    @JvmStatic
    @StyleRes
    fun getDialogTheme(context: Context): Int {
        if (isLightThemeSelected(context)) {
            return R.style.LightDialogTheme
        }
        return if (isBlackThemeSelected(context)) {
            R.style.BlackDialogTheme
        } else {
            R.style.DarkDialogTheme
        }
    }

    /**
     * Return a min-width dialog theme styled according to the (default) selected theme.
     *
     * @param context context to get the selected theme
     * @return the dialog style (the default one)
     */
    @JvmStatic
    @StyleRes
    fun getMinWidthDialogTheme(context: Context): Int {
        if (isLightThemeSelected(context)) {
            return R.style.LightDialogMinWidthTheme
        }
        return if (isBlackThemeSelected(context)) {
            R.style.BlackDialogMinWidthTheme
        } else {
            R.style.DarkDialogMinWidthTheme
        }
    }

    /**
     * Return the selected theme styled according to the serviceId.
     *
     * @param context   context to get the selected theme
     * @param serviceId return a theme styled to this service,
     *                  -1 to get the default
     * @return the selected style (styled)
     */
    @JvmStatic
    @StyleRes
    fun getThemeForService(context: Context, serviceId: Int): Int {
        val res = context.resources
        val lightThemeKey = res.getString(R.string.light_theme_key)
        val blackThemeKey = res.getString(R.string.black_theme_key)
        val automaticDeviceThemeKey = res.getString(R.string.auto_device_theme_key)

        val selectedThemeKey = getSelectedThemeKey(context)

        var baseTheme = R.style.DarkTheme // default to dark theme
        when (selectedThemeKey) {
            lightThemeKey -> baseTheme = R.style.LightTheme

            blackThemeKey -> baseTheme = R.style.BlackTheme

            automaticDeviceThemeKey -> {
                baseTheme = if (isDeviceDarkThemeEnabled(context)) {
                    // use the dark theme variant preferred by the user
                    val selectedNightThemeKey = getSelectedNightThemeKey(context)
                    if (selectedNightThemeKey == blackThemeKey) {
                        R.style.BlackTheme
                    } else {
                        R.style.DarkTheme
                    }
                } else {
                    // there is only one day theme
                    R.style.LightTheme
                }
            }
        }

        if (serviceId <= -1) {
            return baseTheme
        }

        val service = try {
            NewPipe.getService(serviceId)
        } catch (_: ExtractionException) {
            return baseTheme
        }

        var themeName = when (baseTheme) {
            R.style.LightTheme -> "LightTheme"
            R.style.BlackTheme -> "BlackTheme"
            else -> "DarkTheme"
        }

        themeName += ".${service.serviceInfo.name}"
        val resourceId = getThemeOrDefault(themeName, baseTheme)

        return if (resourceId > 0) resourceId else baseTheme
    }

    @JvmStatic
    @StyleRes
    fun getSettingsThemeStyle(context: Context): Int {
        val res = context.resources
        val lightTheme = res.getString(R.string.light_theme_key)
        val blackTheme = res.getString(R.string.black_theme_key)
        val automaticDeviceTheme = res.getString(R.string.auto_device_theme_key)

        return when (getSelectedThemeKey(context)) {
            lightTheme -> R.style.LightSettingsTheme

            blackTheme -> R.style.BlackSettingsTheme

            automaticDeviceTheme -> {
                if (isDeviceDarkThemeEnabled(context)) {
                    // use the dark theme variant preferred by the user
                    if (getSelectedNightThemeKey(context) == blackTheme) {
                        R.style.BlackSettingsTheme
                    } else {
                        R.style.DarkSettingsTheme
                    }
                } else {
                    // there is only one day theme
                    R.style.LightSettingsTheme
                }
            }

            else -> R.style.DarkSettingsTheme
        }
    }

    /**
     * Get a color from an attr styled according to the context's theme.
     *
     * @param context   Android app context
     * @param attrColor attribute reference of the resource
     * @return the color
     */
    @JvmStatic
    fun resolveColorFromAttr(context: Context, @AttrRes attrColor: Int): Int {
        val value = TypedValue()
        context.theme.resolveAttribute(attrColor, value, true)

        if (value.resourceId != 0) {
            return ContextCompat.getColor(context, value.resourceId)
        }

        return value.data
    }

    /**
     * Resolves a [Drawable] by its id.
     *
     * @param context   Context
     * @param attrResId Resource id
     * @return the [Drawable]
     */
    @JvmStatic
    fun resolveDrawable(context: Context, @AttrRes attrResId: Int): Drawable? {
        val typedValue = TypedValue()
        context.theme.resolveAttribute(attrResId, typedValue, true)
        return AppCompatResources.getDrawable(context, typedValue.resourceId)
    }

    /**
     * Gets a runtime dimen from the `android` package. Should be used for dimens for which
     * normal accessing with `R.dimen.` is not available.
     *
     * @param context context
     * @param name    dimen resource name (e.g. navigation_bar_height)
     * @return the obtained dimension, in pixels, or 0 if the resource could not be resolved
     */
    @JvmStatic
    fun getAndroidDimenPx(context: Context, name: String): Int {
        val resId = context.resources.getIdentifier(name, "dimen", "android")
        if (resId <= 0) {
            return 0
        }
        return context.resources.getDimensionPixelSize(resId)
    }

    private fun getSelectedThemeKey(context: Context): String {
        val themeKey = context.getString(R.string.theme_key)
        val defaultTheme = context.getString(R.string.default_theme_value)
        return PreferenceManager.getDefaultSharedPreferences(context)
            .getString(themeKey, defaultTheme) ?: defaultTheme
    }

    private fun getSelectedNightThemeKey(context: Context): String {
        val nightThemeKey = context.getString(R.string.night_theme_key)
        val defaultNightTheme = context.resources.getString(R.string.default_night_theme_value)
        return PreferenceManager.getDefaultSharedPreferences(context)
            .getString(nightThemeKey, defaultNightTheme) ?: defaultNightTheme
    }

    /**
     * Sets the title to the activity, if the activity is an [AppCompatActivity] and has an
     * action bar.
     *
     * @param activity the activity to set the title of
     * @param title    the title to set to the activity
     */
    @JvmStatic
    fun setTitleToAppCompatActivity(activity: Activity?, title: CharSequence?) {
        if (activity is AppCompatActivity) {
            activity.supportActionBar?.setTitle(title)
        }
    }

    /**
     * Get the device theme.
     *
     * It will return true if the device's theme is dark, false otherwise.
     *
     * From https://developer.android.com/guide/topics/ui/look-and-feel/darktheme#java
     *
     * @param context the context to use
     * @return true:dark theme, false:light or unknown
     */
    @JvmStatic
    fun isDeviceDarkThemeEnabled(context: Context): Boolean {
        val deviceTheme = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return deviceTheme == Configuration.UI_MODE_NIGHT_YES
    }

    @JvmStatic
    fun setDayNightMode(context: Context) {
        setDayNightMode(context, getSelectedThemeKey(context))
    }

    @JvmStatic
    fun setDayNightMode(context: Context, selectedThemeKey: String) {
        val res = context.resources
        when (selectedThemeKey) {
            res.getString(R.string.light_theme_key) -> {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            }

            res.getString(R.string.dark_theme_key),
            res.getString(R.string.black_theme_key) -> {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            }

            else -> {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
            }
        }
    }

    /**
     * Calculates the grid span count for channel items.
     *
     * @param context the context to use
     * @return the span count of grid channel items
     */
    @JvmStatic
    fun getGridSpanCountChannels(context: Context): Int {
        return getGridSpanCount(
            context,
            context.resources.getDimensionPixelSize(R.dimen.channel_item_grid_min_width)
        )
    }

    /**
     * Calculates the number of grid stream info items that can fit horizontally on the screen. The
     * width of a grid stream info item is obtained from the thumbnail width plus the right and left
     * paddings.
     *
     * @param context the context to use
     * @return the span count of grid stream info items
     */
    @JvmStatic
    fun getGridSpanCountStreams(context: Context): Int {
        val res = context.resources
        return getGridSpanCount(
            context,
            res.getDimensionPixelSize(R.dimen.video_item_grid_thumbnail_image_width) +
                res.getDimensionPixelSize(R.dimen.video_item_search_padding) * 2
        )
    }

    /**
     * Calculates the number of grid items that can fit horizontally on the screen based on the
     * minimum width.
     *
     * @param context  the context to use
     * @param minWidth the minimum width of items in the grid
     * @return the span count of grid list items
     */
    @JvmStatic
    fun getGridSpanCount(context: Context, minWidth: Int): Int {
        return max(1, context.resources.displayMetrics.widthPixels / minWidth)
    }

    @StyleRes
    private fun getThemeOrDefault(name: String, @StyleRes baseTheme: Int): Int {
        return when (name) {
            "LightTheme.YouTube" -> R.style.LightTheme_YouTube
            "DarkTheme.YouTube" -> R.style.DarkTheme_YouTube
            "BlackTheme.YouTube" -> R.style.BlackTheme_YouTube
            "LightTheme.SoundCloud" -> R.style.LightTheme_SoundCloud
            "DarkTheme.SoundCloud" -> R.style.DarkTheme_SoundCloud
            "BlackTheme.SoundCloud" -> R.style.BlackTheme_SoundCloud
            "LightTheme.PeerTube" -> R.style.LightTheme_PeerTube
            "DarkTheme.PeerTube" -> R.style.DarkTheme_PeerTube
            "BlackTheme.PeerTube" -> R.style.BlackTheme_PeerTube
            "LightTheme.media.ccc.de" -> R.style.LightTheme_media_ccc_de
            "DarkTheme.media.ccc.de" -> R.style.DarkTheme_media_ccc_de
            "BlackTheme.media.ccc.de" -> R.style.BlackTheme_media_ccc_de
            "LightTheme.Bandcamp" -> R.style.LightTheme_Bandcamp
            "DarkTheme.Bandcamp" -> R.style.DarkTheme_Bandcamp
            "BlackTheme.Bandcamp" -> R.style.BlackTheme_Bandcamp
            else -> baseTheme
        }
    }
}
