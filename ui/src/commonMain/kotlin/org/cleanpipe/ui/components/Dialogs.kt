package org.cleanpipe.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.cleanpipe.ui.resources.Res
import org.cleanpipe.ui.resources.ui_cancel
import org.cleanpipe.ui.theme.LibronFontFamily
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.jetbrains.compose.resources.stringResource

/**
 * Heavy pill button used inside infoboxes. [emphasized] draws the solid accent CTA; otherwise a
 * soft bordered chip pill is used.
 */
@Composable
fun InfoBoxPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = true,
    monochrome: Boolean = false,
    enabled: Boolean = true
) {
    val colors = LocalUiColors.current
    val shape = RoundedCornerShape(50)
    val background = when {
        !enabled -> colors.chip.copy(alpha = 0.5f)
        emphasized && monochrome -> colors.textPrimary
        emphasized -> colors.accent
        else -> if (colors.isDark) Color(0xFF2B2B30) else Color(0xFFECEEF2)
    }
    val borderColor = when {
        !enabled || emphasized -> Color.Transparent
        colors.isDark -> Color.White.copy(alpha = 0.12f)
        else -> Color.Black.copy(alpha = 0.08f)
    }
    val textColor = when {
        !enabled -> colors.textTertiary
        emphasized && monochrome -> if (colors.isDark) Color(0xFF0F0F0F) else Color.White
        emphasized -> colors.onAccent
        else -> colors.textPrimary
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(background)
            .then(
                if (borderColor != Color.Transparent) {
                    Modifier.border(1.dp, borderColor, shape)
                } else {
                    Modifier
                }
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 14.5.sp,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.SemiBold,
            letterSpacing = 0.1.sp,
            maxLines = 1
        )
    }
}

/**
 * Rounded, weighted card body shared by [InfoBoxDialog] and platform dialog bridges.
 */
@Composable
fun InfoBoxCard(
    title: String,
    message: AnnotatedString?,
    primaryLabel: String,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    doodle: InfoboxDoodle? = InfoboxDoodle.INFO,
    primaryEnabled: Boolean = true,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
    secondaryEnabled: Boolean = true,
    neutralLabel: String? = null,
    onNeutral: () -> Unit = {},
    codeBlock: String? = null,
    primaryEmphasized: Boolean = true,
    monochromeActions: Boolean = false,
    content: (@Composable ColumnScope.() -> Unit)? = null
) {
    val colors = LocalUiColors.current
    val centered = doodle != null
    val surfaceColor = if (colors.isDark) Color(0xFF1E1E22) else Color(0xFFFFFFFF)
    val borderColor = if (colors.isDark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.08f)
    Surface(
        color = surfaceColor,
        shape = RoundedCornerShape(26.dp),
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 24.dp,
        modifier = modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 22.dp, vertical = 22.dp)) {
            if (doodle != null) {
                InfoboxDoodleArt(
                    kind = doodle,
                    modifier = Modifier
                        .size(72.dp)
                        .align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(14.dp))
            }
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 21.sp,
                lineHeight = 27.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.35).sp,
                textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                modifier = Modifier.fillMaxWidth()
            )
            if (message != null || codeBlock != null || content != null) {
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (message != null) {
                        Text(
                            text = message,
                            fontFamily = LibronFontFamily,
                            color = colors.textSecondary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            textAlign = if (centered && codeBlock == null && content == null) TextAlign.Center else TextAlign.Start,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (codeBlock != null) {
                        Surface(
                            color = colors.card,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SelectionContainer {
                                Text(
                                    text = codeBlock,
                                    color = colors.textPrimary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                    if (content != null) {
                        content()
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            if (secondaryLabel != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    InfoBoxPillButton(
                        label = secondaryLabel,
                        onClick = onSecondary,
                        emphasized = false,
                        monochrome = monochromeActions,
                        enabled = secondaryEnabled,
                        modifier = Modifier.weight(1f)
                    )
                    InfoBoxPillButton(
                        label = primaryLabel,
                        onClick = onPrimary,
                        emphasized = primaryEmphasized,
                        monochrome = monochromeActions,
                        enabled = primaryEnabled,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                InfoBoxPillButton(
                    label = primaryLabel,
                    onClick = onPrimary,
                    emphasized = primaryEmphasized,
                    monochrome = monochromeActions,
                    enabled = primaryEnabled,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (neutralLabel != null) {
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextAction(neutralLabel, onNeutral, fontSize = 14)
                }
            }
        }
    }
}

/**
 * CleanPipe's signature rounded, weighted infobox modal with a vector doodle, bold headline,
 * optional rich message, optional custom body content, and pill action buttons.
 */
@Composable
fun InfoBoxDialog(
    title: String,
    message: AnnotatedString?,
    onDismiss: () -> Unit,
    primaryLabel: String,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    doodle: InfoboxDoodle? = InfoboxDoodle.INFO,
    primaryEnabled: Boolean = true,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = onDismiss,
    secondaryEnabled: Boolean = true,
    neutralLabel: String? = null,
    onNeutral: () -> Unit = {},
    dismissible: Boolean = true,
    codeBlock: String? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = dismissible,
            dismissOnBackPress = dismissible
        )
    ) {
        InfoBoxCard(
            title = title,
            message = message,
            primaryLabel = primaryLabel,
            onPrimary = onPrimary,
            modifier = modifier.padding(horizontal = 24.dp, vertical = 20.dp),
            doodle = doodle,
            primaryEnabled = primaryEnabled,
            secondaryLabel = secondaryLabel,
            onSecondary = onSecondary,
            secondaryEnabled = secondaryEnabled,
            neutralLabel = neutralLabel,
            onNeutral = onNeutral,
            codeBlock = codeBlock,
            content = content
        )
    }
}

/** String-message convenience overload of [InfoBoxDialog]. */
@Composable
fun InfoBoxDialog(
    title: String,
    message: String?,
    onDismiss: () -> Unit,
    primaryLabel: String,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    doodle: InfoboxDoodle? = InfoboxDoodle.INFO,
    primaryEnabled: Boolean = true,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = onDismiss,
    secondaryEnabled: Boolean = true,
    neutralLabel: String? = null,
    onNeutral: () -> Unit = {},
    dismissible: Boolean = true,
    codeBlock: String? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null
) = InfoBoxDialog(
    title = title,
    message = message?.let(::AnnotatedString),
    onDismiss = onDismiss,
    primaryLabel = primaryLabel,
    onPrimary = onPrimary,
    modifier = modifier,
    doodle = doodle,
    primaryEnabled = primaryEnabled,
    secondaryLabel = secondaryLabel,
    onSecondary = onSecondary,
    secondaryEnabled = secondaryEnabled,
    neutralLabel = neutralLabel,
    onNeutral = onNeutral,
    dismissible = dismissible,
    codeBlock = codeBlock,
    content = content
)

/** Asks before something that can't be undone. */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    doodle: InfoboxDoodle = InfoboxDoodle.CAUTION
) {
    InfoBoxDialog(
        title = title,
        message = message,
        onDismiss = onDismiss,
        doodle = doodle,
        primaryLabel = confirmLabel,
        onPrimary = {
            onDismiss()
            onConfirm()
        },
        secondaryLabel = stringResource(Res.string.ui_cancel),
        onSecondary = onDismiss
    )
}

/** Asks for a short piece of text, such as a playlist's name or preference value. */
@Composable
fun TextPromptCard(
    title: String,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    initial: String = "",
    placeholder: String? = null,
    message: String? = null,
    doodle: InfoboxDoodle? = InfoboxDoodle.INFO,
    allowEmpty: Boolean = false
) {
    val colors = LocalUiColors.current
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length)))
    }
    val focus = remember { FocusRequester() }
    val canConfirm = allowEmpty || value.text.isNotBlank()
    fun confirm() {
        if (!canConfirm) return
        onConfirm(value.text.trim())
    }
    InfoBoxCard(
        title = title,
        message = message?.let(::AnnotatedString),
        primaryLabel = confirmLabel,
        onPrimary = ::confirm,
        modifier = modifier,
        doodle = doodle,
        primaryEnabled = canConfirm,
        secondaryLabel = cancelLabel,
        onSecondary = onCancel
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            placeholder = placeholder?.let { { Text(it, color = colors.textSecondary) } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { confirm() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = colors.divider,
                cursorColor = colors.accent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
        )
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

/** Asks for a short piece of text, such as a playlist's name. */
@Composable
fun TextPromptDialog(
    title: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    initial: String = "",
    placeholder: String? = null,
    doodle: InfoboxDoodle? = InfoboxDoodle.PLAYLIST
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        TextPromptCard(
            title = title,
            confirmLabel = confirmLabel,
            cancelLabel = stringResource(Res.string.ui_cancel),
            onConfirm = { text ->
                onDismiss()
                onConfirm(text)
            },
            onCancel = onDismiss,
            initial = initial,
            placeholder = placeholder,
            doodle = doodle,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)
        )
    }
}

/**
 * Curved, weighted single-choice popup card with a doodle header and pill option rows.
 */
@Composable
fun SingleChoiceBoxCard(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    cancelLabel: String,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    doodle: InfoboxDoodle? = null,
    optionColors: List<Color?>? = null
) {
    val colors = LocalUiColors.current
    val groupBg = if (colors.isDark) Color(0xFF141417) else Color(0xFFF3F4F7)
    val groupBorder = if (colors.isDark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.06f)
    val selectedRowBg = if (colors.isDark) Color(0xFF28282E) else Color(0xFFFFFFFF)
    InfoBoxCard(
        title = title,
        message = message?.let(::AnnotatedString),
        primaryLabel = cancelLabel,
        onPrimary = onCancel,
        modifier = modifier,
        doodle = doodle,
        primaryEmphasized = false,
        monochromeActions = true
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(groupBg)
                .border(1.dp, groupBorder, RoundedCornerShape(18.dp))
                .padding(6.dp)
        ) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val swatch = optionColors?.getOrNull(index)
                val activeAccent = swatch ?: colors.accent
                val shape = RoundedCornerShape(13.dp)
                val rowBg = if (selected) selectedRowBg else Color.Transparent
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(rowBg)
                        .then(
                            if (selected) {
                                Modifier
                                    .background(activeAccent.copy(alpha = if (colors.isDark) 0.14f else 0.08f))
                                    .border(1.5.dp, activeAccent.copy(alpha = if (colors.isDark) 0.72f else 0.85f), shape)
                            } else {
                                Modifier
                            }
                        )
                        .clickable(role = Role.RadioButton) { onSelect(index) }
                        .padding(horizontal = 13.dp, vertical = 12.dp)
                ) {
                    if (swatch != null) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (selected) 2.dp else 1.5.dp,
                                    color = if (selected) {
                                        if (colors.isDark) Color.White.copy(alpha = 0.90f) else Color.Black.copy(alpha = 0.25f)
                                    } else {
                                        if (colors.isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.14f)
                                    },
                                    shape = CircleShape
                                )
                        ) {
                            if (selected) {
                                val checkTint = if (swatch == Color(0xFFF5F5F7)) Color(0xFF141417) else Color.White
                                Icon(
                                    imageVector = UiIcons.Check,
                                    contentDescription = null,
                                    tint = checkTint,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) colors.accent else colors.textTertiary.copy(alpha = if (colors.isDark) 0.16f else 0.12f)
                                )
                                .border(
                                    width = if (selected) 0.dp else 1.5.dp,
                                    color = if (selected) Color.Transparent else colors.textTertiary.copy(alpha = 0.45f),
                                    shape = CircleShape
                                )
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = UiIcons.Check,
                                    contentDescription = null,
                                    tint = colors.onAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = label,
                        color = if (selected) colors.textPrimary else colors.textPrimary.copy(alpha = 0.84f),
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = if (selected) (-0.15).sp else 0.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/** Modal [SingleChoiceBoxCard] for Compose screens and desktop dialogs. */
@Composable
fun SingleChoiceBoxDialog(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    doodle: InfoboxDoodle? = null,
    cancelLabel: String? = null,
    optionColors: List<Color?>? = null
) {
    val resolvedCancel = cancelLabel ?: stringResource(Res.string.ui_cancel)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        SingleChoiceBoxCard(
            title = title,
            options = options,
            selectedIndex = selectedIndex,
            onSelect = { idx ->
                onDismiss()
                onSelect(idx)
            },
            cancelLabel = resolvedCancel,
            onCancel = onDismiss,
            modifier = modifier.padding(horizontal = 24.dp, vertical = 20.dp),
            message = message,
            doodle = doodle,
            optionColors = optionColors
        )
    }
}

/**
 * Curved, weighted multi-choice popup card with a doodle header and rounded checkbox rows.
 */
@Composable
fun MultiChoiceBoxCard(
    title: String,
    options: List<String>,
    initialSelectedIndices: Set<Int>,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: (Set<Int>) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    doodle: InfoboxDoodle? = null
) {
    val colors = LocalUiColors.current
    val groupBg = if (colors.isDark) Color(0xFF141417) else Color(0xFFF3F4F7)
    val groupBorder = if (colors.isDark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.06f)
    val selectedRowBg = if (colors.isDark) Color(0xFF28282E) else Color(0xFFFFFFFF)
    val checkedState = remember(options.size, initialSelectedIndices) {
        List(options.size) { idx -> idx in initialSelectedIndices }.toMutableStateList()
    }
    InfoBoxCard(
        title = title,
        message = message?.let(::AnnotatedString),
        primaryLabel = confirmLabel,
        onPrimary = {
            val result = buildSet {
                checkedState.forEachIndexed { idx, isChecked -> if (isChecked) add(idx) }
            }
            onConfirm(result)
        },
        modifier = modifier,
        doodle = doodle,
        secondaryLabel = cancelLabel,
        onSecondary = onCancel,
        monochromeActions = false
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(groupBg)
                .border(1.dp, groupBorder, RoundedCornerShape(18.dp))
                .padding(6.dp)
        ) {
            options.forEachIndexed { index, label ->
                val checked = checkedState[index]
                val shape = RoundedCornerShape(13.dp)
                val rowBg = if (checked) selectedRowBg else Color.Transparent
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(rowBg)
                        .then(
                            if (checked) {
                                Modifier
                                    .background(colors.accent.copy(alpha = if (colors.isDark) 0.14f else 0.08f))
                                    .border(1.5.dp, colors.accent.copy(alpha = if (colors.isDark) 0.72f else 0.85f), shape)
                            } else {
                                Modifier
                            }
                        )
                        .clickable(role = Role.Checkbox) { checkedState[index] = !checked }
                        .padding(horizontal = 13.dp, vertical = 12.dp)
                ) {
                    val boxShape = RoundedCornerShape(7.dp)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(22.dp)
                            .clip(boxShape)
                            .background(
                                if (checked) colors.accent else colors.textTertiary.copy(alpha = if (colors.isDark) 0.16f else 0.12f)
                            )
                            .border(
                                width = if (checked) 0.dp else 1.5.dp,
                                color = if (checked) Color.Transparent else colors.textTertiary.copy(alpha = 0.45f),
                                shape = boxShape
                            )
                    ) {
                        if (checked) {
                            Icon(
                                imageVector = UiIcons.Check,
                                contentDescription = null,
                                tint = colors.onAccent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        text = label,
                        color = if (checked) colors.textPrimary else colors.textPrimary.copy(alpha = 0.84f),
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = if (checked) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = if (checked) (-0.15).sp else 0.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/** Modal [MultiChoiceBoxCard] for Compose screens and desktop dialogs. */
@Composable
fun MultiChoiceBoxDialog(
    title: String,
    options: List<String>,
    initialSelectedIndices: Set<Int>,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: (Set<Int>) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    doodle: InfoboxDoodle? = null
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        MultiChoiceBoxCard(
            title = title,
            options = options,
            initialSelectedIndices = initialSelectedIndices,
            confirmLabel = confirmLabel,
            cancelLabel = cancelLabel,
            onConfirm = { chosen ->
                onDismiss()
                onConfirm(chosen)
            },
            onCancel = onDismiss,
            modifier = modifier.padding(horizontal = 24.dp, vertical = 20.dp),
            message = message,
            doodle = doodle
        )
    }
}

/**
 * Curved, weighted popup dropdown menu with an optional mini doodle header matching CleanPipe's
 * infobox aesthetic.
 */
@Composable
fun CleanDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 4.dp),
    title: String? = null,
    doodle: InfoboxDoodle? = null,
    containerColor: Color = if (LocalUiColors.current.isDark) Color(0xFF1E1E22) else LocalUiColors.current.sheet,
    borderColor: Color = if (LocalUiColors.current.isDark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.08f),
    titleColor: Color = LocalUiColors.current.textPrimary,
    content: @Composable ColumnScope.() -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        offset = offset,
        shape = RoundedCornerShape(18.dp),
        containerColor = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 18.dp,
        modifier = modifier.widthIn(min = 216.dp)
    ) {
        if (title != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                if (doodle != null) {
                    InfoboxDoodleArt(kind = doodle, modifier = Modifier.size(28.dp))
                }
                Text(
                    text = title,
                    color = titleColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            HorizontalDivider(color = borderColor, modifier = Modifier.padding(bottom = 4.dp))
        }
        content()
    }
}
