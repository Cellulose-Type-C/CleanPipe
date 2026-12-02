package org.cleanpipe.app.streams.io

import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.RandomAccessFile

class FileStream : SharpStream {
    @JvmField
    var source: RandomAccessFile?

    @Throws(FileNotFoundException::class)
    constructor(target: File) {
        source = RandomAccessFile(target, "rw")
    }

    @Throws(FileNotFoundException::class)
    constructor(path: String) {
        source = RandomAccessFile(path, "rw")
    }

    private fun requireSource(): RandomAccessFile {
        return source ?: throw IOException("FileStream is closed")
    }

    @Throws(IOException::class)
    override fun read(): Int = requireSource().read()

    @Throws(IOException::class)
    override fun read(buffer: ByteArray): Int = requireSource().read(buffer)

    @Throws(IOException::class)
    override fun read(buffer: ByteArray, offset: Int, count: Int): Int = requireSource().read(buffer, offset, count)

    @Throws(IOException::class)
    override fun skip(amount: Long): Long = requireSource().skipBytes(amount.toInt()).toLong()

    override fun available(): Long {
        val raf = source ?: return 0
        return try {
            raf.length() - raf.filePointer
        } catch (_: IOException) {
            0
        }
    }

    override fun close() {
        val raf = source ?: return
        try {
            raf.close()
        } catch (_: IOException) {
            // nothing to do
        }
        source = null
    }

    override fun isClosed(): Boolean = source == null

    @Throws(IOException::class)
    override fun rewind() {
        requireSource().seek(0)
    }

    override fun canRewind(): Boolean = true

    override fun canRead(): Boolean = true

    override fun canWrite(): Boolean = true

    override fun canSeek(): Boolean = true

    override fun canSetLength(): Boolean = true

    @Throws(IOException::class)
    override fun write(value: Byte) {
        requireSource().write(value.toInt())
    }

    @Throws(IOException::class)
    override fun write(buffer: ByteArray) {
        requireSource().write(buffer)
    }

    @Throws(IOException::class)
    override fun write(buffer: ByteArray, offset: Int, count: Int) {
        requireSource().write(buffer, offset, count)
    }

    @Throws(IOException::class)
    override fun setLength(length: Long) {
        requireSource().setLength(length)
    }

    @Throws(IOException::class)
    override fun seek(offset: Long) {
        requireSource().seek(offset)
    }

    @Throws(IOException::class)
    override fun length(): Long = requireSource().length()
}
