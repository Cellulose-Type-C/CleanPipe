package org.cleanpipe.search.ui.sections

import org.cleanpipe.search.resources.Res
import org.cleanpipe.search.resources.sp_clear_all
import org.cleanpipe.search.resources.sp_empty_body
import org.cleanpipe.search.resources.sp_empty_title
import org.cleanpipe.search.resources.sp_open_link
import org.cleanpipe.search.resources.sp_recent_searches
import org.cleanpipe.search.resources.sp_swipe_hint
import org.cleanpipe.search.resources.sp_use_query

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextAlign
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
import org.cleanpipe.ui.theme.UiIcons

/**
 * What shows while typing: past searches (clock icon, swipe to remove) and then the service's
 * suggestions (magnifier). With an empty field it is the "Recent searches" list or a calm start prompt.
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
    val isLink = typed.isNotEmpty() && typed.none(Char::isWhitespace) && '.' in typed && '/' in typed
    val showEmptyPrompt = typed.isEmpty() && suggestions.isEmpty()
    val showingRecent = typed.isEmpty() && suggestions.isNotEmpty()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    AnimatedContent(
        targetState = showEmptyPrompt,
        transitionSpec = {
            fadeIn(MotionSpecs.stateFade(200)) togetherWith fadeOut(MotionSpecs.stateFade(140))
        },
        modifier = modifier.fillMaxSize().background(colors.page).imePadding(),
        label = "suggestionsState"
    ) { isEmpty ->
        if (isEmpty) {
            EmptySearchPrompt()
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = navBottom + 16.dp)
            ) {
                if (isLink) {
                    item(key = "open_link", contentType = "open_link") {
                        OpenLinkCard(url = typed, onClick = { onPick(typed) })
                    }
                }
                if (showingRecent) {
                    item(key = "header", contentType = "header") { RecentHeader(onClearAll) }
                } else if (!isLink) {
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
                            Box(
                                Modifier
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colors.divider)
                            )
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
                        val hintShape = RoundedCornerShape(12.dp)
                        Text(
                            stringResource(Res.string.sp_swipe_hint),
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier
                                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)
                                .fillMaxWidth()
                                .clip(hintShape)
                                .background(colors.hint)
                                .border(1.dp, colors.divider.copy(alpha = 0.7f), hintShape)
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptySearchPrompt() {
    val colors = LocalSearchColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 24.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(colors.field)
                .border(1.dp, colors.divider, CircleShape)
        ) {
            Icon(
                SearchIcons.Search,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(Res.string.sp_empty_title),
            color = colors.textPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(Res.string.sp_empty_body),
            color = colors.textSecondary,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun OpenLinkCard(url: String, onClick: () -> Unit) {
    val colors = LocalSearchColors.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    val label = stringResource(Res.string.sp_open_link)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .pressScale(interaction, pressedScale = 0.985f)
            .clip(shape)
            .background(colors.accent.copy(alpha = 0.10f))
            .border(1.dp, colors.accent.copy(alpha = 0.28f), shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClickLabel = label,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(colors.accent)
        ) {
            Icon(
                UiIcons.ExternalLink,
                contentDescription = null,
                tint = colors.onAccent,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = url,
                color = colors.accent,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(colors.field)
        ) {
            Icon(
                if (suggestion.fromHistory) SearchIcons.History else SearchIcons.Search,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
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
