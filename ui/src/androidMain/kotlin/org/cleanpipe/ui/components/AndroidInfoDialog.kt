package org.cleanpipe.ui.components

import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.text.Spanned
import android.text.style.URLSpan
import android.view.ViewGroup
import androidx.activity.ComponentDialog
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiScreenTheme
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.ui.theme.themeAccent

/** Reactive state for [showInfoBoxDialog] so non-Compose Android callers can update labels cleanly. */
class AndroidInfoDialogHandle internal constructor(
    val dialog: Dialog,
    initialPrimaryLabel: String,
    initialPrimaryEnabled: Boolean
) {
    var primaryLabel by mutableStateOf(initialPrimaryLabel)
    var primaryEnabled by mutableStateOf(initialPrimaryEnabled)

    fun dismiss() {
        if (dialog.isShowing) dialog.dismiss()
    }
}

/**
 * Displays a rounded, weighted, app-themed Compose infobox dialog from Android `Activity` or
 * `Fragment` code without falling back to unstyled system `AlertDialog` chrome.
 */
fun showInfoBoxDialog(
    context: Context,
    theme: UiTheme,
    title: String,
    message: CharSequence?,
    primaryLabel: String,
    onPrimary: () -> Unit,
    doodle: InfoboxDoodle? = InfoboxDoodle.INFO,
    primaryEnabled: Boolean = true,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
    neutralLabel: String? = null,
    onNeutral: () -> Unit = {},
    onCancel: () -> Unit = {},
    onDismiss: () -> Unit = {},
    dismissOnPrimary: Boolean = true,
    dismissOnSecondary: Boolean = true,
    dismissOnNeutral: Boolean = false,
    dismissible: Boolean = true,
    codeBlock: String? = null
): AndroidInfoDialogHandle {
    val dialog = ComponentDialog(context)
    dialog.setCancelable(dismissible)
    dialog.setCanceledOnTouchOutside(dismissible)
    dialog.setOnCancelListener { onCancel() }
    dialog.setOnDismissListener { onDismiss() }

    val handle = AndroidInfoDialogHandle(dialog, primaryLabel, primaryEnabled)
    val accent = themeAccent(context)
    val composeView = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setViewTreeLifecycleOwner(dialog)
        setViewTreeOnBackPressedDispatcherOwner(dialog)
        findSavedStateOwner(context)?.let { setViewTreeSavedStateRegistryOwner(it) }
        setContent {
            UiScreenTheme(theme, accent) {
                val colors = LocalUiColors.current
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                ) {
                    InfoBoxCard(
                        title = title,
                        message = message?.toRichAnnotatedString(colors.link),
                        primaryLabel = handle.primaryLabel,
                        onPrimary = {
                            if (dismissOnPrimary) dialog.dismiss()
                            onPrimary()
                        },
                        doodle = doodle,
                        primaryEnabled = handle.primaryEnabled,
                        secondaryLabel = secondaryLabel,
                        onSecondary = {
                            if (dismissOnSecondary) dialog.dismiss()
                            onSecondary()
                        },
                        neutralLabel = neutralLabel,
                        onNeutral = {
                            if (dismissOnNeutral) dialog.dismiss()
                            onNeutral()
                        },
                        codeBlock = codeBlock
                    )
                }
            }
        }
    }

    dialog.setContentView(composeView)
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }
    dialog.show()
    return handle
}

/**
 * Displays a curved, weighted, app-themed single-choice popup dialog with a doodle header.
 */
fun showSingleChoiceDialog(
    context: Context,
    theme: UiTheme,
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    cancelLabel: String = context.getString(android.R.string.cancel),
    doodle: InfoboxDoodle? = InfoboxDoodle.INFO,
    message: String? = null,
    showNow: Boolean = true
): Dialog = showComposeCardDialog(context, theme, showNow = showNow) { dialog ->
    SingleChoiceBoxCard(
        title = title,
        options = options,
        selectedIndex = selectedIndex,
        onSelect = { idx ->
            dialog.dismiss()
            onSelect(idx)
        },
        cancelLabel = cancelLabel,
        onCancel = { dialog.dismiss() },
        message = message,
        doodle = doodle
    )
}

/**
 * Displays a curved, weighted, app-themed multi-choice popup dialog with a doodle header.
 */
fun showMultiChoiceDialog(
    context: Context,
    theme: UiTheme,
    title: String,
    options: List<String>,
    selectedIndices: Set<Int>,
    onConfirm: (Set<Int>) -> Unit,
    confirmLabel: String = context.getString(android.R.string.ok),
    cancelLabel: String = context.getString(android.R.string.cancel),
    doodle: InfoboxDoodle? = InfoboxDoodle.INFO,
    message: String? = null
): Dialog = showComposeCardDialog(context, theme) { dialog ->
    MultiChoiceBoxCard(
        title = title,
        options = options,
        initialSelectedIndices = selectedIndices,
        confirmLabel = confirmLabel,
        cancelLabel = cancelLabel,
        onConfirm = { chosen ->
            dialog.dismiss()
            onConfirm(chosen)
        },
        onCancel = { dialog.dismiss() },
        message = message,
        doodle = doodle
    )
}

/**
 * Displays a curved, weighted, app-themed text-input popup dialog with a doodle header.
 */
fun showTextPromptDialog(
    context: Context,
    theme: UiTheme,
    title: String,
    initialText: String = "",
    placeholder: String? = null,
    message: String? = null,
    confirmLabel: String = context.getString(android.R.string.ok),
    cancelLabel: String = context.getString(android.R.string.cancel),
    doodle: InfoboxDoodle? = InfoboxDoodle.INFO,
    allowEmpty: Boolean = true,
    showNow: Boolean = true,
    onConfirm: (String) -> Unit
): Dialog = showComposeCardDialog(context, theme, showNow = showNow) { dialog ->
    TextPromptCard(
        title = title,
        confirmLabel = confirmLabel,
        cancelLabel = cancelLabel,
        onConfirm = { text ->
            dialog.dismiss()
            onConfirm(text)
        },
        onCancel = { dialog.dismiss() },
        initial = initialText,
        placeholder = placeholder,
        message = message,
        doodle = doodle,
        allowEmpty = allowEmpty
    )
}

private fun showComposeCardDialog(
    context: Context,
    theme: UiTheme,
    showNow: Boolean = true,
    card: @Composable (Dialog) -> Unit
): Dialog {
    val dialog = ComponentDialog(context)
    dialog.setCancelable(true)
    dialog.setCanceledOnTouchOutside(true)
    val accent = themeAccent(context)
    val composeView = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setViewTreeLifecycleOwner(dialog)
        setViewTreeOnBackPressedDispatcherOwner(dialog)
        findSavedStateOwner(context)?.let { setViewTreeSavedStateRegistryOwner(it) }
        setContent {
            UiScreenTheme(theme, accent) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                ) {
                    card(dialog)
                }
            }
        }
    }
    dialog.setContentView(composeView)
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }
    if (showNow) dialog.show()
    return dialog
}

private fun CharSequence.toRichAnnotatedString(linkColor: Color): AnnotatedString {
    if (this !is Spanned) return AnnotatedString(toString())
    val spans = getSpans(0, length, URLSpan::class.java)
    if (spans.isEmpty()) return AnnotatedString(toString())
    return buildAnnotatedString {
        append(this@toRichAnnotatedString.toString())
        val linkStyle = TextLinkStyles(
            style = SpanStyle(
                color = linkColor,
                textDecoration = TextDecoration.Underline
            )
        )
        for (span in spans) {
            val start = getSpanStart(span)
            val end = getSpanEnd(span)
            if (start >= 0 && end > start) {
                addLink(LinkAnnotation.Url(url = span.url, styles = linkStyle), start, end)
            }
        }
    }
}

private tailrec fun findSavedStateOwner(context: Context): SavedStateRegistryOwner? = when (context) {
    is SavedStateRegistryOwner -> context
    is ContextWrapper -> findSavedStateOwner(context.baseContext)
    else -> null
}
