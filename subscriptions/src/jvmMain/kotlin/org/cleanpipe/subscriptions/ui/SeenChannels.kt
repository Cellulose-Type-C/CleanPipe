package org.cleanpipe.subscriptions.ui

import java.io.File
import java.time.Instant
import java.util.Properties
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.cleanpipe.ui.platform.PlatformContext

internal actual class SeenChannels private constructor() {
    private val file: File = File(
        System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }
            ?: (System.getProperty("user.home") + "/.config"),
        "CleanPipe/seen_channels.properties"
    )
    private val props = Properties().apply {
        if (file.isFile) {
            runCatching { file.inputStream().use { load(it) } }
        }
    }
    private val _seen = MutableStateFlow(
        props.stringPropertyNames().mapNotNull { url ->
            props.getProperty(url)?.toLongOrNull()?.let { url to it }
        }.toMap()
    )

    actual val seen: StateFlow<Map<String, Long>> = _seen.asStateFlow()

    actual fun markSeen(channelUrl: String, at: Instant) {
        val millis = at.toEpochMilli()
        props.setProperty(channelUrl, millis.toString())
        runCatching {
            file.parentFile?.mkdirs()
            file.outputStream().use { props.store(it, null) }
        }
        _seen.value = _seen.value + (channelUrl to millis)
    }

    actual companion object {
        actual const val NEW_WINDOW_DAYS = 3L

        @Volatile
        private var instance: SeenChannels? = null

        actual fun of(context: PlatformContext): SeenChannels = instance ?: synchronized(this) {
            instance ?: SeenChannels().also { instance = it }
        }
    }
}
