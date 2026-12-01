package org.cleanpipe.desktop.data

import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.cleanpipe.channel.Follow
import org.cleanpipe.channel.GroupChoice
import org.cleanpipe.library.Bookmark
import org.cleanpipe.library.HistoryEntry
import org.cleanpipe.library.PlaylistSummary
import org.cleanpipe.subscriptions.Channel
import org.cleanpipe.subscriptions.ChannelGroup
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.downloads.DownloadKind
import org.cleanpipe.ui.downloads.DownloadRow
import org.cleanpipe.ui.downloads.DownloadStatus
import org.cleanpipe.videopage.ChannelSubscription
import org.cleanpipe.videopage.VideoReaction
import org.cleanpipe.extractor.channel.ChannelInfo
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.extractor.stream.StreamType

internal data class StoredDownload(
    val id: String,
    val name: String,
    val kind: DownloadKind,
    val videoUrl: String,
    val mediaUrl: String,
    val secondaryMediaUrl: String? = null,
    val filePath: String,
    val status: DownloadStatus,
    val progress: Float?,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val error: String? = null
) {
    fun toRow(): DownloadRow {
        val sizeText = when {
            totalBytes > 0 && downloadedBytes > 0 && status != DownloadStatus.COMPLETED ->
                "${formatBytes(downloadedBytes)} / ${formatBytes(totalBytes)}"
            totalBytes > 0 -> formatBytes(totalBytes)
            downloadedBytes > 0 -> formatBytes(downloadedBytes)
            else -> ""
        }
        return DownloadRow(
            id = id,
            name = name,
            kind = kind,
            status = status,
            progress = progress,
            size = sizeText,
            canToggle = status in setOf(
                DownloadStatus.DOWNLOADING,
                DownloadStatus.WAITING,
                DownloadStatus.PAUSED
            ),
            error = error
        )
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.0f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return "%.1f MB".format(mb)
    val gb = mb / 1024.0
    return "%.2f GB".format(gb)
}

/**
 * Single SQLite database backing CleanPipe Desktop's persistent state: streams metadata,
 * watch history, playback progress, search history, subscriptions, groups, feed items,
 * local/bookmarked playlists, loved videos, reactions, and download records.
 */
internal class DesktopDatabase(dbFile: File = DesktopPaths.databaseFile) {
    private val connection: Connection
    private val dbLock = Any()

    private val historyEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    private val subscriptionEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    private val feedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    private val playlistEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    private val lovedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    private val reactionEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    private val downloadEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 16)

    init {
        dbFile.parentFile?.mkdirs()
        connection = DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")
        synchronized(dbLock) {
            connection.createStatement().use { st ->
                st.execute("PRAGMA journal_mode=WAL")
                st.execute("PRAGMA foreign_keys=ON")
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS streams (
                        service_id INTEGER NOT NULL,
                        url TEXT NOT NULL,
                        title TEXT NOT NULL,
                        uploader_name TEXT NOT NULL,
                        uploader_url TEXT,
                        uploader_avatar_url TEXT,
                        thumbnail_url TEXT,
                        duration_s INTEGER NOT NULL DEFAULT -1,
                        view_count INTEGER NOT NULL DEFAULT -1,
                        uploaded_at_ms INTEGER,
                        uploaded_text TEXT,
                        stream_type TEXT NOT NULL DEFAULT 'VIDEO_STREAM',
                        is_short INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY (service_id, url)
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS watch_history (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        service_id INTEGER NOT NULL,
                        url TEXT NOT NULL,
                        watched_at_ms INTEGER NOT NULL,
                        play_mode_at_ms INTEGER
                    )
                    """.trimIndent()
                )
                runCatching { st.execute("ALTER TABLE watch_history ADD COLUMN play_mode_at_ms INTEGER") }
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS stream_state (
                        service_id INTEGER NOT NULL,
                        url TEXT NOT NULL,
                        progress_ms INTEGER NOT NULL,
                        PRIMARY KEY (service_id, url)
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS search_history (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        service_id INTEGER NOT NULL,
                        query TEXT NOT NULL,
                        searched_at_ms INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS subscriptions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        service_id INTEGER NOT NULL,
                        url TEXT NOT NULL,
                        name TEXT NOT NULL,
                        avatar_url TEXT,
                        subscriber_count INTEGER NOT NULL DEFAULT -1,
                        description TEXT NOT NULL DEFAULT '',
                        notify INTEGER NOT NULL DEFAULT 0,
                        last_checked_ms INTEGER,
                        UNIQUE (service_id, url)
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS feed_items (
                        subscription_id INTEGER NOT NULL,
                        service_id INTEGER NOT NULL,
                        url TEXT NOT NULL,
                        title TEXT NOT NULL,
                        uploader_name TEXT NOT NULL,
                        uploader_url TEXT,
                        uploader_avatar_url TEXT,
                        thumbnail_url TEXT,
                        duration_s INTEGER NOT NULL DEFAULT -1,
                        view_count INTEGER NOT NULL DEFAULT -1,
                        uploaded_at_ms INTEGER,
                        uploaded_text TEXT,
                        stream_type TEXT NOT NULL DEFAULT 'VIDEO_STREAM',
                        is_short INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY (subscription_id, service_id, url)
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS feed_groups (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        name TEXT NOT NULL,
                        sort_order INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS feed_group_members (
                        group_id INTEGER NOT NULL REFERENCES feed_groups(id) ON DELETE CASCADE,
                        subscription_id INTEGER NOT NULL REFERENCES subscriptions(id) ON DELETE CASCADE,
                        PRIMARY KEY (group_id, subscription_id)
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS playlists (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        name TEXT NOT NULL,
                        thumbnail_url TEXT,
                        is_watch_later INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS playlist_entries (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        playlist_id INTEGER NOT NULL REFERENCES playlists(id) ON DELETE CASCADE,
                        service_id INTEGER NOT NULL,
                        url TEXT NOT NULL,
                        position INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS remote_playlists (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        service_id INTEGER NOT NULL,
                        url TEXT NOT NULL,
                        name TEXT NOT NULL,
                        uploader TEXT,
                        thumbnail_url TEXT,
                        stream_count INTEGER NOT NULL DEFAULT -1,
                        UNIQUE (service_id, url)
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS loved_videos (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        service_id INTEGER NOT NULL,
                        url TEXT NOT NULL,
                        loved_at_ms INTEGER NOT NULL,
                        UNIQUE (service_id, url)
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS video_reactions (
                        service_id INTEGER NOT NULL,
                        url TEXT NOT NULL,
                        reaction TEXT NOT NULL,
                        PRIMARY KEY (service_id, url)
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS downloads (
                        id TEXT PRIMARY KEY,
                        name TEXT NOT NULL,
                        kind TEXT NOT NULL,
                        video_url TEXT NOT NULL,
                        media_url TEXT NOT NULL,
                        secondary_media_url TEXT,
                        file_path TEXT NOT NULL,
                        status TEXT NOT NULL,
                        progress REAL,
                        downloaded_bytes INTEGER NOT NULL DEFAULT 0,
                        total_bytes INTEGER NOT NULL DEFAULT 0,
                        error TEXT,
                        created_at_ms INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS channel_country_cache (
                        channel_url TEXT PRIMARY KEY,
                        country_code TEXT NOT NULL,
                        expires_at_ms INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }
    }

    fun getCachedChannelCountry(channelUrl: String, nowMs: Long): Pair<String?, Long>? = withDb { conn ->
        conn.prepareStatement(
            "SELECT country_code, expires_at_ms FROM channel_country_cache WHERE channel_url = ?"
        ).use { ps ->
            ps.setString(1, channelUrl)
            ps.executeQuery().use { rs ->
                if (!rs.next()) return@withDb null
                val code = rs.getString("country_code")
                val expiresAt = rs.getLong("expires_at_ms")
                if (expiresAt <= nowMs) {
                    conn.prepareStatement("DELETE FROM channel_country_cache WHERE channel_url = ?").use { del ->
                        del.setString(1, channelUrl)
                        del.executeUpdate()
                    }
                    null
                } else {
                    code to expiresAt
                }
            }
        }
    }

    fun putCachedChannelCountry(channelUrl: String, countryCode: String, expiresAtMs: Long) = withDb { conn ->
        conn.prepareStatement(
            """
            INSERT INTO channel_country_cache(channel_url, country_code, expires_at_ms) VALUES(?,?,?)
            ON CONFLICT(channel_url) DO UPDATE SET country_code = excluded.country_code, expires_at_ms = excluded.expires_at_ms
            """.trimIndent()
        ).use { ps ->
            ps.setString(1, channelUrl)
            ps.setString(2, countryCode)
            ps.setLong(3, expiresAtMs)
            ps.executeUpdate()
        }
    }

    fun clearChannelCountryCache() = withDb { conn ->
        conn.createStatement().use { it.execute("DELETE FROM channel_country_cache") }
    }

    private fun <T> withDb(block: (Connection) -> T): T = synchronized(dbLock) { block(connection) }

    private fun <T> observeSignal(signal: Flow<Unit>, query: () -> T): Flow<T> = flow {
        emit(query())
        signal.collect { emit(query()) }
    }.flowOn(Dispatchers.IO)

    // region Streams

    fun upsertStream(video: VideoItem) = withDb { conn ->
        conn.prepareStatement(
            """
            INSERT INTO streams(
                service_id, url, title, uploader_name, uploader_url, uploader_avatar_url,
                thumbnail_url, duration_s, view_count, uploaded_at_ms, uploaded_text, stream_type, is_short
            ) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT(service_id, url) DO UPDATE SET
                title = CASE WHEN excluded.title != '' THEN excluded.title ELSE streams.title END,
                uploader_name = CASE WHEN excluded.uploader_name != '' THEN excluded.uploader_name ELSE streams.uploader_name END,
                uploader_url = COALESCE(excluded.uploader_url, streams.uploader_url),
                uploader_avatar_url = COALESCE(excluded.uploader_avatar_url, streams.uploader_avatar_url),
                thumbnail_url = COALESCE(excluded.thumbnail_url, streams.thumbnail_url),
                duration_s = CASE WHEN excluded.duration_s > 0 THEN excluded.duration_s ELSE streams.duration_s END,
                view_count = CASE WHEN excluded.view_count >= 0 THEN excluded.view_count ELSE streams.view_count END,
                uploaded_at_ms = COALESCE(excluded.uploaded_at_ms, streams.uploaded_at_ms),
                uploaded_text = COALESCE(excluded.uploaded_text, streams.uploaded_text),
                stream_type = excluded.stream_type,
                is_short = excluded.is_short
            """.trimIndent()
        ).use { ps ->
            ps.setInt(1, video.serviceId)
            ps.setString(2, video.url)
            ps.setString(3, video.title)
            ps.setString(4, video.channelName)
            ps.setNullableString(5, video.channelUrl)
            ps.setNullableString(6, video.channelAvatarUrl)
            ps.setNullableString(7, video.thumbnailUrl)
            ps.setLong(8, video.durationSeconds)
            ps.setLong(9, video.viewCount)
            ps.setNullableLong(10, video.uploadedAt?.toEpochMilli())
            ps.setNullableString(11, video.uploadedText)
            ps.setString(12, video.streamType.name)
            ps.setInt(13, if (video.isShort) 1 else 0)
            ps.executeUpdate()
        }
    }

    fun upsertStreamInfo(info: StreamInfo) {
        val video = VideoItem(
            serviceId = info.serviceId,
            url = info.url,
            title = info.name,
            channelName = info.uploaderName,
            channelUrl = info.uploaderUrl,
            channelAvatarUrl = info.uploaderAvatars.firstOrNull()?.url,
            thumbnailUrl = info.thumbnails.maxByOrNull { it.width * it.height }?.url,
            durationSeconds = info.duration,
            viewCount = info.viewCount,
            uploadedAt = info.uploadDate?.offsetDateTime()?.toInstant(),
            uploadedText = info.textualUploadDate,
            streamType = info.streamType,
            isShort = info.isShortFormContent
        )
        upsertStream(video)
    }

    // endregion

    // region Watch History & Progress

    fun progressMap(serviceIdsAndUrls: List<Pair<Int, String>>): Map<String, Float> = withDb { conn ->
        if (serviceIdsAndUrls.isEmpty()) return@withDb emptyMap()
        val result = HashMap<String, Float>()
        conn.prepareStatement(
            """
            SELECT ss.progress_ms, s.duration_s
            FROM stream_state ss
            LEFT JOIN streams s ON s.service_id = ss.service_id AND s.url = ss.url
            WHERE ss.service_id = ? AND ss.url = ?
            """.trimIndent()
        ).use { ps ->
            for ((serviceId, url) in serviceIdsAndUrls) {
                ps.setInt(1, serviceId)
                ps.setString(2, url)
                ps.executeQuery().use { rs ->
                    if (rs.next()) {
                        val ms = rs.getLong(1)
                        val dur = rs.getLong(2)
                        if (dur > 0 && ms > 0) {
                            result[url] = (ms / (dur * 1000f)).coerceIn(0f, 1f)
                        }
                    }
                }
            }
        }
        result
    }

    fun getProgressMs(serviceId: Int, url: String): Long? = withDb { conn ->
        conn.prepareStatement("SELECT progress_ms FROM stream_state WHERE service_id = ? AND url = ?").use { ps ->
            ps.setInt(1, serviceId)
            ps.setString(2, url)
            ps.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else null }
        }
    }

    fun saveProgress(info: StreamInfo, positionMs: Long) {
        upsertStreamInfo(info)
        withDb { conn ->
            conn.prepareStatement(
                "INSERT INTO stream_state(service_id, url, progress_ms) VALUES(?,?,?) ON CONFLICT(service_id, url) DO UPDATE SET progress_ms = excluded.progress_ms"
            ).use { ps ->
                ps.setInt(1, info.serviceId)
                ps.setString(2, info.url)
                ps.setLong(3, positionMs.coerceAtLeast(0L))
                ps.executeUpdate()
            }
        }
        historyEvents.tryEmit(Unit)
        playlistEvents.tryEmit(Unit)
        lovedEvents.tryEmit(Unit)
        feedEvents.tryEmit(Unit)
    }

    fun markViewed(
        serviceId: Int,
        url: String,
        info: StreamInfo? = null,
        video: VideoItem? = null,
        inPlayMode: Boolean = false
    ) {
        if (info != null) upsertStreamInfo(info)
        if (video != null) upsertStream(video)
        val now = System.currentTimeMillis()
        withDb { conn ->
            val previousPlayModeAt = conn.prepareStatement(
                "SELECT MAX(play_mode_at_ms) FROM watch_history WHERE service_id = ? AND url = ?"
            ).use { ps ->
                ps.setInt(1, serviceId)
                ps.setString(2, url)
                ps.executeQuery().use { rs ->
                    if (rs.next()) {
                        val v = rs.getLong(1)
                        if (rs.wasNull()) null else v
                    } else null
                }
            }
            val nextPlayModeAt = if (inPlayMode) now else previousPlayModeAt
            conn.prepareStatement("DELETE FROM watch_history WHERE service_id = ? AND url = ?").use { ps ->
                ps.setInt(1, serviceId)
                ps.setString(2, url)
                ps.executeUpdate()
            }
            conn.prepareStatement(
                "INSERT INTO watch_history(service_id, url, watched_at_ms, play_mode_at_ms) VALUES(?,?,?,?)"
            ).use { ps ->
                ps.setInt(1, serviceId)
                ps.setString(2, url)
                ps.setLong(3, now)
                if (nextPlayModeAt != null) ps.setLong(4, nextPlayModeAt) else ps.setNull(4, java.sql.Types.INTEGER)
                ps.executeUpdate()
            }
        }
        historyEvents.tryEmit(Unit)
    }

    fun observeHistory(): Flow<List<HistoryEntry>> = observeSignal(historyEvents) {
        withDb { conn ->
            conn.prepareStatement(
                """
                SELECT h.id, s.*, ss.progress_ms, h.watched_at_ms
                FROM watch_history h
                JOIN streams s ON s.service_id = h.service_id AND s.url = h.url
                LEFT JOIN stream_state ss ON ss.service_id = h.service_id AND ss.url = h.url
                ORDER BY h.watched_at_ms DESC
                LIMIT 500
                """.trimIndent()
            ).use { ps ->
                ps.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) {
                            val id = rs.getLong("id")
                            val video = rs.readVideoItem(localId = id)
                            val watchedAt = Instant.ofEpochMilli(rs.getLong("watched_at_ms"))
                            add(HistoryEntry(video, watchedAt))
                        }
                    }
                }
            }
        }
    }

    fun observePlayModeHistory(): Flow<List<HistoryEntry>> = observeSignal(historyEvents) {
        withDb { conn ->
            conn.prepareStatement(
                """
                SELECT h.id, s.*, ss.progress_ms, h.play_mode_at_ms
                FROM watch_history h
                JOIN streams s ON s.service_id = h.service_id AND s.url = h.url
                LEFT JOIN stream_state ss ON ss.service_id = h.service_id AND ss.url = h.url
                WHERE h.play_mode_at_ms IS NOT NULL
                ORDER BY h.play_mode_at_ms DESC
                LIMIT 500
                """.trimIndent()
            ).use { ps ->
                ps.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) {
                            val id = rs.getLong("id")
                            val video = rs.readVideoItem(localId = id)
                            val watchedAt = Instant.ofEpochMilli(rs.getLong("play_mode_at_ms"))
                            add(HistoryEntry(video, watchedAt))
                        }
                    }
                }
            }
        }
    }

    fun removeHistoryEntry(id: Long) {
        withDb { conn ->
            conn.prepareStatement("DELETE FROM watch_history WHERE id = ?").use { ps ->
                ps.setLong(1, id)
                ps.executeUpdate()
            }
        }
        historyEvents.tryEmit(Unit)
    }

    fun clearHistory() {
        withDb { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate("DELETE FROM watch_history")
                st.executeUpdate("DELETE FROM stream_state")
            }
        }
        historyEvents.tryEmit(Unit)
        playlistEvents.tryEmit(Unit)
        lovedEvents.tryEmit(Unit)
        feedEvents.tryEmit(Unit)
    }

    fun clearPlaybackPositions() {
        withDb { conn ->
            conn.createStatement().use { it.executeUpdate("DELETE FROM stream_state") }
        }
        historyEvents.tryEmit(Unit)
        playlistEvents.tryEmit(Unit)
        lovedEvents.tryEmit(Unit)
        feedEvents.tryEmit(Unit)
    }

    fun checkpointWal() {
        withDb { conn ->
            conn.createStatement().use { it.execute("PRAGMA wal_checkpoint(TRUNCATE)") }
        }
    }

    fun recentHistoryTitles(limit: Int = 20): List<String> = withDb { conn ->
        conn.prepareStatement(
            """
            SELECT s.title FROM watch_history h
            JOIN streams s ON s.service_id = h.service_id AND s.url = h.url
            ORDER BY h.watched_at_ms DESC LIMIT ?
            """.trimIndent()
        ).use { ps ->
            ps.setInt(1, limit)
            ps.executeQuery().use { rs ->
                buildList { while (rs.next()) add(rs.getString(1)) }
            }
        }
    }

    internal data class AdaptiveWatchSignal(
        val title: String,
        val uploaderName: String,
        val durationSeconds: Long,
        val progressMs: Long?,
        val watchedAtMs: Long,
        val watchCount: Long
    )

    fun recentWatchSignals(limit: Int = 80): List<AdaptiveWatchSignal> = withDb { conn ->
        conn.prepareStatement(
            """
            SELECT s.title, s.uploader_name, s.duration_s, st.progress_ms,
                   MAX(h.watched_at_ms) AS last_watched_ms,
                   COUNT(*) AS watch_count
            FROM watch_history h
            JOIN streams s ON s.service_id = h.service_id AND s.url = h.url
            LEFT JOIN stream_state st ON st.service_id = s.service_id AND st.url = s.url
            GROUP BY h.service_id, h.url
            ORDER BY last_watched_ms DESC
            LIMIT ?
            """.trimIndent()
        ).use { ps ->
            ps.setInt(1, limit)
            ps.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        val rawProgress = rs.getObject("progress_ms") as? Number
                        add(
                            AdaptiveWatchSignal(
                                title = rs.getString("title").orEmpty(),
                                uploaderName = rs.getString("uploader_name").orEmpty(),
                                durationSeconds = rs.getLong("duration_s"),
                                progressMs = rawProgress?.toLong(),
                                watchedAtMs = rs.getLong("last_watched_ms"),
                                watchCount = rs.getLong("watch_count")
                            )
                        )
                    }
                }
            }
        }
    }

    // endregion

    // region Search History

    fun matchingSearches(query: String, limit: Int): List<String> = withDb { conn ->
        val sql = if (query.isBlank()) {
            "SELECT query FROM search_history ORDER BY searched_at_ms DESC LIMIT ?"
        } else {
            "SELECT query FROM search_history WHERE LOWER(query) LIKE ? ORDER BY searched_at_ms DESC LIMIT ?"
        }
        conn.prepareStatement(sql).use { ps ->
            if (query.isBlank()) {
                ps.setInt(1, limit)
            } else {
                ps.setString(1, "%${query.lowercase()}%")
                ps.setInt(2, limit)
            }
            ps.executeQuery().use { rs ->
                buildList { while (rs.next()) add(rs.getString(1)) }
            }
        }
    }

    fun recordSearch(serviceId: Int, query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        withDb { conn ->
            conn.prepareStatement("DELETE FROM search_history WHERE LOWER(query) = LOWER(?)").use { ps ->
                ps.setString(1, trimmed)
                ps.executeUpdate()
            }
            conn.prepareStatement("INSERT INTO search_history(service_id, query, searched_at_ms) VALUES(?,?,?)").use { ps ->
                ps.setInt(1, serviceId)
                ps.setString(2, trimmed)
                ps.setLong(3, System.currentTimeMillis())
                ps.executeUpdate()
            }
        }
    }

    fun removeSearch(query: String) = withDb { conn ->
        conn.prepareStatement("DELETE FROM search_history WHERE query = ?").use { ps ->
            ps.setString(1, query)
            ps.executeUpdate()
        }
    }

    fun clearSearches() = withDb { conn ->
        conn.createStatement().use { it.executeUpdate("DELETE FROM search_history") }
    }

    // endregion

    // region Subscriptions & Groups & Feed

    fun observeSubscriptions(): Flow<List<Channel>> = observeSignal(subscriptionEvents) {
        listSubscriptions()
    }

    fun listSubscriptions(): List<Channel> = withDb { conn ->
        conn.prepareStatement("SELECT * FROM subscriptions ORDER BY LOWER(name) ASC").use { ps ->
            ps.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(rs.readChannel())
                }
            }
        }
    }

    fun observeSubscription(serviceId: Int, url: String): Flow<ChannelSubscription?> = observeSignal(subscriptionEvents) {
        withDb { conn ->
            conn.prepareStatement("SELECT notify FROM subscriptions WHERE service_id = ? AND url = ?").use { ps ->
                ps.setInt(1, serviceId)
                ps.setString(2, url)
                ps.executeQuery().use { rs ->
                    if (rs.next()) ChannelSubscription(rs.getInt(1) != 0) else null
                }
            }
        }
    }

    fun observeFollow(serviceId: Int, url: String): Flow<Follow?> = observeSignal(subscriptionEvents) {
        withDb { conn ->
            conn.prepareStatement("SELECT notify FROM subscriptions WHERE service_id = ? AND url = ?").use { ps ->
                ps.setInt(1, serviceId)
                ps.setString(2, url)
                ps.executeQuery().use { rs ->
                    if (rs.next()) Follow(rs.getInt(1) != 0) else null
                }
            }
        }
    }

    fun upsertSubscription(
        serviceId: Int,
        url: String,
        name: String,
        avatarUrl: String?,
        subscriberCount: Long,
        description: String = "",
        notify: Boolean = false
    ): Long {
        val id = withDb { conn ->
            conn.prepareStatement(
                """
                INSERT INTO subscriptions(service_id, url, name, avatar_url, subscriber_count, description, notify)
                VALUES(?,?,?,?,?,?,?)
                ON CONFLICT(service_id, url) DO UPDATE SET
                    name = excluded.name,
                    avatar_url = COALESCE(excluded.avatar_url, subscriptions.avatar_url),
                    subscriber_count = CASE WHEN excluded.subscriber_count >= 0 THEN excluded.subscriber_count ELSE subscriptions.subscriber_count END,
                    description = CASE WHEN excluded.description != '' THEN excluded.description ELSE subscriptions.description END
                """.trimIndent()
            ).use { ps ->
                ps.setInt(1, serviceId)
                ps.setString(2, url)
                ps.setString(3, name)
                ps.setNullableString(4, avatarUrl)
                ps.setLong(5, subscriberCount)
                ps.setString(6, description)
                ps.setInt(7, if (notify) 1 else 0)
                ps.executeUpdate()
            }
            conn.prepareStatement("SELECT id FROM subscriptions WHERE service_id = ? AND url = ?").use { ps ->
                ps.setInt(1, serviceId)
                ps.setString(2, url)
                ps.executeQuery().use { rs -> rs.next(); rs.getLong(1) }
            }
        }
        subscriptionEvents.tryEmit(Unit)
        feedEvents.tryEmit(Unit)
        return id
    }

    fun subscribeFromChannelInfo(info: ChannelInfo, notify: Boolean = false): Long = upsertSubscription(
        serviceId = info.serviceId,
        url = info.url,
        name = info.name,
        avatarUrl = info.avatars.maxByOrNull { it.width * it.height }?.url,
        subscriberCount = info.subscriberCount,
        description = info.description.orEmpty(),
        notify = notify
    )

    fun unsubscribe(serviceId: Int, url: String) {
        withDb { conn ->
            conn.prepareStatement("SELECT id FROM subscriptions WHERE service_id = ? AND url = ?").use { ps ->
                ps.setInt(1, serviceId)
                ps.setString(2, url)
                ps.executeQuery().use { rs ->
                    if (rs.next()) {
                        val subId = rs.getLong(1)
                        conn.prepareStatement("DELETE FROM feed_items WHERE subscription_id = ?").use { del ->
                            del.setLong(1, subId)
                            del.executeUpdate()
                        }
                    }
                }
            }
            conn.prepareStatement("DELETE FROM subscriptions WHERE service_id = ? AND url = ?").use { ps ->
                ps.setInt(1, serviceId)
                ps.setString(2, url)
                ps.executeUpdate()
            }
        }
        subscriptionEvents.tryEmit(Unit)
        feedEvents.tryEmit(Unit)
    }

    fun setSubscriptionNotifications(serviceId: Int, url: String, enabled: Boolean) {
        withDb { conn ->
            conn.prepareStatement("UPDATE subscriptions SET notify = ? WHERE service_id = ? AND url = ?").use { ps ->
                ps.setInt(1, if (enabled) 1 else 0)
                ps.setInt(2, serviceId)
                ps.setString(3, url)
                ps.executeUpdate()
            }
        }
        subscriptionEvents.tryEmit(Unit)
    }

    fun observeGroups(): Flow<List<ChannelGroup>> = observeSignal(subscriptionEvents) {
        withDb { conn ->
            val groups = conn.prepareStatement("SELECT id, name FROM feed_groups ORDER BY sort_order ASC, id ASC").use { ps ->
                ps.executeQuery().use { rs ->
                    buildList { while (rs.next()) add(rs.getLong(1) to rs.getString(2)) }
                }
            }
            groups.map { (id, name) ->
                val members = conn.prepareStatement("SELECT subscription_id FROM feed_group_members WHERE group_id = ?").use { ps ->
                    ps.setLong(1, id)
                    ps.executeQuery().use { rs ->
                        buildSet { while (rs.next()) add(rs.getLong(1)) }
                    }
                }
                ChannelGroup(id, name, members)
            }
        }
    }

    fun saveGroup(groupId: Long?, name: String, channelIds: Set<Long>) {
        withDb { conn ->
            val id = if (groupId == null) {
                conn.prepareStatement("INSERT INTO feed_groups(name) VALUES(?)", PreparedStatement.RETURN_GENERATED_KEYS).use { ps ->
                    ps.setString(1, name)
                    ps.executeUpdate()
                    ps.generatedKeys.use { gk -> gk.next(); gk.getLong(1) }
                }
            } else {
                conn.prepareStatement("UPDATE feed_groups SET name = ? WHERE id = ?").use { ps ->
                    ps.setString(1, name)
                    ps.setLong(2, groupId)
                    ps.executeUpdate()
                }
                groupId
            }
            conn.prepareStatement("DELETE FROM feed_group_members WHERE group_id = ?").use { ps ->
                ps.setLong(1, id)
                ps.executeUpdate()
            }
            conn.prepareStatement("INSERT OR IGNORE INTO feed_group_members(group_id, subscription_id) VALUES(?,?)").use { ps ->
                for (subId in channelIds) {
                    ps.setLong(1, id)
                    ps.setLong(2, subId)
                    ps.executeUpdate()
                }
            }
        }
        subscriptionEvents.tryEmit(Unit)
    }

    fun deleteGroup(groupId: Long) {
        withDb { conn ->
            conn.prepareStatement("DELETE FROM feed_groups WHERE id = ?").use { ps ->
                ps.setLong(1, groupId)
                ps.executeUpdate()
            }
        }
        subscriptionEvents.tryEmit(Unit)
    }

    fun observeGroupChoices(serviceId: Int, channelUrl: String): Flow<List<GroupChoice>> = observeSignal(subscriptionEvents) {
        withDb { conn ->
            val subId = conn.prepareStatement("SELECT id FROM subscriptions WHERE service_id = ? AND url = ?").use { ps ->
                ps.setInt(1, serviceId)
                ps.setString(2, channelUrl)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else null }
            } ?: return@withDb emptyList()
            conn.prepareStatement(
                """
                SELECT g.id, g.name, CASE WHEN m.subscription_id IS NOT NULL THEN 1 ELSE 0 END AS member
                FROM feed_groups g
                LEFT JOIN feed_group_members m ON m.group_id = g.id AND m.subscription_id = ?
                ORDER BY g.sort_order ASC, g.id ASC
                """.trimIndent()
            ).use { ps ->
                ps.setLong(1, subId)
                ps.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) add(GroupChoice(rs.getLong(1), rs.getString(2), rs.getInt(3) != 0))
                    }
                }
            }
        }
    }

    fun setChannelInGroup(serviceId: Int, channelUrl: String, groupId: Long, isMember: Boolean) {
        withDb { conn ->
            val subId = conn.prepareStatement("SELECT id FROM subscriptions WHERE service_id = ? AND url = ?").use { ps ->
                ps.setInt(1, serviceId)
                ps.setString(2, channelUrl)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else null }
            } ?: return@withDb
            if (isMember) {
                conn.prepareStatement("INSERT OR IGNORE INTO feed_group_members(group_id, subscription_id) VALUES(?,?)").use { ps ->
                    ps.setLong(1, groupId)
                    ps.setLong(2, subId)
                    ps.executeUpdate()
                }
            } else {
                conn.prepareStatement("DELETE FROM feed_group_members WHERE group_id = ? AND subscription_id = ?").use { ps ->
                    ps.setLong(1, groupId)
                    ps.setLong(2, subId)
                    ps.executeUpdate()
                }
            }
        }
        subscriptionEvents.tryEmit(Unit)
    }

    fun replaceChannelFeedItems(subscriptionId: Long, videos: List<VideoItem>) {
        withDb { conn ->
            conn.prepareStatement("DELETE FROM feed_items WHERE subscription_id = ?").use { ps ->
                ps.setLong(1, subscriptionId)
                ps.executeUpdate()
            }
            conn.prepareStatement(
                """
                INSERT OR REPLACE INTO feed_items(
                    subscription_id, service_id, url, title, uploader_name, uploader_url, uploader_avatar_url,
                    thumbnail_url, duration_s, view_count, uploaded_at_ms, uploaded_text, stream_type, is_short
                ) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """.trimIndent()
            ).use { ps ->
                for (v in videos) {
                    ps.setLong(1, subscriptionId)
                    ps.setInt(2, v.serviceId)
                    ps.setString(3, v.url)
                    ps.setString(4, v.title)
                    ps.setString(5, v.channelName)
                    ps.setNullableString(6, v.channelUrl)
                    ps.setNullableString(7, v.channelAvatarUrl)
                    ps.setNullableString(8, v.thumbnailUrl)
                    ps.setLong(9, v.durationSeconds)
                    ps.setLong(10, v.viewCount)
                    ps.setNullableLong(11, v.uploadedAt?.toEpochMilli())
                    ps.setNullableString(12, v.uploadedText)
                    ps.setString(13, v.streamType.name)
                    ps.setInt(14, if (v.isShort) 1 else 0)
                    ps.executeUpdate()
                }
            }
            conn.prepareStatement("UPDATE subscriptions SET last_checked_ms = ? WHERE id = ?").use { ps ->
                ps.setLong(1, System.currentTimeMillis())
                ps.setLong(2, subscriptionId)
                ps.executeUpdate()
            }
        }
        feedEvents.tryEmit(Unit)
    }

    fun observeFeedItems(): Flow<Triple<List<VideoItem>, Int, Instant?>> = observeSignal(feedEvents) {
        withDb { conn ->
            val count = conn.createStatement().use { st ->
                st.executeQuery("SELECT COUNT(*) FROM subscriptions").use { rs -> if (rs.next()) rs.getInt(1) else 0 }
            }
            val oldestChecked = conn.createStatement().use { st ->
                st.executeQuery("SELECT MIN(last_checked_ms) FROM subscriptions").use { rs ->
                    if (rs.next()) rs.getObject(1)?.let { (it as Number).toLong() } else null
                }
            }
            val videos = conn.prepareStatement(
                """
                SELECT f.*, ss.progress_ms
                FROM feed_items f
                LEFT JOIN stream_state ss ON ss.service_id = f.service_id AND ss.url = f.url
                ORDER BY COALESCE(f.uploaded_at_ms, 0) DESC
                LIMIT 400
                """.trimIndent()
            ).use { ps ->
                ps.executeQuery().use { rs ->
                    buildList { while (rs.next()) add(rs.readVideoItem()) }
                }
            }
            Triple(videos, count, oldestChecked?.let(Instant::ofEpochMilli))
        }
    }

    // endregion

    // region Playlists & Loved Videos

    fun watchLaterId(): Long {
        val existing = withDb { conn ->
            conn.prepareStatement("SELECT id FROM playlists WHERE is_watch_later = 1 LIMIT 1").use { ps ->
                ps.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else null }
            }
        }
        if (existing != null) return existing
        val created = withDb { conn ->
            conn.prepareStatement("INSERT INTO playlists(name, is_watch_later) VALUES('Watch later', 1)", PreparedStatement.RETURN_GENERATED_KEYS).use { ps ->
                ps.executeUpdate()
                ps.generatedKeys.use { gk -> gk.next(); gk.getLong(1) }
            }
        }
        playlistEvents.tryEmit(Unit)
        return created
    }

    fun observePlaylists(): Flow<List<PlaylistSummary>> = observeSignal(playlistEvents) {
        listAllPlaylists()
    }

    fun observePlaylistDurations(): Flow<Map<Long, Long>> = observeSignal(playlistEvents) {
        withDb { conn ->
            conn.prepareStatement(
                """
                SELECT e.playlist_id, COALESCE(SUM(CASE WHEN s.duration_s > 0 THEN s.duration_s ELSE 0 END), 0) AS total_s
                FROM playlist_entries e
                LEFT JOIN streams s ON s.service_id = e.service_id AND s.url = e.url
                GROUP BY e.playlist_id
                """.trimIndent()
            ).use { ps ->
                ps.executeQuery().use { rs ->
                    buildMap {
                        while (rs.next()) {
                            put(rs.getLong("playlist_id"), rs.getLong("total_s"))
                        }
                    }
                }
            }
        }
    }

    fun listAllPlaylists(includeWatchLater: Boolean = false): List<PlaylistSummary> = withDb { conn ->
        val localSql = if (includeWatchLater) {
            """
            SELECT p.id, p.name, p.thumbnail_url, COUNT(e.id) AS cnt,
                   (SELECT s.thumbnail_url FROM playlist_entries pe JOIN streams s ON s.service_id = pe.service_id AND s.url = pe.url WHERE pe.playlist_id = p.id ORDER BY pe.position ASC LIMIT 1) AS first_thumb
            FROM playlists p LEFT JOIN playlist_entries e ON e.playlist_id = p.id
            GROUP BY p.id ORDER BY p.is_watch_later DESC, p.id ASC
            """.trimIndent()
        } else {
            """
            SELECT p.id, p.name, p.thumbnail_url, COUNT(e.id) AS cnt,
                   (SELECT s.thumbnail_url FROM playlist_entries pe JOIN streams s ON s.service_id = pe.service_id AND s.url = pe.url WHERE pe.playlist_id = p.id ORDER BY pe.position ASC LIMIT 1) AS first_thumb
            FROM playlists p LEFT JOIN playlist_entries e ON e.playlist_id = p.id
            WHERE p.is_watch_later = 0
            GROUP BY p.id ORDER BY p.id ASC
            """.trimIndent()
        }
        val local = conn.prepareStatement(localSql).use { ps ->
            ps.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            PlaylistSummary(
                                id = rs.getLong("id"),
                                name = rs.getString("name"),
                                thumbnailUrl = rs.getString("thumbnail_url") ?: rs.getString("first_thumb"),
                                videoCount = rs.getLong("cnt")
                            )
                        )
                    }
                }
            }
        }
        val remote = conn.prepareStatement("SELECT * FROM remote_playlists ORDER BY id DESC").use { ps ->
            ps.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            PlaylistSummary(
                                id = rs.getLong("id"),
                                name = rs.getString("name"),
                                thumbnailUrl = rs.getString("thumbnail_url"),
                                videoCount = rs.getLong("stream_count"),
                                bookmark = Bookmark(
                                    serviceId = rs.getInt("service_id"),
                                    url = rs.getString("url"),
                                    uploader = rs.getString("uploader")
                                )
                            )
                        )
                    }
                }
            }
        }
        local + remote
    }

    fun observePlaylistSummary(playlistId: Long): Flow<PlaylistSummary?> = observeSignal(playlistEvents) {
        withDb { conn ->
            conn.prepareStatement(
                """
                SELECT p.id, p.name, p.thumbnail_url, COUNT(e.id) AS cnt,
                       (SELECT s.thumbnail_url FROM playlist_entries pe JOIN streams s ON s.service_id = pe.service_id AND s.url = pe.url WHERE pe.playlist_id = p.id ORDER BY pe.position ASC LIMIT 1) AS first_thumb
                FROM playlists p LEFT JOIN playlist_entries e ON e.playlist_id = p.id
                WHERE p.id = ? GROUP BY p.id
                """.trimIndent()
            ).use { ps ->
                ps.setLong(1, playlistId)
                ps.executeQuery().use { rs ->
                    if (rs.next()) {
                        PlaylistSummary(
                            id = rs.getLong("id"),
                            name = rs.getString("name"),
                            thumbnailUrl = rs.getString("thumbnail_url") ?: rs.getString("first_thumb"),
                            videoCount = rs.getLong("cnt")
                        )
                    } else null
                }
            }
        }
    }

    fun observePlaylistVideos(playlistId: Long): Flow<List<VideoItem>> = observeSignal(playlistEvents) {
        withDb { conn ->
            conn.prepareStatement(
                """
                SELECT e.position, s.*, ss.progress_ms
                FROM playlist_entries e
                JOIN streams s ON s.service_id = e.service_id AND s.url = e.url
                LEFT JOIN stream_state ss ON ss.service_id = e.service_id AND ss.url = e.url
                WHERE e.playlist_id = ?
                ORDER BY e.position ASC, e.id ASC
                """.trimIndent()
            ).use { ps ->
                ps.setLong(1, playlistId)
                ps.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) add(rs.readVideoItem(localId = rs.getLong("position")))
                    }
                }
            }
        }
    }

    fun createPlaylist(name: String): Long {
        val id = withDb { conn ->
            conn.prepareStatement("INSERT INTO playlists(name) VALUES(?)", PreparedStatement.RETURN_GENERATED_KEYS).use { ps ->
                ps.setString(1, name)
                ps.executeUpdate()
                ps.generatedKeys.use { gk -> gk.next(); gk.getLong(1) }
            }
        }
        playlistEvents.tryEmit(Unit)
        return id
    }

    fun renamePlaylist(playlistId: Long, name: String) {
        withDb { conn ->
            conn.prepareStatement("UPDATE playlists SET name = ? WHERE id = ?").use { ps ->
                ps.setString(1, name)
                ps.setLong(2, playlistId)
                ps.executeUpdate()
            }
        }
        playlistEvents.tryEmit(Unit)
    }

    fun deletePlaylist(playlistId: Long) {
        withDb { conn ->
            conn.prepareStatement("DELETE FROM playlists WHERE id = ?").use { ps ->
                ps.setLong(1, playlistId)
                ps.executeUpdate()
            }
        }
        playlistEvents.tryEmit(Unit)
    }

    fun addToPlaylist(playlistId: Long, video: VideoItem) {
        upsertStream(video)
        withDb { conn ->
            val nextPos = conn.prepareStatement("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_entries WHERE playlist_id = ?").use { ps ->
                ps.setLong(1, playlistId)
                ps.executeQuery().use { rs -> rs.next(); rs.getInt(1) }
            }
            conn.prepareStatement("INSERT INTO playlist_entries(playlist_id, service_id, url, position) VALUES(?,?,?,?)").use { ps ->
                ps.setLong(1, playlistId)
                ps.setInt(2, video.serviceId)
                ps.setString(3, video.url)
                ps.setInt(4, nextPos)
                ps.executeUpdate()
            }
        }
        playlistEvents.tryEmit(Unit)
    }

    fun removeFromPlaylist(playlistId: Long, position: Long) {
        withDb { conn ->
            conn.prepareStatement("DELETE FROM playlist_entries WHERE playlist_id = ? AND position = ?").use { ps ->
                ps.setLong(1, playlistId)
                ps.setLong(2, position)
                ps.executeUpdate()
            }
        }
        playlistEvents.tryEmit(Unit)
    }

    fun removeWatchedFromPlaylist(playlistId: Long): Int {
        val candidates = withDb { conn ->
            conn.prepareStatement(
                """
                SELECT e.id, s.duration_s, ss.progress_ms
                FROM playlist_entries e
                JOIN streams s ON s.service_id = e.service_id AND s.url = e.url
                LEFT JOIN stream_state ss ON ss.service_id = e.service_id AND ss.url = e.url
                WHERE e.playlist_id = ?
                """.trimIndent()
            ).use { ps ->
                ps.setLong(1, playlistId)
                ps.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) {
                            val dur = rs.getLong("duration_s")
                            val ms = rs.getLong("progress_ms")
                            if (dur > 0 && ms > 0 && (ms / (dur * 1000f)) >= VideoItem.WATCHED_FRACTION) {
                                add(rs.getLong("id"))
                            }
                        }
                    }
                }
            }
        }
        if (candidates.isEmpty()) return 0
        withDb { conn ->
            conn.prepareStatement("DELETE FROM playlist_entries WHERE id = ?").use { ps ->
                for (id in candidates) {
                    ps.setLong(1, id)
                    ps.executeUpdate()
                }
            }
        }
        playlistEvents.tryEmit(Unit)
        return candidates.size
    }

    fun removeAllFromPlaylist(playlistId: Long) {
        withDb { conn ->
            conn.prepareStatement("DELETE FROM playlist_entries WHERE playlist_id = ?").use { ps ->
                ps.setLong(1, playlistId)
                ps.executeUpdate()
            }
        }
        playlistEvents.tryEmit(Unit)
    }

    fun setPlaylistCover(playlistId: Long, thumbnailUrl: String?) {
        withDb { conn ->
            conn.prepareStatement("UPDATE playlists SET thumbnail_url = ? WHERE id = ?").use { ps ->
                ps.setNullableString(1, thumbnailUrl)
                ps.setLong(2, playlistId)
                ps.executeUpdate()
            }
        }
        playlistEvents.tryEmit(Unit)
    }

    fun playlistShareLink(playlistId: Long): String {
        val urls = withDb { conn ->
            conn.prepareStatement("SELECT url FROM playlist_entries WHERE playlist_id = ? ORDER BY position ASC LIMIT 50").use { ps ->
                ps.setLong(1, playlistId)
                ps.executeQuery().use { rs ->
                    buildList { while (rs.next()) add(rs.getString(1)) }
                }
            }
        }
        val ids = urls.mapNotNull(::extractYoutubeVideoId)
        return if (ids.isNotEmpty()) {
            "https://www.youtube.com/watch_videos?video_ids=${ids.joinToString(",")}"
        } else ""
    }

    fun isRemotePlaylistBookmarked(serviceId: Int, url: String): Boolean = withDb { conn ->
        conn.prepareStatement("SELECT 1 FROM remote_playlists WHERE service_id = ? AND url = ?").use { ps ->
            ps.setInt(1, serviceId)
            ps.setString(2, url)
            ps.executeQuery().use { it.next() }
        }
    }

    fun bookmarkRemotePlaylist(serviceId: Int, url: String, name: String, uploader: String?, thumbnailUrl: String?, count: Long) {
        withDb { conn ->
            conn.prepareStatement(
                "INSERT OR REPLACE INTO remote_playlists(service_id, url, name, uploader, thumbnail_url, stream_count) VALUES(?,?,?,?,?,?)"
            ).use { ps ->
                ps.setInt(1, serviceId)
                ps.setString(2, url)
                ps.setString(3, name)
                ps.setNullableString(4, uploader)
                ps.setNullableString(5, thumbnailUrl)
                ps.setLong(6, count)
                ps.executeUpdate()
            }
        }
        playlistEvents.tryEmit(Unit)
    }

    fun removeRemoteBookmarkById(id: Long) {
        withDb { conn ->
            conn.prepareStatement("DELETE FROM remote_playlists WHERE id = ?").use { ps ->
                ps.setLong(1, id)
                ps.executeUpdate()
            }
        }
        playlistEvents.tryEmit(Unit)
    }

    fun removeRemoteBookmarkByUrl(serviceId: Int, url: String) {
        withDb { conn ->
            conn.prepareStatement("DELETE FROM remote_playlists WHERE service_id = ? AND url = ?").use { ps ->
                ps.setInt(1, serviceId)
                ps.setString(2, url)
                ps.executeUpdate()
            }
        }
        playlistEvents.tryEmit(Unit)
    }

    fun observeLoved(): Flow<List<VideoItem>> = observeSignal(lovedEvents) {
        withDb { conn ->
            conn.prepareStatement(
                """
                SELECT s.*, ss.progress_ms, l.id AS loved_id
                FROM loved_videos l
                JOIN streams s ON s.service_id = l.service_id AND s.url = l.url
                LEFT JOIN stream_state ss ON ss.service_id = l.service_id AND ss.url = l.url
                ORDER BY l.loved_at_ms DESC
                """.trimIndent()
            ).use { ps ->
                ps.executeQuery().use { rs ->
                    buildList { while (rs.next()) add(rs.readVideoItem(localId = rs.getLong("loved_id"))) }
                }
            }
        }
    }

    fun observeIsLoved(url: String): Flow<Boolean> = observeSignal(lovedEvents) {
        withDb { conn ->
            conn.prepareStatement("SELECT 1 FROM loved_videos WHERE url = ? LIMIT 1").use { ps ->
                ps.setString(1, url)
                ps.executeQuery().use { it.next() }
            }
        }
    }

    fun toggleLoved(video: VideoItem): Boolean {
        upsertStream(video)
        val nowLoved = withDb { conn ->
            val exists = conn.prepareStatement("SELECT 1 FROM loved_videos WHERE url = ?").use { ps ->
                ps.setString(1, video.url)
                ps.executeQuery().use { it.next() }
            }
            if (exists) {
                conn.prepareStatement("DELETE FROM loved_videos WHERE url = ?").use { ps ->
                    ps.setString(1, video.url)
                    ps.executeUpdate()
                }
                false
            } else {
                conn.prepareStatement("INSERT OR REPLACE INTO loved_videos(service_id, url, loved_at_ms) VALUES(?,?,?)").use { ps ->
                    ps.setInt(1, video.serviceId)
                    ps.setString(2, video.url)
                    ps.setLong(3, System.currentTimeMillis())
                    ps.executeUpdate()
                }
                true
            }
        }
        lovedEvents.tryEmit(Unit)
        return nowLoved
    }

    fun removeLoved(video: VideoItem) {
        withDb { conn ->
            conn.prepareStatement("DELETE FROM loved_videos WHERE url = ?").use { ps ->
                ps.setString(1, video.url)
                ps.executeUpdate()
            }
        }
        lovedEvents.tryEmit(Unit)
    }

    fun clearLoved() {
        withDb { conn ->
            conn.createStatement().use { it.executeUpdate("DELETE FROM loved_videos") }
        }
        lovedEvents.tryEmit(Unit)
    }

    // endregion

    // region Reactions

    fun observeReaction(serviceId: Int, url: String): Flow<VideoReaction> = observeSignal(reactionEvents) {
        withDb { conn ->
            conn.prepareStatement("SELECT reaction FROM video_reactions WHERE service_id = ? AND url = ?").use { ps ->
                ps.setInt(1, serviceId)
                ps.setString(2, url)
                ps.executeQuery().use { rs ->
                    if (rs.next()) runCatching { VideoReaction.valueOf(rs.getString(1)) }.getOrDefault(VideoReaction.NONE) else VideoReaction.NONE
                }
            }
        }
    }

    fun setReaction(serviceId: Int, url: String, reaction: VideoReaction) {
        withDb { conn ->
            if (reaction == VideoReaction.NONE) {
                conn.prepareStatement("DELETE FROM video_reactions WHERE service_id = ? AND url = ?").use { ps ->
                    ps.setInt(1, serviceId)
                    ps.setString(2, url)
                    ps.executeUpdate()
                }
            } else {
                conn.prepareStatement(
                    "INSERT INTO video_reactions(service_id, url, reaction) VALUES(?,?,?) ON CONFLICT(service_id, url) DO UPDATE SET reaction = excluded.reaction"
                ).use { ps ->
                    ps.setInt(1, serviceId)
                    ps.setString(2, url)
                    ps.setString(3, reaction.name)
                    ps.executeUpdate()
                }
            }
        }
        reactionEvents.tryEmit(Unit)
    }

    // endregion

    // region Downloads

    fun observeDownloads(): Flow<List<StoredDownload>> = observeSignal(downloadEvents) {
        listDownloads()
    }

    fun listDownloads(): List<StoredDownload> = withDb { conn ->
        conn.prepareStatement("SELECT * FROM downloads ORDER BY created_at_ms DESC").use { ps ->
            ps.executeQuery().use { rs ->
                buildList { while (rs.next()) add(rs.readDownload()) }
            }
        }
    }

    fun upsertDownload(item: StoredDownload) {
        withDb { conn ->
            conn.prepareStatement(
                """
                INSERT INTO downloads(
                    id, name, kind, video_url, media_url, secondary_media_url, file_path,
                    status, progress, downloaded_bytes, total_bytes, error, created_at_ms
                ) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)
                ON CONFLICT(id) DO UPDATE SET
                    status = excluded.status,
                    progress = excluded.progress,
                    downloaded_bytes = excluded.downloaded_bytes,
                    total_bytes = excluded.total_bytes,
                    error = excluded.error
                """.trimIndent()
            ).use { ps ->
                ps.setString(1, item.id)
                ps.setString(2, item.name)
                ps.setString(3, item.kind.name)
                ps.setString(4, item.videoUrl)
                ps.setString(5, item.mediaUrl)
                ps.setNullableString(6, item.secondaryMediaUrl)
                ps.setString(7, item.filePath)
                ps.setString(8, item.status.name)
                if (item.progress == null) ps.setNull(9, java.sql.Types.REAL) else ps.setFloat(9, item.progress)
                ps.setLong(10, item.downloadedBytes)
                ps.setLong(11, item.totalBytes)
                ps.setNullableString(12, item.error)
                ps.setLong(13, System.currentTimeMillis())
                ps.executeUpdate()
            }
        }
        downloadEvents.tryEmit(Unit)
    }

    fun deleteDownloadRecord(id: String) {
        withDb { conn ->
            conn.prepareStatement("DELETE FROM downloads WHERE id = ?").use { ps ->
                ps.setString(1, id)
                ps.executeUpdate()
            }
        }
        downloadEvents.tryEmit(Unit)
    }

    // endregion

    fun close() {
        synchronized(dbLock) {
            runCatching { connection.close() }
        }
    }

    private fun PreparedStatement.setNullableString(index: Int, value: String?) {
        if (value == null) setNull(index, java.sql.Types.VARCHAR) else setString(index, value)
    }

    private fun PreparedStatement.setNullableLong(index: Int, value: Long?) {
        if (value == null) setNull(index, java.sql.Types.INTEGER) else setLong(index, value)
    }

    private fun ResultSet.readVideoItem(localId: Long = -1L): VideoItem {
        val dur = getLong("duration_s")
        val progressMs = runCatching { getObject("progress_ms")?.let { (it as Number).toLong() } ?: 0L }.getOrDefault(0L)
        val frac = if (dur > 0 && progressMs > 0) (progressMs / (dur * 1000f)).coerceIn(0f, 1f) else 0f
        return VideoItem(
            serviceId = getInt("service_id"),
            url = getString("url"),
            title = getString("title"),
            channelName = getString("uploader_name"),
            channelUrl = getString("uploader_url"),
            channelAvatarUrl = getString("uploader_avatar_url"),
            thumbnailUrl = getString("thumbnail_url"),
            durationSeconds = dur,
            viewCount = getLong("view_count"),
            uploadedAt = getObject("uploaded_at_ms")?.let { Instant.ofEpochMilli((it as Number).toLong()) },
            uploadedText = getString("uploaded_text"),
            streamType = runCatching { StreamType.valueOf(getString("stream_type")) }.getOrDefault(StreamType.VIDEO_STREAM),
            isShort = getInt("is_short") != 0,
            progress = frac,
            playbackPositionSeconds = if (progressMs > 0) maxOf(1L, progressMs / 1000L) else 0L,
            localId = localId
        )
    }

    private fun ResultSet.readChannel(): Channel = Channel(
        id = getLong("id"),
        serviceId = getInt("service_id"),
        url = getString("url"),
        name = getString("name"),
        avatarUrl = getString("avatar_url"),
        subscriberCount = getLong("subscriber_count"),
        notify = getInt("notify") != 0
    )

    private fun ResultSet.readDownload(): StoredDownload = StoredDownload(
        id = getString("id"),
        name = getString("name"),
        kind = runCatching { DownloadKind.valueOf(getString("kind")) }.getOrDefault(DownloadKind.VIDEO),
        videoUrl = getString("video_url"),
        mediaUrl = getString("media_url"),
        secondaryMediaUrl = getString("secondary_media_url"),
        filePath = getString("file_path"),
        status = runCatching { DownloadStatus.valueOf(getString("status")) }.getOrDefault(DownloadStatus.FAILED),
        progress = getObject("progress")?.let { (it as Number).toFloat() },
        downloadedBytes = getLong("downloaded_bytes"),
        totalBytes = getLong("total_bytes"),
        error = getString("error")
    )

    private companion object {
        val YT_ID_REGEX = Regex("""(?:[?&]v=|youtu\.be/|/(?:shorts|live)/)([A-Za-z0-9_-]{11})""")
        fun extractYoutubeVideoId(url: String): String? = YT_ID_REGEX.find(url)?.groupValues?.getOrNull(1)
    }
}
