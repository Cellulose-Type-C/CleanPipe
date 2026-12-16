package org.cleanpipe.upnext.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.platform.loadAmbientColor
import org.cleanpipe.ui.theme.UiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.upnext.PlayModePlaylistItem
import org.cleanpipe.upnext.PlayModeTrackItem
import org.cleanpipe.upnext.resources.Res
import org.cleanpipe.upnext.resources.pm_add_to_playlist
import org.cleanpipe.upnext.resources.pm_add_to_queue
import org.cleanpipe.upnext.resources.pm_choose_playlist
import org.cleanpipe.upnext.resources.pm_close
import org.cleanpipe.upnext.resources.pm_copy_link
import org.cleanpipe.upnext.resources.pm_go_to_artist_radio
import org.cleanpipe.upnext.resources.pm_go_to_song_radio
import org.cleanpipe.upnext.resources.pm_like
import org.cleanpipe.upnext.resources.pm_liked
import org.cleanpipe.upnext.resources.pm_more_options
import org.cleanpipe.upnext.resources.pm_new_playlist
import org.cleanpipe.upnext.resources.pm_playlist_videos
import org.cleanpipe.upnext.resources.pm_share
import org.cleanpipe.upnext.resources.pm_share_more
import org.cleanpipe.upnext.resources.pm_view_artist
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal val PmSpotifyGreen = Color(0xFF1ED760)
internal val PmSpotifyInk = Color(0xFF000000)
internal val PmLikedGradient = listOf(Color(0xFF450AF5), Color(0xFF8E8EE5), Color(0xFFC4EFD9))
internal val PmTopSongsGradient = listOf(Color(0xFFC5F467), Color(0xFF28894B))
internal val PmHistoryGradient = listOf(Color(0xFF4F2B7A), Color(0xFF1E3264))
internal val PmJamGradient = listOf(Color(0xFF14532D), Color(0xFF0B2B1B))
internal val PmRadioGradient = listOf(Color(0xFF7F1D1D), Color(0xFF2E1019))

@Immutable
internal data class PmPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val chip: Color,
    val ink: Color,
    val inkMuted: Color,
    val border: Color,
    val accent: Color,
    val onAccent: Color,
    val placeholder: Color
)

internal fun pmPalette(colors: UiColors): PmPalette = when {
    !colors.isDark -> PmPalette(
        isDark = false,
        bg = Color(0xFFF6F4F0),
        surface = Color(0xFFFFFFFF),
        surfaceElevated = Color(0xFFECE8E1),
        chip = Color(0xFFE7E2DA),
        ink = Color(0xFF141414),
        inkMuted = Color(0xFF62605C),
        border = Color(0x1F000000),
        accent = Color(0xFF16A34A),
        onAccent = Color.White,
        placeholder = Color(0xFFE2DDD4)
    )
    colors.page == Color.Black -> PmPalette(
        isDark = true,
        bg = Color(0xFF000000),
        surface = Color(0xFF121212),
        surfaceElevated = Color(0xFF1E1E1E),
        chip = Color(0xFF1B1B1B),
        ink = Color(0xFFFFFFFF),
        inkMuted = Color(0xFFB3B3B3),
        border = Color(0x24FFFFFF),
        accent = PmSpotifyGreen,
        onAccent = PmSpotifyInk,
        placeholder = Color(0xFF242424)
    )
    else -> PmPalette(
        isDark = true,
        bg = Color(0xFF121212),
        surface = Color(0xFF181818),
        surfaceElevated = Color(0xFF242424),
        chip = Color(0xFF222222),
        ink = Color(0xFFFFFFFF),
        inkMuted = Color(0xFFB3B3B3),
        border = Color(0x24FFFFFF),
        accent = PmSpotifyGreen,
        onAccent = PmSpotifyInk,
        placeholder = Color(0xFF282828)
    )
}

internal object PmIcons {
    val Home by lazy {
        stroke("M3 10.5L12 3l9 7.5V20a1 1 0 0 1-1 1h-5.5v-6.5h-5V21H4a1 1 0 0 1-1-1z", width = 2.2f)
    }
    val HomeFilled by lazy {
        fill("M12 3L3 10.5V20a1 1 0 0 0 1 1h5.5v-6.5h5V21H20a1 1 0 0 0 1-1v-9.5L12 3z")
    }
    val Library by lazy {
        stroke("M5 4v16", "M10.5 4v16", "M15.2 4.5l4.3 15.5", width = 2.25f)
    }
    val LibraryFilled by lazy {
        fill(
            "M4 4h2.6v16H4z",
            "M9.4 4h2.6v16H9.4z",
            "M14.4 4.8l2.4-.7 4.4 15.1-2.4.7z"
        )
    }
    val Heart by lazy {
        stroke(
            "M20.8 5.6C18.5 3.3 14.8 3.7 12 6.5C9.2 3.7 5.5 3.3 3.2 5.6" +
                "C0.8 8 2 12 4 14L12 21L20 14C22 12 23.2 8 20.8 5.6Z",
            width = 2.2f
        )
    }
    val HeartFilled by lazy {
        fill(
            "M20.8 5.6C18.5 3.3 14.8 3.7 12 6.5C9.2 3.7 5.5 3.3 3.2 5.6" +
                "C0.8 8 2 12 4 14L12 21L20 14C22 12 23.2 8 20.8 5.6Z"
        )
    }
    val Radio by lazy {
        stroke(
            "M12 12m-1.6 0a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0",
            "M8.5 8.5a5 5 0 0 0 0 7",
            "M15.5 8.5a5 5 0 0 1 0 7",
            "M5.5 5.5a9.2 9.2 0 0 0 0 13",
            "M18.5 5.5a9.2 9.2 0 0 1 0 13",
            width = 2.2f
        )
    }
    val Jam by lazy {
        stroke(
            "M9 11a3 3 0 1 0 0-6a3 3 0 0 0 0 6z",
            "M16.5 11.5a2.5 2.5 0 1 0 0-5a2.5 2.5 0 0 0 0 5z",
            "M3.5 19c0-2.8 2.4-4.5 5.5-4.5s5.5 1.7 5.5 4.5",
            "M15 14.7c2.4.2 4.5 1.6 4.5 4.3",
            width = 2.2f
        )
    }
    val Pin by lazy {
        fill("M16 4l4 4-2 2-1-1-3.5 3.5V16l-1.5 1.5L9.5 15 5 19.5 4.5 19 9 14.5 6.5 12 8 10.5h3.5L15 7l-1-1z")
    }
    val SortArrows by lazy {
        stroke(
            "M7 4v15M4 16l3 3 3-3",
            "M17 20V5M14 8l3-3 3 3",
            width = 2.2f
        )
    }
    val Grid by lazy {
        stroke(
            "M4 4h6.5v6.5H4z",
            "M13.5 4H20v6.5h-6.5z",
            "M4 13.5h6.5V20H4z",
            "M13.5 13.5H20V20h-6.5z",
            width = 2.15f
        )
    }
    val ListRows by lazy {
        stroke(
            "M4 6.5h16M4 12h16M4 17.5h16",
            width = 2.25f
        )
    }
    val Equalizer by lazy {
        fill(
            "M4.5 12h3v8h-3z",
            "M10.5 5h3v15h-3z",
            "M16.5 9h3v11h-3z"
        )
    }
    val Copy by lazy {
        stroke("M9 9h10v11H9z", "M5 15H4V5h10v1", width = 2.15f)
    }
    val Speaker by lazy {
        stroke(
            "M5 9v6h4l5 4V5L9 9H5z",
            "M17 9.5a3.5 3.5 0 0 1 0 5",
            "M19.5 7a7 7 0 0 1 0 10",
            width = 2.15f
        )
    }

    // --- Distinct bold genre glyphs for Search & Browse cards ---
    val GenrePop by lazy {
        fill("M12 2l2.6 6.2L21 9.5l-4.8 4.4 1.3 6.6L12 17.2 6.5 20.5l1.3-6.6L3 9.5l6.4-1.3z")
    }
    val GenreIndie by lazy {
        stroke(
            "M12 12m-8.5 0a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0",
            "M12 12m-2.5 0a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0",
            "M7.5 12a4.5 4.5 0 0 1 4.5-4.5",
            "M16.5 12a4.5 4.5 0 0 1-4.5 4.5",
            width = 2.15f
        )
    }
    val GenreHipHop by lazy {
        stroke(
            "M3 9h18v10H3z",
            "M7 9V6h10v3",
            "M8 14m-2.5 0a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0",
            "M16 14m-2.5 0a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0",
            width = 2.15f
        )
    }
    val GenreRock by lazy {
        fill("M13.5 2L4.5 13.5h6.2L9.5 22l10-12.5h-6.2L13.5 2z")
    }
    val GenrePodcasts by lazy {
        stroke(
            "M12 4a2.8 2.8 0 0 1 2.8 2.8v4.6a2.8 2.8 0 1 1-5.6 0V6.8A2.8 2.8 0 0 1 12 4z",
            "M6.5 11.4a5.5 5.5 0 0 0 11 0",
            "M12 17v3.5M8.5 20.5h7",
            width = 2.2f
        )
    }
    val GenreComedy by lazy {
        stroke(
            "M12 12m-9 0a9 9 0 1 0 18 0a9 9 0 1 0 -18 0",
            "M8 13.5c1 2.4 2.6 3.5 4 3.5s3-1.1 4-3.5",
            "M8.5 9.5h.01M15.5 9.5h.01",
            width = 2.25f
        )
    }
    val GenreNews by lazy {
        stroke(
            "M12 12m-8.5 0a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0",
            "M3.8 9h16.4M3.8 15h16.4",
            "M12 3.5c2.6 2.3 3.8 5.2 3.8 8.5s-1.2 6.2-3.8 8.5c-2.6-2.3-3.8-5.2-3.8-8.5s1.2-6.2 3.8-8.5z",
            width = 2.0f
        )
    }
    val GenreCrime by lazy {
        stroke(
            "M10.5 10.5m-6 0a6 6 0 1 0 12 0a6 6 0 1 0 -12 0",
            "M15.2 15.2L20.5 20.5",
            "M10.5 7.5v3.2M10.5 13.4h.01",
            width = 2.25f
        )
    }
    val GenreLofi by lazy {
        stroke(
            "M4.5 10h11v6.5a3.5 3.5 0 0 1-3.5 3.5H8a3.5 3.5 0 0 1-3.5-3.5V10z",
            "M15.5 11.5h2.2a2.3 2.3 0 0 1 0 4.6h-2.2",
            "M7.5 6.5c0-1 .8-1.5.8-2.5",
            "M11.5 6.5c0-1 .8-1.5.8-2.5",
            width = 2.15f
        )
    }
    val GenreCharts by lazy {
        fill(
            "M4 13h4v7H4z",
            "M10 4h4v16h-4z",
            "M16 9h4v11h-4z"
        )
    }
    val GenreFocus by lazy {
        stroke(
            "M12 12m-8.5 0a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0",
            "M12 12m-4.5 0a4.5 4.5 0 1 0 9 0a4.5 4.5 0 1 0 -9 0",
            "M12 12m-1.2 0a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0",
            width = 2.15f
        )
    }
    val GenreWorkout by lazy {
        stroke(
            "M6.5 8v8M17.5 8v8M4 9.8v4.4M20 9.8v4.4M6.5 12h11",
            width = 2.45f
        )
    }
    val GenreElectronic by lazy {
        stroke(
            "M3 13l2.5-5 3 9 3.5-12 3 11 2.5-6 3.5 3",
            width = 2.3f
        )
    }
    val GenreAcoustic by lazy {
        stroke(
            "M14.5 4.5l5 5-3.2 3.2a4.5 4.5 0 0 1-1.3 5.2 4.5 4.5 0 0 1-6.4 0 4.5 4.5 0 0 1 0-6.4 4.5 4.5 0 0 1 5.2-1.3L14.5 4.5z",
            "M10.5 13.5m-1.2 0a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0",
            width = 2.15f
        )
    }

    private fun stroke(vararg paths: String, width: Float = 2.2f): ImageVector =
        build(paths) { data ->
            addPath(
                pathData = data,
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }

    private fun fill(vararg paths: String): ImageVector =
        build(paths) { data -> addPath(pathData = data, fill = SolidColor(Color.Black)) }

    private inline fun build(
        paths: Array<out String>,
        addOne: ImageVector.Builder.(List<PathNode>) -> Unit
    ): ImageVector {
        val builder = ImageVector.Builder(
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        )
        paths.forEach { builder.addOne(PathParser().parsePathString(it).toNodes()) }
        return builder.build()
    }
}

@Composable
internal fun rememberPmArtworkTint(
    imageUrl: String?,
    fallback: Color = Color(0xFF6B1A1A)
): Color {
    val platformContext = LocalPlatformContext.current
    var target by remember(fallback) { mutableStateOf(fallback) }
    LaunchedEffect(imageUrl, fallback) {
        if (imageUrl.isNullOrBlank()) {
            target = fallback
            return@LaunchedEffect
        }
        val sampled = withContext(Dispatchers.Default) {
            runCatching { loadAmbientColor(platformContext, imageUrl) }.getOrNull()
        }
        target = if (sampled != null) {
            lerp(sampled, Color(0xFF121212), 0.34f)
        } else {
            fallback
        }
    }
    val animated by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 480),
        label = "pmArtworkTint"
    )
    return animated
}

@Composable
internal fun PmIconButton(
    icon: ImageVector,
    description: String,
    tint: Color,
    size: Dp = 42.dp,
    iconSize: Dp = 21.dp,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .pressScale(interaction, pressedScale = 0.9f)
            .clip(CircleShape)
            .semantics { contentDescription = description }
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                onClickLabel = description,
                onClick = onClick
            )
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (enabled) tint else tint.copy(alpha = 0.4f),
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
internal fun PmCoverSquare(
    url: String?,
    size: Dp,
    cornerRadius: Dp = 6.dp,
    placeholder: Color = Color(0xFF282828),
    fallbackGradient: List<Color>? = null,
    fallbackIcon: ImageVector = UiIcons.Music,
    fallbackTint: Color = Color.White.copy(alpha = 0.72f)
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(shape)
            .then(
                if (fallbackGradient != null) {
                    Modifier.background(Brush.linearGradient(fallbackGradient))
                } else {
                    Modifier.background(placeholder)
                }
            )
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                fallbackIcon,
                contentDescription = null,
                tint = fallbackTint,
                modifier = Modifier.size((size.value * 0.44f).dp)
            )
        }
    }
}

@Composable
internal fun PmArtistAvatar(
    url: String?,
    name: String,
    size: Dp,
    placeholder: Color = Color(0xFF2A2A2A),
    ink: Color = Color.White
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(placeholder)
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "♪",
                color = ink,
                fontSize = (size.value * 0.38f).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
internal fun PmTrackRow(
    track: PlayModeTrackItem,
    palette: PmPalette,
    isCurrent: Boolean,
    isPlaying: Boolean,
    indexNumber: Int? = null,
    showCover: Boolean = true,
    onClick: () -> Unit,
    onMore: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
    ) {
        if (indexNumber != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.width(26.dp)
            ) {
                if (isCurrent) {
                    Icon(
                        if (isPlaying) PmIcons.Equalizer else UiIcons.Play,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Text(
                        text = indexNumber.toString(),
                        color = palette.inkMuted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
        }
        if (showCover) {
            PmCoverSquare(
                url = track.thumbnailUrl,
                size = 48.dp,
                cornerRadius = 4.dp,
                placeholder = palette.placeholder
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isCurrent && indexNumber == null) {
                    Icon(
                        PmIcons.Equalizer,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = track.title.ifBlank { track.url },
                    color = if (isCurrent) palette.accent else palette.ink,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(2.dp))
            val subtitle = buildString {
                if (track.uploader.isNotBlank()) append(track.uploader)
                if (track.durationSeconds > 0L) {
                    if (isNotEmpty()) append(" · ")
                    append(formatPmDuration(track.durationSeconds))
                }
            }
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = palette.inkMuted,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        PmIconButton(
            icon = UiIcons.MoreHoriz,
            description = stringResource(Res.string.pm_more_options),
            tint = palette.inkMuted,
            size = 40.dp,
            iconSize = 18.dp,
            onClick = onMore
        )
    }
}

/**
 * Full-screen Spotify-style gradient context overlay (PDF Pages 6 & 8).
 */
@Composable
internal fun PmTrackContextOverlay(
    track: PlayModeTrackItem,
    isLoved: Boolean,
    onDismiss: () -> Unit,
    onToggleLove: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onAddToQueue: () -> Unit,
    onSongRadio: () -> Unit,
    onArtistRadio: () -> Unit,
    onViewArtist: () -> Unit,
    onShare: () -> Unit
) {
    val heroTint = rememberPmArtworkTint(track.thumbnailUrl, fallback = Color(0xFF6B1A1A))
    val backdrop = remember(heroTint) {
        Brush.verticalGradient(
            0.0f to heroTint,
            0.42f to Color(0xFF121212),
            1.0f to Color(0xFF0A0A0A)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backdrop)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 34.dp, bottom = 16.dp)
            ) {
                PmCoverSquare(
                    url = track.thumbnailUrl,
                    size = 156.dp,
                    cornerRadius = 6.dp,
                    placeholder = Color(0xFF282828)
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    text = track.title.ifBlank { track.url },
                    color = Color.White,
                    fontSize = 19.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 28.dp)
                )
                if (track.uploader.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = track.uploader,
                        color = Color(0xFFB3B3B3),
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 28.dp)
                    )
                }
                Spacer(Modifier.height(26.dp))

                PmOverlayMenuRow(
                    icon = if (isLoved) PmIcons.HeartFilled else PmIcons.Heart,
                    label = stringResource(if (isLoved) Res.string.pm_liked else Res.string.pm_like),
                    tint = if (isLoved) PmSpotifyGreen else Color.White,
                    onClick = {
                        onToggleLove()
                        onDismiss()
                    }
                )
                PmOverlayMenuRow(
                    icon = UiIcons.Plus,
                    label = stringResource(Res.string.pm_add_to_playlist),
                    onClick = {
                        onDismiss()
                        onAddToPlaylist()
                    }
                )
                PmOverlayMenuRow(
                    icon = UiIcons.AddToQueue,
                    label = stringResource(Res.string.pm_add_to_queue),
                    onClick = {
                        onAddToQueue()
                        onDismiss()
                    }
                )
                PmOverlayMenuRow(
                    icon = PmIcons.Radio,
                    label = stringResource(Res.string.pm_go_to_song_radio),
                    onClick = {
                        onDismiss()
                        onSongRadio()
                    }
                )
                PmOverlayMenuRow(
                    icon = PmIcons.Radio,
                    label = stringResource(Res.string.pm_go_to_artist_radio),
                    onClick = {
                        onDismiss()
                        onArtistRadio()
                    }
                )
                if (!track.uploaderUrl.isNullOrBlank()) {
                    PmOverlayMenuRow(
                        icon = UiIcons.Person,
                        label = stringResource(Res.string.pm_view_artist),
                        onClick = {
                            onDismiss()
                            onViewArtist()
                        }
                    )
                }
                PmOverlayMenuRow(
                    icon = UiIcons.Share,
                    label = stringResource(Res.string.pm_share),
                    onClick = {
                        onDismiss()
                        onShare()
                    }
                )
            }

            // Centered Close button matching PDF Pages 6 & 8
            val closeInteraction = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = closeInteraction,
                        indication = LocalIndication.current,
                        onClick = onDismiss
                    )
                    .padding(vertical = 18.dp)
            ) {
                Text(
                    text = stringResource(Res.string.pm_close),
                    color = Color.White,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun PmOverlayMenuRow(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 24.dp, vertical = 14.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(18.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Full-screen Spotify-style Share overlay (PDF Page 9).
 */
@Composable
internal fun PmShareOverlay(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    onDismiss: () -> Unit,
    onCopyLink: () -> Unit,
    onShareSystem: () -> Unit
) {
    val heroTint = rememberPmArtworkTint(thumbnailUrl, fallback = Color(0xFF7D1B12))
    val backdrop = remember(heroTint) {
        Brush.verticalGradient(
            0.0f to heroTint,
            0.66f to Color(0xFF141414),
            1.0f to Color(0xFF0A0A0A)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backdrop)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                PmIconButton(
                    icon = UiIcons.Close,
                    description = stringResource(Res.string.pm_close),
                    tint = Color.White,
                    onClick = onDismiss
                )
                Text(
                    text = stringResource(Res.string.pm_share),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.size(42.dp))
            }

            Spacer(Modifier.weight(1f))

            PmCoverSquare(
                url = thumbnailUrl,
                size = 196.dp,
                cornerRadius = 8.dp,
                placeholder = Color(0xFF282828)
            )
            Spacer(Modifier.height(22.dp))
            Text(
                text = title,
                color = Color.White,
                fontSize = 21.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 28.dp)
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    color = Color(0xFFB3B3B3),
                    fontSize = 14.5.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 28.dp)
                )
            }

            Spacer(Modifier.weight(1f))

            Row(
                horizontalArrangement = Arrangement.spacedBy(32.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 36.dp)
            ) {
                PmShareCircleAction(
                    icon = PmIcons.Copy,
                    label = stringResource(Res.string.pm_copy_link),
                    containerColor = Color.White,
                    iconTint = Color.Black,
                    onClick = {
                        onCopyLink()
                        onDismiss()
                    }
                )
                PmShareCircleAction(
                    icon = UiIcons.Share,
                    label = stringResource(Res.string.pm_share_more),
                    containerColor = PmSpotifyGreen,
                    iconTint = Color.Black,
                    onClick = {
                        onShareSystem()
                        onDismiss()
                    }
                )
            }
        }
    }
}

@Composable
private fun PmShareCircleAction(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    iconTint: Color,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .pressScale(interaction, pressedScale = 0.92f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(containerColor)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PmAddToPlaylistSheet(
    playlists: List<PlayModePlaylistItem>,
    palette: PmPalette,
    onDismiss: () -> Unit,
    onSelect: (PlayModePlaylistItem) -> Unit,
    onCreateNew: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val localOnly = remember(playlists) { playlists.filter { !it.isRemote } }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surfaceElevated,
        contentColor = palette.ink
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 18.dp)
        ) {
            Text(
                text = stringResource(Res.string.pm_choose_playlist),
                color = palette.ink,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onDismiss()
                        onCreateNew()
                    }
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.accent.copy(alpha = 0.18f))
                ) {
                    Icon(UiIcons.Plus, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(Res.string.pm_new_playlist),
                    color = palette.ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (localOnly.isNotEmpty()) {
                HorizontalDivider(color = palette.border, modifier = Modifier.padding(vertical = 6.dp))
                LazyColumn(modifier = Modifier.fillMaxWidth().height(260.dp)) {
                    items(localOnly, key = { it.id }) { pl ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelect(pl)
                                    onDismiss()
                                }
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            PmCoverSquare(
                                url = pl.thumbnailUrl,
                                size = 44.dp,
                                cornerRadius = 6.dp,
                                placeholder = palette.placeholder
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = pl.name,
                                    color = palette.ink,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (pl.videoCount >= 0L) {
                                    Text(
                                        text = pluralStringResource(
                                            Res.plurals.pm_playlist_videos,
                                            pl.videoCount.toInt(),
                                            pl.videoCount.toInt()
                                        ),
                                        color = palette.inkMuted,
                                        fontSize = 12.5.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun formatPmDuration(durationSeconds: Long): String {
    val total = durationSeconds.coerceAtLeast(0L)
    val hours = total / 3600L
    val minutes = (total % 3600L) / 60L
    val seconds = total % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

internal fun formatPmTotalDuration(totalSeconds: Long): String {
    if (totalSeconds <= 0L) return ""
    val hours = totalSeconds / 3600L
    val minutes = ((totalSeconds % 3600L) / 60L).coerceAtLeast(if (hours == 0L) 1L else 0L)
    return when {
        hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
        hours > 0L -> "${hours}h"
        else -> "${minutes}m"
    }
}
