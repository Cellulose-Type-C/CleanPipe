package org.cleanpipe.app.local.feed.service

import androidx.annotation.StringRes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.cleanpipe.app.local.feed.service.FeedEventManager.Event.IdleEvent

object FeedEventManager {
    private val state = MutableStateFlow<Event>(IdleEvent)

    fun postEvent(event: Event) {
        state.value = event
    }

    fun events(): Flow<Event> = state.asStateFlow()

    fun reset() {
        state.value = IdleEvent
    }

    sealed class Event {
        data object IdleEvent : Event()
        data class ProgressEvent(val currentProgress: Int = -1, val maxProgress: Int = -1, @StringRes val progressMessage: Int = 0) : Event() {
            constructor(@StringRes progressMessage: Int) : this(-1, -1, progressMessage)
        }

        data class SuccessResultEvent(val itemsErrors: List<Throwable> = emptyList()) : Event()
        data class ErrorResultEvent(val error: Throwable) : Event()
    }
}
