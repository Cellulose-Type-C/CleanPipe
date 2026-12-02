package org.cleanpipe.app.streams

import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import kotlin.math.ceil
import kotlin.math.min
import org.cleanpipe.app.streams.WebMReader.Cluster
import org.cleanpipe.app.streams.WebMReader.Segment
import org.cleanpipe.app.streams.WebMReader.WebMTrack
import org.cleanpipe.app.streams.io.SharpStream

class WebMWriter(vararg source: SharpStream) : Closeable {
    private var infoTracks: Array<WebMTrack?>? = arrayOfNulls(source.size)
    private var sourceTracks: Array<out SharpStream>? = source
    private var readers: Array<WebMReader?>? = arrayOfNulls(source.size)

    var isDone: Boolean = false
        private set
    private var parsed: Boolean = false
    private var written: Long = 0

    private var readersSegment: Array<Segment?>? = null
    private var readersCluster: Array<Cluster?>? = null
    private var clustersOffsetsSizes: ArrayList<ClusterInfo>? = ArrayList(256)

    private var outBuffer: ByteArray? = ByteArray(BUFFER_SIZE)
    private var outByteBuffer: ByteBuffer? = ByteBuffer.wrap(outBuffer!!)

    fun getTracksFromSource(sourceIndex: Int): Array<WebMTrack> {
        check(!isDone) { "already done" }
        check(parsed) { "All sources must be parsed first" }
        return readers!![sourceIndex]!!.availableTracks
    }

    @Throws(IOException::class)
    fun parseSources() {
        check(!isDone) { "already done" }
        check(!parsed) { "already parsed" }

        try {
            val r = readers!!
            val srcs = sourceTracks!!
            for (i in r.indices) {
                r[i] = WebMReader(srcs[i]).also { it.parse() }
            }
        } finally {
            parsed = true
        }
    }

    @Throws(IOException::class)
    fun selectTracks(vararg trackIndex: Int) {
        try {
            val r = readers!!
            readersSegment = arrayOfNulls(r.size)
            readersCluster = arrayOfNulls(r.size)

            for (i in r.indices) {
                infoTracks!![i] = r[i]!!.selectTrack(trackIndex[i])
                readersSegment!![i] = r[i]!!.nextSegment
            }
        } finally {
            parsed = true
        }
    }

    override fun close() {
        isDone = true
        parsed = true

        sourceTracks?.forEach { it.close() }

        sourceTracks = null
        readers = null
        infoTracks = null
        readersSegment = null
        readersCluster = null
        outBuffer = null
        outByteBuffer = null
        clustersOffsetsSizes = null
    }

    @Throws(IOException::class)
    fun build(out: SharpStream) {
        if (!out.canRewind()) {
            throw IOException("The output stream must be allow seek")
        }

        makeEBML(out)

        val offsetSegmentSizeSet = written + 5
        val offsetInfoDurationSet = written + 94
        val offsetClusterSet = written + 58
        val offsetCuesSet = written + 75

        val listBuffer = ArrayList<ByteArray?>(4)

        // segment
        listBuffer.add(
            byteArrayOf(
                0x18, 0x53, 0x80.toByte(), 0x67, 0x01,
                0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00
            )
        )

        val segmentOffset = written + listBuffer[0]!!.size

        // seek head
        listBuffer.add(
            byteArrayOf(
                0x11, 0x4d, 0x9b.toByte(), 0x74, 0xbe.toByte(),
                0x4d, 0xbb.toByte(), 0x8b.toByte(),
                0x53, 0xab.toByte(), 0x84.toByte(), 0x15, 0x49, 0xa9.toByte(), 0x66, 0x53,
                0xac.toByte(), 0x81.toByte(), 0x43,
                0x4d, 0xbb.toByte(), 0x8b.toByte(), 0x53, 0xab.toByte(),
                0x84.toByte(), 0x16, 0x54, 0xae.toByte(), 0x6b, 0x53, 0xac.toByte(), 0x81.toByte(),
                0x56,
                0x4d, 0xbb.toByte(), 0x8e.toByte(), 0x53, 0xab.toByte(), 0x84.toByte(), 0x1f,
                0x43, 0xb6.toByte(), 0x75, 0x53, 0xac.toByte(), 0x84.toByte(),
                0x00, 0x00, 0x00, 0x00,
                0x4d, 0xbb.toByte(), 0x8e.toByte(), 0x53, 0xab.toByte(), 0x84.toByte(), 0x1c, 0x53,
                0xbb.toByte(), 0x6b, 0x53, 0xac.toByte(), 0x84.toByte(),
                0x00, 0x00, 0x00, 0x00
            )
        )

        // info
        listBuffer.add(
            byteArrayOf(
                0x15,
                0x49,
                0xa9.toByte(),
                0x66,
                0x8e.toByte(),
                0x2a,
                0xd7.toByte(),
                0xb1.toByte()
            )
        )
        listBuffer.add(encode(DEFAULT_TIMECODE_SCALE.toLong(), true))
        listBuffer.add(
            byteArrayOf(
                0x44,
                0x89.toByte(),
                0x84.toByte(),
                0x00,
                0x00,
                0x00,
                0x00
            )
        )

        // tracks
        listBuffer.addAll(makeTracks())

        dump(listBuffer, out)

        // reserve space for Cues element
        val cueOffset = written
        makeEbmlVoid(out, CUE_RESERVE_SIZE, true)

        val tracks = infoTracks!!
        val defaultSampleDuration = IntArray(tracks.size)
        val duration = LongArray(tracks.size)

        for (i in tracks.indices) {
            val t = tracks[i]!!
            defaultSampleDuration[i] = if (t.defaultDuration < 0) {
                -1
            } else {
                ceil(t.defaultDuration / DEFAULT_TIMECODE_SCALE.toFloat()).toInt()
            }
            duration[i] = -1
        }

        val cuesForTrackId = selectTrackForCue()
        var nextCueTime: Long = if (tracks[cuesForTrackId]!!.trackType == 1) -1L else 0L
        val keyFrames = ArrayList<KeyFrame>(32)

        var firstClusterOffset = written.toInt()
        var currentClusterOffset = makeCluster(out, 0, 0, true)

        var baseTimecode: Long = 0
        var limitTimecode: Long = -1
        var limitTimecodeByTrackId = cuesForTrackId

        var blockWritten = Int.MAX_VALUE
        var newClusterByTrackId = -1

        val readerCount = readers!!.size
        while (blockWritten > 0) {
            blockWritten = 0
            var i = 0
            while (i < readerCount) {
                val bloq = getNextBlockFrom(i)
                if (bloq == null) {
                    i++
                    continue
                }

                if (bloq.data == null) {
                    blockWritten = 1
                    newClusterByTrackId = i
                    i++
                    continue
                }

                if (newClusterByTrackId == i) {
                    limitTimecodeByTrackId = i
                    newClusterByTrackId = -1
                    baseTimecode = bloq.absoluteTimecode
                    limitTimecode = baseTimecode + INTERV
                    currentClusterOffset = makeCluster(out, baseTimecode, currentClusterOffset, true)
                }

                if (cuesForTrackId == i) {
                    if ((nextCueTime > -1 && bloq.absoluteTimecode >= nextCueTime) ||
                        (nextCueTime < 0 && bloq.isKeyframe)
                    ) {
                        if (nextCueTime > -1) {
                            nextCueTime += DEFAULT_CUES_EACH_MS
                        }
                        keyFrames.add(
                            KeyFrame(segmentOffset, currentClusterOffset, written, bloq.absoluteTimecode)
                        )
                    }
                }

                writeBlock(out, bloq, baseTimecode)
                blockWritten++

                if (defaultSampleDuration[i] < 0 && duration[i] >= 0) {
                    defaultSampleDuration[i] = (bloq.absoluteTimecode - duration[i]).toInt()
                }
                duration[i] = bloq.absoluteTimecode

                if (limitTimecode < 0) {
                    limitTimecode = bloq.absoluteTimecode + INTERV
                    continue
                }

                if (bloq.absoluteTimecode >= limitTimecode) {
                    if (limitTimecodeByTrackId != i) {
                        limitTimecode += INTERV - (bloq.absoluteTimecode - limitTimecode)
                    }
                    i++
                }
            }
        }

        makeCluster(out, -1, currentClusterOffset, false)

        val segmentSize = written - offsetSegmentSizeSet - 7

        // Segment size
        seekTo(out, offsetSegmentSizeSet)
        outByteBuffer!!.putLong(0, segmentSize)
        out.write(outBuffer!!, 1, DataReader.LONG_SIZE - 1)

        // Segment duration
        var longestDuration: Long = 0
        for (i in duration.indices) {
            if (defaultSampleDuration[i] > 0) {
                duration[i] += defaultSampleDuration[i]
            }
            if (duration[i] > longestDuration) {
                longestDuration = duration[i]
            }
        }
        seekTo(out, offsetInfoDurationSet)
        outByteBuffer!!.putFloat(0, longestDuration.toFloat())
        dump(outBuffer!!, DataReader.FLOAT_SIZE, out)

        // first Cluster offset
        firstClusterOffset -= segmentOffset.toInt()
        writeInt(out, offsetClusterSet, firstClusterOffset)

        seekTo(out, cueOffset)

        // Cue
        var cueSize: Short = 0
        dump(byteArrayOf(0x1c, 0x53, 0xbb.toByte(), 0x6b, 0x20, 0x00, 0x00), out)

        for (keyFrame in keyFrames) {
            val size = makeCuePoint(cuesForTrackId, keyFrame, outBuffer!!)
            if ((cueSize + size + 7 + MINIMUM_EBML_VOID_SIZE) > CUE_RESERVE_SIZE) {
                break
            }
            cueSize = (cueSize + size).toShort()
            dump(outBuffer!!, size, out)
        }

        makeEbmlVoid(out, CUE_RESERVE_SIZE - cueSize - 7, false)

        seekTo(out, cueOffset + 5)
        outByteBuffer!!.putShort(0, cueSize)
        dump(outBuffer!!, DataReader.SHORT_SIZE, out)

        // seek head, seek for cues element
        writeInt(out, offsetCuesSet, (cueOffset - segmentOffset).toInt())

        for (cluster in clustersOffsetsSizes!!) {
            writeInt(out, cluster.offset, cluster.size or 0x10000000)
        }
    }

    @Throws(IOException::class)
    private fun getNextBlockFrom(internalTrackId: Int): Block? {
        val segs = readersSegment!!
        val clusts = readersCluster!!
        val r = readers!!

        if (segs[internalTrackId] == null) {
            segs[internalTrackId] = r[internalTrackId]!!.nextSegment
            if (segs[internalTrackId] == null) {
                return null
            }
        }

        if (clusts[internalTrackId] == null) {
            clusts[internalTrackId] = segs[internalTrackId]!!.nextCluster
            if (clusts[internalTrackId] == null) {
                segs[internalTrackId] = null
                return getNextBlockFrom(internalTrackId)
            }
        }

        val res = clusts[internalTrackId]!!.nextSimpleBlock
        if (res == null) {
            clusts[internalTrackId] = null
            return Block() // fake block to indicate the end of the cluster
        }

        return Block().apply {
            data = res.data
            dataSize = res.dataSize
            trackNumber = internalTrackId
            flags = res.flags
            absoluteTimecode = res.absoluteTimeCodeNs / DEFAULT_TIMECODE_SCALE
        }
    }

    @Throws(IOException::class)
    private fun seekTo(stream: SharpStream, offset: Long) {
        if (stream.canSeek()) {
            stream.seek(offset)
        } else {
            if (offset > written) {
                stream.skip(offset - written)
            } else {
                stream.rewind()
                stream.skip(offset)
            }
        }
        written = offset
    }

    @Throws(IOException::class)
    private fun writeInt(stream: SharpStream, offset: Long, number: Int) {
        seekTo(stream, offset)
        outByteBuffer!!.putInt(0, number)
        dump(outBuffer!!, DataReader.INTEGER_SIZE, stream)
    }

    @Throws(IOException::class)
    private fun writeBlock(stream: SharpStream, bloq: Block, clusterTimecode: Long) {
        val relativeTimeCode = bloq.absoluteTimecode - clusterTimecode
        if (relativeTimeCode < Short.MIN_VALUE || relativeTimeCode > Short.MAX_VALUE) {
            throw IndexOutOfBoundsException("SimpleBlock timecode overflow.")
        }

        val listBuffer = ArrayList<ByteArray?>(5)
        listBuffer.add(byteArrayOf(0xa3.toByte()))
        listBuffer.add(null)
        listBuffer.add(encode((bloq.trackNumber + 1).toLong(), false))
        listBuffer.add(
            ByteBuffer.allocate(DataReader.SHORT_SIZE).putShort(relativeTimeCode.toShort()).array()
        )
        listBuffer.add(byteArrayOf(bloq.flags))

        var blockSize = bloq.dataSize
        for (i in 2 until listBuffer.size) {
            blockSize += listBuffer[i]!!.size
        }
        listBuffer[1] = encode(blockSize.toLong(), false)

        dump(listBuffer, stream)

        val buf = outBuffer!!
        val dataStream = bloq.data!!
        var read: Int
        while (dataStream.read(buf).also { read = it } > 0) {
            dump(buf, read, stream)
        }
    }

    @Throws(IOException::class)
    private fun makeCluster(
        stream: SharpStream,
        timecode: Long,
        offsetStart: Long,
        create: Boolean
    ): Long {
        val offsets = clustersOffsetsSizes!!
        if (offsetStart > 0) {
            val cluster = offsets[offsets.size - 1]
            cluster.size = (written - offsetStart - CLUSTER_HEADER_SIZE).toInt()
        }

        val offset = written

        if (create) {
            dump(byteArrayOf(0x1f, 0x43, 0xb6.toByte(), 0x75), stream)

            val cluster = ClusterInfo().apply { this.offset = written }
            offsets.add(cluster)

            dump(byteArrayOf(0x10, 0x00, 0x00, 0x00, 0xe7.toByte()), stream)
            dump(encode(timecode, true), stream)
        }

        return offset
    }

    @Throws(IOException::class)
    private fun makeEBML(stream: SharpStream) {
        dump(
            byteArrayOf(
                0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x01, 0x00, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x1F, 0x42, 0x86.toByte(), 0x81.toByte(), 0x01,
                0x42, 0xF7.toByte(), 0x81.toByte(), 0x01, 0x42, 0xF2.toByte(), 0x81.toByte(), 0x04,
                0x42, 0xF3.toByte(), 0x81.toByte(), 0x08, 0x42, 0x82.toByte(), 0x84.toByte(), 0x77,
                0x65, 0x62, 0x6D, 0x42, 0x87.toByte(), 0x81.toByte(), 0x02,
                0x42, 0x85.toByte(), 0x81.toByte(), 0x02
            ),
            stream
        )
    }

    private fun makeTracks(): ArrayList<ByteArray?> {
        val buffer = ArrayList<ByteArray?>(1)
        buffer.add(byteArrayOf(0x16, 0x54, 0xae.toByte(), 0x6b))
        buffer.add(null)

        val tracks = infoTracks!!
        for (i in tracks.indices) {
            buffer.addAll(makeTrackEntry(i, tracks[i]!!))
        }

        return lengthFor(buffer)
    }

    private fun makeTrackEntry(internalTrackId: Int, track: WebMTrack): ArrayList<ByteArray?> {
        val id = encode((internalTrackId + 1).toLong(), true)
        val buffer = ArrayList<ByteArray?>(12)

        buffer.add(byteArrayOf(0xae.toByte()))
        buffer.add(null)

        buffer.add(byteArrayOf(0xd7.toByte()))
        buffer.add(id)

        buffer.add(byteArrayOf(0x73, 0xc5.toByte()))
        buffer.add(id)

        buffer.add(byteArrayOf(0x9c.toByte(), 0x81.toByte(), 0x00))
        buffer.add(byteArrayOf(0x22, 0xb5.toByte(), 0x9c.toByte(), 0x83.toByte(), 0x75, 0x6e, 0x64))

        buffer.add(byteArrayOf(0x86.toByte()))
        buffer.addAll(encode(track.codecId!!))

        if (track.codecDelay >= 0) {
            buffer.add(byteArrayOf(0x56, 0xAA.toByte()))
            buffer.add(encode(track.codecDelay, true))
        }

        if (track.seekPreRoll >= 0) {
            buffer.add(byteArrayOf(0x56, 0xBB.toByte()))
            buffer.add(encode(track.seekPreRoll, true))
        }

        buffer.add(byteArrayOf(0x83.toByte()))
        buffer.add(encode(track.trackType.toLong(), true))

        if (track.defaultDuration >= 0) {
            buffer.add(byteArrayOf(0x23, 0xe3.toByte(), 0x83.toByte()))
            buffer.add(encode(track.defaultDuration, true))
        }

        val metadata = track.bMetadata
        if ((track.trackType == 1 || track.trackType == 2) && valid(metadata)) {
            buffer.add(byteArrayOf((if (track.trackType == 1) 0xe0 else 0xe1).toByte()))
            buffer.add(encode(metadata!!.size.toLong(), false))
            buffer.add(metadata)
        }

        val codecPriv = track.codecPrivate
        if (valid(codecPriv)) {
            buffer.add(byteArrayOf(0x63, 0xa2.toByte()))
            buffer.add(encode(codecPriv!!.size.toLong(), false))
            buffer.add(codecPriv)
        }

        return lengthFor(buffer)
    }

    private fun makeCuePoint(
        internalTrackId: Int,
        keyFrame: KeyFrame,
        buffer: ByteArray
    ): Int {
        val cue = ArrayList<ByteArray?>(5)
        cue.add(byteArrayOf(0xbb.toByte()))
        cue.add(null)
        cue.add(byteArrayOf(0xb3.toByte()))
        cue.add(encode(keyFrame.duration, true))
        cue.addAll(makeCueTrackPosition(internalTrackId, keyFrame))

        var size = 0
        lengthFor(cue)

        for (buff in cue) {
            val bytes = buff!!
            System.arraycopy(bytes, 0, buffer, size, bytes.size)
            size += bytes.size
        }

        return size
    }

    private fun makeCueTrackPosition(
        internalTrackId: Int,
        keyFrame: KeyFrame
    ): ArrayList<ByteArray?> {
        val buffer = ArrayList<ByteArray?>(8)
        buffer.add(byteArrayOf(0xb7.toByte()))
        buffer.add(null)
        buffer.add(byteArrayOf(0xf7.toByte()))
        buffer.add(encode((internalTrackId + 1).toLong(), true))
        buffer.add(byteArrayOf(0xf1.toByte()))
        buffer.add(encode(keyFrame.clusterPosition, true))

        if (keyFrame.relativePosition > 0) {
            buffer.add(byteArrayOf(0xf0.toByte()))
            buffer.add(encode(keyFrame.relativePosition.toLong(), true))
        }

        return lengthFor(buffer)
    }

    @Throws(IOException::class)
    private fun makeEbmlVoid(out: SharpStream, amount: Int, wipe: Boolean) {
        var size = amount
        val buf = outBuffer!!
        outByteBuffer!!.putShort(0, 0xec20.toShort())
        outByteBuffer!!.putShort(2, (size - 4).toShort())

        dump(buf, 4, out)

        if (wipe) {
            size -= 4
            while (size > 0) {
                val write = min(size, buf.size)
                dump(buf, write, out)
                size -= write
            }
        }
    }

    @Throws(IOException::class)
    private fun dump(buffer: ByteArray, stream: SharpStream) {
        dump(buffer, buffer.size, stream)
    }

    @Throws(IOException::class)
    private fun dump(buffer: ByteArray, count: Int, stream: SharpStream) {
        stream.write(buffer, 0, count)
        written += count
    }

    @Throws(IOException::class)
    private fun dump(buffers: ArrayList<ByteArray?>, stream: SharpStream) {
        for (buffer in buffers) {
            val bytes = buffer!!
            stream.write(bytes)
            written += bytes.size
        }
    }

    private fun lengthFor(buffer: ArrayList<ByteArray?>): ArrayList<ByteArray?> {
        var size = 0L
        for (i in 2 until buffer.size) {
            size += buffer[i]!!.size
        }
        buffer[1] = encode(size, false)
        return buffer
    }

    private fun encode(number: Long, withLength: Boolean): ByteArray {
        var length = -1
        for (i in 1..7) {
            if (number < (1L shl (7 * i))) {
                length = i
                break
            }
        }

        if (length < 1) {
            throw ArithmeticException("Can't encode a number of bigger than 7 bytes")
        }

        if (number == (1L shl (7 * length)) - 1) {
            length++
        }

        val offset = if (withLength) 1 else 0
        val buffer = ByteArray(offset + length)
        val marker = Math.floorDiv(length - 1, 8).toLong()

        var shift = 0
        for (i in length - 1 downTo 0) {
            var b = number ushr shift
            if (!withLength && i.toLong() == marker) {
                b = b or (0x80L ushr (length - 1))
            }
            buffer[offset + i] = b.toByte()
            shift += 8
        }

        if (withLength) {
            buffer[0] = (0x80 or length).toByte()
        }

        return buffer
    }

    private fun encode(value: String): ArrayList<ByteArray?> {
        val str = value.toByteArray(StandardCharsets.UTF_8)
        return ArrayList<ByteArray?>(2).apply {
            add(encode(str.size.toLong(), false))
            add(str)
        }
    }

    private fun valid(buffer: ByteArray?): Boolean = buffer != null && buffer.isNotEmpty()

    private fun selectTrackForCue(): Int {
        val tracks = infoTracks!!
        var videoTracks = 0
        var audioTracks = 0

        for (track in tracks) {
            when (track!!.trackType) {
                1 -> videoTracks++
                2 -> audioTracks++
            }
        }

        val kind = when {
            audioTracks == tracks.size -> 2
            videoTracks == tracks.size -> 1
            videoTracks > 0 -> 1
            audioTracks > 0 -> 2
            else -> return 0
        }

        for (i in tracks.indices) {
            if (kind == tracks[i]!!.trackType) {
                return i
            }
        }
        return 0
    }

    internal class KeyFrame(segment: Long, cluster: Long, block: Long, val duration: Long) {
        val clusterPosition: Long = cluster - segment
        val relativePosition: Int = (block - cluster - CLUSTER_HEADER_SIZE).toInt()
    }

    internal class Block {
        var data: InputStream? = null
        var trackNumber: Int = 0
        var flags: Byte = 0
        var dataSize: Int = 0
        var absoluteTimecode: Long = 0

        val isKeyframe: Boolean
            get() = (flags.toInt() and 0x80) == 0x80

        override fun toString(): String {
            return "trackNumber=$trackNumber  isKeyFrame=${isKeyframe.toString().uppercase()}  " +
                "absoluteTimecode=$absoluteTimecode"
        }
    }

    internal class ClusterInfo {
        var offset: Long = 0
        var size: Int = 0
    }

    companion object {
        private const val BUFFER_SIZE = 8 * 1024
        private const val DEFAULT_TIMECODE_SCALE = 1_000_000
        private const val INTERV = 100 // 100ms on 1000000us timecode scale
        private const val DEFAULT_CUES_EACH_MS = 5000 // 5000ms on 1000000us timecode scale
        private const val CLUSTER_HEADER_SIZE: Byte = 8
        private const val CUE_RESERVE_SIZE = 65535
        private const val MINIMUM_EBML_VOID_SIZE: Byte = 4
    }
}
