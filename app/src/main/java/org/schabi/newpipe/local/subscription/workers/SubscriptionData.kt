package org.schabi.newpipe.local.subscription.workers

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.schabi.newpipe.BuildConfig

@Serializable
class SubscriptionData(
    val subscriptions: List<SubscriptionItem>,
    /** The user's groups; files made before groups existed have none. */
    val groups: List<GroupItem> = emptyList()
) {
    @SerialName("app_version")
    private val appVersion = BuildConfig.VERSION_NAME

    @SerialName("app_version_int")
    private val appVersionInt = BuildConfig.VERSION_CODE
}

@Serializable
data class SubscriptionItem(
    @SerialName("service_id")
    val serviceId: Int,
    val url: String,
    val name: String
)

/** A group of channels, whose members are named by service and address so any device can restore it. */
@Serializable
data class GroupItem(
    val name: String,
    val channels: List<GroupChannel>
)

@Serializable
data class GroupChannel(
    @SerialName("service_id")
    val serviceId: Int,
    val url: String
)
