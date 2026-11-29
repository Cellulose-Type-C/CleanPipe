package org.cleanpipe.search

expect object Search {
    internal val host: SearchHost
    fun install(host: SearchHost)
}
