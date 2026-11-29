package org.cleanpipe.home

expect object Home {
    internal val host: HomeHost
    fun install(host: HomeHost)
}
