package org.schabi.newpipe.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.Preference
import kotlin.concurrent.thread
import kotlinx.coroutines.launch
import org.schabi.newpipe.R
import org.schabi.newpipe.youtubeaccount.YoutubeAccountManager.State
import org.schabi.newpipe.youtubeaccount.YoutubeAccounts
import org.schabi.newpipe.youtubeaccount.YoutubeDiagnosticsLog
import org.schabi.newpipe.youtubeaccount.YoutubeLoginActivity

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
            AlertDialog.Builder(requireContext())
                .setMessage(R.string.youtube_account_sign_out_confirm)
                .setPositiveButton(R.string.youtube_account_sign_out) { _, _ -> signOut() }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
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
        val text = TextView(context).apply {
            val padding = (16 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding, padding, padding)
            typeface = Typeface.MONOSPACE
            textSize = 11f
            setTextIsSelectable(true)
            this.text = log.text().ifEmpty { getString(R.string.youtube_account_diagnostics_empty) }
        }
        AlertDialog.Builder(context)
            .setTitle(R.string.youtube_account_diagnostics_title)
            .setView(ScrollView(context).apply { addView(text) })
            .setPositiveButton(R.string.youtube_account_diagnostics_copy) { _, _ ->
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.youtube_account_diagnostics_title), log.text()))
                Toast.makeText(context, R.string.youtube_account_diagnostics_copied, Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton(R.string.youtube_account_diagnostics_clear) { _, _ -> log.clear() }
            .setNegativeButton(R.string.youtube_account_close, null)
            .show()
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
