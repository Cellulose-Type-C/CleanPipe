package org.cleanpipe.videopage.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.theme.ColorfulMode
import org.cleanpipe.ui.theme.LibronFontFamily
import org.cleanpipe.ui.theme.computeAnimatedPaletteAt
import org.cleanpipe.ui.theme.defaultAmbientPalette
import org.cleanpipe.ui.theme.rememberContinuousSeconds
import org.cleanpipe.ui.theme.rememberSmoothPalette
import org.cleanpipe.videopage.playback.VideoPlaybackSession
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_age_restricted_message
import org.cleanpipe.videopage.resources.vp_age_restricted_title
import org.cleanpipe.videopage.resources.vp_load_failed
import org.cleanpipe.videopage.resources.vp_retry
import org.cleanpipe.videopage.resources.vp_views
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.data.Formats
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
import org.cleanpipe.videopage.ui.sections.UpNextRow
import org.cleanpipe.videopage.ui.sections.UpNextRowSkeleton
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.extractor.stream.StreamInfoItem

internal enum class Sheet { NONE, COMMENTS, DESCRIPTION }

/** Everything below the video: the playback strip, the details list and the sliding panels. */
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
    val playModeActive by viewModel.playModeActive.collectAsStateWithLifecycle()
    val fetchedDislikeCount by viewModel.dislikeCount.collectAsStateWithLifecycle()
    val info = (details as? DetailsState.Loaded)?.info
    val resolvedDislikeCount = fetchedDislikeCount ?: info?.dislikeCount ?: -1L

    var sheet by rememberSaveable { mutableStateOf(Sheet.NONE) }
    val listState = rememberLazyListState()
    val colorfulOn by ColorfulMode.enabled.collectAsState()
    val videoGlowOn by ColorfulMode.videoGlowEnabled.collectAsState()
    val intensity by ColorfulMode.intensity.collectAsState()
    var ambientOverride by remember { mutableStateOf<Boolean?>(null) }
    val ambientOn = ambientOverride ?: (colorfulOn && videoGlowOn)
    val mediaPalette by ColorfulMode.palette.collectAsState()
    val seed by ColorfulMode.activeSeed.collectAsState()
    val smoothPalette = rememberSmoothPalette(mediaPalette ?: defaultAmbientPalette())
    val elapsed = rememberContinuousSeconds(ambientOn)

    LaunchedEffect(request?.url) {
        sheet = Sheet.NONE
        listState.scrollToItem(0)
    }
    // While the page is minimized the sheet is off screen, so Back must not spend itself on it.
    PageBackHandler(BackPriority.SHEET, enabled = sheet != Sheet.NONE && expanded) { sheet = Sheet.NONE }

    Box(modifier.background(colors.page)) {
        if (ambientOn) {
            val intensityScale = intensity.multiplier
            val isPureBlack = colors.page == Color.Black
            Canvas(Modifier.fillMaxSize()) {
                // Fade the ambient glow smoothly as the user scrolls past the video header
                // into comments and recommendations.
                val fadeDistancePx = 280.dp.toPx().coerceAtLeast(1f)
                val scrollPx = if (listState.firstVisibleItemIndex > 0) {
                    fadeDistancePx
                } else {
                    listState.firstVisibleItemScrollOffset.toFloat()
                }
                val scrollFade = (1f - (scrollPx / fadeDistancePx) * 0.86f).coerceIn(0.14f, 1f)
                val effectiveScale = intensityScale * scrollFade

                val anim = computeAnimatedPaletteAt(
                    palette = smoothPalette,
                    seed = seed ?: request?.url ?: "videopage_ambient",
                    elapsedSeconds = elapsed.value,
                    enabled = true
                )
                val bandHeight = minOf(size.height, 340.dp.toPx())
                val topWashAlpha = (when {
                    isPureBlack -> 0.44f
                    colors.isDark -> 0.54f
                    else -> 0.28f
                } * effectiveScale).coerceIn(0f, 0.72f)
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to anim.primary.copy(alpha = topWashAlpha),
                        0.42f to anim.secondary.copy(alpha = topWashAlpha * 0.44f),
                        0.82f to anim.tertiary.copy(alpha = topWashAlpha * 0.14f),
                        1f to Color.Transparent,
                        startY = 0f,
                        endY = bandHeight
                    ),
                    size = androidx.compose.ui.geometry.Size(size.width, bandHeight)
                )
                val glowAlpha = (when {
                    isPureBlack -> 0.48f
                    colors.isDark -> 0.58f
                    else -> 0.30f
                } * effectiveScale).coerceIn(0f, 0.74f)
                val cx1 = size.width * anim.orb1X
                val cy1 = bandHeight * (0.18f + 0.16f * anim.orb1Y)
                scale(scaleX = 1.35f, scaleY = 0.75f, pivot = Offset(cx1, cy1)) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(anim.primary.copy(alpha = glowAlpha), Color.Transparent),
                            center = Offset(cx1, cy1),
                            radius = size.width * 0.72f
                        ),
                        size = androidx.compose.ui.geometry.Size(size.width, bandHeight)
                    )
                }
                val cx2 = size.width * anim.orb2X
                val cy2 = bandHeight * (0.24f + 0.18f * anim.orb2Y)
                scale(scaleX = 1.30f, scaleY = 0.80f, pivot = Offset(cx2, cy2)) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(anim.secondary.copy(alpha = glowAlpha * 0.82f), Color.Transparent),
                            center = Offset(cx2, cy2),
                            radius = size.width * 0.68f
                        ),
                        size = androidx.compose.ui.geometry.Size(size.width, bandHeight)
                    )
                }
            }
        }
        Column(Modifier.fillMaxSize()) {
        val expectPlaying = activePlayer == null &&
            !waitsForPlay &&
            details !is DetailsState.Failed &&
            details !is DetailsState.AgeRestricted &&
            preferences.autoplayOnOpen()
        ControlStrip(
            state = playerState,
            enabled = activePlayer != null,
            seekStepMs = preferences.seekStepMs,
            playEnabled = activePlayer != null || waitsForPlay,
            expectPlaying = expectPlaying,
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
                        else -> {
                            val metadata = info?.let { loadedInfo ->
                                listOfNotNull(
                                    loadedInfo.viewCount.takeIf { it >= 0 }?.let {
                                        stringResource(Res.string.vp_views, Formats.compactCount(it))
                                    },
                                    (Formats.date(loadedInfo.uploadDate) ?: loadedInfo.textualUploadDate)
                                        ?.takeIf { it.isNotBlank() }
                                ).joinToString("  ·  ").takeIf { it.isNotEmpty() }
                            }
                            InfoCard(
                                model = InfoCardModel(
                                    title = title,
                                    metadata = metadata,
                                    channelName = info?.channelName ?: request?.uploaderName.orEmpty(),
                                    channelAvatarUrl = Images.small(info?.channelAvatars) ?: request?.uploaderAvatarUrl,
                                    subscriberCount = info?.uploaderSubscriberCount,
                                    likeCount = info?.likeCount ?: -1,
                                    dislikeCount = resolvedDislikeCount,
                                    reaction = reaction,
                                    loaded = info != null,
                                    hasChannel = !(info?.channelUrl ?: request?.uploaderUrl).isNullOrEmpty(),
                                    playModeActive = playModeActive,
                                    ambientMode = ambientOn
                                ),
                                subscription = subscription,
                                // The ⌄ opens the description, whose panel state lives here.
                                actions = actions.copy(
                                    onOpenDescription = { sheet = Sheet.DESCRIPTION },
                                    onToggleAmbientMode = { ambientOverride = !ambientOn }
                                )
                            )
                        }
                    }
                }
                if (details !is DetailsState.Failed && details !is DetailsState.AgeRestricted) {
                    item(key = "comments", contentType = "comments") {
                        // Fetched when the teaser is actually shown, not for every video opened.
                        LaunchedEffect(request?.url) { viewModel.ensureCommentsLoaded() }
                        CommentsTeaser(
                            state = comments,
                            onOpen = { sheet = Sheet.COMMENTS },
                            onRetry = viewModel::retryComments
                        )
                    }
                }
                if (preferences.showRelated && (relatedLoading || related.isNotEmpty())) {
                    item(key = "upNextGap", contentType = "spacer") {
                        Spacer(Modifier.height(10.dp))
                    }
                    if (relatedLoading) {
                        items(4, key = { "skel:$it" }, contentType = { "upNextSkeleton" }) { UpNextRowSkeleton() }
                    } else {
                        items(related, key = { "rel:${it.url}" }, contentType = { "upNext" }) { item ->
                            UpNextRow(item) { viewModel.openRelated(item) }
                        }
                    }
                }
            }

            SheetLayer(
                sheet = sheet,
                comments = comments,
                info = info,
                dislikeCount = resolvedDislikeCount,
                videoUrl = request?.url,
                viewModel = viewModel,
                onClose = { sheet = Sheet.NONE },
                onSeekTo = onSeekTo
            )
        }
    }
    }
}

/** The comments and description panels, sliding up over the list. */
@Composable
private fun SheetLayer(
    sheet: Sheet,
    comments: CommentsUi,
    info: StreamInfo?,
    dislikeCount: Long,
    videoUrl: String?,
    viewModel: VideoPageViewModel,
    onClose: () -> Unit,
    onSeekTo: (Long) -> Unit
) {
    val sheetEnter = slideInVertically(
        animationSpec = spring<IntOffset>(dampingRatio = 0.88f, stiffness = 460f)
    ) { it } + fadeIn(tween(150))
    val sheetExit = slideOutVertically(tween(200)) { it } + fadeOut(tween(140))

    AnimatedVisibility(
        visible = sheet == Sheet.COMMENTS,
        enter = sheetEnter,
        exit = sheetExit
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
        enter = sheetEnter,
        exit = sheetExit
    ) {
        info?.let { DescriptionSheet(it, dislikeCount = dislikeCount, onClose = onClose, onSeekTo = onSeekTo) }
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
        val retryInteraction = remember { MutableInteractionSource() }
        Text(
            stringResource(Res.string.vp_retry),
            color = colors.onAccent,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .pressScale(retryInteraction, pressedScale = 0.94f)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.accent)
                .clickable(
                    interactionSource = retryInteraction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onRetry
                )
                .padding(horizontal = 20.dp, vertical = 9.dp)
        )
    }
}
