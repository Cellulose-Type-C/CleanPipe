package org.cleanpipe.app.settings.export

import android.content.SharedPreferences
import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonParserException
import com.grack.nanojson.JsonWriter
import java.io.FileNotFoundException
import java.io.IOException
import java.io.ObjectOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipOutputStream
import kotlin.io.path.createParentDirectories
import kotlin.io.path.deleteIfExists
import org.cleanpipe.app.streams.io.SharpOutputStream
import org.cleanpipe.app.streams.io.StoredFileHelper
import org.cleanpipe.app.util.ZipHelper

class ImportExportManager(private val fileLocator: BackupFileLocator) {
    companion object {
        const val TAG = "ImportExportManager"

        /** A preferences entry of a backup is small; anything bigger is not a backup. */
        private const val MAX_PREFS_ENTRY_BYTES = 4L * 1024 * 1024

        /** Generous bound for a database backup; stops a zip bomb filling the device. */
        private const val MAX_DB_ENTRY_BYTES = 512L * 1024 * 1024

        private val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.UTF_8)
    }

    /**
     * Exports given [SharedPreferences] to the file in given outputPath.
     * It also creates the file.
     */
    @Throws(Exception::class)
    fun exportDatabase(preferences: SharedPreferences, file: StoredFileHelper) {
        // truncate the file before writing to it, otherwise if the new content is smaller than the
        // previous file size, the file will retain part of the previous content and be corrupted
        ZipOutputStream(SharpOutputStream(file.openAndTruncateStream()).buffered()).use { outZip ->
            // add the database
            val name = BackupFileLocator.FILE_NAME_DB
            ZipHelper.addFileToZip(outZip, name, fileLocator.db)

            // add the legacy vulnerable serialized preferences (will be removed in the future)
            ZipHelper.addFileToZip(
                outZip,
                BackupFileLocator.FILE_NAME_SERIALIZED_PREFS
            ) { byteOutput ->
                ObjectOutputStream(byteOutput).use { output ->
                    output.writeObject(preferences.all)
                    output.flush()
                }
            }

            // add the JSON preferences
            ZipHelper.addFileToZip(
                outZip,
                BackupFileLocator.FILE_NAME_JSON_PREFS
            ) { byteOutput ->
                JsonWriter
                    .indent("")
                    .on(byteOutput)
                    .`object`(preferences.all)
                    .done()
            }
        }
    }

    /**
     * Tries to create database directory if it does not exist.
     */
    @Throws(IOException::class)
    fun ensureDbDirectoryExists() {
        fileLocator.db.createParentDirectories()
    }

    /**
     * Extracts the database from the given file to the app's database directory.
     * The current app's database will be overwritten.
     * @param file the .zip file to extract the database from
     * @return true if the database was successfully extracted, false otherwise
     */
    fun extractDb(file: StoredFileHelper): Boolean {
        val name = BackupFileLocator.FILE_NAME_DB
        // Bounded and atomic: an oversized or non-SQLite entry is rejected without ever
        // touching the live database file.
        val success = ZipHelper.extractFileFromZip(
            file,
            name,
            fileLocator.db,
            MAX_DB_ENTRY_BYTES,
            ::hasSqliteHeader
        )

        if (success) {
            fileLocator.dbJournal.deleteIfExists()
            fileLocator.dbWal.deleteIfExists()
            fileLocator.dbShm.deleteIfExists()
        }

        return success
    }

    private fun hasSqliteHeader(path: Path): Boolean = runCatching {
        Files.newInputStream(path).use { input ->
            val header = ByteArray(SQLITE_HEADER.size)
            var read = 0
            while (read < header.size) {
                val n = input.read(header, read, header.size - read)
                if (n == -1) break
                read += n
            }
            read == header.size && header.contentEquals(SQLITE_HEADER)
        }
    }.getOrDefault(false)

    @Deprecated(
        "Serializing preferences with Java's ObjectOutputStream is vulnerable to injections",
        replaceWith = ReplaceWith("exportHasJsonPrefs")
    )
    fun exportHasSerializedPrefs(zipFile: StoredFileHelper): Boolean {
        return ZipHelper.zipContainsFile(zipFile, BackupFileLocator.FILE_NAME_SERIALIZED_PREFS)
    }

    fun exportHasJsonPrefs(zipFile: StoredFileHelper): Boolean {
        return ZipHelper.zipContainsFile(zipFile, BackupFileLocator.FILE_NAME_JSON_PREFS)
    }

    /**
     * Remove all shared preferences from the app and load the preferences supplied to the manager.
     */
    @Deprecated(
        "Serializing preferences with Java's ObjectOutputStream is vulnerable to injections",
        replaceWith = ReplaceWith("loadJsonPrefs")
    )
    @Throws(IOException::class, ClassNotFoundException::class)
    fun loadSerializedPrefs(zipFile: StoredFileHelper, preferences: SharedPreferences) {
        ZipHelper.extractFileFromZip(
            zipFile,
            BackupFileLocator.FILE_NAME_SERIALIZED_PREFS,
            MAX_PREFS_ENTRY_BYTES
        ) { input ->
            PreferencesObjectInputStream(input).use { stream ->
                val entries = stream.readObject() as? Map<*, *>
                    ?: throw IOException("Serialized preferences are not a map")

                // Validate everything before touching the live preferences: an entry with
                // an unknown key, a wrong type, or a non-String key/set member is dropped,
                // never half-applied.
                val validated = validatedEntries(entries, preferences)
                commitValidatedPrefs(preferences, validated)
            }
        }.let { fileExists ->
            if (!fileExists) {
                throw FileNotFoundException(BackupFileLocator.FILE_NAME_SERIALIZED_PREFS)
            }
        }
    }

    /**
     * Remove all shared preferences from the app and load the preferences supplied to the manager.
     */
    @Throws(IOException::class, JsonParserException::class)
    fun loadJsonPrefs(zipFile: StoredFileHelper, preferences: SharedPreferences) {
        ZipHelper.extractFileFromZip(
            zipFile,
            BackupFileLocator.FILE_NAME_JSON_PREFS,
            MAX_PREFS_ENTRY_BYTES
        ) { input ->
            val jsonObject = JsonParser.`object`().from(input)

            val entries = LinkedHashMap<String, Any?>()
            for ((key, value) in jsonObject) {
                entries[key] = when (value) {
                    is JsonArray -> value.mapNotNull { e -> e as? String }.toSet()
                    else -> value
                }
            }

            val validated = validatedEntries(entries, preferences)
            commitValidatedPrefs(preferences, validated)
        }.let { fileExists ->
            if (!fileExists) {
                throw FileNotFoundException(BackupFileLocator.FILE_NAME_JSON_PREFS)
            }
        }
    }

    /**
     * The entries of a backup that may be restored: known preference keys (see
     * [BackupPrefValidation]) whose value has the type the app reads that key with.
     * Unknown keys, unsupported types, and type mismatches are dropped — a crafted
     * backup can then neither hijack unrelated settings nor type-confuse a reader
     * into crashing on every launch.
     */
    private fun validatedEntries(
        entries: Map<*, *>,
        preferences: SharedPreferences
    ): Map<String, Any> {
        val validated = LinkedHashMap<String, Any>()
        for ((keyAny, value) in entries) {
            val key = keyAny as? String ?: continue
            if (key !in BackupPrefValidation.allowedKeys || value == null) continue
            val type = BackupPrefValidation.typeOf(value) ?: continue
            if (type != BackupPrefValidation.expectedType(key, preferences)) continue
            when (value) {
                is Boolean, is Int, is Long, is Float, is String -> validated[key] = value

                is Set<*> -> {
                    // Only sets of strings exist as preferences; anything else is dropped.
                    if (value.all { it is String }) {
                        @Suppress("UNCHECKED_CAST")
                        validated[key] = value as Set<String>
                    }
                }

                else -> Unit
            }
        }
        return validated
    }

    private fun commitValidatedPrefs(preferences: SharedPreferences, validated: Map<String, Any>) {
        val editor = preferences.edit()
        editor.clear()

        for ((key, value) in validated) {
            when (value) {
                is Boolean -> editor.putBoolean(key, value)

                is Float -> editor.putFloat(key, value)

                is Int -> editor.putInt(key, value)

                is Long -> editor.putLong(key, value)

                is String -> editor.putString(key, value)

                is Set<*> -> {
                    @Suppress("UNCHECKED_CAST")
                    editor.putStringSet(key, value as Set<String>)
                }

                else -> Unit
            }
        }

        if (!editor.commit()) {
            throw IOException("Unable to commit restored preferences")
        }
    }
}
