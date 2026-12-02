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

    @JvmStatic
    @Throws(IOException::class)
    fun extractFileFromZip(zipFile: StoredFileHelper, nameInZip: String, path: Path): Boolean = extractFileFromZip(zipFile, nameInZip) { input ->
        Files.copy(input, path, StandardCopyOption.REPLACE_EXISTING)
    }

    @JvmStatic
    @Throws(IOException::class)
    fun extractFileFromZip(
        zipFile: StoredFileHelper,
        nameInZip: String,
        streamConsumer: InputStreamConsumer
    ): Boolean {
        ZipInputStream(BufferedInputStream(SharpInputStream(zipFile.stream))).use { inZip ->
            var ze: ZipEntry? = inZip.nextEntry
            while (ze != null) {
                if (ze.name == nameInZip) {
                    streamConsumer.acceptStream(inZip)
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
            while (ze != null) {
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
}
