package org.cleanpipe.app.streams.io

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel

class FileStreamSAF
@Throws(IOException::class)
constructor(
    contentResolver: ContentResolver,
    fileUri: Uri
) : SharpStream() {
    private val file: ParcelFileDescriptor = contentResolver.openFileDescriptor(fileUri, "rw")
        ?: throw IOException("Cannot get the ParcelFileDescriptor for $fileUri")
    private val inputStream = FileInputStream(file.fileDescriptor)
    private val outputStream = FileOutputStream(file.fileDescriptor)
    private val channel: FileChannel = outputStream.channel
    private var disposed = false

    @Throws(IOException::class)
    override fun read(): Int = inputStream.read()

    @Throws(IOException::class)
    override fun read(buffer: ByteArray): Int = inputStream.read(buffer)

    @Throws(IOException::class)
    override fun read(buffer: ByteArray, offset: Int, count: Int): Int = inputStream.read(buffer, offset, count)

    @Throws(IOException::class)
    override fun skip(amount: Long): Long = inputStream.skip(amount)

    override fun available(): Long {
        return try {
            inputStream.available().toLong()
        } catch (_: IOException) {
            0
        }
    }

    @Throws(IOException::class)
    override fun rewind() {
        seek(0)
    }

    override fun close() {
        try {
            disposed = true
            file.close()
            inputStream.close()
            outputStream.close()
            channel.close()
        } catch (e: IOException) {
            Log.e("FileStreamSAF", "close() error", e)
        }
    }

    override fun isClosed(): Boolean = disposed

    override fun canRewind(): Boolean = true

    override fun canRead(): Boolean = true

    override fun canWrite(): Boolean = true

    override fun canSetLength(): Boolean = true

    override fun canSeek(): Boolean = true

    @Throws(IOException::class)
    override fun write(value: Byte) {
        outputStream.write(value.toInt())
    }

    @Throws(IOException::class)
    override fun write(buffer: ByteArray) {
        outputStream.write(buffer)
    }

    @Throws(IOException::class)
    override fun write(buffer: ByteArray, offset: Int, count: Int) {
        outputStream.write(buffer, offset, count)
    }

    @Throws(IOException::class)
    override fun setLength(length: Long) {
        channel.truncate(length)
    }

    @Throws(IOException::class)
    override fun seek(offset: Long) {
        channel.position(offset)
    }

    @Throws(IOException::class)
    override fun length(): Long = channel.size()
}
