package org.cleanpipe.app.core

import android.content.Context
import org.cleanpipe.app.core.concurrent.AppDispatchers
import org.cleanpipe.app.core.concurrent.AppScope
import org.cleanpipe.app.core.data.HistoryRepository
import org.cleanpipe.app.core.data.RoomHistoryRepository
import org.cleanpipe.app.core.data.RoomSubscriptionRepository
import org.cleanpipe.app.core.data.SubscriptionRepository
import org.cleanpipe.app.core.navigation.AppNavigator
import org.cleanpipe.app.core.navigation.FragmentAppNavigator
import org.cleanpipe.app.core.network.LegacyMetadataRepository
import org.cleanpipe.app.core.network.MetadataRepository
import org.cleanpipe.app.core.settings.AppPreferences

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
