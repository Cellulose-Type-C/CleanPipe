package org.cleanpipe.app.download

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.util.Log
import androidx.core.content.edit
import java.io.File
import org.cleanpipe.app.streams.io.StoredFileHelper
import org.cleanpipe.ui.downloads.DownloadKind
import org.cleanpipe.ui.downloads.DownloadStatus
import org.json.JSONArray
import org.json.JSONObject

internal class DownloadRecordStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {
    private val appContext = context.applicationContext

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_DOWNLOADS (
                $COL_ID TEXT PRIMARY KEY,
                $COL_TITLE TEXT NOT NULL,
                $COL_SOURCE_URL TEXT NOT NULL,
                $COL_STREAM_URLS TEXT NOT NULL,
                $COL_STORAGE_URI TEXT NOT NULL,
                $COL_STORAGE_PARENT_URI TEXT,
                $COL_MIME_TYPE TEXT NOT NULL,
                $COL_KIND TEXT NOT NULL,
                $COL_ALGORITHM TEXT,
                $COL_ALGORITHM_ARGS TEXT NOT NULL,
                $COL_METADATA TEXT,
                $COL_STATUS TEXT NOT NULL,
                $COL_BYTES_DONE INTEGER NOT NULL,
                $COL_BYTES_TOTAL INTEGER NOT NULL,
                $COL_UNKNOWN_LENGTH INTEGER NOT NULL,
                $COL_ERROR_CODE INTEGER NOT NULL,
                $COL_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun loadAll(): List<DownloadRecord> {
        migrateLegacyFinishedMissionsIfNeeded()

        val result = mutableListOf<DownloadRecord>()
        readableDatabase.query(
            TABLE_DOWNLOADS,
            null,
            null,
            null,
            null,
            null,
            "$COL_CREATED_AT DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(cursor.getColumnIndexOrThrow(COL_ID))
                val title = cursor.getString(cursor.getColumnIndexOrThrow(COL_TITLE))
                val sourceUrl = cursor.getString(cursor.getColumnIndexOrThrow(COL_SOURCE_URL))
                val streamUrls = decodeStringList(
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_STREAM_URLS))
                )
                val storageUri = cursor.getString(cursor.getColumnIndexOrThrow(COL_STORAGE_URI))
                val storageParentUri =
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_STORAGE_PARENT_URI))
                val mimeType = cursor.getString(cursor.getColumnIndexOrThrow(COL_MIME_TYPE))
                val kind = runCatching {
                    DownloadKind.valueOf(cursor.getString(cursor.getColumnIndexOrThrow(COL_KIND)))
                }.getOrDefault(DownloadKind.VIDEO)
                val algorithm = cursor.getString(cursor.getColumnIndexOrThrow(COL_ALGORITHM))
                val algorithmArgs = decodeStringList(
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_ALGORITHM_ARGS))
                )
                val metadata = cursor.getString(cursor.getColumnIndexOrThrow(COL_METADATA))
                    ?.let(::decodeMetadata)
                val status = runCatching {
                    DownloadStatus.valueOf(
                        cursor.getString(cursor.getColumnIndexOrThrow(COL_STATUS))
                    )
                }.getOrDefault(DownloadStatus.FAILED)
                val bytesDone = cursor.getLong(cursor.getColumnIndexOrThrow(COL_BYTES_DONE))
                val bytesTotal = cursor.getLong(cursor.getColumnIndexOrThrow(COL_BYTES_TOTAL))
                val unknownLength =
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_UNKNOWN_LENGTH)) != 0
                val errorCode = cursor.getInt(cursor.getColumnIndexOrThrow(COL_ERROR_CODE))
                val createdAtMs = cursor.getLong(cursor.getColumnIndexOrThrow(COL_CREATED_AT))

                result.add(
                    DownloadRecord(
                        id = id,
                        title = title,
                        sourceUrl = sourceUrl,
                        streamUrls = streamUrls,
                        storageUri = storageUri,
                        storageParentUri = storageParentUri,
                        mimeType = mimeType,
                        kind = kind,
                        algorithm = algorithm,
                        algorithmArgs = algorithmArgs,
                        metadata = metadata,
                        status = status,
                        bytesDone = bytesDone,
                        bytesTotal = bytesTotal,
                        unknownLength = unknownLength,
                        errorCode = errorCode,
                        createdAtMs = createdAtMs
                    )
                )
            }
        }
        return result
    }

    fun upsert(record: DownloadRecord) {
        val values = ContentValues().apply {
            put(COL_ID, record.id)
            put(COL_TITLE, record.title)
            put(COL_SOURCE_URL, record.sourceUrl)
            put(COL_STREAM_URLS, encodeStringList(record.streamUrls))
            put(COL_STORAGE_URI, record.storageUri)
            put(COL_STORAGE_PARENT_URI, record.storageParentUri)
            put(COL_MIME_TYPE, record.mimeType)
            put(COL_KIND, record.kind.name)
            put(COL_ALGORITHM, record.algorithm)
            put(COL_ALGORITHM_ARGS, encodeStringList(record.algorithmArgs))
            put(COL_METADATA, record.metadata?.let(::encodeMetadata))
            put(COL_STATUS, record.status.name)
            put(COL_BYTES_DONE, record.bytesDone)
            put(COL_BYTES_TOTAL, record.bytesTotal)
            put(COL_UNKNOWN_LENGTH, if (record.unknownLength) 1 else 0)
            put(COL_ERROR_CODE, record.errorCode)
            put(COL_CREATED_AT, record.createdAtMs)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_DOWNLOADS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun delete(id: String) {
        writableDatabase.delete(TABLE_DOWNLOADS, "$COL_ID = ?", arrayOf(id))
    }

    private fun migrateLegacyFinishedMissionsIfNeeded() {
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_MIGRATED_LEGACY_DB, false)) {
            return
        }

        val legacyDbFile: File = appContext.getDatabasePath(LEGACY_DATABASE_NAME)
        if (!legacyDbFile.exists()) {
            prefs.edit { putBoolean(KEY_MIGRATED_LEGACY_DB, true) }
            return
        }

        try {
            SQLiteDatabase.openDatabase(
                legacyDbFile.path,
                null,
                SQLiteDatabase.OPEN_READONLY
            ).use { legacyDb ->
                val hasTable = legacyDb.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name=?",
                    arrayOf(LEGACY_FINISHED_TABLE)
                ).use { it.moveToFirst() }
                if (!hasTable) {
                    prefs.edit { putBoolean(KEY_MIGRATED_LEGACY_DB, true) }
                    return
                }

                legacyDb.query(
                    LEGACY_FINISHED_TABLE,
                    null,
                    null,
                    null,
                    null,
                    null,
                    "timestamp ASC"
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val path = cursor.getString(cursor.getColumnIndexOrThrow("path")) ?: continue
                        val source = cursor.getString(cursor.getColumnIndexOrThrow("url")) ?: ""
                        val done = cursor.getLong(cursor.getColumnIndexOrThrow("bytes_downloaded"))
                        val timestamp = cursor.getLong(cursor.getColumnIndexOrThrow("timestamp"))
                        val legacyKind = cursor.getString(cursor.getColumnIndexOrThrow("kind")) ?: "v"

                        val uri = runCatching { Uri.parse(path) }.getOrNull() ?: continue
                        val title = runCatching {
                            StoredFileHelper(appContext, null, uri, null).name
                        }.getOrNull()
                            ?: uri.lastPathSegment
                            ?: "Download"

                        val kind = when (legacyKind) {
                            "a" -> DownloadKind.AUDIO
                            "s" -> DownloadKind.SUBTITLES
                            else -> DownloadKind.VIDEO
                        }

                        val record = DownloadRecord(
                            id = "legacy_${timestamp}_${path.hashCode()}",
                            title = title,
                            sourceUrl = source,
                            streamUrls = emptyList(),
                            storageUri = path,
                            storageParentUri = null,
                            mimeType = StoredFileHelper.DEFAULT_MIME,
                            kind = kind,
                            algorithm = null,
                            algorithmArgs = emptyList(),
                            metadata = null,
                            status = DownloadStatus.COMPLETED,
                            bytesDone = done,
                            bytesTotal = done,
                            unknownLength = false,
                            errorCode = DownloadErrorCode.ERROR_NOTHING,
                            createdAtMs = timestamp
                        )
                        upsert(record)
                    }
                }
            }
            prefs.edit { putBoolean(KEY_MIGRATED_LEGACY_DB, true) }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to migrate legacy downloads.db", e)
        }
    }

    private fun encodeStringList(items: List<String>): String {
        val array = JSONArray()
        items.forEach(array::put)
        return array.toString()
    }

    private fun decodeStringList(raw: String): List<String> {
        val array = JSONArray(raw)
        return List(array.length()) { idx -> array.getString(idx) }
    }

    private fun encodeMetadata(meta: DownloadStreamMetadata): String {
        return JSONObject()
            .put("url", meta.url)
            .put("category", meta.category)
            .put("uploaderName", meta.uploaderName)
            .put("title", meta.title)
            .put("uploadDateIso", meta.uploadDateIso)
            .toString()
    }

    private fun decodeMetadata(raw: String): DownloadStreamMetadata? {
        return runCatching {
            val obj = JSONObject(raw)
            DownloadStreamMetadata(
                url = obj.optString("url"),
                category = obj.optString("category"),
                uploaderName = obj.optString("uploaderName"),
                title = obj.optString("title"),
                uploadDateIso = obj.optString("uploadDateIso").takeIf { it.isNotBlank() }
            )
        }.getOrNull()
    }

    companion object {
        private const val TAG = "DownloadRecordStore"
        private const val DATABASE_NAME = "downloads_v2.db"
        private const val DATABASE_VERSION = 1
        private const val TABLE_DOWNLOADS = "downloads"

        private const val LEGACY_DATABASE_NAME = "downloads.db"
        private const val LEGACY_FINISHED_TABLE = "finished_missions"
        private const val PREFS_NAME = "cleanpipe_downloads"
        private const val KEY_MIGRATED_LEGACY_DB = "migrated_legacy_downloads_v1"

        private const val COL_ID = "id"
        private const val COL_TITLE = "title"
        private const val COL_SOURCE_URL = "source_url"
        private const val COL_STREAM_URLS = "stream_urls"
        private const val COL_STORAGE_URI = "storage_uri"
        private const val COL_STORAGE_PARENT_URI = "storage_parent_uri"
        private const val COL_MIME_TYPE = "mime_type"
        private const val COL_KIND = "kind"
        private const val COL_ALGORITHM = "algorithm"
        private const val COL_ALGORITHM_ARGS = "algorithm_args"
        private const val COL_METADATA = "metadata"
        private const val COL_STATUS = "status"
        private const val COL_BYTES_DONE = "bytes_done"
        private const val COL_BYTES_TOTAL = "bytes_total"
        private const val COL_UNKNOWN_LENGTH = "unknown_length"
        private const val COL_ERROR_CODE = "error_code"
        private const val COL_CREATED_AT = "created_at"
    }
}
