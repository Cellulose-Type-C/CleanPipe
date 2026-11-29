package org.cleanpipe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.cleanpipe.ui.CountryFilterMode
import org.cleanpipe.ui.CountryLocationController
import org.cleanpipe.ui.CountryLocationState
import org.cleanpipe.ui.CountryOption
import org.cleanpipe.ui.resources.Res
import org.cleanpipe.ui.resources.ui_close
import org.cleanpipe.ui.resources.ui_country_anonymous_search
import org.cleanpipe.ui.resources.ui_country_anonymous_search_desc
import org.cleanpipe.ui.resources.ui_country_match_language
import org.cleanpipe.ui.resources.ui_country_match_language_desc
import org.cleanpipe.ui.resources.ui_country_mode_label
import org.cleanpipe.ui.resources.ui_country_mode_prefer
import org.cleanpipe.ui.resources.ui_country_mode_prefer_desc
import org.cleanpipe.ui.resources.ui_country_mode_standard
import org.cleanpipe.ui.resources.ui_country_mode_standard_desc
import org.cleanpipe.ui.resources.ui_country_mode_strict
import org.cleanpipe.ui.resources.ui_country_mode_strict_desc
import org.cleanpipe.ui.resources.ui_country_mode_strict_short
import org.cleanpipe.ui.resources.ui_country_no_matches
import org.cleanpipe.ui.resources.ui_country_picker_title
import org.cleanpipe.ui.resources.ui_country_search_hint
import org.cleanpipe.ui.resources.ui_country_system_default
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.jetbrains.compose.resources.stringResource

/**
 * Compact pill button showing the active content country (code or name) and strict-mode indicator.
 */
@Composable
fun CountryPillButton(
    state: CountryLocationState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compactLabel: Boolean = false
) {
    val colors = LocalUiColors.current
    val modeSuffix = when (state.mode) {
        CountryFilterMode.STANDARD -> ""
        CountryFilterMode.PREFER_LOCAL -> ""
        CountryFilterMode.STRICT_LOCAL -> " · " + stringResource(Res.string.ui_country_mode_strict_short)
    }
    val labelText = if (compactLabel) state.effectiveCode else state.displayName
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(colors.chip)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 12.dp, end = 8.dp)
    ) {
        Text(
            text = labelText + modeSuffix,
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            UiIcons.ChevronDown,
            contentDescription = stringResource(Res.string.ui_country_picker_title),
            tint = colors.textSecondary,
            modifier = Modifier.size(14.dp)
        )
    }
}

/**
 * Searchable bottom sheet to pick the content country and tune location accuracy controls.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CountryPickerSheet(
    state: CountryLocationState,
    controller: CountryLocationController,
    onDismiss: () -> Unit
) {
    val colors = LocalUiColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }

    fun close() {
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    val filteredOptions = remember(state.options, query) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) {
            state.options
        } else {
            state.options.filter { option ->
                option.name.lowercase().contains(needle) ||
                    option.code.lowercase().contains(needle)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.sheet,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 8.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.sheetHandle)
            )
        }
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp)
            ) {
                Icon(
                    UiIcons.Globe,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(Res.string.ui_country_picker_title),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconAction(
                    UiIcons.Close,
                    stringResource(Res.string.ui_close),
                    colors.textPrimary,
                    ::close
                )
            }

            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(
                    stringResource(Res.string.ui_country_mode_label),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ModeChip(
                        label = stringResource(Res.string.ui_country_mode_standard),
                        selected = state.mode == CountryFilterMode.STANDARD,
                        onClick = { controller.setCountryFilterMode(CountryFilterMode.STANDARD) }
                    )
                    ModeChip(
                        label = stringResource(Res.string.ui_country_mode_prefer),
                        selected = state.mode == CountryFilterMode.PREFER_LOCAL,
                        onClick = { controller.setCountryFilterMode(CountryFilterMode.PREFER_LOCAL) }
                    )
                    ModeChip(
                        label = stringResource(Res.string.ui_country_mode_strict),
                        selected = state.mode == CountryFilterMode.STRICT_LOCAL,
                        onClick = { controller.setCountryFilterMode(CountryFilterMode.STRICT_LOCAL) }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = when (state.mode) {
                        CountryFilterMode.STANDARD -> stringResource(Res.string.ui_country_mode_standard_desc)
                        CountryFilterMode.PREFER_LOCAL -> stringResource(Res.string.ui_country_mode_prefer_desc)
                        CountryFilterMode.STRICT_LOCAL -> stringResource(Res.string.ui_country_mode_strict_desc)
                    },
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
            }

            ToggleRow(
                title = stringResource(Res.string.ui_country_match_language),
                subtitle = stringResource(Res.string.ui_country_match_language_desc),
                checked = state.matchLanguage,
                onCheckedChange = controller::setMatchLanguage
            )
            ToggleRow(
                title = stringResource(Res.string.ui_country_anonymous_search),
                subtitle = stringResource(Res.string.ui_country_anonymous_search_desc),
                checked = state.anonymousSearch,
                onCheckedChange = controller::setAnonymousSearch
            )

            HorizontalDivider(
                color = colors.divider,
                modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)
            )

            CountrySearchField(
                value = query,
                onValueChange = { query = it },
                onClear = { query = "" },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            if (filteredOptions.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth().height(160.dp)
                ) {
                    Text(
                        stringResource(Res.string.ui_country_no_matches),
                        color = colors.textSecondary,
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 120.dp, max = 340.dp)
                ) {
                    items(
                        filteredOptions,
                        key = { if (it.isSystem) "system" else it.code }
                    ) { option ->
                        val isSelected = if (option.isSystem) {
                            state.selectedCode == null
                        } else {
                            state.selectedCode.equals(option.code, ignoreCase = true)
                        }
                        CountryOptionRow(
                            option = option,
                            selected = isSelected,
                            onClick = {
                                controller.selectCountry(if (option.isSystem) null else option.code)
                                close()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalUiColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(if (selected) colors.textPrimary else colors.chip)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp)
    ) {
        Text(
            label,
            color = if (selected) colors.page else colors.chipText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 6.dp)
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = colors.textSecondary, fontSize = 12.sp, lineHeight = 15.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent
            )
        )
    }
}

@Composable
private fun CountrySearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.chip)
            .padding(horizontal = 12.dp)
    ) {
        Icon(
            UiIcons.Search,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    stringResource(Res.string.ui_country_search_hint),
                    color = colors.textTertiary,
                    fontSize = 14.sp,
                    maxLines = 1
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = colors.textPrimary, fontSize = 14.sp),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            IconAction(
                UiIcons.Close,
                stringResource(Res.string.ui_close),
                colors.textSecondary,
                onClear,
                iconSize = 16.dp
            )
        }
    }
}

@Composable
private fun CountryOptionRow(
    option: CountryOption,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalUiColors.current
    val title = if (option.isSystem) {
        stringResource(Res.string.ui_country_system_default, option.name)
    } else {
        option.name
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Text(option.flagEmoji, fontSize = 18.sp)
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = option.code,
            color = colors.textSecondary,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        if (selected) {
            Icon(
                UiIcons.Check,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
