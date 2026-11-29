package org.cleanpipe.subscriptions

expect object Subscriptions {
    internal val host: SubscriptionsHost
    fun install(host: SubscriptionsHost)
}
