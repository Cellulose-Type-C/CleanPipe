package org.cleanpipe.upnext

actual object UpNext {
    @Volatile
    private var installedHost: UpNextHost? = null

    internal actual val host: UpNextHost
        get() = checkNotNull(installedHost) { "UpNext.install() must be called before use" }

    actual fun install(host: UpNextHost) {
        installedHost = host
    }
}
