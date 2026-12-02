package org.cleanpipe.search.ui.sections

import org.cleanpipe.search.resources.Res
import org.cleanpipe.search.resources.sp_back
import org.cleanpipe.search.resources.sp_cancel
import org.cleanpipe.search.resources.sp_clear
import org.cleanpipe.search.resources.sp_edit_search
import org.cleanpipe.search.resources.sp_hint
import org.cleanpipe.search.resources.sp_voice_search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.search.ui.components.IconAction
import org.cleanpipe.search.ui.theme.LocalSearchColors
import org.cleanpipe.search.ui.theme.SearchIcons

private val FIELD_SHAPE = RoundedCornerShape(22.dp)

/**
 * Back plus the rounded search field. While [editing] the field takes text (with the keyboard
 * up); otherwise it shows the searched query and a tap goes back to editing it.
 */
@Composable
internal fun SearchTopBar(
    query: TextFieldValue,
    editing: Boolean,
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
                .clip(FIELD_SHAPE)
                .background(colors.field)
                .then(if (editing) Modifier.border(1.5.dp, colors.accent, FIELD_SHAPE) else Modifier)
                .padding(start = 16.dp, end = 2.dp)
        ) {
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
                            Modifier.clickable(onClickLabel = editLabel, role = Role.Button, onClick = onStartEditing)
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
            when {
                query.text.isNotEmpty() -> IconAction(
                    SearchIcons.Close,
                    stringResource(Res.string.sp_clear),
                    if (editing) colors.textPrimary else colors.textSecondary,
                    onClear,
                    size = 40.dp,
                    iconSize = 20.dp
                )
                editing && voiceSearchAvailable -> IconAction(
                    SearchIcons.Mic,
                    stringResource(Res.string.sp_voice_search),
                    colors.textPrimary,
                    onVoiceSearch,
                    size = 40.dp,
                    iconSize = 22.dp
                )
            }
        }
        if (editing) {
            Text(
                text = stringResource(Res.string.sp_cancel),
                color = colors.accent,
                fontSize = 15.sp,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(
                        onClickLabel = stringResource(Res.string.sp_cancel),
                        role = Role.Button,
                        onClick = onCancel
                    )
                    .padding(horizontal = 12.dp)
                    .wrapContentHeight(Alignment.CenterVertically)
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
    // The field only exists while editing, so arriving here means: focus it and bring the keyboard.
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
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
