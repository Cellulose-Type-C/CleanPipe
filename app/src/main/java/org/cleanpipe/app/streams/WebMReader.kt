package org.cleanpipe.app.streams

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.NoSuchElementException
import org.cleanpipe.app.streams.io.SharpStream

class WebMReader(source: SharpStream) {
    enum class TrackKind {
        Audio, // 2
        Video, // 1
        Other
    }

    private val stream = DataReader(source)
    private var segment: Segment? = null
    private var tracks: Array<WebMTrack> = emptyArray()
    private var selectedTrack = -1
    private var done = false
    private var firstSegment = false

    @Throws(IOException::class)
    fun parse() {
        var elem = readElement(ID_EMBL)
        if (!readEbml(elem, 1, 2)) {
            throw UnsupportedOperationException("Unsupported EBML data (WebM)")
        }
        ensure(elem)

        elem = untilElement(null, ID_SEGMENT)
            ?: throw IOException("Fragment element not found")
        val parsedSegment = readSegment(elem, trackLacingExpected = 0, metadataExpected = true)
        segment = parsedSegment
        tracks = parsedSegment.tracks
        selectedTrack = -1
        done = false
        firstSegment = true
    }

    val availableTracks: Array<WebMTrack>
        get() = tracks

    fun selectTrack(index: Int): WebMTrack {
        selectedTrack = index
        return tracks[index]
    }

    val nextSegment: Segment?
        @Throws(IOException::class)
        get() {
            if (done) {
                return null
            }

            if (firstSegment && segment != null) {
                firstSegment = false
                return segment
            }

            ensure(segment!!.ref)
            val elem = untilElement(null, ID_SEGMENT)
            if (elem == null) {
                done = true
                return null
            }
            segment = readSegment(elem, trackLacingExpected = 0, metadataExpected = false)
            return segment
        }

    @Throws(IOException::class)
    private fun readNumber(parent: Element): Long {
        var length = parent.contentSize.toInt()
        var value = 0L
        while (length-- > 0) {
            val read = stream.read()
            if (read == -1) {
                throw EOFException()
            }
            value = (value shl 8) or read.toLong()
        }
        return value
    }

    @Throws(IOException::class)
    private fun readString(parent: Element): String {
        return String(readBlob(parent), StandardCharsets.UTF_8)
    }

    @Throws(IOException::class)
    private fun readBlob(parent: Element): ByteArray {
        val length = parent.contentSize
        // contentSize is a raw stream-declared varint (and -1 means "unknown size" in
        // EBML): never allocate from it unchecked.
        if (length < 0 || length > MAX_ELEMENT_BYTES) {
            throw IOException("Element size $length is out of range")
        }
        val buffer = ByteArray(length.toInt())
        val read = stream.read(buffer)
        if (read < length) {
            throw EOFException()
        }
        return buffer
    }

    @Throws(IOException::class)
    private fun readEncodedNumber(): Long {
        var value = stream.read()

        if (value > 0) {
            var size = 1
            var mask = 0x80

            while (size < 9) {
                if ((value and mask) == mask) {
                    mask = 0xFF shr size
                    var number = (value and mask).toLong()

                    for (i in 1 until size) {
                        value = stream.read()
                        number = (number shl 8) or value.toLong()
                    }

                    return number
                }

                mask = mask ushr 1
                size++
            }
        }

        throw IOException("Invalid encoded length")
    }

    @Throws(IOException::class)
    private fun readElement(): Element {
        val elem = Element()
        elem.offset = stream.position()
        elem.type = readEncodedNumber().toInt()
        elem.contentSize = readEncodedNumber()
        elem.size = elem.contentSize + stream.position() - elem.offset
        return elem
    }

    @Throws(IOException::class)
    private fun readElement(expected: Int): Element {
        val elem = readElement()
        if (expected != 0 && elem.type != expected) {
            throw NoSuchElementException(
                "expected ${elementID(expected.toLong())} found ${elementID(elem.type.toLong())}"
            )
        }
        return elem
    }

    @Throws(IOException::class)
    private fun untilElement(ref: Element?, vararg expected: Int): Element? {
        while (if (ref == null) stream.available() else stream.position() < ref.offset + ref.size) {
            val elem = readElement()
            if (expected.isEmpty()) {
                return elem
            }
            for (type in expected) {
                if (elem.type == type) {
                    return elem
                }
            }
            ensure(elem)
        }
        return null
    }

    private fun elementID(type: Long): String = "0x${java.lang.Long.toHexString(type)}"

    @Throws(IOException::class)
    private fun ensure(ref: Element) {
        val skip = (ref.offset + ref.size) - stream.position()
        if (skip == 0L) {
            return
        } else if (skip < 0L) {
            throw EOFException(
                "parser go beyond limits of the Element. type=${elementID(ref.type.toLong())} " +
                    "offset=${ref.offset} size=${ref.size} position=${stream.position()}"
            )
        }
        stream.skipBytes(skip)
    }

    @Throws(IOException::class)
    private fun readEbml(ref: Element, minReadVersion: Int, minDocTypeVersion: Int): Boolean {
        var elem = untilElement(ref, ID_EMBL_READ_VERSION) ?: return false
        if (readNumber(elem) > minReadVersion) {
            return false
        }

        elem = untilElement(ref, ID_EMBL_DOC_TYPE) ?: return false
        if (readString(elem) != "webm") {
            return false
        }

        elem = untilElement(ref, ID_EMBL_DOC_TYPE_READ_VERSION) ?: return false
        return readNumber(elem) <= minDocTypeVersion
    }

    @Throws(IOException::class)
    private fun readInfo(ref: Element): Info {
        val info = Info()
        while (true) {
            val elem = untilElement(ref, ID_TIMECODE_SCALE, ID_DURATION) ?: break
            when (elem.type) {
                ID_TIMECODE_SCALE -> info.timecodeScale = readNumber(elem)
                ID_DURATION -> info.duration = readNumber(elem)
            }
            ensure(elem)
        }

        if (info.timecodeScale == 0L) {
            throw NoSuchElementException("Element Timecode not found")
        }
        return info
    }

    @Throws(IOException::class)
    private fun readSegment(
        ref: Element,
        trackLacingExpected: Int,
        metadataExpected: Boolean
    ): Segment {
        val obj = Segment(ref)
        var parsedInfo: Info? = null
        var parsedTracks: Array<WebMTrack>? = null
        while (true) {
            val elem = untilElement(ref, ID_INFO, ID_TRACKS, ID_CLUSTER) ?: break
            if (elem.type == ID_CLUSTER) {
                obj.currentCluster = elem
                break
            }
            when (elem.type) {
                ID_INFO -> parsedInfo = readInfo(elem)
                ID_TRACKS -> parsedTracks = readTracks(elem, trackLacingExpected)
            }
            ensure(elem)
        }

        if (metadataExpected && (parsedInfo == null || parsedTracks == null)) {
            throw RuntimeException(
                "Cluster element found without Info and/or Tracks element at position ${ref.offset}"
            )
        }

        if (parsedInfo != null) {
            obj.info = parsedInfo
        }
        if (parsedTracks != null) {
            obj.tracks = parsedTracks
        }
        return obj
    }

    @Throws(IOException::class)
    private fun readTracks(ref: Element, lacingExpected: Int): Array<WebMTrack> {
        val trackEntries = ArrayList<WebMTrack>(2)

        while (true) {
            val elemTrackEntry = untilElement(ref, ID_TRACK_ENTRY) ?: break
            val entry = WebMTrack()
            var drop = false
            while (true) {
                val elem = untilElement(elemTrackEntry) ?: break
                when (elem.type) {
                    ID_TRACK_NUMBER -> entry.trackNumber = readNumber(elem)
                    ID_TRACK_TYPE -> entry.trackType = readNumber(elem).toInt()
                    ID_CODEC_ID -> entry.codecId = readString(elem)
                    ID_CODEC_PRIVATE -> entry.codecPrivate = readBlob(elem)
                    ID_AUDIO, ID_VIDEO -> entry.bMetadata = readBlob(elem)
                    ID_DEFAULT_DURATION -> entry.defaultDuration = readNumber(elem)
                    ID_FLAG_LACING -> drop = readNumber(elem) != lacingExpected.toLong()
                    ID_CODEC_DELAY -> entry.codecDelay = readNumber(elem)
                    ID_SEEK_PRE_ROLL -> entry.seekPreRoll = readNumber(elem)
                }
                ensure(elem)
            }
            if (!drop) {
                trackEntries.add(entry)
            }
            ensure(elemTrackEntry)
        }

        val entries = trackEntries.toTypedArray()
        for (entry in entries) {
            entry.kind = when (entry.trackType) {
                1 -> TrackKind.Video
                2 -> TrackKind.Audio
                else -> TrackKind.Other
            }
        }
        return entries
    }

    @Throws(IOException::class)
    private fun readSimpleBlock(ref: Element): SimpleBlock {
        val obj = SimpleBlock(ref)
        obj.trackNumber = readEncodedNumber()
        obj.relativeTimeCode = stream.readShort()
        obj.flags = stream.read().toByte()
        obj.dataSize = ((ref.offset + ref.size) - stream.position()).toInt()
        obj.createdFromBlock = ref.type == ID_BLOCK

        if (obj.dataSize < 0) {
            throw IOException("Unexpected SimpleBlock element size, missing ${-obj.dataSize} bytes")
        }
        return obj
    }

    @Throws(IOException::class)
    private fun readCluster(ref: Element): Cluster {
        val obj = Cluster(ref)
        val elem = untilElement(ref, ID_TIMECODE)
            ?: throw NoSuchElementException("Cluster at ${ref.offset} without Timecode element")
        obj.timecode = readNumber(elem)
        return obj
    }

    internal class Element {
        var type: Int = 0
        var offset: Long = 0
        var contentSize: Long = 0
        var size: Long = 0
    }

    class Info {
        var timecodeScale: Long = 0
        var duration: Long = 0
    }

    class WebMTrack {
        var trackNumber: Long = 0
        var trackType: Int = 0
            internal set
        var codecId: String? = null
        var codecPrivate: ByteArray? = null
        var bMetadata: ByteArray? = null
        var kind: TrackKind = TrackKind.Other
        var defaultDuration: Long = -1
        var codecDelay: Long = -1
        var seekPreRoll: Long = -1
    }

    inner class Segment internal constructor(internal val ref: Element) {
        lateinit var info: Info
        internal var tracks: Array<WebMTrack> = emptyArray()
        internal var currentCluster: Element? = null
        internal var firstClusterInSegment = true

        val nextCluster: Cluster?
            @Throws(IOException::class)
            get() {
                if (done) {
                    return null
                }
                val seg = segment!!
                if (firstClusterInSegment && seg.currentCluster != null) {
                    firstClusterInSegment = false
                    return readCluster(seg.currentCluster!!)
                }
                seg.currentCluster?.let { ensure(it) }

                val elem = untilElement(seg.ref, ID_CLUSTER) ?: return null
                seg.currentCluster = elem
                return readCluster(elem)
            }
    }

    class SimpleBlock internal constructor(internal val ref: Element) {
        lateinit var data: InputStream
        var createdFromBlock: Boolean = false
        var trackNumber: Long = 0
        var relativeTimeCode: Short = 0
        var absoluteTimeCodeNs: Long = 0
        var flags: Byte = 0
        var dataSize: Int = 0

        val isKeyframe: Boolean
            get() = (flags.toInt() and 0x80) == 0x80
    }

    inner class Cluster internal constructor(internal var ref: Element) {
        private var currentSimpleBlock: SimpleBlock? = null
        private var currentBlockGroup: Element? = null
        var timecode: Long = 0

        internal fun insideClusterBounds(): Boolean = stream.position() >= ref.offset + ref.size

        val nextSimpleBlock: SimpleBlock?
            @Throws(IOException::class)
            get() {
                if (insideClusterBounds()) {
                    return null
                }

                val group = currentBlockGroup
                if (group != null) {
                    ensure(group)
                    currentBlockGroup = null
                    currentSimpleBlock = null
                } else {
                    currentSimpleBlock?.let { ensure(it.ref) }
                }

                while (!insideClusterBounds()) {
                    var elem = untilElement(ref, ID_SIMPLE_BLOCK, ID_GROUP_BLOCK) ?: return null

                    if (elem.type == ID_GROUP_BLOCK) {
                        currentBlockGroup = elem
                        val blockElem = untilElement(elem, ID_BLOCK)
                        if (blockElem == null) {
                            ensure(elem)
                            currentBlockGroup = null
                            continue
                        }
                        elem = blockElem
                    }

                    val block = readSimpleBlock(elem)
                    currentSimpleBlock = block
                    if (block.trackNumber == tracks[selectedTrack].trackNumber) {
                        block.data = stream.getView(block.dataSize)
                        block.absoluteTimeCodeNs = (block.relativeTimeCode + this.timecode) *
                            segment!!.info.timecodeScale
                        return block
                    }

                    ensure(elem)
                }
                return null
            }
    }

    companion object {
        private const val MAX_ELEMENT_BYTES = 64L * 1024 * 1024

        private const val ID_EMBL = 0x0A45DFA3
        private const val ID_EMBL_READ_VERSION = 0x02F7
        private const val ID_EMBL_DOC_TYPE = 0x0282
        private const val ID_EMBL_DOC_TYPE_READ_VERSION = 0x0285

        private const val ID_SEGMENT = 0x08538067

        private const val ID_INFO = 0x0549A966
        private const val ID_TIMECODE_SCALE = 0x0AD7B1
        private const val ID_DURATION = 0x489

        private const val ID_TRACKS = 0x0654AE6B
        private const val ID_TRACK_ENTRY = 0x2E
        private const val ID_TRACK_NUMBER = 0x57
        private const val ID_TRACK_TYPE = 0x03
        private const val ID_CODEC_ID = 0x06
        private const val ID_CODEC_PRIVATE = 0x23A2
        private const val ID_VIDEO = 0x60
        private const val ID_AUDIO = 0x61
        private const val ID_DEFAULT_DURATION = 0x3E383
        private const val ID_FLAG_LACING = 0x1C
        private const val ID_CODEC_DELAY = 0x16AA
        private const val ID_SEEK_PRE_ROLL = 0x16BB

        private const val ID_CLUSTER = 0x0F43B675
        private const val ID_TIMECODE = 0x67
        private const val ID_SIMPLE_BLOCK = 0x23
        private const val ID_BLOCK = 0x21
        private const val ID_GROUP_BLOCK = 0x20
    }
}
