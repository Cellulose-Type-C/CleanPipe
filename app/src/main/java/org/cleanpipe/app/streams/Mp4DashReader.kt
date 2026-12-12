package org.cleanpipe.app.streams

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.NoSuchElementException
import org.cleanpipe.app.streams.io.SharpStream

class Mp4DashReader(source: SharpStream) {
    enum class TrackKind {
        Audio,
        Video,
        Subtitles,
        Other
    }

    private val stream = DataReader(source)

    private var tracks: Array<Mp4Track>? = null
    private var _brands: IntArray? = null

    private var box: Box? = null
    private var moof: Moof? = null

    private var chunkZero = false
    private var selectedTrack = -1
    private var backupBox: Box? = null

    @Throws(IOException::class, NoSuchElementException::class)
    fun parse() {
        if (selectedTrack > -1) {
            return
        }

        var currentBox = readBox(ATOM_FTYP)
        val parsedBrands = parseFtyp(currentBox)
        _brands = parsedBrands
        when (parsedBrands[0]) {
            BRAND_DASH, BRAND_ISO5 -> Unit

            else -> throw NoSuchElementException(
                "Not a MPEG-4 DASH container, major brand is not 'dash' or 'iso5' is " +
                    boxName(parsedBrands[0])
            )
        }

        var moov: Moov? = null
        while (currentBox.type != ATOM_MOOF) {
            ensure(currentBox)
            currentBox = readBox()

            when (currentBox.type) {
                ATOM_MOOV -> moov = parseMoov(currentBox)
                ATOM_SIDX, ATOM_MFRA -> Unit
            }
        }

        if (moov == null) {
            throw IOException("The provided Mp4 doesn't have the 'moov' box")
        }

        val parsedTracks = Array(moov.trak.size) { i ->
            val track = Mp4Track()
            track.trak = moov.trak[i]

            moov.mvexTrex?.forEach { mvexTrex ->
                if (track.trak.tkhd.trackId == mvexTrex.trackId) {
                    track.trex = mvexTrex
                }
            }

            track.kind = when (moov.trak[i].mdia.hdlr.subType) {
                HANDLER_VIDE -> TrackKind.Video
                HANDLER_SOUN -> TrackKind.Audio
                HANDLER_SUBT -> TrackKind.Subtitles
                else -> TrackKind.Other
            }
            track
        }

        tracks = parsedTracks
        box = currentBox
        backupBox = currentBox
    }

    internal fun selectTrack(index: Int): Mp4Track {
        selectedTrack = index
        return tracks!![index]
    }

    val brands: IntArray
        get() = _brands ?: throw IllegalStateException("Not parsed")

    @Throws(IOException::class)
    fun rewind() {
        if (!stream.canRewind()) {
            throw IOException("The provided stream doesn't allow seek")
        }
        val b = backupBox ?: return

        box = b
        chunkZero = false

        stream.rewind()
        stream.skipBytes(b.offset + (DataReader.INTEGER_SIZE * 2))
    }

    val availableTracks: Array<Mp4Track>
        get() = tracks!!

    @Throws(IOException::class)
    fun getNextChunk(infoOnly: Boolean): Mp4DashChunk? {
        val track = tracks!![selectedTrack]

        while (stream.available()) {
            if (chunkZero) {
                ensure(box!!)
                if (!stream.available()) {
                    break
                }
                box = readBox()
            } else {
                chunkZero = true
            }

            val currentBox = box!!
            when (currentBox.type) {
                ATOM_MOOF -> {
                    if (moof != null) {
                        throw IOException("moof found without mdat")
                    }

                    val parsedMoof = parseMoof(currentBox, track.trak.tkhd.trackId)
                    moof = parsedMoof

                    val traf = parsedMoof.traf
                    if (traf != null) {
                        if (hasFlag(traf.trun.bFlags, 0x0001)) {
                            traf.trun.dataOffset -= (currentBox.size + 8).toInt()
                            if (traf.trun.dataOffset < 0) {
                                throw IOException(
                                    "trun box has wrong data offset, " +
                                        "points outside of concurrent mdat box"
                                )
                            }
                        }

                        if (traf.trun.chunkSize < 1) {
                            traf.trun.chunkSize = if (hasFlag(traf.tfhd.bFlags, 0x10)) {
                                traf.tfhd.defaultSampleSize * traf.trun.entryCount
                            } else {
                                (currentBox.size - 8).toInt()
                            }
                        }
                        if (!hasFlag(traf.trun.bFlags, 0x900) && traf.trun.chunkDuration == 0) {
                            if (hasFlag(traf.tfhd.bFlags, 0x20)) {
                                traf.trun.chunkDuration =
                                    traf.tfhd.defaultSampleDuration * traf.trun.entryCount
                            }
                        }
                    }
                }

                ATOM_MDAT -> {
                    val currentMoof = moof ?: throw IOException("mdat found without moof")

                    if (currentMoof.traf == null) {
                        moof = null
                        continue
                    }

                    val chunk = Mp4DashChunk()
                    chunk.moof = currentMoof
                    if (!infoOnly) {
                        chunk.data = stream.getView(currentMoof.traf!!.trun.chunkSize)
                    }

                    moof = null
                    stream.skipBytes(chunk.moof.traf!!.trun.dataOffset.toLong())
                    return chunk
                }
            }
        }

        return null
    }

    private fun boxName(ref: Box): String = boxName(ref.type)

    private fun boxName(type: Int): String {
        return String(ByteBuffer.allocate(4).putInt(type).array(), StandardCharsets.UTF_8)
    }

    @Throws(IOException::class)
    private fun readBox(): Box {
        val b = Box()
        b.offset = stream.position()
        b.size = stream.readUnsignedInt()
        b.type = stream.readInt()

        if (b.size == 1L) {
            b.size = stream.readLong()
        }
        return b
    }

    @Throws(IOException::class)
    private fun readBox(expected: Int): Box {
        val b = readBox()
        if (b.type != expected) {
            throw NoSuchElementException("expected ${boxName(expected)} found ${boxName(b)}")
        }
        return b
    }

    @Throws(IOException::class)
    private fun readFullBox(ref: Box): ByteArray {
        if (ref.size < 8 || ref.size > MAX_BOX_BYTES) {
            throw IOException("Box size ${ref.size} is out of range: type=${boxName(ref.type)}")
        }
        val size = ref.size.toInt()
        val buffer = ByteBuffer.allocate(size)
        buffer.putInt(size)
        buffer.putInt(ref.type)

        val read = size - 8
        if (stream.read(buffer.array(), 8, read) != read) {
            throw EOFException(
                "EOF reached in box: type=${boxName(ref.type)} offset=${ref.offset} size=${ref.size}"
            )
        }
        return buffer.array()
    }

    @Throws(IOException::class)
    private fun ensure(ref: Box) {
        val skip = ref.offset + ref.size - stream.position()
        if (skip == 0L) {
            return
        } else if (skip < 0L) {
            throw EOFException(
                "parser go beyond limits of the box. type=${boxName(ref)} offset=${ref.offset} " +
                    "size=${ref.size} position=${stream.position()}"
            )
        }
        stream.skipBytes(skip)
    }

    @Throws(IOException::class)
    private fun untilBox(ref: Box, vararg expected: Int): Box? {
        while (stream.position() < (ref.offset + ref.size)) {
            val b = readBox()
            for (type in expected) {
                if (b.type == type) {
                    return b
                }
            }
            ensure(b)
        }
        return null
    }

    @Throws(IOException::class)
    private fun untilAnyBox(ref: Box): Box? {
        if (stream.position() >= (ref.offset + ref.size)) {
            return null
        }
        return readBox()
    }

    @Throws(IOException::class)
    private fun parseMoof(ref: Box, trackId: Int): Moof {
        val obj = Moof()

        var b = readBox(ATOM_MFHD)
        obj.mfhdSequenceNumber = parseMfhd()
        ensure(b)

        while (true) {
            b = untilBox(ref, ATOM_TRAF) ?: break
            obj.traf = parseTraf(b, trackId)
            ensure(b)

            if (obj.traf != null) {
                return obj
            }
        }
        return obj
    }

    @Throws(IOException::class)
    private fun parseMfhd(): Int {
        stream.skipBytes(4)
        return stream.readInt()
    }

    @Throws(IOException::class)
    private fun parseTraf(ref: Box, trackId: Int): Traf? {
        val traf = Traf()

        var b = readBox(ATOM_TFHD)
        val parsedTfhd = parseTfhd(trackId)
        ensure(b)

        if (parsedTfhd == null) {
            return null
        }
        traf.tfhd = parsedTfhd

        b = untilBox(ref, ATOM_TRUN, ATOM_TFDT)!!
        if (b.type == ATOM_TFDT) {
            traf.tfdt = parseTfdt()
            ensure(b)
            b = readBox(ATOM_TRUN)
        }

        traf.trun = parseTrun()
        ensure(b)
        return traf
    }

    @Throws(IOException::class)
    private fun parseTfhd(trackId: Int): Tfhd? {
        val obj = Tfhd()
        obj.bFlags = stream.readInt()
        obj.trackId = stream.readInt()

        if (trackId != -1 && obj.trackId != trackId) {
            return null
        }

        if (hasFlag(obj.bFlags, 0x01)) {
            stream.skipBytes(8)
        }
        if (hasFlag(obj.bFlags, 0x02)) {
            stream.skipBytes(4)
        }
        if (hasFlag(obj.bFlags, 0x08)) {
            obj.defaultSampleDuration = stream.readInt()
        }
        if (hasFlag(obj.bFlags, 0x10)) {
            obj.defaultSampleSize = stream.readInt()
        }
        if (hasFlag(obj.bFlags, 0x20)) {
            obj.defaultSampleFlags = stream.readInt()
        }
        return obj
    }

    @Throws(IOException::class)
    private fun parseTfdt(): Long {
        val version = stream.read()
        stream.skipBytes(3)
        return if (version == 0) stream.readUnsignedInt() else stream.readLong()
    }

    @Throws(IOException::class)
    private fun parseTrun(): Trun {
        val obj = Trun()
        obj.bFlags = stream.readInt()
        obj.entryCount = stream.readInt()

        obj.entriesRowSize = 0
        if (hasFlag(obj.bFlags, 0x0100)) obj.entriesRowSize += 4
        if (hasFlag(obj.bFlags, 0x0200)) obj.entriesRowSize += 4
        if (hasFlag(obj.bFlags, 0x0400)) obj.entriesRowSize += 4
        if (hasFlag(obj.bFlags, 0x0800)) obj.entriesRowSize += 4
        val entriesBytes = obj.entriesRowSize.toLong() * obj.entryCount.toLong()
        if (obj.entryCount < 0 || entriesBytes < 0 || entriesBytes > MAX_ENTRIES_BYTES) {
            throw IOException("Trun entry count ${obj.entryCount} is out of range")
        }
        obj.bEntries = ByteArray(entriesBytes.toInt())

        if (hasFlag(obj.bFlags, 0x0001)) {
            obj.dataOffset = stream.readInt()
        }
        if (hasFlag(obj.bFlags, 0x0004)) {
            obj.bFirstSampleFlags = stream.readInt()
        }

        stream.read(obj.bEntries)

        for (i in 0 until obj.entryCount) {
            val entry = obj.getEntry(i)
            if (hasFlag(obj.bFlags, 0x0100)) {
                obj.chunkDuration += entry.sampleDuration
            }
            if (hasFlag(obj.bFlags, 0x0200)) {
                obj.chunkSize += entry.sampleSize
            }
            if (hasFlag(obj.bFlags, 0x0800) && !hasFlag(obj.bFlags, 0x0100)) {
                obj.chunkDuration += entry.sampleCompositionTimeOffset
            }
        }

        return obj
    }

    @Throws(IOException::class)
    private fun parseFtyp(ref: Box): IntArray {
        var i = 0
        val list = IntArray(((ref.offset + ref.size - stream.position() - 4) / 4).toInt())
        list[i++] = stream.readInt()
        stream.skipBytes(4)
        while (i < list.size) {
            list[i] = stream.readInt()
            i++
        }
        return list
    }

    @Throws(IOException::class)
    private fun parseMvhd(): Mvhd {
        val version = stream.read()
        stream.skipBytes(3)
        stream.skipBytes((2 * (if (version == 0) 4 else 8)).toLong())

        val obj = Mvhd()
        obj.timeScale = stream.readUnsignedInt()
        stream.skipBytes((if (version == 0) 4 else 8).toLong())
        stream.skipBytes(76)
        obj.nextTrackId = stream.readUnsignedInt()
        return obj
    }

    @Throws(IOException::class)
    private fun parseTkhd(): Tkhd {
        val version = stream.read()
        val obj = Tkhd()

        stream.skipBytes((3 + (2 * (if (version == 0) 4 else 8))).toLong())
        obj.trackId = stream.readInt()
        stream.skipBytes(4)
        obj.duration = if (version == 0) stream.readUnsignedInt() else stream.readLong()
        stream.skipBytes(2 * 4)

        obj.bLayer = stream.readShort()
        obj.bAlternateGroup = stream.readShort()
        obj.bVolume = stream.readShort()
        stream.skipBytes(2)

        obj.matrix = ByteArray(9 * 4)
        stream.read(obj.matrix)

        obj.bWidth = stream.readInt()
        obj.bHeight = stream.readInt()
        return obj
    }

    @Throws(IOException::class)
    private fun parseTrak(ref: Box): Trak {
        val trak = Trak()

        var b = readBox(ATOM_TKHD)
        trak.tkhd = parseTkhd()
        ensure(b)

        while (true) {
            b = untilBox(ref, ATOM_MDIA, ATOM_EDTS) ?: break
            when (b.type) {
                ATOM_MDIA -> trak.mdia = parseMdia(b)
                ATOM_EDTS -> trak.edstElst = parseEdts(b)
            }
            ensure(b)
        }
        return trak
    }

    @Throws(IOException::class)
    private fun parseMdia(ref: Box): Mdia {
        val obj = Mdia()

        while (true) {
            val b = untilBox(ref, ATOM_MDHD, ATOM_HDLR, ATOM_MINF) ?: break
            when (b.type) {
                ATOM_MDHD -> {
                    obj.mdhd = readFullBox(b)
                    val buffer = ByteBuffer.wrap(obj.mdhd)
                    val version = buffer.get(8)
                    buffer.position(12 + ((if (version == 0.toByte()) 4 else 8) * 2))
                    obj.mdhdTimeScale = buffer.int
                }

                ATOM_HDLR -> obj.hdlr = parseHdlr(b)

                ATOM_MINF -> obj.minf = parseMinf(b)
            }
            ensure(b)
        }
        return obj
    }

    @Throws(IOException::class)
    private fun parseHdlr(ref: Box): Hdlr {
        stream.skipBytes(4)
        val obj = Hdlr()
        obj.bReserved = ByteArray(12)
        obj.type = stream.readInt()
        obj.subType = stream.readInt()
        stream.read(obj.bReserved)
        stream.skipBytes((ref.offset + ref.size) - stream.position())
        return obj
    }

    @Throws(IOException::class)
    private fun parseMoov(ref: Box): Moov {
        var b = readBox(ATOM_MVHD)
        val moov = Moov()
        moov.mvhd = parseMvhd()
        ensure(b)

        // nextTrackId is stream-controlled; it sizes a guess, never an allocation need.
        val tmp = ArrayList<Trak>(moov.mvhd.nextTrackId.toInt().coerceIn(0, 1024))
        while (true) {
            b = untilBox(ref, ATOM_TRAK, ATOM_MVEX) ?: break
            when (b.type) {
                ATOM_TRAK -> tmp.add(parseTrak(b))
                ATOM_MVEX -> moov.mvexTrex = parseMvex(b, moov.mvhd.nextTrackId.toInt())
            }
            ensure(b)
        }

        moov.trak = tmp.toTypedArray()
        return moov
    }

    @Throws(IOException::class)
    private fun parseMvex(ref: Box, possibleTrackCount: Int): Array<Trex> {
        val tmp = ArrayList<Trex>(possibleTrackCount)
        while (true) {
            val b = untilBox(ref, ATOM_TREX) ?: break
            tmp.add(parseTrex())
            ensure(b)
        }
        return tmp.toTypedArray()
    }

    @Throws(IOException::class)
    private fun parseTrex(): Trex {
        stream.skipBytes(4)
        val obj = Trex()
        obj.trackId = stream.readInt()
        obj.defaultSampleDescriptionIndex = stream.readInt()
        obj.defaultSampleDuration = stream.readInt()
        obj.defaultSampleSize = stream.readInt()
        obj.defaultSampleFlags = stream.readInt()
        return obj
    }

    @Throws(IOException::class)
    private fun parseEdts(ref: Box): Elst? {
        untilBox(ref, ATOM_ELST) ?: return null
        val obj = Elst()
        val v1 = stream.read() == 1
        stream.skipBytes(3)

        val entryCount = stream.readInt()
        if (entryCount < 1) {
            obj.bMediaRate = 0x00010000
            return obj
        }

        if (v1) {
            stream.skipBytes(DataReader.LONG_SIZE.toLong())
            obj.mediaTime = stream.readLong()
            stream.skipBytes((entryCount - 1).toLong() * (DataReader.LONG_SIZE * 2))
        } else {
            stream.skipBytes(DataReader.INTEGER_SIZE.toLong())
            obj.mediaTime = stream.readInt().toLong()
        }

        obj.bMediaRate = stream.readInt()
        return obj
    }

    @Throws(IOException::class)
    private fun parseMinf(ref: Box): Minf {
        val obj = Minf()
        while (true) {
            val b = untilAnyBox(ref) ?: break
            when (b.type) {
                ATOM_DINF -> obj.dinf = readFullBox(b)
                ATOM_STBL -> obj.stblStsd = parseStbl(b)
                ATOM_VMHD, ATOM_SMHD -> obj.mhd = readFullBox(b)
            }
            ensure(b)
        }
        return obj
    }

    @Throws(IOException::class)
    private fun parseStbl(ref: Box): ByteArray {
        val b = untilBox(ref, ATOM_STSD) ?: return ByteArray(0)
        return readFullBox(b)
    }

    internal class Box {
        var type: Int = 0
        var offset: Long = 0
        var size: Long = 0
    }

    class Moof {
        var mfhdSequenceNumber: Int = 0
        var traf: Traf? = null
    }

    class Traf {
        lateinit var tfhd: Tfhd
        var tfdt: Long = 0
        lateinit var trun: Trun
    }

    class Tfhd {
        var bFlags: Int = 0
        var trackId: Int = 0
        var defaultSampleDuration: Int = 0
        var defaultSampleSize: Int = 0
        var defaultSampleFlags: Int = 0
    }

    internal class TrunEntry {
        var sampleDuration: Int = 0
        var sampleSize: Int = 0
        var sampleFlags: Int = 0
        var sampleCompositionTimeOffset: Int = 0

        var hasCompositionTimeOffset: Boolean = false
        var isKeyframe: Boolean = false
    }

    class Trun {
        var chunkDuration: Int = 0
        var chunkSize: Int = 0
        var bFlags: Int = 0
        var bFirstSampleFlags: Int = 0
        var dataOffset: Int = 0
        var entryCount: Int = 0
        lateinit var bEntries: ByteArray
        var entriesRowSize: Int = 0

        internal fun getEntry(i: Int): TrunEntry {
            val buffer = ByteBuffer.wrap(bEntries, i * entriesRowSize, entriesRowSize)
            val entry = TrunEntry()

            if (hasFlag(bFlags, 0x0100)) entry.sampleDuration = buffer.int
            if (hasFlag(bFlags, 0x0200)) entry.sampleSize = buffer.int
            if (hasFlag(bFlags, 0x0400)) entry.sampleFlags = buffer.int
            if (hasFlag(bFlags, 0x0800)) entry.sampleCompositionTimeOffset = buffer.int

            entry.hasCompositionTimeOffset = hasFlag(bFlags, 0x0800)
            entry.isKeyframe = !hasFlag(entry.sampleFlags, 0x10000)
            return entry
        }

        internal fun getAbsoluteEntry(i: Int, header: Tfhd): TrunEntry {
            val entry = getEntry(i)

            if (!hasFlag(bFlags, 0x0100) && hasFlag(header.bFlags, 0x20)) {
                entry.sampleFlags = header.defaultSampleFlags
            }
            if (!hasFlag(bFlags, 0x0200) && hasFlag(header.bFlags, 0x10)) {
                entry.sampleSize = header.defaultSampleSize
            }
            if (!hasFlag(bFlags, 0x0100) && hasFlag(header.bFlags, 0x08)) {
                entry.sampleDuration = header.defaultSampleDuration
            }
            if (i == 0 && hasFlag(bFlags, 0x0004)) {
                entry.sampleFlags = bFirstSampleFlags
            }
            return entry
        }
    }

    class Tkhd {
        var trackId: Int = 0
        var duration: Long = 0
        var bVolume: Short = 0
        var bWidth: Int = 0
        var bHeight: Int = 0
        lateinit var matrix: ByteArray
        var bLayer: Short = 0
        var bAlternateGroup: Short = 0
    }

    class Trak {
        lateinit var tkhd: Tkhd
        var edstElst: Elst? = null
        lateinit var mdia: Mdia
    }

    internal class Mvhd {
        var timeScale: Long = 0
        var nextTrackId: Long = 0
    }

    internal class Moov {
        lateinit var mvhd: Mvhd
        lateinit var trak: Array<Trak>
        var mvexTrex: Array<Trex>? = null
    }

    class Trex {
        internal var trackId: Int = 0
        var defaultSampleDescriptionIndex: Int = 0
        var defaultSampleDuration: Int = 0
        var defaultSampleSize: Int = 0
        var defaultSampleFlags: Int = 0
    }

    class Elst {
        var mediaTime: Long = 0
        var bMediaRate: Int = 0
    }

    class Mdia {
        var mdhdTimeScale: Int = 0
        lateinit var mdhd: ByteArray
        lateinit var hdlr: Hdlr
        lateinit var minf: Minf
    }

    class Hdlr {
        var type: Int = 0
        var subType: Int = 0
        lateinit var bReserved: ByteArray
    }

    class Minf {
        lateinit var dinf: ByteArray
        lateinit var stblStsd: ByteArray
        lateinit var mhd: ByteArray
    }

    class Mp4Track {
        lateinit var kind: TrackKind
        lateinit var trak: Trak
        var trex: Trex? = null
    }

    class Mp4DashChunk {
        var data: InputStream? = null
        lateinit var moof: Moof
        private var i = 0

        internal fun getNextSampleInfo(): TrunEntry? {
            val traf = moof.traf!!
            if (i >= traf.trun.entryCount) {
                return null
            }
            return traf.trun.getAbsoluteEntry(i++, traf.tfhd)
        }

        @Throws(IOException::class)
        fun getNextSample(): Mp4DashSample? {
            val streamData = data ?: throw IllegalStateException("This chunk has info only")
            val traf = moof.traf!!
            if (i >= traf.trun.entryCount) {
                return null
            }

            val sample = Mp4DashSample()
            sample.info = traf.trun.getAbsoluteEntry(i++, traf.tfhd)
            if (sample.info.sampleSize < 0 || sample.info.sampleSize > MAX_SAMPLE_BYTES) {
                throw IOException("Sample size ${sample.info.sampleSize} is out of range")
            }
            sample.data = ByteArray(sample.info.sampleSize)

            if (streamData.read(sample.data) != sample.info.sampleSize) {
                throw EOFException("EOF reached while reading a sample")
            }
            return sample
        }
    }

    class Mp4DashSample {
        internal lateinit var info: TrunEntry
        lateinit var data: ByteArray
    }

    companion object {
        // Sizes in a downloaded segment can be lies; every allocation below is bounded
        // by one of these rather than by the (unchecked) header values alone.
        private const val MAX_BOX_BYTES = 64L * 1024 * 1024
        private const val MAX_ENTRIES_BYTES = 64L * 1024 * 1024
        private const val MAX_SAMPLE_BYTES = 256L * 1024 * 1024

        private const val ATOM_MOOF = 0x6D6F6F66
        private const val ATOM_MFHD = 0x6D666864
        private const val ATOM_TRAF = 0x74726166
        private const val ATOM_TFHD = 0x74666864
        private const val ATOM_TFDT = 0x74666474
        private const val ATOM_TRUN = 0x7472756E
        private const val ATOM_MDIA = 0x6D646961
        private const val ATOM_FTYP = 0x66747970
        private const val ATOM_SIDX = 0x73696478
        private const val ATOM_MOOV = 0x6D6F6F76
        private const val ATOM_MDAT = 0x6D646174
        private const val ATOM_MVHD = 0x6D766864
        private const val ATOM_TRAK = 0x7472616B
        private const val ATOM_MVEX = 0x6D766578
        private const val ATOM_TREX = 0x74726578
        private const val ATOM_TKHD = 0x746B6864
        private const val ATOM_MFRA = 0x6D667261
        private const val ATOM_MDHD = 0x6D646864
        private const val ATOM_EDTS = 0x65647473
        private const val ATOM_ELST = 0x656C7374
        private const val ATOM_HDLR = 0x68646C72
        private const val ATOM_MINF = 0x6D696E66
        private const val ATOM_DINF = 0x64696E66
        private const val ATOM_STBL = 0x7374626C
        private const val ATOM_STSD = 0x73747364
        private const val ATOM_VMHD = 0x766D6864
        private const val ATOM_SMHD = 0x736D6864

        private const val BRAND_DASH = 0x64617368
        private const val BRAND_ISO5 = 0x69736F35

        private const val HANDLER_VIDE = 0x76696465
        private const val HANDLER_SOUN = 0x736F756E
        private const val HANDLER_SUBT = 0x73756274

        @JvmStatic
        fun hasFlag(flags: Int, mask: Int): Boolean = (flags and mask) == mask
    }
}
