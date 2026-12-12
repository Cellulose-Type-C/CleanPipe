package org.cleanpipe.search.ui.sections

import org.cleanpipe.search.resources.Res
import org.cleanpipe.search.resources.sp_clear_all
import org.cleanpipe.search.resources.sp_recent_searches
import org.cleanpipe.search.resources.sp_swipe_hint
import org.cleanpipe.search.resources.sp_use_query

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.search.ui.Suggestion
import org.cleanpipe.search.ui.components.IconAction
import org.cleanpipe.search.ui.theme.LocalSearchColors
import org.cleanpipe.search.ui.theme.SearchIcons
import org.cleanpipe.ui.components.MotionSpecs
import org.cleanpipe.ui.components.pressScale

/**
 * What shows while typing: past searches (clock icon, swipe to remove) and then the service's
 * suggestions (magnifier). With an empty field it is the "Recent searches" list.
 */
@Composable
internal fun SuggestionList(
    typed: String,
    suggestions: List<Suggestion>,
    onPick: (String) -> Unit,
    onInsert: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSearchColors.current
    val showingRecent = typed.isEmpty() && suggestions.isNotEmpty()
    LazyColumn(modifier.fillMaxSize().background(colors.page)) {
        if (showingRecent) {
            item(key = "header", contentType = "header") { RecentHeader(onClearAll) }
        } else {
            item(key = "top", contentType = "spacer") { Spacer(Modifier.height(4.dp)) }
        }
        itemsIndexed(
            suggestions,
            key = { _, s -> "${s.fromHistory}:${s.text}" },
            contentType = { _, s -> s.fromHistory }
        ) { index, suggestion ->
            Column(
                Modifier.animateItem(
                    fadeInSpec = MotionSpecs.stateFade(150),
                    placementSpec = MotionSpecs.smoothSpring(),
                    fadeOutSpec = MotionSpecs.stateFade(120)
                )
            ) {
                if (index > 0 && !suggestion.fromHistory && suggestions[index - 1].fromHistory) {
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().height(1.dp).background(colors.divider))
                }
                if (suggestion.fromHistory) {
                    SwipeToRemove(onRemove = { onRemove(suggestion.text) }) {
                        SuggestionRow(typed, suggestion, onPick, onInsert)
                    }
                } else {
                    SuggestionRow(typed, suggestion, onPick, onInsert)
                }
            }
        }
        if (showingRecent) {
            item(key = "hint", contentType = "hint") {
                Text(
                    stringResource(Res.string.sp_swipe_hint),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.hint)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun RecentHeader(onClearAll: () -> Unit) {
    val colors = LocalSearchColors.current
    val clearInteraction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 12.dp)
            .heightIn(min = 44.dp)
    ) {
        Text(
            stringResource(Res.string.sp_recent_searches),
            color = colors.textSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        Text(
            stringResource(Res.string.sp_clear_all),
            color = colors.link,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .pressScale(clearInteraction, pressedScale = 0.94f)
                .clip(RoundedCornerShape(22.dp))
                .clickable(
                    interactionSource = clearInteraction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClearAll
                )
                .padding(horizontal = 12.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun SuggestionRow(
    typed: String,
    suggestion: Suggestion,
    onPick: (String) -> Unit,
    onInsert: (String) -> Unit
) {
    val colors = LocalSearchColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.page)
            .pressScale(interactionSource, pressedScale = 0.99f)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button
            ) { onPick(suggestion.text) }
            .heightIn(min = 52.dp)
            .padding(start = 16.dp)
    ) {
        Icon(
            if (suggestion.fromHistory) SearchIcons.History else SearchIcons.Search,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            highlighted(suggestion.text, typed),
            color = colors.textPrimary,
            fontSize = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp)
        )
        IconAction(
            SearchIcons.Insert,
            stringResource(Res.string.sp_use_query, suggestion.text),
            colors.textSecondary,
            onClick = { onInsert(suggestion.text) },
            iconSize = 20.dp
        )
    }
}

/** The part already typed stays quiet; the completion is bold, so the eye goes to what's new. */
@Composable
private fun highlighted(text: String, typed: String): AnnotatedString {
    val colors = LocalSearchColors.current
    if (typed.isEmpty() || !text.startsWith(typed, ignoreCase = true)) return AnnotatedString(text)
    return buildAnnotatedString {
        withStyle(SpanStyle(color = colors.textSecondary)) { append(text.substring(0, typed.length)) }
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(text.substring(typed.length)) }
    }
}

/** Swiping a past search sideways (either way) removes it from the history. */
@Composable
private fun SwipeToRemove(onRemove: () -> Unit, content: @Composable () -> Unit) {
    val colors = LocalSearchColors.current
    val state = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val alignment = when (state.dismissDirection) {
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                else -> Alignment.CenterEnd
            }
            Box(
                contentAlignment = alignment,
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.accent.copy(alpha = 0.14f))
                    .padding(horizontal = 20.dp)
            ) {
                Icon(
                    SearchIcons.Close,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        },
        onDismiss = { value -> if (value != SwipeToDismissBoxValue.Settled) onRemove() }
    ) {
        content()
    }
}
