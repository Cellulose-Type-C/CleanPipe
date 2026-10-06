package org.cleanpipe.subscriptions.ui

import android.app.Application
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.cleanpipe.subscriptions.FollowResult
import org.cleanpipe.subscriptions.ImportSource
import org.cleanpipe.subscriptions.R
import org.cleanpipe.subscriptions.Subscriptions

internal class ImportViewModel(application: Application) : AndroidViewModel(application) {
    private val host = Subscriptions.host

    /** How many channels there are to export. */
    val channelCount: StateFlow<Int> = host.channels
        .map { it.size }
        .catch { emit(0) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0)

    private val _following = MutableStateFlow(false)

    /** Whether a channel is being looked up to be followed. */
    val following: StateFlow<Boolean> = _following.asStateFlow()

    val exportFileName: String get() = host.exportFileName()

    fun importFrom(source: ImportSource, fileUri: String) {
        host.importChannels(source, fileUri)
        toast(R.string.sb_import_started)
    }

    fun exportTo(fileUri: String) {
        host.exportChannels(fileUri)
        toast(R.string.sb_export_started)
    }

    /** Follows the channel at [address] and says how that went. */
    fun follow(address: String) {
        if (_following.value) return
        _following.value = true
        viewModelScope.launch {
            val message = try {
                when (val result = host.follow(address.trim())) {
                    is FollowResult.Added -> {
                        host.feed.refresh(onlyIfStale = true)
                        getApplication<Application>().getString(R.string.sb_follow_added, result.channelName)
                    }
                    is FollowResult.AlreadyFollowing -> getApplication<Application>().getString(R.string.sb_follow_already, result.channelName)
                    FollowResult.NotAChannel -> getApplication<Application>().getString(R.string.sb_follow_invalid)
                    FollowResult.Failed -> getApplication<Application>().getString(R.string.sb_follow_failed)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not follow a channel", e)
                getApplication<Application>().getString(R.string.sb_follow_failed)
            } finally {
                _following.value = false
            }
            Toast.makeText(getApplication<Application>(), message, Toast.LENGTH_LONG).show()
        }
    }

    private fun toast(message: Int) {
        Toast.makeText(getApplication<Application>(), message, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val TAG = "ImportViewModel"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
