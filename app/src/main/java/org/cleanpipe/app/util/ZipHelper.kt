/*
 * SPDX-FileCopyrightText: 2018-2026 NewPipe contributors <https://newpipe.net>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package org.cleanpipe.app.util

import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.cleanpipe.app.streams.io.SharpInputStream
import org.cleanpipe.app.streams.io.StoredFileHelper

object ZipHelper {
    fun interface InputStreamConsumer {
        @Throws(IOException::class)
        fun acceptStream(inputStream: InputStream)
    }

    fun interface OutputStreamConsumer {
        @Throws(IOException::class)
        fun acceptStream(outputStream: OutputStream)
    }

    @JvmStatic
    @Throws(IOException::class)
    fun addFileToZip(outZip: ZipOutputStream, nameInZip: String, path: Path) {
        Files.newInputStream(path).use { inputStream ->
            addFileToZip(outZip, nameInZip, inputStream)
        }
    }

    @JvmStatic
    @Throws(IOException::class)
    fun addFileToZip(outZip: ZipOutputStream, nameInZip: String, streamConsumer: OutputStreamConsumer) {
        val bytes = ByteArrayOutputStream().use { byteOutput ->
            streamConsumer.acceptStream(byteOutput)
            byteOutput.toByteArray()
        }
        ByteArrayInputStream(bytes).use { byteInput ->
            addFileToZip(outZip, nameInZip, byteInput)
        }
    }

    private fun addFileToZip(outZip: ZipOutputStream, nameInZip: String, inputStream: InputStream) {
        outZip.putNextEntry(ZipEntry(nameInZip))
        inputStream.transferTo(outZip)
    }

    /**
     * Extracts [nameInZip] to [path] atomically: the content lands in a temp file in the
     * same directory first (bounded to [maxBytes]), is checked by [validator], and only
     * then replaces [path]. A rejected entry (missing, oversized, invalid) therefore
     * never leaves a truncated file at the target — the previous file stays intact.
     *
     * @return false when the entry is absent or [validator] rejects it
     * @throws IOException when the entry exceeds [maxBytes] or reading/writing fails
     */
    @JvmStatic
    @Throws(IOException::class)
    fun extractFileFromZip(
        zipFile: StoredFileHelper,
        nameInZip: String,
        path: Path,
        maxBytes: Long,
        validator: (Path) -> Boolean = { true }
    ): Boolean {
        val dir = path.toAbsolutePath().parent ?: path.parent
        val temp = Files.createTempFile(dir, "backup_extract_", ".tmp")
        try {
            val found = extractFileFromZip(zipFile, nameInZip, maxBytes) { input ->
                Files.newOutputStream(temp).use { out -> input.transferTo(out) }
            }
            if (!found || !validator(temp)) {
                return false
            }
            try {
                Files.move(
                    temp,
                    path,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: IOException) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING)
            }
            return true
        } finally {
            runCatching { Files.deleteIfExists(temp) }
        }
    }

    @JvmStatic
    @Throws(IOException::class)
    fun extractFileFromZip(zipFile: StoredFileHelper, nameInZip: String, path: Path): Boolean = extractFileFromZip(zipFile, nameInZip, path, DEFAULT_MAX_ENTRY_BYTES)

    @JvmStatic
    @Throws(IOException::class)
    fun extractFileFromZip(
        zipFile: StoredFileHelper,
        nameInZip: String,
        streamConsumer: InputStreamConsumer
    ): Boolean = extractFileFromZip(zipFile, nameInZip, DEFAULT_MAX_ENTRY_BYTES, streamConsumer)

    /**
     * Streams [nameInZip] to [streamConsumer], refusing entries over [maxBytes] and
     * archives with more than [MAX_ENTRIES] entries: backup zips are user-supplied files,
     * and an unbounded entry is a disk-fill/OOM vector.
     */
    @JvmStatic
    @Throws(IOException::class)
    fun extractFileFromZip(
        zipFile: StoredFileHelper,
        nameInZip: String,
        maxBytes: Long,
        streamConsumer: InputStreamConsumer
    ): Boolean {
        ZipInputStream(BufferedInputStream(SharpInputStream(zipFile.stream))).use { inZip ->
            var ze: ZipEntry? = inZip.nextEntry
            var scanned = 0
            while (ze != null) {
                if (++scanned > MAX_ENTRIES) {
                    throw IOException("Backup archive has too many entries")
                }
                if (ze.name == nameInZip) {
                    streamConsumer.acceptStream(LimitedInputStream(inZip, maxBytes))
                    return true
                }
                ze = inZip.nextEntry
            }
            return false
        }
    }

    @JvmStatic
    @Throws(Exception::class)
    fun zipContainsFile(zipFile: StoredFileHelper, fileInZip: String): Boolean {
        ZipInputStream(BufferedInputStream(SharpInputStream(zipFile.stream))).use { inZip ->
            var ze: ZipEntry? = inZip.nextEntry
            var scanned = 0
            while (ze != null) {
                if (++scanned > MAX_ENTRIES) {
                    throw IOException("Backup archive has too many entries")
                }
                if (ze.name == fileInZip) {
                    return true
                }
                ze = inZip.nextEntry
            }
            return false
        }
    }

    @JvmStatic
    fun isValidZipFile(file: StoredFileHelper): Boolean = try {
        ZipInputStream(BufferedInputStream(SharpInputStream(file.stream))).use { true }
    } catch (_: IOException) {
        false
    }

    /** Entries a backup archive may contain (a real one has three). */
    const val MAX_ENTRIES = 1024

    /** Default per-entry size cap when a caller does not state its own. */
    const val DEFAULT_MAX_ENTRY_BYTES = 64L * 1024 * 1024

    /** Fails reads that produce more than [maxBytes] bytes in total. */
    private class LimitedInputStream(
        private val delegate: InputStream,
        private val maxBytes: Long
    ) : InputStream() {
        private var remaining = maxBytes

        override fun read(): Int {
            val b = ByteArray(1)
            return if (read(b, 0, 1) == -1) -1 else b[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (remaining <= 0L) {
                // One probe byte past the limit decides between a clean EOF exactly at
                // the cap and an oversized entry.
                val probe = delegate.read()
                if (probe == -1) return -1
                throw IOException("Backup entry exceeds the size limit")
            }
            val allowed = minOf(len.toLong(), remaining).toInt()
            val read = delegate.read(b, off, allowed)
            if (read > 0) {
                remaining -= read
            }
            return read
        }

        override fun close() = delegate.close()
    }
}
