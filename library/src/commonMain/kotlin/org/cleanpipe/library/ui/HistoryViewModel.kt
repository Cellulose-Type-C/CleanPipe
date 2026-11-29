package org.cleanpipe.library.ui

import org.cleanpipe.ui.platform.PlatformLog
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import java.time.ZoneId
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.cleanpipe.library.HistoryEntry
import org.cleanpipe.library.Library

/** The videos watched on one day. */
internal data class HistoryDay(val date: LocalDate, val entries: List<HistoryEntry>)

internal data class HistoryState(
    /** Null while loading. */
    val days: List<HistoryDay>?,
    /** Whether anything was watched at all (as opposed to nothing matching the search). */
    val isEmpty: Boolean,
    val enabled: Boolean
)

internal class HistoryViewModel : ViewModel() {
    private val host = Library.host

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private val entries = host.history.entries()
        .map<List<HistoryEntry>, List<HistoryEntry>?> { it }
        .onStart { emit(null) }
        .catch { error ->
            PlatformLog.w(TAG, "Could not load the history", error)
            emit(emptyList())
        }

    val state: StateFlow<HistoryState> = combine(entries, _query) { entries, query ->
        val matching = entries?.let { filter(it, query) }
        HistoryState(matching?.let(::byDay), entries?.isEmpty() == true, host.history.isEnabled)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HistoryState(null, false, true))

    fun startSearch() {
        _searching.value = true
    }

    /** Leaves the search, showing the whole history again. */
    fun stopSearch() {
        _searching.value = false
        _query.value = ""
    }

    fun setQuery(text: String) {
        _query.value = text
    }

    fun remove(entry: HistoryEntry) = act("remove a video from the history") { host.history.remove(entry) }

    fun clear() = act("clear the history") { host.history.clear() }

    private fun act(what: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlatformLog.w(TAG, "Could not $what", e)
            }
        }
    }

    private companion object {
        const val TAG = "HistoryViewModel"
        const val STOP_TIMEOUT_MS = 5_000L

        fun filter(entries: List<HistoryEntry>, query: String): List<HistoryEntry> {
            val words = query.trim().split(' ').filter { it.isNotEmpty() }
            if (words.isEmpty()) return entries
            return entries.filter { entry ->
                val video = entry.video
                words.all { word -> video.title.contains(word, ignoreCase = true) || video.channelName.contains(word, ignoreCase = true) }
            }
        }

        /** Keeps the newest-first order, cut into days in the device's time zone. */
        fun byDay(entries: List<HistoryEntry>): List<HistoryDay> {
            val zone = ZoneId.systemDefault()
            val days = ArrayList<HistoryDay>()
            var date: LocalDate? = null
            var current = ArrayList<HistoryEntry>()
            for (entry in entries) {
                val day = entry.watchedAt.atZone(zone).toLocalDate()
                if (day != date) {
                    date?.let { days += HistoryDay(it, current) }
                    date = day
                    current = ArrayList()
                }
                current += entry
            }
            date?.let { days += HistoryDay(it, current) }
            return days
        }
    }
}
