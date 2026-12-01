package org.cleanpipe.desktop.ui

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.desktop.data.DesktopDatabase
import org.cleanpipe.desktop.data.DesktopMetadataCache
import org.cleanpipe.desktop.data.toVideoItem
import org.cleanpipe.desktop.data.withDatabaseProgress
import org.cleanpipe.desktop.hosts.DesktopPlayModeController
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.components.VideoRow
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.menu.VideoMenuSheet
import org.cleanpipe.ui.platform.PlatformFragment
import org.cleanpipe.ui.platform.rememberPlatformContext
import org.cleanpipe.ui.platform.showToast
import org.cleanpipe.ui.theme.LibronFontFamily
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.colorfulPageBackground
import org.cleanpipe.videopage.data.Images
import org.cleanpipe.extractor.NewPipe
import org.cleanpipe.extractor.Page
import org.cleanpipe.extractor.playlist.PlaylistInfo
import org.cleanpipe.extractor.stream.StreamInfoItem

@Composable
internal fun RemotePlaylistScreen(
    serviceId: Int,
    url: String,
    initialName: String,
    db: DesktopDatabase,
    metadata: DesktopMetadataCache,
    videoActions: VideoActions,
    playMode: DesktopPlayModeController,
    fragment: PlatformFragment,
    onBack: () -> Unit,
    onOpenPlayMode: () -> Unit
) {
    val colors = LocalUiColors.current
    val context = rememberPlatformContext()
    val scope = rememberCoroutineScope()

    var title by remember(url) { mutableStateOf(initialName) }
    var uploader by remember(url) { mutableStateOf<String?>(null) }
    var thumbnailUrl by remember(url) { mutableStateOf<String?>(null) }
    var totalCount by remember(url) { mutableStateOf(-1L) }
    var videos by remember(url) { mutableStateOf<List<VideoItem>>(emptyList()) }
    var nextPage by remember(url) { mutableStateOf<Page?>(null) }
    var loading by remember(url) { mutableStateOf(true) }
    var loadingMore by remember(url) { mutableStateOf(false) }
    var error by remember(url) { mutableStateOf<String?>(null) }
    var bookmarked by remember(url) { mutableStateOf(db.isRemotePlaylistBookmarked(serviceId, url)) }
    var menuFor by remember { mutableStateOf<VideoItem?>(null) }
    var reloadTick by remember { mutableStateOf(0) }

    LaunchedEffect(serviceId, url, reloadTick) {
        loading = true
        error = null
        runCatching { metadata.getPlaylistInfo(serviceId, url, forceRefresh = reloadTick > 0) }
            .onSuccess { info ->
                title = info.name.ifBlank { initialName }
                uploader = info.uploaderName
                thumbnailUrl = Images.best(info.thumbnails) ?: Images.small(info.thumbnails)
                totalCount = info.streamCount
                videos = info.relatedItems.filterIsInstance<StreamInfoItem>()
                    .map { it.toVideoItem() }
                    .withDatabaseProgress(db)
                nextPage = info.nextPage
                loading = false
            }
            .onFailure {
                error = it.message ?: "Failed to load playlist"
                loading = false
            }
    }

    fun loadMore() {
        val page = nextPage ?: return
        if (loadingMore) return
        loadingMore = true
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    PlaylistInfo.getMoreItems(NewPipe.getService(serviceId), url, page)
                }
            }.onSuccess { more ->
                val extra = more.items.filterIsInstance<StreamInfoItem>()
                    .map { it.toVideoItem() }
                    .withDatabaseProgress(db)
                videos = (videos + extra).distinctBy(VideoItem::url)
                nextPage = more.nextPage
                loadingMore = false
            }.onFailure {
                loadingMore = false
            }
        }
    }

    Column(Modifier.fillMaxSize().background(colors.page)) {
        ScreenTopBar(
            title = title,
            onBack = onBack,
            actions = {
                IconButton(onClick = {
                    if (bookmarked) {
                        db.removeRemoteBookmarkByUrl(serviceId, url)
                        bookmarked = false
                        showToast(context, "Removed playlist bookmark")
                    } else {
                        db.bookmarkRemotePlaylist(serviceId, url, title, uploader, thumbnailUrl, totalCount)
                        bookmarked = true
                        showToast(context, "Playlist bookmarked in Library")
                    }
                }) {
                    Icon(
                        if (bookmarked) UiIcons.Bookmark else UiIcons.Save,
                        contentDescription = "Bookmark playlist",
                        tint = if (bookmarked) colors.accent else colors.textPrimary
                    )
                }
            }
        )

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.accent)
            }
        } else if (error != null && videos.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(error!!, color = colors.textSecondary, fontFamily = LibronFontFamily)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { reloadTick++ }) { Text("Retry") }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp)
            ) {
                item("header") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(title, color = colors.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        val meta = listOfNotNull(
                            uploader?.takeIf { it.isNotBlank() },
                            totalCount.takeIf { it >= 0 }?.let { "$it videos" }
                        ).joinToString(" · ")
                        if (meta.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(meta, color = colors.textSecondary, fontSize = 13.sp, fontFamily = LibronFontFamily)
                        }
                        if (videos.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = { videoActions.playAll(context, videos, 0) }) {
                                    Text("Play all")
                                }
                                OutlinedButton(onClick = {
                                    playMode.playList(context, videos, 0)
                                    onOpenPlayMode()
                                }) {
                                    Text("Play mode")
                                }
                            }
                        }
                    }
                }
                itemsIndexed(videos, key = { idx, item -> "${idx}:${item.url}" }) { idx, item ->
                    if (idx >= videos.size - 4 && nextPage != null) {
                        LaunchedEffect(idx) { loadMore() }
                    }
                    VideoRow(
                        video = item,
                        details = listOfNotNull(
                            item.viewCount.takeIf { it >= 0 }?.let { "${Formats.compactCount(it)} views" },
                            item.uploadedText
                        ).joinToString(" · "),
                        actions = VideoRowActions(
                            open = { videoActions.open(context, item) },
                            menu = { menuFor = item },
                            press = videoActions::prefetch,
                            openChannel = { videoActions.openChannel(fragment, item) }
                        )
                    )
                }
                if (loadingMore) {
                    item("more") {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = colors.accent)
                        }
                    }
                }
            }
        }
    }

    VideoMenuSheet(menuFor, fragment, videoActions, onDismiss = { menuFor = null })
}
