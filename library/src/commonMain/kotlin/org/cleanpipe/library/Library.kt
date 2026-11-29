package org.cleanpipe.library

expect object Library {
    internal val host: LibraryHost
    fun install(host: LibraryHost)
}
