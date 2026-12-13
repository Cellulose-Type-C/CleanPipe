package org.cleanpipe.search.ui.sections

import org.cleanpipe.search.resources.Res
import org.cleanpipe.search.resources.sp_back
import org.cleanpipe.search.resources.sp_cancel
import org.cleanpipe.search.resources.sp_clear
import org.cleanpipe.search.resources.sp_edit_search
import org.cleanpipe.search.resources.sp_hint
import org.cleanpipe.search.resources.sp_voice_search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.search.ui.components.IconAction
import org.cleanpipe.search.ui.theme.LocalSearchColors
import org.cleanpipe.search.ui.theme.SearchIcons
import org.cleanpipe.ui.components.MotionSpecs
import org.cleanpipe.ui.components.pressScale

private val FIELD_SHAPE = RoundedCornerShape(22.dp)

private enum class TrailingAction { NONE, CLEAR, VOICE }

/**
 * Back plus the rounded search field. While [editing] the field takes text (with the keyboard
 * up); otherwise it shows the searched query and a tap goes back to editing it.
 */
@Composable
internal fun SearchTopBar(
    query: TextFieldValue,
    editing: Boolean,
    canCancel: Boolean,
    voiceSearchAvailable: Boolean,
    onQueryChange: (TextFieldValue) -> Unit,
    onSubmit: (String) -> Unit,
    onBack: () -> Unit,
    onCancel: () -> Unit,
    onStartEditing: () -> Unit,
    onClear: () -> Unit,
    onVoiceSearch: () -> Unit
) {
    val colors = LocalSearchColors.current
    val borderColor by animateColorAsState(
        targetValue = if (editing) colors.accent else colors.divider,
        animationSpec = MotionSpecs.stateFade(180),
        label = "searchBorderColor"
    )
    val iconColor by animateColorAsState(
        targetValue = if (editing) colors.accent else colors.textSecondary,
        animationSpec = MotionSpecs.stateFade(180),
        label = "searchIconColor"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (editing) 1.5.dp else 1.dp,
        animationSpec = MotionSpecs.snappySpring(),
        label = "searchBorderWidth"
    )
    val fieldInteraction = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(start = 4.dp, end = 12.dp)
        ) {
            IconAction(SearchIcons.Back, stringResource(Res.string.sp_back), colors.textPrimary, onBack, iconSize = 24.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .pressScale(fieldInteraction, pressedScale = 0.985f, enabled = !editing)
                    .clip(FIELD_SHAPE)
                    .background(colors.field)
                    .border(borderWidth, borderColor, FIELD_SHAPE)
                    .padding(start = 14.dp, end = 2.dp)
            ) {
                Icon(
                    SearchIcons.Search,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                val editLabel = stringResource(Res.string.sp_edit_search)
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(
                            if (editing) {
                                Modifier
                            } else {
                                Modifier.clickable(
                                    interactionSource = fieldInteraction,
                                    indication = LocalIndication.current,
                                    onClickLabel = editLabel,
                                    role = Role.Button,
                                    onClick = onStartEditing
                                )
                            }
                        )
                ) {
                    if (editing) {
                        QueryField(query, onQueryChange, onSubmit)
                    } else {
                        Text(
                            query.text,
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                val trailing = when {
                    query.text.isNotEmpty() -> TrailingAction.CLEAR
                    editing && voiceSearchAvailable -> TrailingAction.VOICE
                    else -> TrailingAction.NONE
                }
                AnimatedContent(
                    targetState = trailing,
                    transitionSpec = {
                        (fadeIn(MotionSpecs.stateFade(140)) + scaleIn(initialScale = 0.8f)) togetherWith
                            (fadeOut(MotionSpecs.stateFade(100)) + scaleOut(targetScale = 0.8f))
                    },
                    label = "searchTrailing"
                ) { action ->
                    when (action) {
                        TrailingAction.CLEAR -> IconAction(
                            SearchIcons.Close,
                            stringResource(Res.string.sp_clear),
                            if (editing) colors.textPrimary else colors.textSecondary,
                            onClear,
                            size = 40.dp,
                            iconSize = 20.dp
                        )
                        TrailingAction.VOICE -> IconAction(
                            SearchIcons.Mic,
                            stringResource(Res.string.sp_voice_search),
                            colors.textPrimary,
                            onVoiceSearch,
                            size = 40.dp,
                            iconSize = 22.dp
                        )
                        TrailingAction.NONE -> Unit
                    }
                }
            }
            AnimatedVisibility(
                visible = canCancel,
                enter = fadeIn(MotionSpecs.stateFade(160)) + expandHorizontally(expandFrom = Alignment.End),
                exit = fadeOut(MotionSpecs.stateFade(120)) + shrinkHorizontally(shrinkTowards = Alignment.End)
            ) {
                val cancelInteraction = remember { MutableInteractionSource() }
                Text(
                    text = stringResource(Res.string.sp_cancel),
                    color = colors.accent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .heightIn(min = 44.dp)
                        .pressScale(cancelInteraction, pressedScale = 0.92f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = cancelInteraction,
                            indication = LocalIndication.current,
                            onClickLabel = stringResource(Res.string.sp_cancel),
                            role = Role.Button,
                            onClick = onCancel
                        )
                        .padding(horizontal = 10.dp)
                        .wrapContentHeight(Alignment.CenterVertically)
                )
            }
        }
        AnimatedVisibility(
            visible = editing,
            enter = fadeIn(MotionSpecs.stateFade(160)),
            exit = fadeOut(MotionSpecs.stateFade(120))
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.divider.copy(alpha = 0.55f))
            )
        }
    }
}

@Composable
private fun QueryField(query: TextFieldValue, onQueryChange: (TextFieldValue) -> Unit, onSubmit: (String) -> Unit) {
    val colors = LocalSearchColors.current
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    // Wait a frame so the entering layout node is attached before requesting focus & keyboard.
    LaunchedEffect(Unit) {
        withFrameNanos {}
        runCatching { focusRequester.requestFocus() }
        keyboard?.show()
    }
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = TextStyle(color = colors.textPrimary, fontSize = 16.sp),
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Search
        ),
        keyboardActions = KeyboardActions(onSearch = {
            if (query.text.isNotBlank()) {
                focusManager.clearFocus()
                keyboard?.hide()
                onSubmit(query.text)
            }
        }),
        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (query.text.isEmpty()) {
                    Text(stringResource(Res.string.sp_hint), color = colors.placeholder, fontSize = 16.sp, maxLines = 1)
                }
                inner()
            }
        }
    )
}
