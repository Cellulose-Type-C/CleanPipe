package org.cleanpipe.home.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.home.R
import org.cleanpipe.ui.components.EmptyState
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.components.ScreenTopBar
import org.cleanpipe.ui.components.VideoCard
import org.cleanpipe.ui.components.VideoCardSkeleton
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons

@Composable
internal fun ExploreContent(
    state: ExploreState,
    search: () -> Unit,
    select: (String) -> Unit,
    retry: () -> Unit,
    videos: VideoRowActions
) {
    val colors = LocalUiColors.current
    Column(Modifier.fillMaxSize().background(colors.page)) {
        ScreenTopBar(stringResource(R.string.ex_title)) {
            IconAction(UiIcons.Search, stringResource(R.string.ex_search), colors.textPrimary, search)
        }
        if (state.kiosks.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.kiosks, key = { it.id }) { kiosk ->
                    val isSelected = kiosk.id == state.selected
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) colors.textPrimary else colors.chip)
                            .clickable(role = Role.Tab) { select(kiosk.id) }
                            .semantics { selected = isSelected }
                            .padding(horizontal = 16.dp)
                    ) {
                        Text(
                            kiosk.label,
                            color = if (isSelected) colors.page else colors.chipText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        when (val list = state.list) {
            ExploreList.Loading -> Column(Modifier.padding(top = 8.dp)) { repeat(3) { VideoCardSkeleton() } }
            ExploreList.Failed -> EmptyState(
                icon = UiIcons.Error,
                title = stringResource(R.string.ex_failed_title),
                message = stringResource(R.string.ex_failed_message),
                primaryLabel = stringResource(R.string.ex_retry),
                onPrimary = retry,
                modifier = Modifier.fillMaxSize()
            )
            is ExploreList.Loaded -> if (list.videos.isEmpty()) {
                EmptyState(
                    icon = UiIcons.Compass,
                    title = stringResource(R.string.ex_empty_title),
                    message = stringResource(R.string.ex_empty_message),
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 8.dp), modifier = Modifier.fillMaxSize()) {
                    items(list.videos, key = { it.url }, contentType = { "video" }) { video ->
                        VideoCard(video, videos)
                    }
                }
            }
        }
    }
}
