package org.cleanpipe.home

actual object Home {
    @Volatile
    private var installedHost: HomeHost? = null

    internal actual val host: HomeHost
        get() = checkNotNull(installedHost) { "Home.install() must be called before use" }

    actual fun install(host: HomeHost) {
        installedHost = host
    }
}
