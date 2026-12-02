package org.cleanpipe.app.core.playback.queue

import java.io.Serializable
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

/**
 * PlayQueue is responsible for keeping track of a list of streams and the index of
 * the stream that should be currently playing.
 */
abstract class PlayQueue internal constructor(
    index: Int,
    startWith: List<PlayQueueItem>
) : Serializable {
    private val queueIndex = AtomicInteger(index)
    private val history = mutableListOf<PlayQueueItem>()

    private var backup: MutableList<PlayQueueItem>? = null
    private var _streams: MutableList<PlayQueueItem> = startWith.toMutableList()

    /**
     * The playlist or collection this queue was started from, when one is known. It is only a
     * display name for Play mode; queues without one fall back to the current item's title.
     */
    var name: String? = null

    val index: Int
        get() = queueIndex.get()

    val isEmpty: Boolean
        get() = _streams.isEmpty()

    val streams: List<PlayQueueItem>
        get() = Collections.unmodifiableList(_streams)

    init {
        if (_streams.size > index && index >= 0) {
            history.add(_streams[index])
        }
    }

    /**
     * Checks if the queue is complete.
     */
    abstract fun isComplete(): Boolean

    /**
     * Changes the current playing index to a new index.
     */
    @Synchronized
    fun setIndex(index: Int) {
        val oldIndex = this.index

        val newIndex = when {
            index < 0 -> 0
            index < _streams.size -> index
            _streams.isEmpty() -> 0
            isComplete() -> index % _streams.size
            else -> _streams.size - 1
        }

        queueIndex.set(newIndex)

        if (oldIndex != newIndex && _streams.size > newIndex) {
            history.add(_streams[newIndex])
        }
    }

    /**
     * @return the current item that should be played, or null if the queue is empty
     */
    fun getItem(): PlayQueueItem? = getItem(index)

    /**
     * @return the item at the given index, or null if the index is out of bounds
     */
    fun getItem(index: Int): PlayQueueItem? {
        if (index < 0 || index >= _streams.size) {
            return null
        }
        return _streams[index]
    }

    /**
     * Returns the index of the given item using referential equality.
     */
    fun indexOf(item: PlayQueueItem): Int = _streams.indexOf(item)

    /**
     * @return the current size of play queue.
     */
    fun size(): Int = _streams.size

    /**
     * Determines if the current play queue is shuffled.
     */
    fun isShuffled(): Boolean = backup != null

    /**
     * Changes the current playing index by an offset amount.
     */
    @Synchronized
    fun offsetIndex(offset: Int) {
        setIndex(index + offset)
    }

    /**
     * Appends the given [PlayQueueItem]s to the current play queue.
     */
    @Synchronized
    fun append(items: List<PlayQueueItem>) {
        if (items.isEmpty()) {
            return
        }
        val itemList = items.toMutableList()

        if (isShuffled()) {
            backup?.addAll(itemList)
            itemList.shuffle()
        }
        if (_streams.isNotEmpty() && _streams.last().isAutoQueued && !itemList[0].isAutoQueued) {
            _streams.removeAt(_streams.size - 1)
        }
        _streams.addAll(itemList)
    }

    /**
     * Add the given item after the current stream.
     */
    fun enqueueNext(item: PlayQueueItem, skipIfSame: Boolean) {
        val currentIndex = index
        if (skipIfSame && item.isSameItem(getItem(currentIndex + 1))) {
            return
        }
        append(listOf(item))
        move(size() - 1, currentIndex + 1)
    }

    /**
     * Removes the item at the given index from the play queue.
     */
    @Synchronized
    fun remove(index: Int) {
        if (index >= _streams.size || index < 0) {
            return
        }
        removeInternal(index)
    }

    /**
     * Report an exception for the item at the current index and skip to the next one.
     */
    @Synchronized
    fun error() {
        queueIndex.incrementAndGet()
        if (_streams.size > queueIndex.get()) {
            history.add(_streams[queueIndex.get()])
        }
    }

    @Synchronized
    private fun removeInternal(removeIndex: Int) {
        val currentIndex = queueIndex.get()
        val currentSize = size()

        if (currentIndex > removeIndex) {
            queueIndex.decrementAndGet()
        } else if (currentIndex >= currentSize && currentSize > 1) {
            queueIndex.set(currentIndex % (currentSize - 1))
        } else if (currentIndex == removeIndex && currentIndex == currentSize - 1) {
            queueIndex.set(0)
        }

        backup?.remove(getItem(removeIndex))

        history.remove(_streams.removeAt(removeIndex))
        if (_streams.size > queueIndex.get()) {
            history.add(_streams[queueIndex.get()])
        }
    }

    /**
     * Moves a queue item at the source index to the target index.
     */
    @Synchronized
    fun move(source: Int, target: Int) {
        if (source < 0 || target < 0) {
            return
        }
        if (source >= _streams.size || target >= _streams.size) {
            return
        }

        val current = index
        if (source == current) {
            queueIndex.set(target)
        } else if (source < current && target >= current) {
            queueIndex.decrementAndGet()
        } else if (source > current && target <= current) {
            queueIndex.incrementAndGet()
        }

        val playQueueItem = _streams.removeAt(source)
        playQueueItem.setAutoQueued(false)
        _streams.add(target, playQueueItem)
    }

    /**
     * Sets the recovery record of the item at the index.
     */
    @Synchronized
    fun setRecovery(index: Int, position: Long) {
        if (index < 0 || index >= _streams.size) {
            return
        }
        _streams[index].recoveryPosition = position
    }

    /**
     * Revoke the recovery record of the item at the index.
     */
    @Synchronized
    fun unsetRecovery(index: Int) {
        setRecovery(index, PlayQueueItem.RECOVERY_UNSET)
    }

    /**
     * Shuffles the current play queue.
     */
    @Synchronized
    fun shuffle() {
        // Create a backup if it doesn't already exist
        if (backup == null) {
            backup = _streams.toMutableList()
        }
        // Can't shuffle a list that's empty or only has one or two elements
        if (size() <= 2) {
            return
        }

        val currentItem = getItem() ?: return
        _streams.shuffle()

        // Move currentItem to the head of the queue
        _streams.remove(currentItem)
        _streams.add(0, currentItem)
        queueIndex.set(0)

        history.add(currentItem)
    }

    /**
     * Unshuffles the current play queue if a backup play queue exists.
     */
    @Synchronized
    fun unshuffle() {
        val savedBackup = backup ?: return
        val current = getItem()

        _streams = savedBackup
        backup = null

        val newIndex = if (current != null) _streams.indexOf(current) else -1
        if (newIndex != -1) {
            queueIndex.set(newIndex)
        } else {
            queueIndex.set(0)
        }
        if (_streams.size > queueIndex.get()) {
            history.add(_streams[queueIndex.get()])
        }
    }

    /**
     * Selects previous played item.
     */
    @Synchronized
    fun previous(): Boolean {
        if (history.size <= 1) {
            return false
        }

        history.removeAt(history.size - 1)
        val last = history.removeAt(history.size - 1)
        setIndex(indexOf(last))

        return true
    }

    fun equalStreams(other: PlayQueue?): Boolean {
        if (other == null) {
            return false
        }
        if (size() != other.size()) {
            return false
        }
        for (i in 0 until size()) {
            val stream = _streams[i]
            val otherStream = other._streams[i]
            if (!stream.isSameItem(otherStream)) {
                return false
            }
        }
        return true
    }

    fun equalStreamsAndIndex(other: PlayQueue?): Boolean {
        if (equalStreams(other)) {
            return other!!.index == index
        }
        return false
    }
}
