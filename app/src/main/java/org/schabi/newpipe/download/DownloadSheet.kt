package org.schabi.newpipe.download

import android.app.Activity
import android.os.Bundle
import android.text.format.Formatter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.ui.R as UiR
import org.cleanpipe.ui.downloads.DownloadChoice
import org.cleanpipe.ui.downloads.DownloadKind
import org.cleanpipe.ui.downloads.DownloadSetupState
import org.cleanpipe.ui.downloads.DownloadViews
import org.schabi.newpipe.error.ErrorInfo
import org.schabi.newpipe.error.ErrorUtil
import org.schabi.newpipe.error.UserAction
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.SubtitlesStream
import org.schabi.newpipe.extractor.stream.VideoStream
import org.schabi.newpipe.newui.uiTheme
import org.schabi.newpipe.streams.io.StoredDirectoryHelper
import org.schabi.newpipe.util.FilenameUtils
import org.schabi.newpipe.util.ListHelper
import org.schabi.newpipe.util.Localization
import org.schabi.newpipe.util.SecondaryStreamHelper

/** CleanPipe's save flow, independent of the old download dialog. */
class DownloadSheet : BottomSheetDialogFragment() {
    private val model = MutableStateFlow(DownloadSetupState())
    private var info: StreamInfo? = null
    private var selections = emptyList<DownloadSelection>()
    private var pending = -1
    private var pendingName = ""
    private var load: Job? = null

    /** The folder is asked for once; after that the saved one is used. */
    private val pickFolder = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        model.value = model.value.copy(busy = false)
        if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
        val uri = result.data?.data ?: return@registerForActivityResult
        val selection = selections.getOrNull(pending)
        val directory = selection?.let { DownloadFolder.remember(requireContext(), uri, it.kind == DownloadKind.AUDIO) }
        if (directory == null) {
            Toast.makeText(context, UiR.string.dl_start_error, Toast.LENGTH_LONG).show()
            return@registerForActivityResult
        }
        Toast.makeText(context, UiR.string.dl_folder_picked, Toast.LENGTH_SHORT).show()
        confirmInFooter(directory)
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_TITLE, com.google.android.material.R.style.ThemeOverlay_Material3_BottomSheetDialog)
        pending = savedInstanceState?.getInt("selection", -1) ?: -1
        pendingName = savedInstanceState?.getString("name").orEmpty()
        info = savedInstanceState?.getSerializable("picker_info") as? StreamInfo
        if (info != null) showFormats(info!!) else loadFormats()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View = DownloadViews.setup(requireContext(), uiTheme(requireContext()), model, ::save, ::loadFormats) { dismiss() }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.behavior?.apply {
            state = BottomSheetBehavior.STATE_EXPANDED
            skipCollapsed = true
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("selection", pending)
        outState.putString("name", pendingName)
        // Rotation while the file picker is open must keep the exact selected stream.
        if (pending >= 0) outState.putSerializable("picker_info", info)
    }

    private fun loadFormats() {
        load?.cancel()
        model.value = DownloadSetupState()
        val serviceId = requireArguments().getInt("service")
        val url = requireArguments().getString("url")!!
        load = lifecycleScope.launch {
            try {
                val fresh = withContext(Dispatchers.IO) {
                    val extractor = NewPipe.getService(serviceId).getStreamExtractor(url)
                    (extractor as? YoutubeStreamExtractor)?.setForDownload(true)
                    StreamInfo.getInfo(extractor)
                }
                info = fresh
                showFormats(fresh)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                model.value = DownloadSetupState(loading = false, error = true)
                if (isAdded) {
                    ErrorUtil.showSnackbar(
                        requireActivity(),
                        ErrorInfo(
                            error,
                            UserAction.DOWNLOAD_OPEN_DIALOG,
                            "Loading download formats",
                            serviceId,
                            url
                        )
                    )
                }
            }
        }
    }

    private fun showFormats(info: StreamInfo) {
        fun eligible(stream: Stream) = stream.isUrl && stream.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && stream.format != null
        val audio = info.audioStreams.filter(::eligible)
        // Every resolution, container and codec is offered: the file can be any of them, and the
        // list used for playback keeps only one stream per resolution and hides the high ones.
        val videos = ListHelper.getAllStreamVideosList(
            info.videoStreams.filter(::eligible),
            info.videoOnlyStreams.filter(::eligible)
        )
        selections = videos.map { video ->
            DownloadSelection(
                video,
                if (video.isVideoOnly) SecondaryStreamHelper.getAudioStreamFor(requireContext(), audio, video) else null
            )
        } + audio.map { DownloadSelection(it) } + info.subtitles.filter(::eligible).map { DownloadSelection(it) }
        val choices = selections.mapIndexed { index, selection ->
            val stream = selection.stream
            val format = selection.outputFormat
            val title = when (stream) {
                is VideoStream -> listOfNotNull(stream.resolution, format.suffix.uppercase(), codecName(stream.codec))
                    .joinToString(" · ")

                is AudioStream -> if (stream.averageBitrate > 0) "${format.suffix.uppercase()} · ${stream.averageBitrate} kbps" else format.getName()

                is SubtitlesStream -> "${stream.displayLanguageName} · ${format.suffix.uppercase()}"

                else -> format.getName()
            }
            val detail = when (stream) {
                is VideoStream -> getString(if (stream.isVideoOnly && selection.audio == null) UiR.string.dl_video_only else UiR.string.dl_video_sound)
                is AudioStream -> Localization.audioTrackName(requireContext(), stream)
                is SubtitlesStream -> stream.languageTag
                else -> ""
            }
            DownloadChoice(index, selection.kind, title, detail, estimatedSize(selection))
        }
        model.value = DownloadSetupState(title = info.name, choices = choices, loading = false)
    }

    private fun save(id: Int, name: String) {
        val selection = selections.getOrNull(id) ?: return
        if (model.value.busy) return
        pending = id
        pendingName = name
        val directory = DownloadFolder.open(requireContext(), selection.kind == DownloadKind.AUDIO)
        if (directory != null) {
            confirmInFooter(directory)
            return
        }
        // No folder yet (or access to it was lost): ask once, and keep the answer
        try {
            model.value = model.value.copy(busy = true)
            pickFolder.launch(DownloadFolder.picker(requireContext()))
        } catch (error: Exception) {
            model.value = model.value.copy(busy = false)
            Toast.makeText(context, UiR.string.dl_start_error, Toast.LENGTH_LONG).show()
        }
    }

    /** Closes the sheet and lets the footer box ask for the confirmation. */
    private fun confirmInFooter(directory: StoredDirectoryHelper) {
        val selection = selections.getOrNull(pending)
        val info = info
        if (selection == null || info == null) {
            Toast.makeText(context, UiR.string.dl_start_error, Toast.LENGTH_LONG).show()
            return
        }
        val context = requireContext()
        val format = model.value.choices.firstOrNull { it.id == pending }?.title.orEmpty()
        DownloadFooter.request(
            context.applicationContext,
            DownloadFooter.Pending(
                info,
                selection,
                directory,
                selection.fileName(FilenameUtils.createFilename(context, pendingName)),
                context.getString(UiR.string.dl_footer_confirm, format, DownloadFolder.displayName(context, directory))
            )
        )
        dismiss()
    }

    /** The name of a codec as shown to people, from the identifier in the stream such as `avc1.640028`. */
    private fun codecName(codec: String?): String? = when (codec?.substringBefore('.')?.lowercase()) {
        null, "" -> null
        "avc1", "avc3" -> "H.264"
        "hvc1", "hev1" -> "HEVC"
        "vp09", "vp9" -> "VP9"
        "vp08", "vp8" -> "VP8"
        "av01" -> "AV1"
        else -> null
    }

    /** Human-readable estimated size from the content lengths the extractor knows, or empty. */
    private fun estimatedSize(selection: DownloadSelection): String {
        val videoBytes = selection.stream.itagItem?.contentLength ?: -1L
        val audioBytes = selection.audio?.itagItem?.contentLength ?: -1L
        // Both streams must have a known size when a mux is involved; for a single stream, one is enough.
        val bytes = when {
            selection.audio != null -> if (videoBytes > 0 && audioBytes > 0) videoBytes + audioBytes else -1L
            else -> videoBytes.takeIf { it > 0 }
        } ?: return ""
        if (bytes <= 0) return ""
        return Formatter.formatShortFileSize(requireContext(), bytes)
    }

    companion object {
        fun create(serviceId: Int, url: String) = DownloadSheet().apply {
            arguments = Bundle().apply {
                putInt("service", serviceId)
                putString("url", url)
            }
        }
    }
}
