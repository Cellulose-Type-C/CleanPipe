package org.cleanpipe.subscriptions

actual object Subscriptions {
    @Volatile
    private var installedHost: SubscriptionsHost? = null

    internal actual val host: SubscriptionsHost
        get() = checkNotNull(installedHost) { "Subscriptions.install() must be called before use" }

    actual fun install(host: SubscriptionsHost) {
        installedHost = host
    }
}
