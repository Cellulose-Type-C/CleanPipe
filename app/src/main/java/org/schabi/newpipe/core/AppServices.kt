package org.schabi.newpipe.core

import android.content.Context
import org.schabi.newpipe.core.concurrent.AppDispatchers
import org.schabi.newpipe.core.concurrent.AppScope
import org.schabi.newpipe.core.data.HistoryRepository
import org.schabi.newpipe.core.data.RoomHistoryRepository
import org.schabi.newpipe.core.data.RoomSubscriptionRepository
import org.schabi.newpipe.core.data.SubscriptionRepository
import org.schabi.newpipe.core.navigation.AppNavigator
import org.schabi.newpipe.core.navigation.FragmentAppNavigator
import org.schabi.newpipe.core.network.LegacyMetadataRepository
import org.schabi.newpipe.core.network.MetadataRepository
import org.schabi.newpipe.core.settings.AppPreferences

/** Small composition root for new code; legacy hosts are migrated behind these interfaces. */
class AppServices(context: Context) {
    val dispatchers = AppDispatchers()
    val scope = AppScope()
    val metadata: MetadataRepository = LegacyMetadataRepository()
    val navigator: AppNavigator = FragmentAppNavigator()
    val preferences = AppPreferences(context)
    val history: HistoryRepository by lazy { RoomHistoryRepository(context, preferences) }
    val subscriptions: SubscriptionRepository by lazy { RoomSubscriptionRepository(context) }
}
