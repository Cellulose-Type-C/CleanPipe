package org.cleanpipe.videopage.playback

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.cleanpipe.ui.platform.PlatformLog
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormat
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormatCallbackAdapter
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.RenderCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.format.RV32BufferFormat

internal class VlcVideoPlaybackSession(
    private val seekStepProvider: () -> Long,
    private val onStateChanged: () -> Unit,
    private val onEnded: () -> Unit,
    private val onError: (String) -> Unit
) : VideoPlaybackSession {

    private val controlExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "VlcControl").apply { isDaemon = true }
    }
    private val eventExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "VlcEvents").apply { isDaemon = true }
    }
    private val mediaGeneration = AtomicLong(0L)
    @Volatile
    private var activeMediaGen = 0L
    @Volatile
    private var startPosForEof = 0L
    private val reportedErrorGen = AtomicLong(0L)

    private var factory: MediaPlayerFactory? = null
    private var mediaPlayer: EmbeddedMediaPlayer? = null
    @Volatile
    private var disposed = false

    @Volatile
    var renderVideoFrames: Boolean = true

    private val _videoFrame = MutableStateFlow<ImageBitmap?>(null)
    val videoFrame: StateFlow<ImageBitmap?> = _videoFrame.asStateFlow()

    private val _hasRenderedFirstFrame = MutableStateFlow(false)
    val hasRenderedFirstFrame: StateFlow<Boolean> = _hasRenderedFirstFrame.asStateFlow()

    private val _tick = MutableStateFlow(0L)
    val stateVersion: StateFlow<Long> = _tick.asStateFlow()

    @Volatile
    private var _isPlaying = false
    override val isPlaying: Boolean get() = _isPlaying

    @Volatile
    private var _playWhenReady = false
    override val playWhenReady: Boolean get() = _playWhenReady

    @Volatile
    private var _playbackState = PlaybackConsts.STATE_IDLE
    override val playbackState: Int get() = _playbackState

    @Volatile
    private var _currentPosition = 0L
    @Volatile
    private var lastTimeSyncNanos = 0L

    // Read only our local snapshots (never libvlc_media_player_get_time) so UI and
    // LibVLC event callbacks never block or deadlock on LibVLC's internal mutex.
    override val currentPosition: Long
        get() = snapshotPosition()

    @Volatile
    private var _duration = PlaybackConsts.TIME_UNSET
    override val duration: Long
        get() = _duration

    @Volatile
    private var _bufferedPosition = 0L
    override val bufferedPosition: Long get() = _bufferedPosition

    @Volatile
    private var _speed = 1f
    override val playbackSpeed: Float get() = _speed

    @Volatile
    private var _isLive = false
    override val isCurrentMediaItemLive: Boolean get() = _isLive

    @Volatile
    private var startPausedOnOpen = false
    @Volatile
    private var isBridgedStream = false
    @Volatile
    private var bridgeBaseMrl: String? = null
    @Volatile
    private var seekOffsetMs = 0L

    private fun snapshotPosition(): Long {
        val base = _currentPosition
        if (!_isPlaying || _playbackState != PlaybackConsts.STATE_READY || lastTimeSyncNanos == 0L) {
            return base
        }
        val elapsedMs = ((System.nanoTime() - lastTimeSyncNanos).coerceAtLeast(0L) / 1_000_000L * _speed).toLong()
        val est = (base + elapsedMs).coerceAtLeast(0L)
        val dur = _duration
        return if (dur > 0L) est.coerceAtMost(dur) else est
    }

    private fun freezePosition() {
        _currentPosition = snapshotPosition()
        lastTimeSyncNanos = System.nanoTime()
    }

    private inline fun runOnVlc(crossinline block: () -> Unit) {
        if (disposed || controlExecutor.isShutdown) return
        runCatching {
            controlExecutor.execute {
                if (!disposed) {
                    runCatching { block() }
                        .onFailure { PlatformLog.w(TAG, "VLC command failed", it) }
                }
            }
        }
    }

    private inline fun emitEvent(expectedGen: Long, crossinline block: () -> Unit) {
        if (disposed || eventExecutor.isShutdown || expectedGen == 0L) return
        runCatching {
            eventExecutor.execute {
                if (!disposed && activeMediaGen == expectedGen) {
                    runCatching { block() }
                        .onFailure { PlatformLog.w(TAG, "VLC event handler failed", it) }
                }
            }
        }
    }

    private fun reportPlaybackError(expectedGen: Long, message: String) {
        if (expectedGen == 0L) return
        if (reportedErrorGen.getAndSet(expectedGen) == expectedGen) return
        emitEvent(expectedGen) { onError(message) }
    }

    fun ensureInitialized(): Boolean {
        if (disposed) return false
        if (mediaPlayer != null) return true
        return runCatching {
            controlExecutor.submit<Boolean> { initOnControlThread() }.get()
        }.getOrDefault(false)
    }

    private fun initOnControlThread(): Boolean {
        if (disposed) return false
        if (mediaPlayer != null) return true
        return runCatching {
            // Frames go straight into RV32 CPU buffers, so disable VA-API/VDPAU GPU decoding
            // to avoid unnecessary GPU VCN/IOMMU transitions on Linux APUs.
            val f = MediaPlayerFactory(
                "--no-video-title-show",
                "--quiet",
                "--network-caching=800",
                "--avcodec-hw=none"
            )
            val player = f.mediaPlayers().newEmbeddedMediaPlayer()
            val surface = f.videoSurfaces().newVideoSurface(
                object : BufferFormatCallbackAdapter() {
                    override fun getBufferFormat(sourceWidth: Int, sourceHeight: Int): BufferFormat {
                        val w = sourceWidth.coerceAtLeast(1)
                        val h = sourceHeight.coerceAtLeast(1)
                        return RV32BufferFormat(w, h)
                    }
                },
                object : RenderCallback {
                    private var pixelBuf = ByteArray(0)

                    override fun lock(mp: MediaPlayer?) {}

                    override fun display(
                        mp: MediaPlayer?,
                        nativeBuffers: Array<out ByteBuffer>,
                        bufferFormat: BufferFormat,
                        displayWidth: Int,
                        displayHeight: Int
                    ) {
                        if (!renderVideoFrames || disposed || nativeBuffers.isEmpty()) return
                        val bufW = bufferFormat.width
                        val bufH = bufferFormat.height
                        if (bufW <= 0 || bufH <= 0) return
                        val pitch = bufferFormat.pitches.firstOrNull() ?: (bufW * 4)
                        val needed = pitch * bufH
                        if (pixelBuf.size != needed) pixelBuf = ByteArray(needed)
                        val src = nativeBuffers[0].duplicate()
                        if (src.remaining() < needed) return
                        src.get(pixelBuf, 0, needed)
                        val outW = displayWidth.coerceIn(1, bufW)
                        val outH = displayHeight.coerceIn(1, bufH)
                        val copy = pixelBuf.copyOf()
                        val info = ImageInfo(outW, outH, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
                        val bitmap = Image.makeRaster(info, copy, pitch).toComposeImageBitmap()
                        _videoFrame.value = bitmap
                        if (!_hasRenderedFirstFrame.value) {
                            _hasRenderedFirstFrame.value = true
                            bump()
                        }
                    }

                    override fun unlock(mp: MediaPlayer?) {}
                },
                true
            )
            player.videoSurface().set(surface)
            player.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
                override fun buffering(mp: MediaPlayer?, newCache: Float) {
                    val gen = activeMediaGen
                    if (gen == 0L) return
                    if (newCache < 100f) {
                        val wasPlaying = _isPlaying
                        if (_isPlaying || _playbackState != PlaybackConsts.STATE_BUFFERING) {
                            freezePosition()
                            _isPlaying = false
                            _playbackState = PlaybackConsts.STATE_BUFFERING
                            bump()
                            if (wasPlaying) emitEvent(gen) { onStateChanged() }
                        }
                    } else if (_playbackState == PlaybackConsts.STATE_BUFFERING) {
                        val playingNow = _playWhenReady && !startPausedOnOpen
                        lastTimeSyncNanos = System.nanoTime()
                        _isPlaying = playingNow
                        _playbackState = PlaybackConsts.STATE_READY
                        bump()
                        emitEvent(gen) { onStateChanged() }
                    }
                }

                override fun playing(mp: MediaPlayer?) {
                    val gen = activeMediaGen
                    if (gen == 0L) return
                    if (startPausedOnOpen) {
                        startPausedOnOpen = false
                        _playWhenReady = false
                        _isPlaying = false
                        _playbackState = PlaybackConsts.STATE_READY
                        lastTimeSyncNanos = System.nanoTime()
                        runOnVlc { mediaPlayer?.controls()?.setPause(true) }
                    } else {
                        lastTimeSyncNanos = System.nanoTime()
                        _isPlaying = true
                        _playWhenReady = true
                        _playbackState = PlaybackConsts.STATE_READY
                        if (_speed != 1f) {
                            runOnVlc { mediaPlayer?.controls()?.setRate(_speed) }
                        }
                    }
                    bump()
                    emitEvent(gen) { onStateChanged() }
                }

                override fun paused(mp: MediaPlayer?) {
                    val gen = activeMediaGen
                    if (gen == 0L) return
                    freezePosition()
                    _isPlaying = false
                    _playWhenReady = false
                    _playbackState = PlaybackConsts.STATE_READY
                    bump()
                    emitEvent(gen) { onStateChanged() }
                }

                override fun stopped(mp: MediaPlayer?) {
                    val gen = activeMediaGen
                    if (gen == 0L) return
                    freezePosition()
                    _isPlaying = false
                    if (_playbackState != PlaybackConsts.STATE_ENDED) {
                        _playbackState = PlaybackConsts.STATE_IDLE
                    }
                    bump()
                    emitEvent(gen) { onStateChanged() }
                }

                override fun finished(mp: MediaPlayer?) {
                    val gen = activeMediaGen
                    if (gen == 0L) return
                    val videoNotShown = renderVideoFrames && !_hasRenderedFirstFrame.value
                    val nearStart = _currentPosition <= startPosForEof + 1_500L
                    val prematureEof = (videoNotShown || nearStart) && (_duration <= 0L || _duration > 5_000L)
                    freezePosition()
                    _isPlaying = false
                    if (prematureEof) {
                        _playbackState = PlaybackConsts.STATE_IDLE
                        bump()
                        reportPlaybackError(gen, "Stream ended before playback started")
                        return
                    }
                    _playbackState = PlaybackConsts.STATE_ENDED
                    bump()
                    emitEvent(gen) {
                        onStateChanged()
                        onEnded()
                    }
                }

                override fun timeChanged(mp: MediaPlayer?, newTime: Long) {
                    if (activeMediaGen == 0L) return
                    if (newTime >= 0) {
                        _currentPosition = (seekOffsetMs + newTime).coerceAtLeast(0L)
                        lastTimeSyncNanos = System.nanoTime()
                    }
                    if (!_isPlaying && _playWhenReady && _playbackState == PlaybackConsts.STATE_BUFFERING) {
                        _isPlaying = true
                        _playbackState = PlaybackConsts.STATE_READY
                        bump()
                    }
                }

                override fun lengthChanged(mp: MediaPlayer?, newLength: Long) {
                    if (activeMediaGen == 0L) return
                    if (!isBridgedStream && newLength > 0) {
                        _duration = newLength
                        bump()
                    }
                }

                override fun error(mp: MediaPlayer?) {
                    val gen = activeMediaGen
                    if (gen == 0L) return
                    freezePosition()
                    _isPlaying = false
                    _playbackState = PlaybackConsts.STATE_IDLE
                    bump()
                    reportPlaybackError(gen, "VLC playback error")
                }
            })
            factory = f
            mediaPlayer = player
            true
        }.onFailure {
            PlatformLog.w(TAG, "Could not initialize VLC media player", it)
        }.getOrDefault(false)
    }

    fun openMedia(
        mrl: String,
        options: List<String>,
        startPositionMs: Long,
        playWhenReady: Boolean,
        knownDurationMs: Long,
        isLive: Boolean,
        bridgedSeekable: Boolean = false
    ): Boolean {
        if (disposed || controlExecutor.isShutdown) return false
        val gen = mediaGeneration.incrementAndGet()
        activeMediaGen = 0L
        val startTarget = startPositionMs.coerceAtLeast(0L)
        isBridgedStream = bridgedSeekable
        bridgeBaseMrl = if (bridgedSeekable) mrl else null
        seekOffsetMs = if (bridgedSeekable) startTarget else 0L
        startPosForEof = startTarget
        _hasRenderedFirstFrame.value = false
        _videoFrame.value = null
        _isLive = isLive
        _duration = if (!isLive && knownDurationMs > 0) knownDurationMs else PlaybackConsts.TIME_UNSET
        _currentPosition = startTarget
        lastTimeSyncNanos = System.nanoTime()
        _bufferedPosition = 0L
        _playWhenReady = playWhenReady
        _isPlaying = false
        _playbackState = PlaybackConsts.STATE_BUFFERING
        startPausedOnOpen = !playWhenReady

        val mediaOpts = options.toMutableList()
        if (!bridgedSeekable && startPositionMs > 0 && !isLive) {
            mediaOpts += ":start-time=${startPositionMs / 1000.0}"
        }
        val effectiveMrl = if (bridgedSeekable && startTarget > 0L) "$mrl?startMs=$startTarget" else mrl
        bump()
        return runCatching {
            controlExecutor.submit<Boolean> {
                if (disposed || mediaGeneration.get() != gen) return@submit false
                if (!initOnControlThread()) return@submit false
                val player = mediaPlayer ?: return@submit false
                activeMediaGen = gen
                val started = player.media().play(effectiveMrl, *mediaOpts.toTypedArray())
                if (_speed != 1f) player.controls().setRate(_speed)
                if (!started) {
                    activeMediaGen = 0L
                    _playbackState = PlaybackConsts.STATE_IDLE
                    bump()
                }
                started
            }.get()
        }.getOrDefault(false)
    }

    fun setSpeed(speed: Float) {
        freezePosition()
        _speed = speed
        runOnVlc { mediaPlayer?.controls()?.setRate(speed) }
        bump()
    }

    override fun play() {
        startPausedOnOpen = false
        val wasEnded = _playbackState == PlaybackConsts.STATE_ENDED
        if (wasEnded && isBridgedStream) {
            _playWhenReady = true
            seekTo(0L)
            onStateChanged()
            return
        }
        _playWhenReady = true
        _isPlaying = true
        lastTimeSyncNanos = System.nanoTime()
        runOnVlc {
            val mp = mediaPlayer ?: return@runOnVlc
            if (wasEnded) mp.controls().setTime(0)
            mp.controls().play()
        }
        bump()
        onStateChanged()
    }

    override fun pause() {
        startPausedOnOpen = false
        freezePosition()
        _playWhenReady = false
        _isPlaying = false
        runOnVlc { mediaPlayer?.controls()?.setPause(true) }
        bump()
        onStateChanged()
    }

    override fun stop() {
        mediaGeneration.incrementAndGet()
        activeMediaGen = 0L
        startPausedOnOpen = false
        isBridgedStream = false
        bridgeBaseMrl = null
        seekOffsetMs = 0L
        freezePosition()
        _playWhenReady = false
        _isPlaying = false
        _playbackState = PlaybackConsts.STATE_IDLE
        _hasRenderedFirstFrame.value = false
        _videoFrame.value = null
        runOnVlc { mediaPlayer?.controls()?.stop() }
        bump()
        onStateChanged()
    }

    override fun seekTo(positionMs: Long) {
        val dur = _duration
        val target = positionMs.coerceAtLeast(0L).let { if (dur > 0L) it.coerceAtMost(dur) else it }
        if (isBridgedStream) {
            val base = bridgeBaseMrl ?: return
            if (disposed || controlExecutor.isShutdown) return
            val gen = mediaGeneration.incrementAndGet()
            activeMediaGen = 0L
            seekOffsetMs = target
            startPosForEof = target
            _currentPosition = target
            lastTimeSyncNanos = System.nanoTime()
            _playbackState = PlaybackConsts.STATE_BUFFERING
            startPausedOnOpen = !_playWhenReady
            bump()
            val targetMrl = if (target > 0L) "$base?startMs=$target" else base
            runOnVlc {
                if (disposed || mediaGeneration.get() != gen) return@runOnVlc
                val player = mediaPlayer ?: return@runOnVlc
                activeMediaGen = gen
                val started = player.media().play(targetMrl)
                if (_speed != 1f) player.controls().setRate(_speed)
                if (!started) {
                    activeMediaGen = 0L
                    _playbackState = PlaybackConsts.STATE_IDLE
                    bump()
                }
            }
            return
        }
        _currentPosition = target
        lastTimeSyncNanos = System.nanoTime()
        runOnVlc { mediaPlayer?.controls()?.setTime(target) }
        bump()
    }

    override fun seekBack() {
        seekTo((currentPosition - seekStepProvider()).coerceAtLeast(0L))
    }

    override fun seekForward() {
        val target = currentPosition + seekStepProvider()
        val dur = duration
        seekTo(if (dur > 0) target.coerceAtMost(dur) else target)
    }

    override fun seekToDefaultPosition() {
        seekTo(0L)
    }

    fun release() {
        if (disposed) return
        disposed = true
        mediaGeneration.incrementAndGet()
        activeMediaGen = 0L
        _videoFrame.value = null
        _isPlaying = false
        _playbackState = PlaybackConsts.STATE_IDLE
        bump()
        runCatching {
            controlExecutor.submit {
                runCatching { mediaPlayer?.controls()?.stop() }
                runCatching { mediaPlayer?.release() }
                runCatching { factory?.release() }
                mediaPlayer = null
                factory = null
            }.get(1, TimeUnit.SECONDS)
        }
        runCatching { controlExecutor.shutdown() }
        runCatching { eventExecutor.shutdown() }
    }

    private fun bump() {
        _tick.value = _tick.value + 1L
    }

    private companion object {
        const val TAG = "VlcPlaybackSession"
    }
}
