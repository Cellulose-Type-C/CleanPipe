package org.cleanpipe.videopage.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.cleanpipe.ui.theme.LibronFontFamily
import org.cleanpipe.videopage.playback.VideoPlaybackSession
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_age_restricted_message
import org.cleanpipe.videopage.resources.vp_age_restricted_title
import org.cleanpipe.videopage.resources.vp_load_failed
import org.cleanpipe.videopage.resources.vp_retry
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.data.Images
import org.cleanpipe.videopage.data.channelAvatars
import org.cleanpipe.videopage.data.channelName
import org.cleanpipe.videopage.data.channelUrl
import org.cleanpipe.videopage.ui.components.PlayerUiState
import org.cleanpipe.videopage.ui.sections.CommentsSheet
import org.cleanpipe.videopage.ui.sections.CommentsTeaser
import org.cleanpipe.videopage.ui.sections.ControlStrip
import org.cleanpipe.videopage.ui.sections.DescriptionSheet
import org.cleanpipe.videopage.ui.sections.InfoCard
import org.cleanpipe.videopage.ui.sections.InfoCardActions
import org.cleanpipe.videopage.ui.sections.InfoCardModel
import org.cleanpipe.videopage.ui.sections.UpNextHeader
import org.cleanpipe.videopage.ui.sections.UpNextRow
import org.cleanpipe.videopage.ui.sections.UpNextRowSkeleton
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

internal enum class Sheet { NONE, COMMENTS, DESCRIPTION }

private const val UP_NEXT_HEADER_INDEX = 2

/** Everything below the video: the playback strip, the details list and the sliding panels. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PageBody(
    viewModel: VideoPageViewModel,
    actions: InfoCardActions,
    playerState: PlayerUiState,
    activePlayer: VideoPlaybackSession?,
    /** A video waits for the play button instead of starting, as while Play mode plays. */
    waitsForPlay: Boolean,
    title: String,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFullscreen: () -> Unit,
    /** Whether the page is fully open; while minimized the sheet is not visible to the user. */
    expanded: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalPageColors.current
    val preferences = VideoPage.host.preferences

    val request by viewModel.request.collectAsStateWithLifecycle()
    val details by viewModel.details.collectAsStateWithLifecycle()
    val filteredRelated by viewModel.filteredRelated.collectAsStateWithLifecycle()
    val comments by viewModel.comments.collectAsStateWithLifecycle()
    val subscription by viewModel.subscription.collectAsStateWithLifecycle()
    val reaction by viewModel.reaction.collectAsStateWithLifecycle()
    val autoplayNext by viewModel.autoplayNext.collectAsStateWithLifecycle()
    val playModeActive by viewModel.playModeActive.collectAsStateWithLifecycle()
    val info = (details as? DetailsState.Loaded)?.info

    var sheet by rememberSaveable { mutableStateOf(Sheet.NONE) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(request?.url) {
        sheet = Sheet.NONE
        listState.scrollToItem(0)
    }
    // While the page is minimized the sheet is off screen, so Back must not spend itself on it.
    PageBackHandler(BackPriority.SHEET, enabled = sheet != Sheet.NONE && expanded) { sheet = Sheet.NONE }

    Column(modifier.background(colors.page)) {
        ControlStrip(
            state = playerState,
            enabled = activePlayer != null,
            seekStepMs = preferences.seekStepMs,
            playEnabled = activePlayer != null || waitsForPlay,
            onPlayPause = onPlayPause,
            onSeekBy = { direction ->
                activePlayer?.let { p ->
                    val target = (p.currentPosition + direction * preferences.seekStepMs).coerceAtLeast(0)
                    p.seekTo(if (p.duration > 0) target.coerceAtMost(p.duration) else target)
                }
            },
            onToggleFullscreen = onToggleFullscreen
        )

        Box(Modifier.fillMaxWidth().weight(1f)) {
            val stuck by remember { derivedStateOf { listState.firstVisibleItemIndex >= UP_NEXT_HEADER_INDEX } }
            val related = filteredRelated.orEmpty()
            val relatedLoading = details is DetailsState.Loading || (info != null && filteredRelated == null)
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "info") {
                    val failed = details as? DetailsState.Failed
                    when {
                        failed != null -> LoadError(failed.error, viewModel::retry)
                        details is DetailsState.AgeRestricted -> AgeRestrictedNotice()
                        else -> InfoCard(
                            model = InfoCardModel(
                                title = title,
                                channelName = info?.channelName ?: request?.uploaderName.orEmpty(),
                                channelAvatarUrl = Images.small(info?.channelAvatars) ?: request?.uploaderAvatarUrl,
                                subscriberCount = info?.uploaderSubscriberCount,
                                likeCount = info?.likeCount ?: -1,
                                dislikeCount = info?.dislikeCount ?: -1,
                                reaction = reaction,
                                loaded = info != null,
                                hasChannel = !(info?.channelUrl ?: request?.uploaderUrl).isNullOrEmpty(),
                                playModeActive = playModeActive
                            ),
                            subscription = subscription,
                            // The ⌄ opens the description, whose panel state lives here.
                            actions = actions.copy(onOpenDescription = { sheet = Sheet.DESCRIPTION })
                        )
                    }
                }
                item(key = "comments") {
                    // Fetched when the teaser is actually shown, not for every video opened.
                    LaunchedEffect(request?.url) { viewModel.ensureCommentsLoaded() }
                    CommentsTeaser(
                        state = comments,
                        onOpen = { sheet = Sheet.COMMENTS },
                        onRetry = viewModel::retryComments
                    )
                }
                if (preferences.showRelated && (relatedLoading || related.isNotEmpty())) {
                    stickyHeader(key = "upNext") {
                        UpNextHeader(
                            autoplay = autoplayNext,
                            onAutoplayChange = viewModel::setAutoplayNext,
                            stuck = stuck,
                            currentTitle = title,
                            onBackToTop = { scope.launch { listState.animateScrollToItem(0) } }
                        )
                    }
                    if (relatedLoading) {
                        items(4) { UpNextRowSkeleton() }
                    } else {
                        items(related, key = { "rel:${it.url}" }) { item ->
                            UpNextRow(item) { viewModel.openRelated(item) }
                        }
                    }
                }
            }

            SheetLayer(
                sheet = sheet,
                comments = comments,
                info = info,
                videoUrl = request?.url,
                viewModel = viewModel,
                onClose = { sheet = Sheet.NONE },
                onSeekTo = onSeekTo
            )
        }
    }
}

/** The comments and description panels, sliding up over the list. */
@Composable
private fun SheetLayer(
    sheet: Sheet,
    comments: CommentsUi,
    info: StreamInfo?,
    videoUrl: String?,
    viewModel: VideoPageViewModel,
    onClose: () -> Unit,
    onSeekTo: (Long) -> Unit
) {
    AnimatedVisibility(
        visible = sheet == Sheet.COMMENTS,
        enter = slideInVertically(tween(260)) { it } + fadeIn(tween(160)),
        exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(160))
    ) {
        CommentsSheet(
            state = comments,
            videoUrl = videoUrl,
            onClose = onClose,
            onLoadMore = viewModel::loadMoreComments,
            onToggleCollapsed = viewModel::toggleCollapsed,
            onToggleChildren = viewModel::toggleChildren,
            onToggleReplies = viewModel::toggleReplies,
            onLoadMoreReplies = viewModel::loadReplies,
            onSeekTo = onSeekTo
        )
    }
    AnimatedVisibility(
        visible = sheet == Sheet.DESCRIPTION && info != null,
        enter = slideInVertically(tween(260)) { it } + fadeIn(tween(160)),
        exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(160))
    ) {
        info?.let { DescriptionSheet(it, onClose = onClose, onSeekTo = onSeekTo) }
    }
}

/** The video has an age limit and the app hides age-restricted content. */
@Composable
private fun AgeRestrictedNotice() {
    val colors = LocalPageColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
            .background(colors.card)
            .padding(24.dp)
    ) {
        Text(
            stringResource(Res.string.vp_age_restricted_title),
            color = colors.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(Res.string.vp_age_restricted_message),
            fontFamily = LibronFontFamily,
            color = colors.textSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun LoadError(error: Throwable, onRetry: () -> Unit) {
    val colors = LocalPageColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
            .background(colors.card)
            .padding(24.dp)
    ) {
        Text(stringResource(Res.string.vp_load_failed), color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        val reason = error.message?.takeIf { it.isNotBlank() }
        if (reason != null) {
            Spacer(Modifier.height(6.dp))
            Text(reason, fontFamily = LibronFontFamily, color = colors.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 4)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            stringResource(Res.string.vp_retry),
            color = colors.onAccent,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(colors.accent)
                .clickable(role = Role.Button, onClick = onRetry)
                .padding(horizontal = 20.dp, vertical = 9.dp)
        )
    }
}
