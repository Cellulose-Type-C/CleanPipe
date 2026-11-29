package org.cleanpipe.upnext

expect object UpNext {
    internal val host: UpNextHost
    fun install(host: UpNextHost)
}
