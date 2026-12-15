package org.cleanpipe.search.ui.sections

import org.cleanpipe.search.resources.Res
import org.cleanpipe.search.resources.sp_clear_filters
import org.cleanpipe.search.resources.sp_country_filtered
import org.cleanpipe.search.resources.sp_country_relax
import org.cleanpipe.search.resources.sp_did_you_mean
import org.cleanpipe.search.resources.sp_filters
import org.cleanpipe.search.resources.sp_load_failed
import org.cleanpipe.search.resources.sp_load_more_failed
import org.cleanpipe.search.resources.sp_no_results_body
import org.cleanpipe.search.resources.sp_no_results_title
import org.cleanpipe.search.resources.sp_retry
import org.cleanpipe.search.resources.sp_showing_results_for

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import org.cleanpipe.search.data.ContentFilters
import org.cleanpipe.search.ui.Results
import org.cleanpipe.search.ui.SearchViewModel
import org.cleanpipe.search.ui.components.FilterChip
import org.cleanpipe.search.ui.components.Pill
import org.cleanpipe.search.ui.components.filterText
import org.cleanpipe.search.ui.theme.LocalSearchColors
import org.cleanpipe.search.ui.theme.SearchIcons
import org.cleanpipe.ui.CountryLocationState
import org.cleanpipe.ui.components.CountryPillButton
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.theme.LibronFontFamily
import org.cleanpipe.extractor.channel.ChannelInfoItem
import org.cleanpipe.extractor.playlist.PlaylistInfoItem
import org.cleanpipe.extractor.stream.StreamInfoItem

/** Start loading the next page when this few rows are left below the screen. */
private const val LOAD_MORE_THRESHOLD = 5

/**
 * The result-type chips: a filters button, then All and the service's main types. A YouTube Music
 * type chosen in the filters sheet shows up as an extra selected chip.
 */
@Composable
internal fun TypeChips(
    available: List<String>,
    selected: String?,
    country: CountryLocationState,
    onSelect: (String?) -> Unit,
    onOpenFilters: () -> Unit,
    onOpenCountry: () -> Unit
) {
    val colors = LocalSearchColors.current
    val main = available.filterNot { it.startsWith(ContentFilters.MUSIC_PREFIX) }
    val hasActiveFilter = selected != null
    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp)
        ) {
            Pill(
                onClick = onOpenFilters,
                background = if (hasActiveFilter) colors.chipSelected else colors.chip,
                borderColor = if (hasActiveFilter) null else colors.divider,
                description = stringResource(Res.string.sp_filters),
                horizontalPadding = 10.dp
            ) {
                Icon(
                    SearchIcons.Filters,
                    contentDescription = null,
                    tint = if (hasActiveFilter) colors.onChipSelected else colors.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (country.enabled) {
                CountryPillButton(
                    state = country,
                    onClick = onOpenCountry,
                    compactLabel = true,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            FilterChip(filterText(null), selected == null, onClick = { onSelect(null) })
            main.forEach { filter ->
                FilterChip(filterText(filter), selected == filter, onClick = { onSelect(filter) })
            }
            if (selected != null && selected !in main) {
                FilterChip(filterText(selected), selected = true, onClick = onOpenFilters)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider.copy(alpha = 0.55f)))
    }
}

/** The result list, which loads further pages as it nears the end. */
@Composable
internal fun ResultList(
    results: Results.Loaded,
    countryName: String,
    progress: Map<String, Float>,
    listState: LazyListState,
    actions: ResultActions,
    youtubeStyleCards: Boolean = false,
    onSearchInstead: (String) -> Unit,
    onRelaxCountryFilter: () -> Unit,
    onLoadMore: () -> Unit
) {
    val loadMore by rememberUpdatedState(onLoadMore)
    LaunchedEffect(listState) {
        snapshotFlow {
            val layout = listState.layoutInfo
            val last = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            // The count is part of the key, so a short page that leaves the end in view asks again.
            (last >= layout.totalItemsCount - LOAD_MORE_THRESHOLD) to layout.totalItemsCount
        }
            .distinctUntilChanged()
            .filter { (nearEnd, total) -> nearEnd && total > 0 }
            .collect { loadMore() }
    }

    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = bottomInset + 80.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (results.filteredOutCount > 0) {
            item(key = "country-filter", contentType = "banner") {
                CountryFilterRow(countryName, results.filteredOutCount, onRelaxCountryFilter)
            }
        }
        results.suggestion?.let { suggestion ->
            item(key = "spelling", contentType = "spelling") {
                SpellingRow(suggestion, results.corrected, onSearchInstead)
            }
        }
        items(
            results.items,
            key = SearchViewModel::itemKey,
            contentType = { "${it.infoType}:$youtubeStyleCards" }
        ) { item ->
            when (item) {
                is StreamInfoItem -> if (youtubeStyleCards) {
                    VideoCard(item, progress[item.url] ?: 0f, actions)
                } else {
                    VideoRow(item, progress[item.url] ?: 0f, actions)
                }
                is ChannelInfoItem -> ChannelRow(item, actions)
                is PlaylistInfoItem -> if (youtubeStyleCards) {
                    PlaylistCard(item, actions)
                } else {
                    PlaylistRow(item, actions)
                }
            }
        }
        when {
            results.loadingMore -> item(key = "more", contentType = "footer") { LoadingMoreFooter() }
            results.loadMoreFailed -> item(key = "moreFailed", contentType = "footer") { LoadMoreFailedFooter(onLoadMore) }
        }
    }
}

/** "Did you mean …?" (tap to search it) or "Showing results for …" when already corrected. */
@Composable
private fun SpellingRow(suggestion: String, corrected: Boolean, onSearchInstead: (String) -> Unit) {
    val colors = LocalSearchColors.current
    val template = stringResource(if (corrected) Res.string.sp_showing_results_for else Res.string.sp_did_you_mean, suggestion)
    Text(
        withBold(template, suggestion),
        color = if (corrected) colors.textSecondary else colors.link,
        fontSize = 14.sp,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (corrected) Modifier else Modifier.clickable(role = Role.Button) { onSearchInstead(suggestion) })
            .heightIn(min = 44.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    )
}

private fun withBold(text: String, part: String): AnnotatedString {
    val start = text.indexOf(part)
    if (start < 0) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text.substring(0, start))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) }
        append(text.substring(start + part.length))
    }
}

@Composable
private fun LoadingMoreFooter() {
    val colors = LocalSearchColors.current
    Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = colors.accent, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun LoadMoreFailedFooter(onRetry: () -> Unit) {
    val colors = LocalSearchColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Text(stringResource(Res.string.sp_load_more_failed), color = colors.textSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Pill(onClick = onRetry, background = colors.chip) {
            Text(stringResource(Res.string.sp_retry), color = colors.chipText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** While the first page loads: a thin progress line and placeholder rows in the shape of results. */
@Composable
internal fun LoadingState(youtubeStyleCards: Boolean = false) {
    val colors = LocalSearchColors.current
    Column(Modifier.fillMaxSize()) {
        LinearProgressIndicator(
            color = colors.accent,
            trackColor = colors.field,
            modifier = Modifier.fillMaxWidth().height(2.dp)
        )
        if (youtubeStyleCards) {
            repeat(3) { VideoCardSkeleton() }
        } else {
            Spacer(Modifier.height(6.dp))
            repeat(6) { VideoRowSkeleton() }
        }
    }
}

/** Nothing found: say so plainly, and offer the ways out (a corrected spelling, dropping the filter). */
@Composable
private fun CountryFilterRow(
    countryName: String,
    filteredOutCount: Int,
    onRelax: () -> Unit
) {
    val colors = LocalSearchColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.field)
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
    ) {
        Text(
            pluralStringResource(Res.plurals.sp_country_filtered, filteredOutCount, countryName, filteredOutCount),
            color = colors.textSecondary,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
        val relaxInteraction = remember { MutableInteractionSource() }
        Text(
            stringResource(Res.string.sp_country_relax),
            color = colors.link,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .pressScale(relaxInteraction, pressedScale = 0.94f)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    interactionSource = relaxInteraction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onRelax
                )
                .padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
internal fun EmptyState(
    query: String,
    suggestion: String?,
    filterActive: Boolean,
    countryName: String,
    filteredOutCount: Int = 0,
    onSearchInstead: (String) -> Unit,
    onClearFilters: () -> Unit,
    onRelaxCountryFilter: () -> Unit = {}
) {
    val colors = LocalSearchColors.current
    CenteredMessage(
        icon = { Icon(SearchIcons.NoResults, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(40.dp)) },
        title = stringResource(Res.string.sp_no_results_title, query),
        body = if (filteredOutCount > 0) {
            pluralStringResource(Res.plurals.sp_country_filtered, filteredOutCount, countryName, filteredOutCount)
        } else {
            stringResource(Res.string.sp_no_results_body)
        }
    ) {
        if (suggestion != null) {
            val text = stringResource(Res.string.sp_did_you_mean, suggestion)
            Text(
                withBold(text, suggestion),
                color = colors.link,
                fontSize = 15.sp,
                modifier = Modifier
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(role = Role.Button) { onSearchInstead(suggestion) }
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            )
        }
        if (filteredOutCount > 0) {
            WideButton(stringResource(Res.string.sp_country_relax), onRelaxCountryFilter, Modifier.padding(top = 8.dp))
        }
        if (filterActive) {
            WideButton(stringResource(Res.string.sp_clear_filters), onClearFilters, Modifier.padding(top = 8.dp))
        }
    }
}

/** The first page couldn't be loaded. */
@Composable
internal fun ErrorState(error: Throwable, onRetry: () -> Unit) {
    val colors = LocalSearchColors.current
    CenteredMessage(
        icon = { Icon(SearchIcons.Error, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(36.dp)) },
        title = stringResource(Res.string.sp_load_failed),
        body = error.message?.takeIf { it.isNotBlank() }
    ) {
        WideButton(stringResource(Res.string.sp_retry), onRetry, Modifier.padding(top = 16.dp))
    }
}

@Composable
private fun CenteredMessage(
    icon: @Composable () -> Unit,
    title: String,
    body: String?,
    actions: @Composable () -> Unit
) {
    val colors = LocalSearchColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 32.dp, end = 32.dp, bottom = 96.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(88.dp).clip(CircleShape).background(colors.field)
        ) { icon() }
        Spacer(Modifier.height(20.dp))
        Text(title, color = colors.textPrimary, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (body != null) {
            Spacer(Modifier.height(8.dp))
            Text(body, fontFamily = LibronFontFamily, color = colors.textSecondary, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, maxLines = 4)
        }
        actions()
    }
}

/** A 48dp rounded button in the quiet chip color. */
@Composable
internal fun WideButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalSearchColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(48.dp)
            .pressScale(interactionSource, pressedScale = 0.95f)
            .clip(RoundedCornerShape(24.dp))
            .background(colors.chip)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 24.dp)
    ) {
        Text(label, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}
