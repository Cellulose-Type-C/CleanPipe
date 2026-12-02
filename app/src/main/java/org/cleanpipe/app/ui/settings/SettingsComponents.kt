package org.cleanpipe.app.ui.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.ArrayRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import org.cleanpipe.app.R
import org.cleanpipe.app.util.Localization
import org.cleanpipe.ui.components.Divider
import org.cleanpipe.ui.components.TextAction
import org.cleanpipe.ui.components.TextPromptDialog
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons

/**
 * Reactive wrapper around default SharedPreferences for Compose settings screens.
 */
internal class PreferenceStore(
    val context: Context,
    val prefs: SharedPreferences,
    private val version: Int
) {
    fun key(resId: Int): String = context.getString(resId)

    fun getBoolean(keyRes: Int, default: Boolean = false): Boolean = version.let {
        prefs.getBoolean(key(keyRes), default)
    }

    fun putBoolean(keyRes: Int, value: Boolean) {
        prefs.edit { putBoolean(key(keyRes), value) }
    }

    fun getString(keyRes: Int, default: String = ""): String = version.let {
        prefs.getString(key(keyRes), default) ?: default
    }

    fun getString(keyRes: Int, defaultRes: Int): String = getString(keyRes, context.getString(defaultRes))

    fun putString(keyRes: Int, value: String?) {
        prefs.edit { putString(key(keyRes), value) }
    }

    fun getStringSet(keyRes: Int, defaultArrayRes: Int): Set<String> {
        val defaultSet = context.resources.getStringArray(defaultArrayRes).toSet()
        return version.let { prefs.getStringSet(key(keyRes), defaultSet) ?: defaultSet }
    }

    fun putStringSet(keyRes: Int, value: Set<String>) {
        prefs.edit { putStringSet(key(keyRes), value) }
    }
}

@Composable
internal fun rememberPreferenceStore(): PreferenceStore {
    val context = LocalContext.current
    val prefs = remember(context) { PreferenceManager.getDefaultSharedPreferences(context) }
    var version by remember { mutableIntStateOf(0) }

    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            version++
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    return PreferenceStore(context, prefs, version)
}

internal fun durationEntries(
    context: Context,
    @ArrayRes entriesRes: Int,
    @ArrayRes valuesRes: Int
): Pair<List<String>, List<String>> {
    val titles = context.resources.getStringArray(entriesRes)
    val values = context.resources.getStringArray(valuesRes)
    val formatted = values.mapIndexed { index, raw ->
        val seconds = raw.toIntOrNull() ?: 0
        if (seconds <= 0) titles.getOrElse(index) { raw } else Localization.localizeDuration(context, seconds)
    }
    return formatted to values.toList()
}

@Composable
internal fun SettingsCategoryHeader(title: String, modifier: Modifier = Modifier) {
    val colors = LocalUiColors.current
    Text(
        text = title,
        color = colors.accent,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp)
            .semantics { heading() }
    )
}

@Composable
internal fun SettingsNavRow(
    title: String,
    summary: String? = null,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(16.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium
            )
            if (!summary.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = summary,
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }
        }
        Icon(
            imageVector = UiIcons.Chevron,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
internal fun SettingsActionRow(
    title: String,
    summary: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val colors = LocalUiColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Medium
        )
        if (!summary.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = summary,
                color = colors.textSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
internal fun SettingsSwitchRow(
    title: String,
    summary: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium
            )
            if (!summary.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = summary,
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent,
                uncheckedThumbColor = colors.textSecondary,
                uncheckedTrackColor = colors.chip
            )
        )
    }
}

@Composable
internal fun SettingsSingleChoiceRow(
    title: String,
    summary: String? = null,
    entries: List<String>,
    values: List<String>,
    selectedValue: String,
    enabled: Boolean = true,
    useSelectedSummary: Boolean = true,
    onValueSelected: (String) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val selectedIndex = values.indexOf(selectedValue)
    val resolvedSummary = if (useSelectedSummary && selectedIndex in entries.indices) {
        entries[selectedIndex]
    } else {
        summary
    }

    SettingsActionRow(
        title = title,
        summary = resolvedSummary,
        enabled = enabled,
        onClick = { open = true }
    )

    if (open) {
        SingleChoiceSettingsDialog(
            title = title,
            entries = entries,
            values = values,
            selectedValue = selectedValue,
            onSelect = { value ->
                open = false
                onValueSelected(value)
            },
            onDismiss = { open = false }
        )
    }
}

@Composable
internal fun SettingsMultiChoiceRow(
    title: String,
    summary: String? = null,
    entries: List<String>,
    values: List<String>,
    selectedValues: Set<String>,
    enabled: Boolean = true,
    onValuesSelected: (Set<String>) -> Unit
) {
    var open by remember { mutableStateOf(false) }

    SettingsActionRow(
        title = title,
        summary = summary,
        enabled = enabled,
        onClick = { open = true }
    )

    if (open) {
        MultiChoiceSettingsDialog(
            title = title,
            entries = entries,
            values = values,
            selectedValues = selectedValues,
            onConfirm = { updated ->
                open = false
                onValuesSelected(updated)
            },
            onDismiss = { open = false }
        )
    }
}

@Composable
internal fun SettingsEditTextRow(
    title: String,
    summary: String? = null,
    value: String,
    enabled: Boolean = true,
    onValueSaved: (String) -> Unit
) {
    var open by remember { mutableStateOf(false) }

    SettingsActionRow(
        title = title,
        summary = summary,
        enabled = enabled,
        onClick = { open = true }
    )

    if (open) {
        TextPromptDialog(
            title = title,
            confirmLabel = stringResource(R.string.ok),
            initial = value,
            onConfirm = { newVal ->
                open = false
                onValueSaved(newVal)
            },
            onDismiss = { open = false }
        )
    }
}

@Composable
private fun SingleChoiceSettingsDialog(
    title: String,
    entries: List<String>,
    values: List<String>,
    selectedValue: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalUiColors.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = colors.card,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(vertical = 18.dp)) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                Spacer(Modifier.height(10.dp))
                Divider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    entries.forEachIndexed { index, label ->
                        val value = values.getOrNull(index) ?: return@forEachIndexed
                        val selected = value == selectedValue
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.RadioButton) { onSelect(value) }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = colors.accent,
                                    unselectedColor = colors.textSecondary
                                )
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = label,
                                color = colors.textPrimary,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    TextAction(stringResource(R.string.cancel), onClick = onDismiss)
                }
            }
        }
    }
}

@Composable
private fun MultiChoiceSettingsDialog(
    title: String,
    entries: List<String>,
    values: List<String>,
    selectedValues: Set<String>,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalUiColors.current
    var current by remember(selectedValues) { mutableStateOf(selectedValues) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = colors.card,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(vertical = 18.dp)) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                Spacer(Modifier.height(10.dp))
                Divider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    entries.forEachIndexed { index, label ->
                        val value = values.getOrNull(index) ?: return@forEachIndexed
                        val checked = value in current
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Checkbox) {
                                    current = if (checked) current - value else current + value
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = null,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = colors.accent,
                                    uncheckedColor = colors.textSecondary,
                                    checkmarkColor = colors.onAccent
                                )
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = label,
                                color = colors.textPrimary,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    TextAction(stringResource(R.string.cancel), onClick = onDismiss)
                    TextAction(stringResource(R.string.ok), onClick = { onConfirm(current) })
                }
            }
        }
    }
}
