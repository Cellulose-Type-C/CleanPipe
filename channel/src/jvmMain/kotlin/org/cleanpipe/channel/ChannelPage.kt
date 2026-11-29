package org.cleanpipe.channel

actual object ChannelPage {
    @Volatile
    private var installedHost: ChannelHost? = null

    internal actual val host: ChannelHost
        get() = checkNotNull(installedHost) { "ChannelPage.install() must be called before use" }

    actual fun install(host: ChannelHost) {
        installedHost = host
    }

    actual const val ARG_SERVICE_ID = "serviceId"
    actual const val ARG_URL = "url"
    actual const val ARG_NAME = "name"
}
