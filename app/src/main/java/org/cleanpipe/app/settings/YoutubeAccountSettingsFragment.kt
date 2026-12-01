package org.cleanpipe.app.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.Preference
import kotlin.concurrent.thread
import kotlinx.coroutines.launch
import org.cleanpipe.app.R
import org.cleanpipe.app.newui.uiTheme
import org.cleanpipe.app.youtubeaccount.YoutubeAccountManager.State
import org.cleanpipe.app.youtubeaccount.YoutubeAccounts
import org.cleanpipe.app.youtubeaccount.YoutubeDiagnosticsLog
import org.cleanpipe.app.youtubeaccount.YoutubeLoginActivity
import org.cleanpipe.ui.components.InfoboxDoodle
import org.cleanpipe.ui.components.showInfoBoxDialog

/** Signing in to and out of the YouTube account, which is optional. */
class YoutubeAccountSettingsFragment : BasePreferenceFragment() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        addPreferencesFromResource(R.xml.youtube_account_settings)

        requirePreference<Preference>(R.string.youtube_account_sign_in_key).setOnPreferenceClickListener {
            startActivity(Intent(requireContext(), YoutubeLoginActivity::class.java))
            true
        }
        requirePreference<Preference>(R.string.youtube_account_diagnostics_key).setOnPreferenceClickListener {
            showDiagnostics()
            true
        }
        requirePreference<Preference>(R.string.youtube_account_sign_out_key).setOnPreferenceClickListener {
            val context = requireContext()
            showInfoBoxDialog(
                context = context,
                theme = uiTheme(context),
                title = getString(R.string.youtube_account_sign_out),
                message = getString(R.string.youtube_account_sign_out_confirm),
                primaryLabel = getString(R.string.youtube_account_sign_out),
                onPrimary = ::signOut,
                doodle = InfoboxDoodle.SIGN_IN,
                secondaryLabel = getString(android.R.string.cancel)
            )
            true
        }
    }

    override fun onViewCreated(rootView: android.view.View, savedInstanceState: Bundle?) {
        super.onViewCreated(rootView, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                YoutubeAccounts.manager.state.collect(::show)
            }
        }
    }

    /** What the extractor did, which can be copied to say why a video does not play. */
    private fun showDiagnostics() {
        val context = requireContext()
        val log = YoutubeDiagnosticsLog.instance
        val diagnosticsText = log.text().ifEmpty { getString(R.string.youtube_account_diagnostics_empty) }
        showInfoBoxDialog(
            context = context,
            theme = uiTheme(context),
            title = getString(R.string.youtube_account_diagnostics_title),
            message = null,
            primaryLabel = getString(R.string.youtube_account_diagnostics_copy),
            onPrimary = {
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.youtube_account_diagnostics_title), log.text()))
                Toast.makeText(context, R.string.youtube_account_diagnostics_copied, Toast.LENGTH_SHORT).show()
            },
            doodle = InfoboxDoodle.DIAGNOSTICS,
            secondaryLabel = getString(R.string.youtube_account_close),
            neutralLabel = getString(R.string.youtube_account_diagnostics_clear),
            onNeutral = { log.clear() },
            dismissOnNeutral = true,
            codeBlock = diagnosticsText
        )
    }

    private fun signOut() {
        val appContext = requireContext().applicationContext
        // Writes a file and clears the web view
        thread(name = "YouTubeSignOut") {
            YoutubeAccounts.manager.signOut()
            android.os.Handler(appContext.mainLooper).post {
                Toast.makeText(appContext, R.string.youtube_account_signed_out_toast, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun show(state: State) {
        val status = requirePreference<Preference>(R.string.youtube_account_status_key)
        val signIn = requirePreference<Preference>(R.string.youtube_account_sign_in_key)
        val signOut = requirePreference<Preference>(R.string.youtube_account_sign_out_key)

        when (state) {
            State.SignedOut -> {
                status.setTitle(R.string.youtube_account_status_signed_out)
                status.setSummary(R.string.youtube_account_status_signed_out_summary)
            }

            is State.SignedIn -> {
                status.title = state.name?.let { getString(R.string.youtube_account_status_signed_in, it) }
                    ?: getString(R.string.youtube_account_status_signed_in_no_name)
                status.summary = state.handle
            }

            is State.SessionExpired -> {
                status.setTitle(R.string.youtube_account_status_expired)
                status.setSummary(R.string.youtube_account_status_expired_summary)
            }
        }
        signIn.isVisible = state !is State.SignedIn
        signOut.isVisible = state !is State.SignedOut
    }
}
