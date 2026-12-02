package org.cleanpipe.app.error

import android.content.Context
import android.os.Process
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean
import org.cleanpipe.app.R

/**
 * Installs a lightweight [Thread.UncaughtExceptionHandler] that routes uncaught exceptions to
 * [ErrorActivity] before terminating the crashing process.
 */
object CrashHandler {
    private const val TAG = "CrashHandler"
    private val handlingCrash = AtomicBoolean(false)

    @JvmStatic
    fun install(context: Context) {
        val appContext = context.applicationContext
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (handlingCrash.compareAndSet(false, true)) {
                try {
                    ErrorUtil.openActivity(
                        appContext,
                        ErrorInfo(
                            arrayOf(Log.getStackTraceString(throwable)),
                            UserAction.UI_ERROR,
                            "Uncaught exception on ${thread.name}",
                            null,
                            R.string.app_ui_crash
                        )
                    )
                } catch (ignored: Throwable) {
                    Log.e(TAG, "Failed to launch ErrorActivity", ignored)
                }
            }
            if (previousHandler != null) {
                previousHandler.uncaughtException(thread, throwable)
            } else {
                Process.killProcess(Process.myPid())
            }
        }
    }
}
