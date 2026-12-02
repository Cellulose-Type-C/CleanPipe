package org.cleanpipe.app.settings

import android.app.Dialog
import android.content.Context
import androidx.core.util.Consumer
import androidx.preference.DialogPreference
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import java.util.function.IntConsumer
import org.cleanpipe.app.newui.uiTheme
import org.cleanpipe.ui.components.AndroidInfoDialogHandle
import org.cleanpipe.ui.components.InfoboxDoodle
import org.cleanpipe.ui.components.showInfoBoxDialog
import org.cleanpipe.ui.components.showMultiChoiceDialog
import org.cleanpipe.ui.components.showSingleChoiceDialog
import org.cleanpipe.ui.components.showTextPromptDialog

object SettingsDialogs {

    @JvmStatic
    fun showPreferenceDialog(
        fragment: PreferenceFragmentCompat,
        preference: Preference
    ): Boolean {
        if (preference !is DialogPreference) return false
        val context = fragment.context ?: return false
        val theme = uiTheme(context)
        val doodle = doodleForPreference(fragment, preference.key)
        val title = preference.dialogTitle?.toString()
            ?: preference.title?.toString().orEmpty()
        val message = preference.dialogMessage?.toString()

        return when (preference) {
            is ListPreference -> {
                val entries = preference.entries?.map { it.toString() } ?: return false
                val entryValues = preference.entryValues ?: return false
                if (entries.isEmpty() || entryValues.size != entries.size) return false
                val selectedIndex = preference.findIndexOfValue(preference.value)
                showSingleChoiceDialog(
                    context = context,
                    theme = theme,
                    title = title,
                    options = entries,
                    selectedIndex = selectedIndex,
                    onSelect = { index ->
                        val value = entryValues[index]?.toString()
                        if (preference.callChangeListener(value)) {
                            preference.value = value
                        }
                    },
                    cancelLabel = preference.negativeButtonText?.toString()
                        ?: context.getString(android.R.string.cancel),
                    doodle = doodle,
                    message = message
                )
                true
            }

            is MultiSelectListPreference -> {
                val entries = preference.entries?.map { it.toString() } ?: return false
                val entryValues = preference.entryValues ?: return false
                if (entries.isEmpty() || entryValues.size != entries.size) return false
                val currentValues = preference.values
                val selectedIndices = entryValues.indices.filterTo(mutableSetOf()) { idx ->
                    currentValues.contains(entryValues[idx]?.toString())
                }
                showMultiChoiceDialog(
                    context = context,
                    theme = theme,
                    title = title,
                    options = entries,
                    selectedIndices = selectedIndices,
                    onConfirm = { indices ->
                        val newValues = indices.sorted()
                            .mapNotNull { idx -> entryValues.getOrNull(idx)?.toString() }
                            .toSet()
                        if (preference.callChangeListener(newValues)) {
                            preference.values = newValues
                        }
                    },
                    confirmLabel = preference.positiveButtonText?.toString()
                        ?: context.getString(android.R.string.ok),
                    cancelLabel = preference.negativeButtonText?.toString()
                        ?: context.getString(android.R.string.cancel),
                    doodle = doodle,
                    message = message
                )
                true
            }

            is EditTextPreference -> {
                showTextPromptDialog(
                    context = context,
                    theme = theme,
                    title = title,
                    initialText = preference.text.orEmpty(),
                    placeholder = preference.summary?.toString(),
                    message = message,
                    confirmLabel = preference.positiveButtonText?.toString()
                        ?: context.getString(android.R.string.ok),
                    cancelLabel = preference.negativeButtonText?.toString()
                        ?: context.getString(android.R.string.cancel),
                    doodle = doodle,
                    allowEmpty = true
                ) { newText ->
                    if (preference.callChangeListener(newText)) {
                        preference.text = newText
                    }
                }
                true
            }

            else -> false
        }
    }

    @JvmStatic
    @JvmOverloads
    fun showConfirmBox(
        context: Context,
        title: String,
        message: CharSequence?,
        primaryLabel: String = context.getString(android.R.string.ok),
        secondaryLabel: String = context.getString(android.R.string.cancel),
        doodle: InfoboxDoodle = InfoboxDoodle.CAUTION,
        dismissible: Boolean = true,
        onPrimary: Runnable,
        onSecondary: Runnable = Runnable {},
        onCancel: Runnable = Runnable {},
        onDismiss: Runnable = Runnable {}
    ): AndroidInfoDialogHandle {
        return showInfoBoxDialog(
            context = context,
            theme = uiTheme(context),
            title = title,
            message = message,
            primaryLabel = primaryLabel,
            onPrimary = { onPrimary.run() },
            doodle = doodle,
            secondaryLabel = secondaryLabel,
            onSecondary = { onSecondary.run() },
            onCancel = { onCancel.run() },
            onDismiss = { onDismiss.run() },
            dismissible = dismissible
        )
    }

    @JvmStatic
    @JvmOverloads
    fun showMessageBox(
        context: Context,
        title: String,
        message: CharSequence?,
        primaryLabel: String = context.getString(android.R.string.ok),
        doodle: InfoboxDoodle = InfoboxDoodle.INFO,
        dismissible: Boolean = true,
        onDismiss: Runnable? = null
    ): AndroidInfoDialogHandle {
        return showInfoBoxDialog(
            context = context,
            theme = uiTheme(context),
            title = title,
            message = message,
            primaryLabel = primaryLabel,
            onPrimary = {},
            doodle = doodle,
            onDismiss = { onDismiss?.run() },
            dismissible = dismissible
        )
    }

    @JvmStatic
    @JvmOverloads
    fun showThreeButtonBox(
        context: Context,
        title: String,
        message: CharSequence?,
        primaryLabel: String,
        onPrimary: Runnable,
        secondaryLabel: String,
        onSecondary: Runnable,
        neutralLabel: String,
        onNeutral: Runnable = Runnable {},
        doodle: InfoboxDoodle = InfoboxDoodle.INFO,
        dismissOnNeutral: Boolean = true,
        dismissible: Boolean = true,
        onDismiss: Runnable? = null
    ): AndroidInfoDialogHandle {
        return showInfoBoxDialog(
            context = context,
            theme = uiTheme(context),
            title = title,
            message = message,
            primaryLabel = primaryLabel,
            onPrimary = { onPrimary.run() },
            doodle = doodle,
            secondaryLabel = secondaryLabel,
            onSecondary = { onSecondary.run() },
            neutralLabel = neutralLabel,
            onNeutral = { onNeutral.run() },
            onDismiss = { onDismiss?.run() },
            dismissOnNeutral = dismissOnNeutral,
            dismissible = dismissible
        )
    }

    @JvmStatic
    fun createSingleChoiceBox(
        context: Context,
        title: String,
        message: String?,
        options: List<String>,
        selectedIndex: Int,
        doodle: InfoboxDoodle,
        showNow: Boolean,
        onSelect: IntConsumer
    ): Dialog {
        return showSingleChoiceDialog(
            context = context,
            theme = uiTheme(context),
            title = title,
            options = options,
            selectedIndex = selectedIndex,
            onSelect = { idx -> onSelect.accept(idx) },
            doodle = doodle,
            message = message,
            showNow = showNow
        )
    }

    @JvmStatic
    fun createTextPromptBox(
        context: Context,
        title: String,
        initialText: String,
        placeholder: String?,
        message: String?,
        confirmLabel: String,
        cancelLabel: String,
        doodle: InfoboxDoodle,
        allowEmpty: Boolean,
        showNow: Boolean,
        onConfirm: Consumer<String>
    ): Dialog {
        return showTextPromptDialog(
            context = context,
            theme = uiTheme(context),
            title = title,
            initialText = initialText,
            placeholder = placeholder,
            message = message,
            confirmLabel = confirmLabel,
            cancelLabel = cancelLabel,
            doodle = doodle,
            allowEmpty = allowEmpty,
            showNow = showNow,
            onConfirm = { text -> onConfirm.accept(text) }
        )
    }

    fun doodleForPreference(
        fragment: PreferenceFragmentCompat?,
        key: String?
    ): InfoboxDoodle {
        // Keys are ASCII identifiers; locale-aware folding breaks them under Turkish locale.
        val k = key.orEmpty().lowercase(java.util.Locale.ROOT)
        when {
            "playlist" in k -> return InfoboxDoodle.PLAYLIST

            "notification" in k || "feed" in k -> return InfoboxDoodle.NOTIFICATIONS

            "download" in k || "saf" in k || "storage" in k || "filename" in k -> {
                return InfoboxDoodle.DOWNLOADS
            }

            "history" in k || "cache" in k || "resume" in k || "watch" in k -> {
                return InfoboxDoodle.HISTORY
            }

            "language" in k || "country" in k || "locale" in k -> return InfoboxDoodle.LANGUAGE

            "backup" in k || "import" in k || "export" in k || "reset" in k -> {
                return InfoboxDoodle.BACKUP
            }

            "theme" in k || "night" in k || "accent" in k || "caption" in k -> {
                return InfoboxDoodle.APPEARANCE
            }

            "player" in k || "video" in k || "audio" in k || "resolution" in k ||
                "seek" in k || "gesture" in k || "popup" in k || "playback" in k ||
                "quality" in k || "format" in k -> return InfoboxDoodle.PLAYBACK

            "debug" in k || "leak" in k -> return InfoboxDoodle.DIAGNOSTICS

            "account" in k || "youtube" in k || "signin" in k -> return InfoboxDoodle.SIGN_IN
        }

        val name = fragment?.javaClass?.simpleName.orEmpty()
        return when {
            "Appearance" in name -> InfoboxDoodle.APPEARANCE
            "VideoAudio" in name || "ExoPlayer" in name -> InfoboxDoodle.PLAYBACK
            "Download" in name -> InfoboxDoodle.DOWNLOADS
            "Notification" in name || "Update" in name -> InfoboxDoodle.NOTIFICATIONS
            "History" in name -> InfoboxDoodle.HISTORY
            "Content" in name -> InfoboxDoodle.LANGUAGE
            "BackupRestore" in name -> InfoboxDoodle.BACKUP
            "Debug" in name -> InfoboxDoodle.DIAGNOSTICS
            "Account" in name -> InfoboxDoodle.SIGN_IN
            else -> InfoboxDoodle.INFO
        }
    }
}
