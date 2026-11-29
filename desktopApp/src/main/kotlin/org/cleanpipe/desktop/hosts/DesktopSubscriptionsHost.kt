package org.cleanpipe.desktop.hosts

import java.io.File
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.cleanpipe.desktop.data.DesktopDatabase
import org.cleanpipe.desktop.data.DesktopMetadataCache
import org.cleanpipe.desktop.data.DesktopSettingsStore
import org.cleanpipe.desktop.ui.DesktopNavigator
import org.cleanpipe.desktop.ui.DesktopRoute
import org.cleanpipe.desktop.ui.TopTab
import org.cleanpipe.subscriptions.Channel
import org.cleanpipe.subscriptions.ChannelGroup
import org.cleanpipe.subscriptions.FollowResult
import org.cleanpipe.subscriptions.ImportSource
import org.cleanpipe.subscriptions.SubscriptionsHost
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.feed.SubscriptionFeed
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.ui.platform.PlatformFragment
import org.cleanpipe.ui.platform.PlatformLog
import org.cleanpipe.ui.platform.showToast
import org.cleanpipe.ui.theme.UiTheme
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.StreamingService

@Serializable
private data class BackupSubscription(
    val service_id: Int,
    val url: String,
    val name: String
)

@Serializable
private data class BackupSubscriptionsFile(
    val app_version: String = "CleanPipe-Desktop",
    val subscriptions: List<BackupSubscription>
)

internal class DesktopSubscriptionsHost(
    override val context: PlatformContext,
    private val settings: DesktopSettingsStore,
    private val db: DesktopDatabase,
    private val metadata: DesktopMetadataCache,
    override val videoActions: VideoActions,
    override val feed: SubscriptionFeed,
    private val navigator: DesktopNavigator
) : SubscriptionsHost {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    override val theme: UiTheme get() = settings.uiTheme
    override val channels: Flow<List<Channel>> = db.observeSubscriptions()
    override val groups: Flow<List<ChannelGroup>> = db.observeGroups()

    override suspend fun setNotifications(channel: Channel, enabled: Boolean) = withContext(Dispatchers.IO) {
        db.setSubscriptionNotifications(channel.serviceId, channel.url, enabled)
    }

    override suspend fun unsubscribe(channel: Channel) = withContext(Dispatchers.IO) {
        db.unsubscribe(channel.serviceId, channel.url)
    }

    override suspend fun saveGroup(groupId: Long?, name: String, channelIds: Set<Long>) = withContext(Dispatchers.IO) {
        db.saveGroup(groupId, name, channelIds)
    }

    override suspend fun deleteGroup(groupId: Long) = withContext(Dispatchers.IO) {
        db.deleteGroup(groupId)
    }

    override suspend fun follow(address: String): FollowResult = withContext(Dispatchers.IO) {
        val raw = address.trim()
        if (raw.isEmpty()) return@withContext FollowResult.NotAChannel
        val url = when {
            raw.startsWith("http://") || raw.startsWith("https://") -> raw
            raw.startsWith("@") -> "https://www.youtube.com/$raw"
            raw.startsWith("youtube.com/") || raw.startsWith("www.youtube.com/") -> "https://$raw"
            else -> return@withContext FollowResult.NotAChannel
        }
        val service = runCatching { NewPipe.getServiceByUrl(url) }.getOrNull() ?: return@withContext FollowResult.NotAChannel
        if (service.getLinkTypeByUrl(url) != StreamingService.LinkType.CHANNEL) {
            return@withContext FollowResult.NotAChannel
        }
        val info = runCatching { metadata.getChannelInfo(service.serviceId, url) }.getOrNull()
            ?: return@withContext FollowResult.Failed
        val existing = db.listSubscriptions().any { it.serviceId == info.serviceId && it.url == info.url }
        if (existing) {
            FollowResult.AlreadyFollowing(info.name)
        } else {
            db.subscribeFromChannelInfo(info, notify = false)
            feed.refresh(onlyIfStale = false)
            FollowResult.Added(info.name)
        }
    }

    override fun importChannels(source: ImportSource, fileUri: String) {
        scope.launch {
            val file = File(fileUri)
            if (!file.isFile) {
                showToast(context, "Could not read file")
                return@launch
            }
            val importedCount = runCatching {
                val text = file.readText()
                val items: List<Triple<Int, String, String>> = when (source) {
                    ImportSource.BACKUP -> parseBackupJson(text)
                    ImportSource.YOUTUBE_EXPORT -> parseYoutubeExport(file.name.lowercase(Locale.ROOT), text)
                }
                var added = 0
                for ((serviceId, url, name) in items) {
                    val existing = db.listSubscriptions().any { it.url == url }
                    if (!existing) {
                        db.upsertSubscription(
                            serviceId = serviceId,
                            url = url,
                            name = name.ifBlank { url },
                            avatarUrl = null,
                            subscriberCount = -1L,
                            notify = false
                        )
                        added++
                    }
                }
                if (added > 0) feed.refresh(onlyIfStale = false)
                added
            }.onFailure {
                PlatformLog.w(TAG, "Import failed", it)
                showToast(context, "Import failed: ${it.message}")
            }.getOrNull() ?: return@launch
            showToast(context, "Imported $importedCount channels")
        }
    }

    override fun exportChannels(fileUri: String) {
        scope.launch {
            runCatching {
                val channels = db.listSubscriptions()
                val payload = BackupSubscriptionsFile(
                    subscriptions = channels.map { BackupSubscription(it.serviceId, it.url, it.name) }
                )
                File(fileUri).writeText(json.encodeToString(payload))
                showToast(context, "Exported ${channels.size} channels")
            }.onFailure {
                showToast(context, "Export failed: ${it.message}")
            }
        }
    }

    override fun exportFileName(): String = "cleanpipe_subscriptions_${LocalDate.now()}.json"

    override fun openChannel(activity: PlatformActivity, channel: Channel) {
        navigator.push(DesktopRoute.Channel(channel.serviceId, channel.url, channel.name))
    }

    override fun openSearch(activity: PlatformActivity) {
        navigator.push(DesktopRoute.Search(ServiceList.YouTube.serviceId))
    }

    override fun openExplore(activity: PlatformActivity) {
        navigator.selectTab(TopTab.EXPLORE)
    }

    override fun showScreen(activity: PlatformActivity, screen: PlatformFragment) {}

    private fun parseBackupJson(text: String): List<Triple<Int, String, String>> {
        val root = json.parseToJsonElement(text).jsonObject
        val arr = root["subscriptions"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val url = obj["url"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val serviceId = obj["service_id"]?.jsonPrimitive?.intOrNull ?: ServiceList.YouTube.serviceId
            val name = obj["name"]?.jsonPrimitive?.content ?: url
            Triple(serviceId, url, name)
        }
    }

    private fun parseYoutubeExport(fileName: String, text: String): List<Triple<Int, String, String>> {
        val ytId = ServiceList.YouTube.serviceId
        if (fileName.endsWith(".csv") || (!text.trimStart().startsWith("<") && !text.trimStart().startsWith("{"))) {
            return text.lines()
                .drop(1)
                .mapNotNull { line ->
                    val cols = line.split(',')
                    if (cols.size < 3) null else {
                        val id = cols[0].trim().removeSurrounding("\"")
                        val url = cols[1].trim().removeSurrounding("\"")
                        val title = cols[2].trim().removeSurrounding("\"")
                        val resolvedUrl = when {
                            url.startsWith("http") -> url
                            id.startsWith("UC") -> "https://www.youtube.com/channel/$id"
                            else -> return@mapNotNull null
                        }
                        Triple(ytId, resolvedUrl.replace("http://", "https://"), title)
                    }
                }
        }
        val doc = Jsoup.parse(text, "", Parser.xmlParser())
        val outlines = doc.select("outline[xmlUrl], outline[htmlUrl]")
        return outlines.mapNotNull { el ->
            val title = el.attr("title").ifBlank { el.attr("text") }
            val xmlUrl = el.attr("xmlUrl")
            val channelId = Regex("""channel_id=([A-Za-z0-9_-]+)""").find(xmlUrl)?.groupValues?.getOrNull(1)
            val url = el.attr("htmlUrl").takeIf { it.startsWith("http") }
                ?: channelId?.let { "https://www.youtube.com/channel/$it" }
                ?: return@mapNotNull null
            Triple(ytId, url, title)
        }
    }

    private companion object {
        const val TAG = "DesktopSubHost"
    }
}
