package org.cleanpipe.channel

expect object ChannelPage {
    internal val host: ChannelHost
    fun install(host: ChannelHost)

    internal val ARG_SERVICE_ID: String
    internal val ARG_URL: String
    internal val ARG_NAME: String
}
