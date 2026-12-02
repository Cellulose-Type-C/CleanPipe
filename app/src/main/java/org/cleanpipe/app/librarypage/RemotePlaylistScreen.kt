package org.cleanpipe.app.librarypage

import android.app.Application
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.app.NewPipeDatabase
import org.cleanpipe.app.R
import org.cleanpipe.app.core.navigation.appNavigator
import org.cleanpipe.app.core.playback.Media3Playback
import org.cleanpipe.app.database.playlist.model.PlaylistRemoteEntity
import org.cleanpipe.app.database.stream.model.StreamEntity
import org.cleanpipe.app.local.dialog.AddToPlaylistSheet
import org.cleanpipe.app.local.playlist.RemotePlaylistManager
import org.cleanpipe.app.newui.AppVideoActions
import org.cleanpipe.app.newui.toStreamInfoItem
import org.cleanpipe.app.newui.toVideoItem
import org.cleanpipe.app.newui.toVideoRequest
import org.cleanpipe.app.newui.uiTheme
import org.cleanpipe.app.util.ExtractorHelper
import org.cleanpipe.app.util.Localization
import org.cleanpipe.app.util.external_communication.ShareUtils
import org.cleanpipe.app.util.image.ImageStrategy
import org.cleanpipe.extractor.Page
import org.cleanpipe.extractor.playlist.PlaylistInfo
import org.cleanpipe.extractor.stream.StreamInfoItem
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.ActionPill
import org.cleanpipe.ui.components.Avatar
import org.cleanpipe.ui.components.EmptyState
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.components.MenuItem
import org.cleanpipe.ui.components.OverflowMenu
import org.cleanpipe.ui.components.PlaylistCover
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.components.TextAction
import org.cleanpipe.ui.components.VideoRow
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.components.VideoRowSkeleton
import org.cleanpipe.ui.menu.VideoMenuSheet
import org.cleanpipe.ui.resources.Res as UiRes
import org.cleanpipe.ui.resources.ui_play_in_play_mode
import org.cleanpipe.ui.resources.ui_shuffle
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.ui.videoDetailsText

/**
 * Compose host fragment for viewing a remote playlist, replacing the legacy XML PlaylistFragment.
 */
class RemotePlaylistFragment : ComposeScreen() {
    private val viewModel: RemotePlaylistViewModel by viewModels()

    override val theme: UiTheme
        get() = uiTheme(requireContext())

    override val hidesHeaderOnScroll: Boolean
        get() = false

    @Composable
    override fun Content() {
        val videoActions = remember { AppVideoActions(requireContext()) }
        RemotePlaylistScreen(
            viewModel = viewModel,
            fragment = this,
            videoActions = videoActions,
            onBack = ::goBack,
            onOpenChannel = { serviceId, url, name ->
                requireActivity().appNavigator().openChannel(requireActivity(), serviceId, url, name)
            }
        )
    }

    companion object {
        internal const val ARG_SERVICE_ID = "serviceId"
        internal const val ARG_URL = "url"
        internal const val ARG_TITLE = "title"

        fun newInstance(serviceId: Int, url: String, title: String): RemotePlaylistFragment = RemotePlaylistFragment().apply {
            arguments = Bundle().apply {
                putInt(ARG_SERVICE_ID, serviceId)
                putString(ARG_URL, url)
                putString(ARG_TITLE, title)
            }
        }

        fun isScreen(fragment: Fragment?): Boolean = fragment is RemotePlaylistFragment
    }
}

internal data class RemotePlaylistState(
    val serviceId: Int,
    val url: String,
    val title: String,
    val loading: Boolean = true,
    val error: Boolean = false,
    val info: PlaylistInfo? = null,
    val videos: List<VideoItem> = emptyList(),
    val streamItems: List<StreamInfoItem> = emptyList(),
    val hasNextPage: Boolean = false,
    val loadingMore: Boolean = false,
    val loadMoreError: Boolean = false,
    val isBookmarked: Boolean = false
)

internal class RemotePlaylistViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {
    private val serviceId: Int = savedStateHandle.get<Int>(RemotePlaylistFragment.ARG_SERVICE_ID) ?: -1
    private val url: String = savedStateHandle.get<String>(RemotePlaylistFragment.ARG_URL).orEmpty()
    private val initialTitle: String = savedStateHandle.get<String>(RemotePlaylistFragment.ARG_TITLE).orEmpty()

    private val remotePlaylistManager = RemotePlaylistManager(NewPipeDatabase.getInstance(application))
    private val _state = MutableStateFlow(
        RemotePlaylistState(serviceId = serviceId, url = url, title = initialTitle)
    )
    val state: StateFlow<RemotePlaylistState> = _state.asStateFlow()

    private var nextPage: Page? = null
    private var bookmarkEntity: PlaylistRemoteEntity? = null
    private var loadJob: Job? = null
    private var moreJob: Job? = null
    private var bookmarkJob: Job? = null

    init {
        load(forceRefresh = false)
    }

    fun load(forceRefresh: Boolean = false) {
        loadJob?.cancel()
        moreJob?.cancel()
        _state.update { it.copy(loading = true, error = false, loadMoreError = false) }
        loadJob = viewModelScope.launch {
            try {
                val info = ExtractorHelper.getPlaylistInfo(serviceId, url, forceRefresh)
                nextPage = info.nextPage
                val items = info.relatedItems.filterIsInstance<StreamInfoItem>()
                _state.update {
                    it.copy(
                        loading = false,
                        error = false,
                        info = info,
                        title = info.name.ifBlank { it.title },
                        streamItems = items,
                        videos = items.map { item -> item.toVideoItem() },
                        hasNextPage = info.hasNextPage(),
                        loadingMore = false,
                        loadMoreError = false
                    )
                }
                observeBookmark(info)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                _state.update { it.copy(loading = false, error = true) }
            }
        }
    }

    fun loadMore() {
        val page = nextPage ?: return
        if (moreJob?.isActive == true) return
        _state.update { it.copy(loadingMore = true, loadMoreError = false) }
        moreJob = viewModelScope.launch {
            try {
                val result = ExtractorHelper.getMorePlaylistItems(serviceId, url, page)
                nextPage = result.nextPage
                val newItems = result.items.filterIsInstance<StreamInfoItem>()
                _state.update { current ->
                    val mergedStreams = current.streamItems + newItems
                    current.copy(
                        streamItems = mergedStreams,
                        videos = mergedStreams.map { it.toVideoItem() },
                        hasNextPage = result.hasNextPage(),
                        loadingMore = false,
                        loadMoreError = false
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                _state.update { it.copy(loadingMore = false, loadMoreError = true) }
            }
        }
    }

    private fun observeBookmark(info: PlaylistInfo) {
        if (bookmarkJob != null) return
        bookmarkJob = viewModelScope.launch {
            remotePlaylistManager.getPlaylist(info).collect { list ->
                val existing = list.firstOrNull()
                bookmarkEntity = existing
                _state.update { it.copy(isBookmarked = existing != null) }
                if (existing != null && !existing.isIdenticalTo(info)) {
                    remotePlaylistManager.onUpdate(existing.uid, info)
                }
            }
        }
    }

    fun toggleBookmark() {
        val info = _state.value.info ?: return
        val existing = bookmarkEntity
        viewModelScope.launch {
            if (existing == null) {
                remotePlaylistManager.onBookmark(info)
            } else {
                remotePlaylistManager.deletePlaylist(existing.uid)
            }
        }
    }
}

@Composable
internal fun RemotePlaylistScreen(
    viewModel: RemotePlaylistViewModel,
    fragment: Fragment,
    videoActions: AppVideoActions,
    onBack: () -> Unit,
    onOpenChannel: (serviceId: Int, url: String, name: String) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalUiColors.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<VideoItem?>(null) }

    val rowActions = remember(context, videoActions, state.videos) {
        VideoRowActions(
            open = { video ->
                val idx = state.videos.indexOf(video).coerceAtLeast(0)
                videoActions.playAll(context, state.videos, idx)
            },
            menu = { menuFor = it },
            press = videoActions::prefetch,
            openChannel = { video ->
                val channelUrl = video.channelUrl
                if (!channelUrl.isNullOrBlank()) {
                    onOpenChannel(video.serviceId, channelUrl, video.channelName)
                }
            }
        )
    }

    val overflowItems = buildList {
        if (state.videos.isNotEmpty()) {
            add(
                MenuItem(stringResource(R.string.add_to_playlist)) {
                    val entities = state.streamItems.map { StreamEntity(it) }
                    AddToPlaylistSheet.show(fragment, entities)
                }
            )
            add(
                MenuItem(org.jetbrains.compose.resources.stringResource(UiRes.string.ui_play_in_play_mode)) {
                    Media3Playback.playQueue(
                        context,
                        state.videos.map { it.toVideoRequest() },
                        0,
                        0L,
                        true,
                        state.title
                    )
                }
            )
            add(
                MenuItem(stringResource(R.string.enqueue)) {
                    val enqueued = Media3Playback.enqueue(state.videos.map { it.toVideoRequest() }, next = false)
                    val msg = if (enqueued) R.string.play_mode_added_to_queue else R.string.play_mode_queue_unavailable
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            )
        }
        add(
            MenuItem(stringResource(R.string.share)) {
                ShareUtils.shareText(context, state.title, state.url, state.info?.thumbnails.orEmpty())
            }
        )
        add(
            MenuItem(stringResource(R.string.open_in_browser)) {
                ShareUtils.openUrlInBrowser(context, state.url)
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.page)
    ) {
        ScreenTopBar(title = "", onBack = onBack) {
            if (state.info != null) {
                IconAction(
                    icon = if (state.isBookmarked) UiIcons.Check else UiIcons.Bookmark,
                    description = stringResource(
                        if (state.isBookmarked) R.string.unbookmark_playlist else R.string.bookmark_playlist
                    ),
                    tint = if (state.isBookmarked) colors.accent else colors.textPrimary,
                    onClick = viewModel::toggleBookmark
                )
            }
            OverflowMenu(overflowItems)
        }

        when {
            state.loading && state.videos.isEmpty() -> {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(6) { VideoRowSkeleton() }
                }
            }

            state.error && state.videos.isEmpty() -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    EmptyState(
                        icon = UiIcons.Error,
                        title = state.title.ifBlank { stringResource(R.string.network_error) },
                        message = stringResource(R.string.network_error),
                        primaryLabel = stringResource(R.string.retry),
                        onPrimary = { viewModel.load(forceRefresh = true) }
                    )
                }
            }

            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(key = "header") {
                        RemotePlaylistHeader(
                            state = state,
                            onOpenChannel = onOpenChannel
                        )
                    }

                    if (state.videos.isNotEmpty()) {
                        item(key = "actions") {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                ActionPill(
                                    label = stringResource(R.string.play_all),
                                    icon = UiIcons.Play,
                                    primary = true,
                                    onClick = { videoActions.playAll(context, state.videos, 0) }
                                )
                                ActionPill(
                                    label = org.jetbrains.compose.resources.stringResource(UiRes.string.ui_shuffle),
                                    icon = UiIcons.Shuffle,
                                    primary = false,
                                    onClick = { videoActions.playAll(context, state.videos.shuffled(), 0) }
                                )
                                ActionPill(
                                    label = stringResource(R.string.enqueue),
                                    icon = UiIcons.AddToQueue,
                                    primary = false,
                                    onClick = {
                                        val enqueued = Media3Playback.enqueue(
                                            state.videos.map { it.toVideoRequest() },
                                            next = false
                                        )
                                        val msg = if (enqueued) {
                                            R.string.play_mode_added_to_queue
                                        } else {
                                            R.string.play_mode_queue_unavailable
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }
                    }

                    itemsIndexed(
                        state.videos,
                        key = { index, video -> "rp-$index-${video.url}" },
                        contentType = { _, _ -> "video" }
                    ) { index, video ->
                        if (index >= state.videos.lastIndex - 3 &&
                            state.hasNextPage &&
                            !state.loadingMore &&
                            !state.loadMoreError
                        ) {
                            LaunchedEffect(state.videos.size) {
                                viewModel.loadMore()
                            }
                        }
                        VideoRow(
                            video = video,
                            details = videoDetailsText(video, withChannel = true),
                            actions = rowActions
                        )
                    }

                    if (state.loadingMore) {
                        item(key = "loading_more") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            ) {
                                CircularProgressIndicator(color = colors.accent, strokeWidth = 2.5.dp)
                            }
                        }
                    } else if (state.loadMoreError) {
                        item(key = "load_more_error") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            ) {
                                TextAction(
                                    label = stringResource(R.string.retry),
                                    onClick = viewModel::loadMore
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    VideoMenuSheet(
        video = menuFor,
        fragment = fragment,
        actions = videoActions,
        onDismiss = { menuFor = null }
    )
}

@Composable
private fun RemotePlaylistHeader(
    state: RemotePlaylistState,
    onOpenChannel: (serviceId: Int, url: String, name: String) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalUiColors.current
    val info = state.info
    val coverUrl = remember(info, state.videos) {
        info?.thumbnails?.let { ImageStrategy.imageListToDbUrl(it) }
            ?: state.videos.firstOrNull()?.thumbnailUrl
    }
    val uploaderAvatarUrl = remember(info) {
        info?.uploaderAvatars?.let { ImageStrategy.imageListToDbUrl(it) }
    }
    val totalDuration = remember(state.videos) {
        state.videos.sumOf { it.durationSeconds.coerceAtLeast(0L) }
    }
    val statsText = remember(info, state.videos.size, state.hasNextPage, totalDuration) {
        val count = info?.streamCount ?: state.videos.size.toLong()
        val countStr = Localization.localizeStreamCount(context, count)
        if (totalDuration > 0) {
            Localization.concatenateStrings(
                countStr,
                Localization.getDurationString(totalDuration, !state.hasNextPage, true)
            )
        } else {
            countStr
        }
    }
    val description = info?.description?.content.orEmpty().trim()
    var expanded by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        PlaylistCover(
            thumbnailUrl = coverUrl,
            modifier = Modifier
                .fillMaxWidth()
                .height(184.dp),
            corner = 12.dp,
            strip = 8.dp,
            stripInset = 16.dp
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = state.title,
            color = colors.textPrimary,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.height(6.dp))
        val uploaderName = info?.uploaderName.orEmpty()
        val uploaderUrl = info?.uploaderUrl.orEmpty()
        if (uploaderName.isNotBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .let { base ->
                        if (uploaderUrl.isNotBlank() && info != null) {
                            base.clickable(role = Role.Button) {
                                onOpenChannel(info.serviceId, uploaderUrl, uploaderName)
                            }
                        } else {
                            base
                        }
                    }
                    .padding(vertical = 4.dp)
            ) {
                Avatar(uploaderAvatarUrl, uploaderName, 24.dp)
                Text(
                    text = uploaderName,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else if (info != null) {
            Text(
                text = stringResource(R.string.playlist_no_uploader),
                color = colors.textSecondary,
                fontSize = 13.sp
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = statsText,
            color = colors.textSecondary,
            fontSize = 13.sp
        )
        if (description.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = description,
                color = colors.textSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis
            )
            TextAction(
                label = stringResource(if (expanded) R.string.show_less else R.string.show_more),
                onClick = { expanded = !expanded },
                fontSize = 13
            )
        }
    }
}
