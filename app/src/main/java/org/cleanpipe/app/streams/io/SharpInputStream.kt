package org.cleanpipe.app.streams.io

import java.io.IOException
import java.io.InputStream

/**
 * Simply wraps a readable [SharpStream] allowing it to be used with built-in Java APIs that
 * support [InputStream].
 */
class SharpInputStream(private val stream: SharpStream) : InputStream() {
    init {
        if (!stream.canRead()) {
            throw IOException("SharpStream is not readable")
        }
    }

    @Throws(IOException::class)
    override fun read(): Int = stream.read()

    @Throws(IOException::class)
    override fun read(b: ByteArray): Int = stream.read(b)

    @Throws(IOException::class)
    override fun read(b: ByteArray, off: Int, len: Int): Int = stream.read(b, off, len)

    @Throws(IOException::class)
    override fun skip(n: Long): Long = stream.skip(n)

    override fun available(): Int {
        val res = stream.available()
        return if (res > Int.MAX_VALUE) Int.MAX_VALUE else res.toInt()
    }

    override fun close() {
        stream.close()
    }
}
