package org.cleanpipe.app.streams

import android.util.Log
import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.math.min
import org.cleanpipe.app.MainActivity.Companion.DEBUG
import org.cleanpipe.app.streams.WebMReader.Cluster
import org.cleanpipe.app.streams.WebMReader.Segment
import org.cleanpipe.app.streams.WebMReader.SimpleBlock
import org.cleanpipe.app.streams.WebMReader.TrackKind
import org.cleanpipe.app.streams.WebMReader.WebMTrack
import org.cleanpipe.app.streams.io.SharpStream
import org.cleanpipe.extractor.stream.StreamInfo

class OggFromWebMWriter(
    private val source: SharpStream,
    private val output: SharpStream,
    private val streamInfo: StreamInfo?
) : Closeable {
    var isDone: Boolean = false
        private set
    var isParsed: Boolean = false
        private set

    private var sequenceCount: Int = 0
    private val streamId: Int = System.currentTimeMillis().toInt()
    private var packetFlag: Byte = FLAG_FIRST

    private var webm: WebMReader? = null
    private var webmTrack: WebMTrack? = null
    private var webmSegment: Segment? = null
    private var webmCluster: Cluster? = null
    private var webmBlock: SimpleBlock? = null

    private var webmBlockLastTimecode: Long = 0
    private var webmBlockNearDuration: Long = 0

    private var segmentTableSize: Short = 0
    private val segmentTable = ByteArray(255)
    private var segmentTableNextTimestamp: Long = TIME_SCALE_NS.toLong()

    private val crc32Table = IntArray(256)

    init {
        require(source.canRead() && source.canRewind()) {
            "source stream must be readable and allows seeking"
        }
        require(output.canWrite() && output.canRewind()) {
            "output stream must be writable and allows seeking"
        }
        populateCrc32Table()
    }

    val tracksFromSource: Array<WebMTrack>
        get() {
            check(isParsed) { "source must be parsed first" }
            return webm!!.availableTracks
        }

    @Throws(IOException::class)
    fun parseSource() {
        check(!isDone) { "already done" }
        check(!isParsed) { "already parsed" }

        try {
            val reader = WebMReader(source)
            reader.parse()
            webm = reader
            webmSegment = reader.nextSegment
        } finally {
            isParsed = true
        }
    }

    @Throws(IOException::class)
    fun selectTrack(trackIndex: Int) {
        check(isParsed) { "source must be parsed first" }
        if (isDone) {
            throw IOException("already done")
        }
        if (webmTrack != null) {
            throw IOException("tracks already selected")
        }

        val reader = webm!!
        when (reader.availableTracks[trackIndex].kind) {
            TrackKind.Audio, TrackKind.Video -> Unit
            else -> throw UnsupportedOperationException("the track must an audio or video stream")
        }

        try {
            webmTrack = reader.selectTrack(trackIndex)
        } finally {
            isParsed = true
        }
    }

    @Throws(IOException::class)
    override fun close() {
        isDone = true
        isParsed = true

        webmTrack = null
        webm = null

        if (!output.isClosed()) {
            output.flush()
        }

        source.close()
        output.close()
    }

    @Throws(IOException::class)
    fun build() {
        val track = webmTrack!!
        val header = ByteBuffer.allocate(27 + (255 * 255)).apply {
            order(ByteOrder.LITTLE_ENDIAN)
        }
        val page = ByteBuffer.allocate(64 * 1024)

        val resolution: Float = when (track.kind) {
            TrackKind.Audio -> {
                val sampleRate = getSampleFrequencyFromTrack(track.bMetadata)
                if (sampleRate == 0f) {
                    throw RuntimeException("cannot get the audio sample rate")
                }
                sampleRate
            }

            TrackKind.Video -> {
                if (track.defaultDuration == 0L) {
                    throw RuntimeException("missing default frame time")
                }
                1000f / (track.defaultDuration.toFloat() / webmSegment!!.info.timecodeScale)
            }

            else -> throw RuntimeException("not implemented")
        }

        val codecPrivate = track.codecPrivate
        if (codecPrivate != null) {
            addPacketSegment(codecPrivate.size)
            makePacketHeader(0x00, header, codecPrivate)
            write(header)
            output.write(codecPrivate)
        }

        val metadataBuffer = makeMetadata()
        if (metadataBuffer != null) {
            addPacketSegment(metadataBuffer.size)
            makePacketHeader(0x00, header, metadataBuffer)
            write(header)
            output.write(metadataBuffer)
        }

        while (webmSegment != null) {
            val bloq = getNextBlock()

            if (bloq != null && addPacketSegment(bloq)) {
                val pos = page.position()
                bloq.data.read(page.array(), pos, bloq.dataSize)
                page.position(pos + bloq.dataSize)
                continue
            }

            var elapsedNs = track.codecDelay.toDouble()
            if (bloq == null) {
                packetFlag = FLAG_LAST
                elapsedNs += webmBlockLastTimecode
                elapsedNs += if (track.defaultDuration > 0) {
                    track.defaultDuration
                } else {
                    webmBlockNearDuration
                }
            } else {
                elapsedNs += bloq.absoluteTimeCodeNs
            }

            elapsedNs /= TIME_SCALE_NS
            elapsedNs = ceil(elapsedNs * resolution)

            var checksum = makePacketHeader(elapsedNs.toLong(), header, null)
            checksum = calcCrc32(checksum, page.array(), page.position())

            header.putInt(HEADER_CHECKSUM_OFFSET.toInt(), checksum)

            write(header)
            write(page)

            webmBlock = bloq
        }
    }

    private fun makePacketHeader(
        granPos: Long,
        buffer: ByteBuffer,
        immediatePage: ByteArray?
    ): Int {
        var length: Short = HEADER_SIZE.toShort()

        buffer.putInt(0x5367674f) // "OggS" binary string in little-endian
        buffer.put(0x00.toByte()) // version
        buffer.put(packetFlag) // type
        buffer.putLong(granPos) // granulate position
        buffer.putInt(streamId) // bitstream serial number
        buffer.putInt(sequenceCount++) // page sequence number
        buffer.putInt(0x00) // page checksum
        buffer.put(segmentTableSize.toByte()) // segment table
        buffer.put(segmentTable, 0, segmentTableSize.toInt()) // segment size

        length = (length + segmentTableSize).toShort()
        clearSegmentTable()

        var checksumCrc32 = calcCrc32(0x00, buffer.array(), length.toInt())

        if (immediatePage != null) {
            checksumCrc32 = calcCrc32(checksumCrc32, immediatePage, immediatePage.size)
            buffer.putInt(HEADER_CHECKSUM_OFFSET.toInt(), checksumCrc32)
            segmentTableNextTimestamp -= TIME_SCALE_NS
        }

        return checksumCrc32
    }

    private fun makeMetadata(): ByteArray? {
        val track = webmTrack!!
        if (DEBUG) {
            Log.d("OggFromWebMWriter", "Downloading media with codec ID ${track.codecId}")
        }

        if ("A_OPUS" == track.codecId) {
            val metadata = mutableListOf<Pair<String, String>>()
            if (streamInfo != null) {
                metadata.add("COMMENT" to streamInfo.url)
                metadata.add("GENRE" to streamInfo.category)
                metadata.add("ARTIST" to streamInfo.uploaderName)
                metadata.add("TITLE" to streamInfo.name)
                streamInfo.uploadDate?.let { date ->
                    metadata.add("DATE" to date.localDateTime.format(DateTimeFormatter.ISO_DATE))
                }
            }

            if (DEBUG) {
                Log.d("OggFromWebMWriter", "Creating metadata header with this data:")
                metadata.forEach { (k, v) -> Log.d("OggFromWebMWriter", "$k=$v") }
            }

            return makeOpusTagsHeader(metadata)
        } else if ("A_VORBIS" == track.codecId) {
            return byteArrayOf(
                0x03,
                0x76, 0x6f, 0x72, 0x62, 0x69, 0x73, // "vorbis"
                0x00, 0x00, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x00
            )
        }

        return null
    }

    @Throws(IOException::class)
    private fun write(buffer: ByteBuffer) {
        output.write(buffer.array(), 0, buffer.position())
        buffer.position(0)
    }

    @Throws(IOException::class)
    private fun getNextBlock(): SimpleBlock? {
        if (webmBlock != null) {
            val res = webmBlock
            webmBlock = null
            return res
        }

        if (webmSegment == null) {
            webmSegment = webm!!.nextSegment
            if (webmSegment == null) {
                return null
            }
        }

        if (webmCluster == null) {
            webmCluster = webmSegment!!.nextCluster
            if (webmCluster == null) {
                webmSegment = null
                return getNextBlock()
            }
        }

        val res = webmCluster!!.nextSimpleBlock
        if (res == null) {
            webmCluster = null
            return getNextBlock()
        }

        webmBlockNearDuration = res.absoluteTimeCodeNs - webmBlockLastTimecode
        webmBlockLastTimecode = res.absoluteTimeCodeNs

        return res
    }

    private fun getSampleFrequencyFromTrack(bMetadata: ByteArray?): Float {
        val buffer = ByteBuffer.wrap(bMetadata ?: return 0.0f)
        while (buffer.remaining() >= 6) {
            val id = buffer.getShort().toInt() and 0xFFFF
            if (id == 0x0000B584) {
                return buffer.getFloat()
            }
        }
        return 0.0f
    }

    private fun clearSegmentTable() {
        segmentTableNextTimestamp += TIME_SCALE_NS
        packetFlag = FLAG_UNSET
        segmentTableSize = 0
    }

    private fun addPacketSegment(block: SimpleBlock): Boolean {
        val timestamp = block.absoluteTimeCodeNs + webmTrack!!.codecDelay
        if (timestamp >= segmentTableNextTimestamp) {
            return false
        }
        return addPacketSegment(block.dataSize)
    }

    private fun addPacketSegment(size: Int): Boolean {
        if (size > 65025) {
            throw UnsupportedOperationException("page size cannot be larger than 65025")
        }

        var available = (segmentTable.size - segmentTableSize) * 255
        val extra = (size % 255) == 0

        if (extra) {
            available -= 255
        }

        if (available < size) {
            return false
        }

        var seg = size
        while (seg > 0) {
            segmentTable[segmentTableSize++.toInt()] = min(seg, 255).toByte()
            seg -= 255
        }

        if (extra) {
            segmentTable[segmentTableSize++.toInt()] = 0x00
        }

        return true
    }

    private fun populateCrc32Table() {
        for (i in 0 until 0x100) {
            var crc = i shl 24
            for (j in 0 until 8) {
                val b = (crc ushr 31).toLong()
                crc = crc shl 1
                crc = crc xor ((0x100000000L - b).toInt() and 0x04c11db7)
            }
            crc32Table[i] = crc
        }
    }

    private fun calcCrc32(initialCrc: Int, buffer: ByteArray, size: Int): Int {
        var crc = initialCrc
        for (i in 0 until size) {
            val reg = (crc ushr 24) and 0xff
            crc = (crc shl 8) xor crc32Table[reg xor (buffer[i].toInt() and 0xff)]
        }
        return crc
    }

    companion object {
        private const val FLAG_UNSET: Byte = 0x00
        private const val FLAG_FIRST: Byte = 0x02
        private const val FLAG_LAST: Byte = 0x04

        private const val HEADER_CHECKSUM_OFFSET: Byte = 22
        private const val HEADER_SIZE: Byte = 27

        private const val TIME_SCALE_NS = 1_000_000_000

        private fun makeOpusMetadataTag(pair: Pair<String, String>): ByteArray {
            val keyValue = "${pair.first.uppercase()}=${pair.second.trim()}"
            val bytes = keyValue.toByteArray()
            val buf = ByteBuffer.allocate(4 + bytes.size).apply {
                order(ByteOrder.LITTLE_ENDIAN)
                putInt(bytes.size)
                put(bytes)
            }
            return buf.array()
        }

        private fun makeOpusTagsHeader(keyValueLines: List<Pair<String, String>>): ByteArray {
            val tags = keyValueLines
                .filter { it.second.isNotBlank() }
                .map(::makeOpusMetadataTag)
            val tagsBytes = tags.sumOf { it.size }
            val byteCount = 16 + tagsBytes

            val head = ByteBuffer.allocate(byteCount).apply {
                order(ByteOrder.LITTLE_ENDIAN)
                put(
                    byteArrayOf(
                        0x4F, 0x70, 0x75, 0x73, 0x54, 0x61, 0x67, 0x73, // "OpusTags"
                        0x00, 0x00, 0x00, 0x00
                    )
                )
                putInt(tags.size)
            }
            tags.forEach { head.put(it) }
            return head.array()
        }
    }
}
