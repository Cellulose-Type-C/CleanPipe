package org.schabi.newpipe.youtubeaccount

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.quickJs
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import org.schabi.newpipe.extractor.services.youtube.YoutubeJavaScriptRuntime

/**
 * Runs the JavaScript which the YouTube extractor needs, with QuickJS.
 *
 * Each program runs in a new environment, on its own thread. The solver which parses the player of
 * YouTube recurses deeply, so the thread has a big stack, and the memory is limited so that a
 * program which goes wrong can not take the device down with it. It is stopped if the thread
 * which waits for it is interrupted, and after a time limit.
 *
 * @param memoryLimitBytes the most memory which a program can use, which is a few hundred
 * megabytes for the parser of the player
 * @param stackBytes the size of the stack of the thread, and of the stack which QuickJS lets the
 * program use
 * @param timeoutMillis how long a program can run, which is a lot longer than it takes on
 * a slow device
 */
class QuickJsRuntime(
    private val memoryLimitBytes: Long = DEFAULT_MEMORY_LIMIT_BYTES,
    private val stackBytes: Long = DEFAULT_STACK_BYTES,
    private val timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS
) : YoutubeJavaScriptRuntime {

    override fun evaluate(program: String): String {
        val outcome = AtomicReference<Result<String>>()
        val running = AtomicReference<QuickJs>()

        // The stack of the thread must be at least what QuickJS is allowed to use, as it is that
        // of the native code which it runs on
        val worker = Thread(null, { outcome.set(runCatching { run(program, running) }) }, THREAD_NAME, stackBytes + EXTRA_STACK_BYTES)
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
            // The caller catches exceptions, and a native library which is missing or a lack of
            // memory are errors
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

    companion object {
        const val DEFAULT_MEMORY_LIMIT_BYTES = 640L * 1024 * 1024
        const val DEFAULT_STACK_BYTES = 32L * 1024 * 1024
        const val DEFAULT_TIMEOUT_MILLIS = 8L * 60 * 1000
        private const val EXTRA_STACK_BYTES = 4L * 1024 * 1024
        private const val THREAD_NAME = "YouTubeJavaScript"
    }
}
