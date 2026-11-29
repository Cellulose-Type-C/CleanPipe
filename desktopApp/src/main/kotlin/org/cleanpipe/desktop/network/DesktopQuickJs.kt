package org.cleanpipe.desktop.network

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.quickJs
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import org.schabi.newpipe.extractor.services.youtube.YoutubeJavaScriptRuntime
import org.schabi.newpipe.extractor.services.youtube.YoutubePreprocessedPlayerStore

internal class DesktopQuickJsRuntime(
    private val memoryLimitBytes: Long = 384L * 1024 * 1024,
    private val stackBytes: Long = 24L * 1024 * 1024,
    private val timeoutMillis: Long = 60_000L
) : YoutubeJavaScriptRuntime {
    override fun evaluate(program: String): String {
        val outcome = AtomicReference<Result<String>>()
        val running = AtomicReference<QuickJs>()
        val worker = Thread(
            null,
            { outcome.set(runCatching { run(program, running) }) },
            "YouTubeJavaScript",
            stackBytes + 4L * 1024 * 1024
        )
        worker.start()
        try {
            worker.join()
        } catch (e: InterruptedException) {
            running.get()?.interruptEvaluation()
            worker.interrupt()
            Thread.currentThread().interrupt()
            throw IllegalStateException("Interrupted while running JavaScript", e)
        }
        return outcome.get().getOrElse { failure ->
            throw if (failure is RuntimeException) failure else IllegalStateException("JavaScript failed: $failure", failure)
        }
    }

    private fun run(program: String, running: AtomicReference<QuickJs>): String = runBlocking {
        quickJs {
            running.set(this)
            memoryLimit = memoryLimitBytes
            maxStackSize = stackBytes
            evaluationTimeoutMillis = timeoutMillis
            evaluate<String>(program)
        }
    }
}

internal class DesktopFilePreprocessedPlayerStore(
    private val directory: File,
    private val keep: Int = 2
) : YoutubePreprocessedPlayerStore {
    override fun load(playerId: String): String? {
        val file = fileOf(playerId) ?: return null
        return runCatching { if (file.isFile) file.readText() else null }.getOrNull()
    }

    override fun save(playerId: String, preprocessedPlayer: String) {
        val file = fileOf(playerId) ?: return
        runCatching {
            directory.mkdirs()
            val temp = File.createTempFile(playerId, ".tmp", directory)
            try {
                temp.writeText(preprocessedPlayer)
                if (!temp.renameTo(file)) {
                    file.delete()
                    if (!temp.renameTo(file)) throw IOException("Could not move $temp")
                }
            } finally {
                temp.delete()
            }
            val files = directory.listFiles() ?: return@runCatching
            files.filter { it.name.endsWith(".js") && it != file }
                .sortedByDescending { it.lastModified() }
                .drop((keep - 1).coerceAtLeast(0))
                .forEach { it.delete() }
        }
    }

    private fun fileOf(playerId: String): File? =
        if (Regex("[A-Za-z0-9_-]{1,64}").matches(playerId)) File(directory, "$playerId.js") else null
}
