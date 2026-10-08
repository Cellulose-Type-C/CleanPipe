package org.schabi.newpipe.util

import io.reactivex.rxjava3.core.Single
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.rx3.await
import kotlinx.coroutines.withContext

/**
 * Waits for a single which does its work on the thread it is subscribed on, as the ones of
 * [ExtractorHelper] do: they load over the network, which the main thread is not allowed to.
 */
suspend fun <T : Any> Single<T>.awaitOnIo(): T = withContext(Dispatchers.IO) { await() }
