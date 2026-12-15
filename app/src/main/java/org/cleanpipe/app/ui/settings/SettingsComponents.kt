package org.cleanpipe.app.ui.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.ArrayRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import org.cleanpipe.app.R
import org.cleanpipe.app.util.Localization
import org.cleanpipe.ui.components.InfoboxDoodle
import org.cleanpipe.ui.components.MultiChoiceBoxDialog
import org.cleanpipe.ui.components.SingleChoiceBoxDialog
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
internal fun SettingsSectionHeader(title: String, modifier: Modifier = Modifier) {
    val colors = LocalUiColors.current
    Text(
        text = title,
        color = colors.textPrimary,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.25).sp,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp)
            .semantics { heading() }
    )
}

@Composable
internal fun SettingsCategoryHeader(title: String, modifier: Modifier = Modifier) {
    val colors = LocalUiColors.current
    Text(
        text = title,
        color = colors.textPrimary.copy(alpha = 0.88f),
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp)
            .semantics { heading() }
    )
}

@Composable
internal fun SettingsNavRow(
    title: String,
    summary: String? = null,
    icon: ImageVector? = null,
    showChevron: Boolean = false,
    onClick: () -> Unit
) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textPrimary.copy(alpha = 0.84f),
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal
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
        if (showChevron) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = UiIcons.Chevron,
                contentDescription = null,
                tint = colors.textTertiary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun SettingsActionRow(
    title: String,
    summary: String? = null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal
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
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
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
            .heightIn(min = 52.dp)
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
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal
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
                checkedThumbColor = colors.page,
                checkedTrackColor = colors.textPrimary.copy(alpha = 0.86f),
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
    doodle: InfoboxDoodle? = null,
    optionColors: List<Color?>? = null,
    onValueSelected: (String) -> Unit
) {
    val colors = LocalUiColors.current
    var open by remember { mutableStateOf(false) }
    val selectedIndex = values.indexOf(selectedValue)
    val hasSelection = selectedIndex in entries.indices
    // Rows that keep their own descriptive summary often end it with a "%s" placeholder for the
    // current option; fill it in so the literal placeholder never reaches the screen.
    val resolvedSummary = when {
        useSelectedSummary && hasSelection -> entries[selectedIndex]

        hasSelection && summary != null && summary.contains("%s") ->
            runCatching { summary.format(entries[selectedIndex]) }.getOrDefault(summary)

        else -> summary
    }
    val selectedSwatch = optionColors?.getOrNull(selectedIndex)

    SettingsActionRow(
        title = title,
        summary = resolvedSummary,
        enabled = enabled,
        trailing = selectedSwatch?.let { swatch ->
            {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(
                            1.5.dp,
                            if (colors.isDark) Color.White.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.14f),
                            CircleShape
                        )
                )
            }
        },
        onClick = { open = true }
    )

    if (open) {
        SingleChoiceBoxDialog(
            title = title,
            options = entries,
            selectedIndex = selectedIndex,
            onSelect = { index ->
                values.getOrNull(index)?.let(onValueSelected)
            },
            onDismiss = { open = false },
            doodle = doodle,
            cancelLabel = stringResource(R.string.cancel),
            optionColors = optionColors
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
    doodle: InfoboxDoodle? = null,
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
        val selectedIndices = remember(values, selectedValues) {
            values.indices.filterTo(mutableSetOf()) { idx -> values[idx] in selectedValues }
        }
        MultiChoiceBoxDialog(
            title = title,
            options = entries,
            initialSelectedIndices = selectedIndices,
            confirmLabel = stringResource(R.string.ok),
            cancelLabel = stringResource(R.string.cancel),
            onConfirm = { indices ->
                val updated = indices.mapNotNull { idx -> values.getOrNull(idx) }.toSet()
                onValuesSelected(updated)
            },
            onDismiss = { open = false },
            doodle = doodle
        )
    }
}

@Composable
internal fun SettingsEditTextRow(
    title: String,
    summary: String? = null,
    value: String,
    enabled: Boolean = true,
    doodle: InfoboxDoodle? = InfoboxDoodle.INFO,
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
            onDismiss = { open = false },
            doodle = doodle
        )
    }
}
