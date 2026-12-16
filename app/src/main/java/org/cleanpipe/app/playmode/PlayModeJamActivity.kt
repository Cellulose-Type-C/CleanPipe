package org.cleanpipe.app.playmode

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import org.cleanpipe.app.core.playback.Media3Playback
import org.cleanpipe.app.util.NavigationHelper
import org.cleanpipe.app.util.ServiceHelper
import org.cleanpipe.app.util.ThemeHelper
import org.cleanpipe.app.util.external_communication.ShareUtils
import org.cleanpipe.ui.R as UiR
import org.cleanpipe.ui.playmode.PlayModeActions
import org.cleanpipe.ui.playmode.PlayModeJamView
import org.cleanpipe.ui.playmode.PlayModePlaylist
import org.cleanpipe.ui.playmode.PlayModeSuggestion
import org.cleanpipe.ui.playmode.PlayModeUiModel

/**
 * Standalone full-screen Live Jam page for Play Mode.
 *
 * Hosts room setup, active listening-together presence, host playback permissions, invite sharing,
 * and handles incoming `cleanpipe://jam` deep links directly without cluttering [PlayModeActivity].
 */
class PlayModeJamActivity : AppCompatActivity() {
    private lateinit var model: PlayModeUiModel
    private var lastToastSeq = 0L

    private val actions = object : PlayModeActions {
        override fun close() {
            if (isTaskRoot) {
                startActivity(Intent(this@PlayModeJamActivity, PlayModeActivity::class.java))
            }
            finish()
        }

        override fun closeAndStop() = finish()
        override fun openSettings() = NavigationHelper.openSettings(this@PlayModeJamActivity)
        override fun openDetails() = Unit
        override fun openChannel() = Unit
        override fun playSuggestion(suggestion: PlayModeSuggestion) = Unit
        override fun loadPlaylists(forSaving: Boolean) = Unit
        override fun openPlaylist(playlist: PlayModePlaylist) = Unit
        override fun saveToPlaylist(playlist: PlayModePlaylist) = Unit
        override fun createPlaylist(name: String) = Unit
        override fun loadLyrics() = Unit
        override fun playPause() = Media3Playback.togglePlayPause()
        override fun previous() = Media3Playback.skipPrevious()
        override fun next() = Media3Playback.skipNext()
        override fun seekTo(positionMs: Long) = Unit
        override fun toggleShuffle() = Media3Playback.toggleShuffle()
        override fun cycleRepeat() = Media3Playback.cycleRepeat()
        override fun share() = Unit
        override fun toggleLoved() = Unit
        override fun addCurrentToQueue() = Unit
        override fun selectQueueItem(index: Int) = Media3Playback.select(index)
        override fun removeQueueItem(index: Int) = Media3Playback.remove(index)
        override fun setPlaybackSpeed(speed: Float) = Media3Playback.setSpeed(speed)
        override fun openOutput() = Unit
        override fun playAsOverlay() = Unit

        override fun closeJamSheet() {
            finish()
        }

        override fun startJam(
            serverUrl: String,
            displayName: String,
            guestsCanControl: Boolean,
            password: String
        ) {
            PlayModeJamEngine.startJam(
                context = this@PlayModeJamActivity,
                serverUrlInput = serverUrl,
                displayNameInput = displayName,
                guestsCanControl = guestsCanControl,
                password = password
            )
        }

        override fun joinJam(
            serverUrl: String,
            roomCodeOrLink: String,
            displayName: String,
            password: String
        ) {
            PlayModeJamEngine.joinJam(
                context = this@PlayModeJamActivity,
                serverUrlInput = serverUrl,
                roomCodeOrLink = roomCodeOrLink,
                displayNameInput = displayName,
                password = password
            )
        }

        override fun cancelJamConnect() {
            PlayModeJamEngine.cancelConnect()
        }

        override fun retryJamReconnect() {
            PlayModeJamEngine.retryReconnectNow()
        }

        override fun testJamServer(serverUrl: String) {
            PlayModeJamEngine.testServerConnection(serverUrl)
        }

        override fun clearJamHealthCheck() {
            PlayModeJamEngine.clearHealthCheck()
        }

        override fun kickJamParticipant(participantId: String) {
            PlayModeJamEngine.kickParticipant(participantId)
        }

        override fun reorderQueueItem(fromIndex: Int, toIndex: Int) {
            if (PlayModeJamEngine.state.value.active) {
                PlayModeJamEngine.reorderQueueItem(fromIndex, toIndex)
            } else {
                Media3Playback.moveQueueItem(fromIndex, toIndex)
            }
        }

        override fun leaveJam() {
            PlayModeJamEngine.leaveJam()
        }

        override fun endJam() {
            PlayModeJamEngine.endJam()
        }

        override fun setJamGuestsCanControl(allowed: Boolean) {
            PlayModeJamEngine.setGuestsCanControl(allowed)
        }

        override fun shareJamInvite() {
            val code = model.jamRoomCode
            val link = model.jamInviteLink
            if (code.isBlank()) return
            val shareBody = if (link.isNotBlank()) {
                getString(UiR.string.ui_jam_share_message, code, link)
            } else {
                code
            }
            ShareUtils.shareText(
                this@PlayModeJamActivity,
                getString(UiR.string.ui_live_jam),
                shareBody,
                model.thumbnailUrl
            )
        }

        override fun copyJamCode() {
            val code = model.jamRoomCode
            if (code.isBlank()) return
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText(getString(UiR.string.ui_live_jam), code))
            Toast.makeText(
                this@PlayModeJamActivity,
                UiR.string.ui_jam_code_copied,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setDayNightMode(this)
        ThemeHelper.setTheme(this, ServiceHelper.getSelectedServiceId(this))
        super.onCreate(savedInstanceState)
        configureWindow()

        val vm = ViewModelProvider(this)[PlayModeViewModel::class.java]
        model = vm.model
        setContentView(PlayModeJamView.create(this, model, actions))
        vm.start()
        PlayModeJamEngine.clearError()
        lastToastSeq = PlayModeJamEngine.state.value.eventToast?.first ?: 0L
        observeJamToasts()
        handleJamInviteIntent(intent)
    }

    private fun observeJamToasts() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                PlayModeJamEngine.state.collect { jam ->
                    val toast = jam.eventToast ?: return@collect
                    if (toast.first > lastToastSeq) {
                        lastToastSeq = toast.first
                        Toast.makeText(this@PlayModeJamActivity, toast.second, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleJamInviteIntent(intent)
    }

    private fun handleJamInviteIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (!uri.scheme.equals("cleanpipe", ignoreCase = true) ||
            !uri.host.equals("jam", ignoreCase = true)
        ) {
            return
        }
        val parsed = PlayModeJamEngine.parseInviteInput(uri.toString()) ?: return
        model.jamPrefillCode = parsed.roomCode
        model.jamPrefillServer = parsed.serverUrl.orEmpty()
        PlayModeJamEngine.clearError()
    }

    private fun configureWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.navigationBarDividerColor = Color.TRANSPARENT
        window.setStatusBarContrastEnforced(false)
        window.setNavigationBarContrastEnforced(false)
        window.setBackgroundDrawable(ColorDrawable(0xFF121212.toInt()))
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.setAppearanceLightStatusBars(false)
        controller.setAppearanceLightNavigationBars(false)
    }

    companion object {
        fun createIntent(context: Context): Intent = Intent(context, PlayModeJamActivity::class.java)
    }
}
