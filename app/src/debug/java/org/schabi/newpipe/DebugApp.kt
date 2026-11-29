package org.schabi.newpipe

import androidx.preference.PreferenceManager
import leakcanary.LeakCanary
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.downloader.Downloader

class DebugApp : App() {
    override fun onCreate() {
        super.onCreate()
        // Stetho was dropped from the debug build: its inspector plumbing ran on the main
        // thread at every launch and inflated the frame times this build type is used to
        // judge. LeakCanary stays for leak reports.

        LeakCanary.config = LeakCanary.config.copy(
            dumpHeap = PreferenceManager
                .getDefaultSharedPreferences(this).getBoolean(
                    getString(
                        R.string.allow_heap_dumping_key
                    ),
                    false
                )
        )
    }

    override fun getDownloader(): Downloader {
        val downloader = DownloaderImpl.init(
            OkHttpClient.Builder()
                .cache(DownloaderImpl.createCache(cacheDir))
        )
        setCookiesToDownloader(downloader)
        return downloader
    }

    override fun isDisposedRxExceptionsReported(): Boolean {
        return PreferenceManager.getDefaultSharedPreferences(this)
            .getBoolean(getString(R.string.allow_disposed_exceptions_key), false)
    }
}
