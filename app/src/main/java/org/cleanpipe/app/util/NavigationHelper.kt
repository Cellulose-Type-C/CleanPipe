package org.cleanpipe.app.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import com.jakewharton.processphoenix.ProcessPhoenix
import org.cleanpipe.app.MainActivity
import org.cleanpipe.app.NewPipeDatabase
import org.cleanpipe.app.R
import org.cleanpipe.app.RouterActivity
import org.cleanpipe.app.core.playback.Media3Playback
import org.cleanpipe.app.core.playback.queue.PlayQueue
import org.cleanpipe.app.download.DownloadActivity
import org.cleanpipe.app.playmode.PlayModeActivity
import org.cleanpipe.app.settings.SettingsActivity
import org.cleanpipe.app.settings.SettingsDialogs
import org.cleanpipe.app.util.ListHelper.getUrlAndNonTorrentStreams
import org.cleanpipe.app.util.external_communication.ShareUtils
import org.cleanpipe.extractor.NewPipe
import org.cleanpipe.extractor.StreamingService
import org.cleanpipe.extractor.exceptions.ExtractionException
import org.cleanpipe.extractor.stream.AudioStream
import org.cleanpipe.extractor.stream.DeliveryMethod
import org.cleanpipe.extractor.stream.Stream
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.extractor.stream.VideoStream
import org.cleanpipe.shared.extensions.navigateTo
import org.cleanpipe.shared.navigation.Destination
import org.cleanpipe.ui.components.InfoboxDoodle
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.VideoPopup

object NavigationHelper {
    // Playback actions used by playlist/share compatibility entry points

    @JvmStatic
    fun playOnPopupPlayer(
        context: Context,
        queue: PlayQueue,
        @Suppress("UNUSED_PARAMETER") resumePlayback: Boolean
    ) {
        val requests = queue.toVideoRequests()
        if (requests.isNotEmpty()) {
            VideoPopup.openQueue(
                context,
                requests,
                queue.index.coerceIn(0, requests.size - 1)
            )
        }
    }

    @JvmStatic
    fun playInPlayMode(
        context: Context,
        queue: PlayQueue,
        @Suppress("UNUSED_PARAMETER") resumePlayback: Boolean
    ) {
        queue.play(context, true, true)
        context.startActivity(getPlayModeActivityIntent(context))
    }

    @JvmStatic
    fun enqueueOnPlayer(context: Context, queue: PlayQueue) {
        if (queue.isEmpty) {
            return
        }
        if (Media3Playback.isAudioActive()) {
            queue.enqueueInPlayMode(context)
        } else {
            queue.toVideoRequests().forEach { request ->
                VideoPage.enqueue(context, request)
            }
        }
        Toast.makeText(context, R.string.enqueued, Toast.LENGTH_SHORT).show()
    }

    // External Players

    @JvmStatic
    fun playOnExternalAudioPlayer(context: Context, info: StreamInfo) {
        val audioStreams = info.audioStreams
        if (audioStreams.isNullOrEmpty()) {
            Toast.makeText(context, R.string.audio_streams_empty, Toast.LENGTH_SHORT).show()
            return
        }

        val audioStreamsForExternalPlayers = getUrlAndNonTorrentStreams(audioStreams)
        if (audioStreamsForExternalPlayers.isEmpty()) {
            Toast.makeText(
                context,
                R.string.no_audio_streams_available_for_external_players,
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val index = ListHelper.getDefaultAudioFormat(context, audioStreamsForExternalPlayers)
        val audioStream = audioStreamsForExternalPlayers[index]

        playOnExternalPlayer(context, info.name, info.uploaderName, audioStream)
    }

    @JvmStatic
    fun playOnExternalVideoPlayer(context: Context, info: StreamInfo) {
        val videoStreams = info.videoStreams
        if (videoStreams.isNullOrEmpty()) {
            Toast.makeText(context, R.string.video_streams_empty, Toast.LENGTH_SHORT).show()
            return
        }

        val videoStreamsForExternalPlayers = ListHelper.getSortedStreamVideosList(
            context,
            getUrlAndNonTorrentStreams(videoStreams),
            null,
            false,
            false
        )
        if (videoStreamsForExternalPlayers.isEmpty()) {
            Toast.makeText(
                context,
                R.string.no_video_streams_available_for_external_players,
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val index = ListHelper.getDefaultResolutionIndex(context, videoStreamsForExternalPlayers)
        val videoStream = videoStreamsForExternalPlayers[index]
        playOnExternalPlayer(context, info.name, info.uploaderName, videoStream)
    }

    private fun playOnExternalPlayer(
        context: Context,
        name: String?,
        artist: String?,
        stream: Stream
    ) {
        val deliveryMethod = stream.deliveryMethod
        if (!stream.isUrl || deliveryMethod == DeliveryMethod.TORRENT) {
            Toast.makeText(
                context,
                R.string.selected_stream_external_player_not_supported,
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val mimeType = when (deliveryMethod) {
            DeliveryMethod.PROGRESSIVE_HTTP -> stream.format?.mimeType ?: when (stream) {
                is AudioStream -> "audio/*"
                is VideoStream -> "video/*"
                else -> return
            }

            DeliveryMethod.HLS -> "application/x-mpegURL"

            DeliveryMethod.DASH -> "application/dash+xml"

            DeliveryMethod.SS -> "application/vnd.ms-sstr+xml"

            else -> ""
        }

        val streamUri = Uri.parse(stream.content)
        val scheme = streamUri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") {
            return
        }

        val intent = Intent().apply {
            action = Intent.ACTION_VIEW
            setDataAndType(streamUri, mimeType)
            putExtra(Intent.EXTRA_TITLE, name)
            putExtra("title", name)
            putExtra("artist", artist)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        resolveActivityOrAskToInstall(context, intent)
    }

    private fun resolveActivityOrAskToInstall(context: Context, intent: Intent) {
        if (!ShareUtils.tryOpenIntentInApp(context, intent)) {
            if (context is Activity) {
                SettingsDialogs.showConfirmBox(
                    context,
                    context.getString(R.string.no_player_found),
                    null,
                    context.getString(R.string.install),
                    context.getString(R.string.cancel),
                    InfoboxDoodle.PLAYBACK,
                    true,
                    {
                        ShareUtils.installApp(context, context.getString(R.string.vlc_package))
                    },
                    {
                        Log.i("NavigationHelper", "You unlocked a secret unicorn.")
                    }
                )
            } else {
                Toast.makeText(context, R.string.no_player_found_toast, Toast.LENGTH_LONG).show()
            }
        }
    }

    // Through Intents

    @JvmStatic
    fun openSearch(context: Context, serviceId: Int, searchString: String?) {
        val mIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(KEY_SERVICE_ID, serviceId)
            putExtra(KEY_SEARCH_STRING, searchString)
            putExtra(KEY_OPEN_SEARCH, true)
        }
        context.startActivity(mIntent)
    }

    /**
     * Opens the channel page when no FragmentManager is available.
     */
    @JvmStatic
    fun openChannelFragmentUsingIntent(
        context: Context,
        serviceId: Int,
        url: String,
        title: String
    ) {
        val intent = getOpenIntent(context, url, serviceId, StreamingService.LinkType.CHANNEL).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(KEY_TITLE, title)
        }
        context.startActivity(intent)
    }

    @JvmStatic
    fun openRouterActivity(context: Context, url: String) {
        val mIntent = Intent(context, RouterActivity::class.java).apply {
            data = Uri.parse(url)
        }
        context.startActivity(mIntent)
    }

    @JvmStatic
    fun openAbout(context: Context) {
        context.navigateTo(Destination.About)
    }

    @JvmStatic
    fun openSettings(context: Context) {
        // TODO: Replace with "context.navigateTo(Destination.Settings)" later
        context.startActivity(Intent(context, SettingsActivity::class.java))
    }

    @JvmStatic
    fun openDownloads(activity: Activity) {
        activity.startActivity(Intent(activity, DownloadActivity::class.java))
    }

    @JvmStatic
    fun getPlayModeActivityIntent(context: Context): Intent = Intent(context, PlayModeActivity::class.java)
        .putExtra(PlayModeActivity.EXTRA_PLAYBACK_STARTED, true)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

    @JvmStatic
    fun openPlayMode(context: Context) {
        openPlayMode(context, false)
    }

    private fun openPlayMode(context: Context, playbackStarted: Boolean) {
        val intent = getPlayModeActivityIntent(context)
            .putExtra(PlayModeActivity.EXTRA_PLAYBACK_STARTED, playbackStarted)
        context.startActivity(intent)
    }

    // Link handling

    private fun getOpenIntent(
        context: Context,
        url: String,
        serviceId: Int,
        type: StreamingService.LinkType
    ): Intent = Intent(context, MainActivity::class.java).apply {
        putExtra(KEY_SERVICE_ID, serviceId)
        putExtra(KEY_URL, url)
        putExtra(KEY_LINK_TYPE, type)
    }

    @JvmStatic
    @Throws(ExtractionException::class)
    fun getIntentByLink(context: Context, url: String): Intent = getIntentByLink(context, NewPipe.getServiceByUrl(url), url)

    @JvmStatic
    @Throws(ExtractionException::class)
    fun getIntentByLink(
        context: Context,
        service: StreamingService,
        url: String
    ): Intent {
        val linkType = service.getLinkTypeByUrl(url)
        if (linkType == StreamingService.LinkType.NONE) {
            throw ExtractionException(
                "Url not known to service. service=$service url=$url"
            )
        }
        return getOpenIntent(context, url, service.serviceId, linkType)
    }

    @JvmStatic
    fun getChannelIntent(context: Context, serviceId: Int, url: String): Intent = getOpenIntent(context, url, serviceId, StreamingService.LinkType.CHANNEL)

    @JvmStatic
    fun getStreamIntent(
        context: Context,
        serviceId: Int,
        url: String,
        title: String?
    ): Intent = getOpenIntent(context, url, serviceId, StreamingService.LinkType.STREAM)
        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtra(KEY_TITLE, title)

    /**
     * Finish this [Activity] as well as all [Activity]s running below it
     * and then start [MainActivity].
     */
    @JvmStatic
    fun restartApp(activity: Activity) {
        NewPipeDatabase.close()
        ProcessPhoenix.triggerRebirth(activity.applicationContext)
    }
}
