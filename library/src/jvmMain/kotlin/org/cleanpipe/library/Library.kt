package org.cleanpipe.library

actual object Library {
    @Volatile
    private var installedHost: LibraryHost? = null

    internal actual val host: LibraryHost
        get() = checkNotNull(installedHost) { "Library.install() must be called before use" }

    actual fun install(host: LibraryHost) {
        installedHost = host
    }
}
