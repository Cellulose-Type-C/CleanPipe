package org.schabi.newpipe.subscriptionspage

import android.content.Context
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import kotlinx.coroutines.rx3.await
import org.schabi.newpipe.R
import org.schabi.newpipe.database.subscription.NotificationMode
import org.schabi.newpipe.local.feed.notifications.NotificationWorker
import org.schabi.newpipe.local.subscription.SubscriptionManager

/**
 * Turns new-video notifications for a channel on or off. A bell means nothing while notifications
 * are off as a whole, so ringing one also turns them on.
 */
internal suspend fun SubscriptionManager.setChannelNotifications(context: Context, serviceId: Int, url: String, enabled: Boolean) {
    val mode = if (enabled) NotificationMode.ENABLED else NotificationMode.DISABLED
    updateNotificationMode(serviceId, url, mode).await()
    val notificationsKey = context.getString(R.string.enable_streams_notifications)
    val prefs = PreferenceManager.getDefaultSharedPreferences(context)
    if (enabled && !prefs.getBoolean(notificationsKey, false)) {
        prefs.edit { putBoolean(notificationsKey, true) }
        NotificationWorker.schedule(context)
    }
}
