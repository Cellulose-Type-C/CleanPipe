/*
 * SPDX-FileCopyrightText: 2017-2024 NewPipe contributors <https://newpipe.net>
 * SPDX-FileCopyrightText: 2025 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.cleanpipe.app.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import org.cleanpipe.app.database.feed.dao.FeedDAO
import org.cleanpipe.app.database.feed.dao.FeedGroupDAO
import org.cleanpipe.app.database.feed.model.FeedEntity
import org.cleanpipe.app.database.feed.model.FeedGroupEntity
import org.cleanpipe.app.database.feed.model.FeedGroupSubscriptionEntity
import org.cleanpipe.app.database.feed.model.FeedLastUpdatedEntity
import org.cleanpipe.app.database.history.dao.SearchHistoryDAO
import org.cleanpipe.app.database.history.dao.StreamHistoryDAO
import org.cleanpipe.app.database.history.model.SearchHistoryEntry
import org.cleanpipe.app.database.history.model.StreamHistoryEntity
import org.cleanpipe.app.database.playlist.dao.PlaylistDAO
import org.cleanpipe.app.database.playlist.dao.PlaylistRemoteDAO
import org.cleanpipe.app.database.playlist.dao.PlaylistStreamDAO
import org.cleanpipe.app.database.playlist.model.PlaylistEntity
import org.cleanpipe.app.database.playlist.model.PlaylistRemoteEntity
import org.cleanpipe.app.database.playlist.model.PlaylistStreamEntity
import org.cleanpipe.app.database.stream.dao.StreamDAO
import org.cleanpipe.app.database.stream.dao.StreamStateDAO
import org.cleanpipe.app.database.stream.model.StreamEntity
import org.cleanpipe.app.database.stream.model.StreamStateEntity
import org.cleanpipe.app.database.subscription.SubscriptionDAO
import org.cleanpipe.app.database.subscription.SubscriptionEntity

@TypeConverters(Converters::class)
@Database(
    version = Migrations.DB_VER_10,
    entities = [
        SubscriptionEntity::class,
        SearchHistoryEntry::class,
        StreamEntity::class,
        StreamHistoryEntity::class,
        StreamStateEntity::class,
        PlaylistEntity::class,
        PlaylistStreamEntity::class,
        PlaylistRemoteEntity::class,
        FeedEntity::class,
        FeedGroupEntity::class,
        FeedGroupSubscriptionEntity::class,
        FeedLastUpdatedEntity::class
    ]
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun feedDAO(): FeedDAO
    abstract fun feedGroupDAO(): FeedGroupDAO
    abstract fun playlistDAO(): PlaylistDAO
    abstract fun playlistRemoteDAO(): PlaylistRemoteDAO
    abstract fun playlistStreamDAO(): PlaylistStreamDAO
    abstract fun searchHistoryDAO(): SearchHistoryDAO
    abstract fun streamDAO(): StreamDAO
    abstract fun streamHistoryDAO(): StreamHistoryDAO
    abstract fun streamStateDAO(): StreamStateDAO
    abstract fun subscriptionDAO(): SubscriptionDAO

    companion object {
        const val DATABASE_NAME: String = "newpipe.db"
    }
}
