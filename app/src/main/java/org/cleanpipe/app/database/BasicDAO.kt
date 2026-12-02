/*
 * SPDX-FileCopyrightText: 2017-2022 NewPipe contributors <https://newpipe.net>
 * SPDX-FileCopyrightText: 2025 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.cleanpipe.app.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BasicDAO<Entity> {

    /* Inserts */
    @Insert
    fun insert(entity: Entity): Long

    @Insert
    fun insertAll(entities: Collection<Entity>): List<Long>

    /* Searches */
    fun getAll(): Flow<List<Entity>>

    fun listByService(serviceId: Int): Flow<List<Entity>>

    /* Deletes */
    @Delete
    fun delete(entity: Entity)

    fun deleteAll(): Int

    /* Updates */
    @Update
    fun update(entity: Entity): Int

    @Update
    fun update(entities: Collection<Entity>)
}
