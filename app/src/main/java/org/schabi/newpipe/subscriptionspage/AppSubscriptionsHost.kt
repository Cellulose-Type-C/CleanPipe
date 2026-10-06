package org.schabi.newpipe.subscriptionspage

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceManager
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.reactive.asFlow
import kotlinx.coroutines.rx3.await
import kotlinx.coroutines.rx3.awaitSingle
import kotlinx.coroutines.rx3.awaitSingleOrNull
import kotlinx.coroutines.withContext
import org.cleanpipe.subscriptions.Channel
import org.cleanpipe.subscriptions.ChannelGroup
import org.cleanpipe.subscriptions.FollowResult
import org.cleanpipe.subscriptions.ImportSource
import org.cleanpipe.subscriptions.SubscriptionsHost
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.feed.SubscriptionFeed
import org.cleanpipe.ui.theme.UiTheme
import org.schabi.newpipe.MainActivity
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.R
import org.schabi.newpipe.database.subscription.NotificationMode
import org.schabi.newpipe.database.subscription.SubscriptionEntity
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.ParsingException
import org.schabi.newpipe.local.feed.FeedDatabaseManager
import org.schabi.newpipe.local.feed.notifications.NotificationWorker
import org.schabi.newpipe.local.subscription.FeedGroupIcon
import org.schabi.newpipe.local.subscription.SubscriptionManager
import org.schabi.newpipe.local.subscription.workers.SubscriptionExportWorker
import org.schabi.newpipe.local.subscription.workers.SubscriptionImportInput
import org.schabi.newpipe.local.subscription.workers.SubscriptionImportWorker
import org.schabi.newpipe.newui.uiTheme
import org.schabi.newpipe.util.ExtractorHelper
import org.schabi.newpipe.util.NavigationHelper

/**
 * Plugs the app's subscriptions, feed groups, import workers and screens into the new
 * Subscriptions tab. This is the only place where that tab and the old code meet.
 */
class AppSubscriptionsHost(
    context: Context,
    override val videoActions: VideoActions,
    override val feed: SubscriptionFeed
) : SubscriptionsHost {
    private val app = context.applicationContext
    private val database by lazy { NewPipeDatabase.getInstance(app) }
    private val subscriptions by lazy { SubscriptionManager(app) }
    private val feedDatabase by lazy { FeedDatabaseManager(app) }
    private val youtube get() = ServiceList.YouTube

    override val theme: UiTheme
        get() = uiTheme(app)

    override val channels: Flow<List<Channel>> by lazy {
        subscriptions.subscriptions().asFlow()
            .map { entities -> entities.mapNotNull { it.toChannel() } }
            .flowOn(Dispatchers.Default)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override val groups: Flow<List<ChannelGroup>> by lazy {
        val groupTable = database.feedGroupDAO()
        groupTable.getAll().asFlow()
            .flatMapLatest { groups ->
                if (groups.isEmpty()) {
                    flowOf(emptyList())
                } else {
                    // Every group keeps its own list of members, so the lists are watched together.
                    combine(
                        groups.map { group ->
                            groupTable.getSubscriptionIdsFor(group.uid).asFlow()
                                .map { ids -> ChannelGroup(group.uid, group.name, ids.toSet()) }
                        }
                    ) { it.toList() }
                }
            }
            .flowOn(Dispatchers.IO)
    }

    override suspend fun setNotifications(channel: Channel, enabled: Boolean) {
        val mode = if (enabled) NotificationMode.ENABLED else NotificationMode.DISABLED
        subscriptions.updateNotificationMode(channel.serviceId, channel.url, mode).await()
        // A bell means nothing while new-video notifications are off, so ringing one turns them on.
        val notificationsKey = app.getString(R.string.enable_streams_notifications)
        val prefs = PreferenceManager.getDefaultSharedPreferences(app)
        if (enabled && !prefs.getBoolean(notificationsKey, false)) {
            prefs.edit { putBoolean(notificationsKey, true) }
            NotificationWorker.schedule(app)
        }
    }

    override suspend fun unsubscribe(channel: Channel) {
        subscriptions.deleteSubscription(channel.serviceId, channel.url).await()
    }

    override suspend fun saveGroup(groupId: Long?, name: String, channelIds: Set<Long>) {
        val id = if (groupId == null) {
            feedDatabase.createGroup(name, FeedGroupIcon.ALL).awaitSingle()
        } else {
            feedDatabase.getGroup(groupId).awaitSingleOrNull()?.let { group ->
                group.name = name
                feedDatabase.updateGroup(group).await()
            }
            groupId
        }
        feedDatabase.updateSubscriptionsForGroup(id, channelIds.toList()).await()
    }

    override suspend fun deleteGroup(groupId: Long) {
        feedDatabase.deleteGroup(groupId).await()
    }

    override suspend fun follow(address: String): FollowResult = withContext(Dispatchers.IO) {
        val url = channelAddress(address)
        try {
            youtube.channelLHFactory.fromUrl(url)
        } catch (e: ParsingException) {
            return@withContext FollowResult.NotAChannel
        }
        try {
            val info = ExtractorHelper.getChannelInfo(youtube.serviceId, url, true).await()
            if (database.subscriptionDAO().getSubscription(info.serviceId, info.url).blockingGet() != null) {
                return@withContext FollowResult.AlreadyFollowing(info.name)
            }
            subscriptions.upsertAll(listOf(info to null))
            FollowResult.Added(info.name)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            FollowResult.Failed
        }
    }

    override fun importChannels(source: ImportSource, fileUri: String) {
        val input = when (source) {
            ImportSource.YOUTUBE_EXPORT -> SubscriptionImportInput.InputStreamMode(youtube.serviceId, fileUri)
            ImportSource.BACKUP -> SubscriptionImportInput.PreviousExportMode(fileUri)
        }
        val request = OneTimeWorkRequest.Builder(SubscriptionImportWorker::class.java)
            .setInputData(input.toData())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(app)
            .enqueueUniqueWork(SubscriptionImportWorker.WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    override fun exportChannels(fileUri: String) {
        SubscriptionExportWorker.schedule(app, Uri.parse(fileUri))
    }

    override fun exportFileName(): String = "cleanpipe_subscriptions_" + SimpleDateFormat("yyyyMMddHHmm", Locale.ENGLISH).format(Date()) + ".json"

    override fun openChannel(activity: Activity, channel: Channel) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        NavigationHelper.openChannelFragment(fragmentActivity.supportFragmentManager, channel.serviceId, channel.url, channel.name)
    }

    override fun openSearch(activity: Activity) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        NavigationHelper.openSearchFragment(fragmentActivity.supportFragmentManager, youtube.serviceId, "")
    }

    override fun openExplore(activity: Activity) {
        (activity as? MainActivity)?.selectBottomTab(R.id.bottom_nav_explore)
    }

    override fun showScreen(activity: Activity, screen: Fragment) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        NavigationHelper.showScreen(fragmentActivity.supportFragmentManager, screen)
    }

    private fun SubscriptionEntity.toChannel(): Channel? {
        val address = url ?: return null
        return Channel(
            id = uid,
            serviceId = serviceId,
            url = address,
            name = name.orEmpty(),
            avatarUrl = avatarUrl,
            subscriberCount = subscriberCount ?: -1,
            notify = notificationMode != NotificationMode.DISABLED
        )
    }

    /** A pasted link, or a bare @handle, as a channel address. */
    private fun channelAddress(text: String): String = when {
        text.startsWith("@") -> "https://www.youtube.com/$text"
        text.startsWith("http", ignoreCase = true) -> text
        else -> "https://$text"
    }
}
