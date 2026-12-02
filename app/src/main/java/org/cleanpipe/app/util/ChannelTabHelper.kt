package org.cleanpipe.app.util

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import org.cleanpipe.app.R
import org.cleanpipe.extractor.channel.tabs.ChannelTabs
import org.cleanpipe.extractor.linkhandler.ListLinkHandler

object ChannelTabHelper {
    @JvmStatic
    fun isStreamsTab(tab: String): Boolean = when (tab) {
        ChannelTabs.VIDEOS,
        ChannelTabs.TRACKS,
        ChannelTabs.LIKES,
        ChannelTabs.SHORTS,
        ChannelTabs.LIVESTREAMS,
        ChannelTabs.PODCASTS,
        ChannelTabs.COURSES -> true

        else -> false
    }

    @JvmStatic
    fun isStreamsTab(tab: ListLinkHandler): Boolean {
        val contentFilters = tab.contentFilters
        return if (contentFilters.isEmpty()) false else isStreamsTab(contentFilters[0])
    }

    @StringRes
    private fun getShowTabKey(tab: String): Int = when (tab) {
        ChannelTabs.VIDEOS -> R.string.show_channel_tabs_videos
        ChannelTabs.TRACKS -> R.string.show_channel_tabs_tracks
        ChannelTabs.SHORTS -> R.string.show_channel_tabs_shorts
        ChannelTabs.LIVESTREAMS -> R.string.show_channel_tabs_livestreams
        ChannelTabs.CHANNELS -> R.string.show_channel_tabs_channels
        ChannelTabs.PLAYLISTS -> R.string.show_channel_tabs_playlists
        ChannelTabs.ALBUMS -> R.string.show_channel_tabs_albums
        ChannelTabs.LIKES -> R.string.show_channel_tabs_likes
        ChannelTabs.PODCASTS -> R.string.show_channel_tabs_podcasts
        ChannelTabs.COURSES -> R.string.show_channel_tabs_courses
        else -> -1
    }

    @StringRes
    private fun getFetchFeedTabKey(tab: String): Int = when (tab) {
        ChannelTabs.VIDEOS -> R.string.fetch_channel_tabs_videos
        ChannelTabs.TRACKS -> R.string.fetch_channel_tabs_tracks
        ChannelTabs.SHORTS -> R.string.fetch_channel_tabs_shorts
        ChannelTabs.LIVESTREAMS -> R.string.fetch_channel_tabs_livestreams
        ChannelTabs.LIKES -> R.string.fetch_channel_tabs_likes
        ChannelTabs.PODCASTS -> R.string.fetch_channel_tabs_podcasts
        ChannelTabs.COURSES -> R.string.fetch_channel_tabs_courses
        else -> -1
    }

    @JvmStatic
    @StringRes
    fun getTranslationKey(tab: String): Int = when (tab) {
        ChannelTabs.VIDEOS -> R.string.channel_tab_videos
        ChannelTabs.TRACKS -> R.string.channel_tab_tracks
        ChannelTabs.SHORTS -> R.string.channel_tab_shorts
        ChannelTabs.LIVESTREAMS -> R.string.channel_tab_livestreams
        ChannelTabs.CHANNELS -> R.string.channel_tab_channels
        ChannelTabs.PLAYLISTS -> R.string.channel_tab_playlists
        ChannelTabs.ALBUMS -> R.string.channel_tab_albums
        ChannelTabs.LIKES -> R.string.channel_tab_likes
        ChannelTabs.PODCASTS -> R.string.channel_tab_podcasts
        ChannelTabs.COURSES -> R.string.channel_tab_courses
        else -> R.string.unknown_content
    }

    @JvmStatic
    fun showChannelTab(
        context: Context,
        sharedPreferences: SharedPreferences,
        @StringRes key: Int
    ): Boolean {
        val enabledTabs = sharedPreferences.getStringSet(
            context.getString(R.string.show_channel_tabs_key),
            null
        ) ?: return true
        return enabledTabs.contains(context.getString(key))
    }

    @JvmStatic
    fun showChannelTab(
        context: Context,
        sharedPreferences: SharedPreferences,
        tab: String
    ): Boolean {
        val key = getShowTabKey(tab)
        return if (key == -1) false else showChannelTab(context, sharedPreferences, key)
    }

    @JvmStatic
    fun fetchFeedChannelTab(
        context: Context,
        sharedPreferences: SharedPreferences,
        tab: ListLinkHandler
    ): Boolean {
        val contentFilters = tab.contentFilters
        if (contentFilters.isEmpty()) return false
        val key = getFetchFeedTabKey(contentFilters[0])
        if (key == -1) return false
        val enabledTabs = sharedPreferences.getStringSet(
            context.getString(R.string.feed_fetch_channel_tabs_key),
            null
        ) ?: return true
        return enabledTabs.contains(context.getString(key))
    }
}
