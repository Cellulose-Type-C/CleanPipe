package org.cleanpipe.search

actual object Search {
    @Volatile
    private var installedHost: SearchHost? = null

    internal actual val host: SearchHost
        get() = checkNotNull(installedHost) { "Search.install() must be called before use" }

    actual fun install(host: SearchHost) {
        installedHost = host
    }
}
