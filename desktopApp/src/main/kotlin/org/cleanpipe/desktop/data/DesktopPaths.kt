package org.cleanpipe.desktop.data

import java.io.File

internal object DesktopPaths {
    private const val APP_DIR = "CleanPipe"

    val homeDir: File by lazy { File(System.getProperty("user.home", ".")) }

    val configDir: File by lazy {
        val base = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }?.let(::File)
            ?: File(homeDir, ".config")
        File(base, APP_DIR).apply { mkdirs() }
    }

    val dataDir: File by lazy {
        val base = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }?.let(::File)
            ?: File(homeDir, ".local/share")
        File(base, APP_DIR).apply { mkdirs() }
    }

    val cacheDir: File by lazy {
        val base = System.getenv("XDG_CACHE_HOME")?.takeIf { it.isNotBlank() }?.let(::File)
            ?: File(homeDir, ".cache")
        File(base, APP_DIR).apply { mkdirs() }
    }

    val defaultDownloadDir: File by lazy {
        val xdg = System.getenv("XDG_DOWNLOAD_DIR")?.takeIf { it.isNotBlank() }?.let(::File)
            ?: File(homeDir, "Downloads")
        File(xdg, APP_DIR).apply { mkdirs() }
    }

    val databaseFile: File get() = File(dataDir, "cleanpipe.db")
    val settingsFile: File get() = File(configDir, "settings.json")
    val accountFile: File get() = File(configDir, "youtube_account.json")
    val homeplaysCacheFile: File get() = File(cacheDir, "homeplays_cache.json")
    val playersCacheDir: File get() = File(cacheDir, "youtube-players").apply { mkdirs() }
    val httpCacheDir: File get() = File(cacheDir, "okhttp").apply { mkdirs() }
    val imageCacheDir: File get() = File(cacheDir, "images").apply { mkdirs() }
}
