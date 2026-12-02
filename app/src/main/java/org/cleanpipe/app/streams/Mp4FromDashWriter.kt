package org.cleanpipe.app.streams

import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.math.ceil
import kotlin.math.min
import org.cleanpipe.app.streams.Mp4DashReader.Hdlr
import org.cleanpipe.app.streams.Mp4DashReader.Mdia
import org.cleanpipe.app.streams.Mp4DashReader.Mp4DashChunk
import org.cleanpipe.app.streams.Mp4DashReader.Mp4DashSample
import org.cleanpipe.app.streams.Mp4DashReader.Mp4Track
import org.cleanpipe.app.streams.Mp4DashReader.TrackKind
import org.cleanpipe.app.streams.io.SharpStream

class Mp4FromDashWriter(vararg sources: SharpStream) : Closeable {
    private val time: Long = (System.currentTimeMillis() / 1000L) + EPOCH_OFFSET
    private var auxBuffer: ByteBuffer? = null
    private var outStream: SharpStream? = null

    private var lastWriteOffset: Long = -1
    private var writeOffset: Long = 0

    private var moovSimulation = true
    var isDone = false
        private set
    var isParsed = false
        private set

    private var tracks: Array<Mp4Track>? = null
    private var sourceTracks: Array<out SharpStream>? = sources

    private var readers: Array<Mp4DashReader?>? = arrayOfNulls(sources.size)
    private var readersChunks: Array<Mp4DashChunk?>? = arrayOfNulls(sources.size)

    private var overrideMainBrand = 0x00
    private val compatibleBrands = ArrayList<Int>(5)

    init {
        for (src in sources) {
            if (!src.canRewind() && !src.canRead()) {
                throw IOException("All sources must be readable and allow rewind")
            }
        }
        compatibleBrands.add(0x6D703431) // mp41
        compatibleBrands.add(0x69736F6D) // isom
        compatibleBrands.add(0x69736F32) // iso2
    }

    fun getTracksFromSource(sourceIndex: Int): Array<Mp4Track> {
        check(isParsed) { "All sources must be parsed first" }
        return readers!![sourceIndex]!!.availableTracks
    }

    @Throws(IOException::class)
    fun parseSources() {
        check(!isDone) { "already done" }
        check(!isParsed) { "already parsed" }

        try {
            val r = readers!!
            val srcs = sourceTracks!!
            for (i in r.indices) {
                r[i] = Mp4DashReader(srcs[i]).also { it.parse() }
            }
        } finally {
            isParsed = true
        }
    }

    @Throws(IOException::class)
    fun selectTracks(vararg trackIndex: Int) {
        if (isDone) {
            throw IOException("already done")
        }
        if (tracks != null) {
            throw IOException("tracks already selected")
        }

        try {
            val r = readers!!
            tracks = Array(r.size) { i ->
                r[i]!!.selectTrack(trackIndex[i])
            }
        } finally {
            isParsed = true
        }
    }

    fun setMainBrand(brand: Int) {
        overrideMainBrand = brand
    }

    @Throws(IOException::class)
    override fun close() {
        isDone = true
        isParsed = true

        sourceTracks?.forEach { it.close() }

        tracks = null
        sourceTracks = null
        readers = null
        readersChunks = null
        auxBuffer = null
        outStream = null
    }

    @Throws(IOException::class)
    fun build(output: SharpStream) {
        if (isDone) {
            throw RuntimeException("already done")
        }
        if (!output.canWrite()) {
            throw IOException("the provided output is not writable")
        }

        outStream = output
        val r = readers!!
        val trks = tracks!!

        var read: Long = 8 // mdat box header size
        var totalSampleSize: Long = 0
        val sampleExtra = IntArray(r.size)
        val defaultMediaTime = IntArray(r.size)
        val defaultSampleDuration = IntArray(r.size)
        val sampleCount = IntArray(r.size)

        val tablesInfo = Array(trks.size) { TablesInfo() }

        val singleSampleBuffer = if (trks.size == 1 && trks[0].kind == TrackKind.Audio) {
            trks[0].trak.mdia.mdhdTimeScale / 1000
        } else {
            -1
        }

        for (i in r.indices) {
            var samplesSize = 0
            var sampleSizeChanges = 0
            var compositionOffsetLast = -1

            while (true) {
                val chunk = r[i]!!.getNextChunk(true) ?: break
                val traf = chunk.moof.traf!!

                if (defaultMediaTime[i] < 1 && traf.tfhd.defaultSampleDuration > 0) {
                    defaultMediaTime[i] = traf.tfhd.defaultSampleDuration
                }

                read += traf.trun.chunkSize
                sampleExtra[i] += traf.trun.chunkDuration

                while (true) {
                    val info = chunk.getNextSampleInfo() ?: break
                    if (info.isKeyframe) {
                        tablesInfo[i].stss++
                    }

                    if (info.sampleDuration > defaultSampleDuration[i]) {
                        defaultSampleDuration[i] = info.sampleDuration
                    }

                    tablesInfo[i].stsz++
                    if (samplesSize != info.sampleSize) {
                        samplesSize = info.sampleSize
                        sampleSizeChanges++
                    }

                    if (info.hasCompositionTimeOffset &&
                        info.sampleCompositionTimeOffset != compositionOffsetLast
                    ) {
                        tablesInfo[i].ctts++
                        compositionOffsetLast = info.sampleCompositionTimeOffset
                    }

                    totalSampleSize += info.sampleSize
                }
            }

            if (defaultMediaTime[i] < 1) {
                defaultMediaTime[i] = defaultSampleDuration[i]
            }

            r[i]!!.rewind()

            if (singleSampleBuffer > 0) {
                initChunkTables(tablesInfo[i], singleSampleBuffer, singleSampleBuffer)
            } else {
                initChunkTables(tablesInfo[i], SAMPLES_PER_CHUNK_INIT.toInt(), SAMPLES_PER_CHUNK.toInt())
            }

            sampleCount[i] = tablesInfo[i].stsz

            if (sampleSizeChanges == 1) {
                tablesInfo[i].stsz = 0
                tablesInfo[i].stszDefault = samplesSize
            } else {
                tablesInfo[i].stszDefault = 0
            }

            if (tablesInfo[i].stss == tablesInfo[i].stsz) {
                tablesInfo[i].stss = -1
            }

            if (trks[i].trak.tkhd.duration < 1) {
                trks[i].trak.tkhd.duration = sampleExtra[i].toLong()
            }
        }

        val is64 = read > THRESHOLD_FOR_CO64

        val auxSize = makeMoov(defaultMediaTime, tablesInfo, is64)

        if (auxSize < THRESHOLD_MOOV_LENGTH) {
            auxBuffer = ByteBuffer.allocate(auxSize)
        }

        moovSimulation = false
        writeOffset = 0

        val ftypSize = makeFtyp()

        if (auxSize > 0) {
            var length = auxSize
            val buffer = ByteArray(64 * 1024)
            while (length > 0) {
                val count = min(length, buffer.size)
                outWrite(buffer, count)
                length -= count
            }
        }

        if (auxBuffer == null) {
            outSeek(ftypSize.toLong())
        }

        makeMoov(defaultMediaTime, tablesInfo, is64)

        for (i in r.indices) {
            writeEntryArray(tablesInfo[i].stts, 2, sampleCount[i], defaultSampleDuration[i])
            writeEntryArray(
                tablesInfo[i].stsc,
                tablesInfo[i].stscBEntries!!.size,
                *tablesInfo[i].stscBEntries!!
            )
            tablesInfo[i].stscBEntries = null
            if (tablesInfo[i].ctts > 0) {
                sampleCount[i] = 1
                sampleExtra[i] = -1
            }
            if (tablesInfo[i].sbgp > 0) {
                writeEntryArray(tablesInfo[i].sbgp, 1, sampleCount[i])
            }
        }

        if (auxBuffer == null) {
            outRestore()
        }

        outWrite(makeMdat(totalSampleSize, is64))

        val sampleIndex = IntArray(r.size)
        val chunkLimit = if (singleSampleBuffer > 0) singleSampleBuffer else SAMPLES_PER_CHUNK.toInt()
        val sizes = IntArray(chunkLimit)
        val sync = IntArray(chunkLimit)

        var written = r.size
        while (written > 0) {
            written = 0

            for (i in r.indices) {
                if (sampleIndex[i] < 0) {
                    continue
                }

                val chunkOffset = writeOffset
                var syncCount = 0
                val limit = if (singleSampleBuffer > 0) {
                    singleSampleBuffer
                } else {
                    if (sampleIndex[i] == 0) SAMPLES_PER_CHUNK_INIT.toInt() else SAMPLES_PER_CHUNK.toInt()
                }

                var j = 0
                while (j < limit) {
                    val sample = getNextSample(i)

                    if (sample == null) {
                        if (tablesInfo[i].ctts > 0 && sampleExtra[i] >= 0) {
                            writeEntryArray(tablesInfo[i].ctts, 1, sampleCount[i], sampleExtra[i])
                            outRestore()
                        }
                        sampleIndex[i] = -1
                        break
                    }

                    sampleIndex[i]++

                    if (tablesInfo[i].ctts > 0) {
                        if (sample.info.sampleCompositionTimeOffset == sampleExtra[i]) {
                            sampleCount[i]++
                        } else {
                            if (sampleExtra[i] >= 0) {
                                tablesInfo[i].ctts = writeEntryArray(
                                    tablesInfo[i].ctts,
                                    2,
                                    sampleCount[i],
                                    sampleExtra[i]
                                )
                                outRestore()
                            }
                            sampleCount[i] = 1
                            sampleExtra[i] = sample.info.sampleCompositionTimeOffset
                        }
                    }

                    if (tablesInfo[i].stss > 0 && sample.info.isKeyframe) {
                        sync[syncCount++] = sampleIndex[i]
                    }

                    if (tablesInfo[i].stsz > 0) {
                        sizes[j] = sample.data.size
                    }

                    outWrite(sample.data, sample.data.size)
                    j++
                }

                if (j > 0) {
                    written++

                    if (tablesInfo[i].stsz > 0) {
                        tablesInfo[i].stsz = writeEntryArray(tablesInfo[i].stsz, j, *sizes)
                    }

                    if (syncCount > 0) {
                        tablesInfo[i].stss = writeEntryArray(tablesInfo[i].stss, syncCount, *sync)
                    }

                    if (tablesInfo[i].stco > 0) {
                        tablesInfo[i].stco = if (is64) {
                            writeEntry64(tablesInfo[i].stco, chunkOffset)
                        } else {
                            writeEntryArray(tablesInfo[i].stco, 1, chunkOffset.toInt())
                        }
                    }

                    outRestore()
                }
            }
        }

        auxBuffer?.let { buf ->
            outSeek(ftypSize.toLong())
            outStream!!.write(buf.array(), 0, buf.capacity())
            auxBuffer = null
        }
    }

    @Throws(IOException::class)
    private fun getNextSample(track: Int): Mp4DashSample? {
        val chunks = readersChunks!!
        if (chunks[track] == null) {
            chunks[track] = readers!![track]!!.getNextChunk(false)
            if (chunks[track] == null) {
                return null
            }
        }

        val sample = chunks[track]!!.getNextSample()
        if (sample == null) {
            chunks[track] = null
            return getNextSample(track)
        }
        return sample
    }

    @Throws(IOException::class)
    private fun writeEntry64(offset: Int, value: Long): Int {
        outBackup()
        auxSeek(offset)
        auxWrite(ByteBuffer.allocate(8).putLong(value).array())
        return offset + 8
    }

    @Throws(IOException::class)
    private fun writeEntryArray(offset: Int, count: Int, vararg values: Int): Int {
        outBackup()
        auxSeek(offset)

        val size = count * 4
        val buffer = ByteBuffer.allocate(size)
        for (i in 0 until count) {
            buffer.putInt(values[i])
        }
        auxWrite(buffer.array())
        return offset + size
    }

    private fun outBackup() {
        if (auxBuffer == null && lastWriteOffset < 0) {
            lastWriteOffset = writeOffset
        }
    }

    @Throws(IOException::class)
    private fun outRestore() {
        if (lastWriteOffset > 0) {
            outSeek(lastWriteOffset)
            lastWriteOffset = -1
        }
    }

    private fun initChunkTables(tables: TablesInfo, firstCount: Int, successiveCount: Int) {
        val totalSamples = tables.stsz - firstCount
        val chunkAmount = totalSamples / successiveCount.toFloat()
        val remainChunkOffset = ceil(chunkAmount).toInt()
        val remain = remainChunkOffset != chunkAmount.toInt()
        var index = 0

        tables.stsc = 1
        if (firstCount != successiveCount) {
            tables.stsc++
        }
        if (remain) {
            tables.stsc++
        }

        val entries = IntArray(tables.stsc * 3)
        tables.stscBEntries = entries
        tables.stco = remainChunkOffset + 1

        entries[index++] = 1
        entries[index++] = firstCount
        entries[index++] = 1

        if (firstCount != successiveCount) {
            entries[index++] = 2
            entries[index++] = successiveCount
            entries[index++] = 1
        }

        if (remain) {
            entries[index++] = remainChunkOffset + 1
            entries[index++] = totalSamples % successiveCount
            entries[index] = 1
        }
    }

    @Throws(IOException::class)
    private fun outWrite(buffer: ByteArray) {
        outWrite(buffer, buffer.size)
    }

    @Throws(IOException::class)
    private fun outWrite(buffer: ByteArray, count: Int) {
        writeOffset += count
        outStream!!.write(buffer, 0, count)
    }

    @Throws(IOException::class)
    private fun outSeek(offset: Long) {
        val out = outStream!!
        when {
            out.canSeek() -> {
                out.seek(offset)
                writeOffset = offset
            }

            out.canRewind() -> {
                out.rewind()
                writeOffset = 0
                outSkip(offset)
            }

            else -> throw IOException("cannot seek or rewind the output stream")
        }
    }

    @Throws(IOException::class)
    private fun outSkip(amount: Long) {
        outStream!!.skip(amount)
        writeOffset += amount
    }

    @Throws(IOException::class)
    private fun lengthFor(offset: Int): Int {
        val size = auxOffset() - offset
        if (moovSimulation) {
            return size
        }

        auxSeek(offset)
        auxWrite(size)
        auxSkip(size - 4)
        return size
    }

    @Throws(IOException::class)
    private fun make(type: Int, extra: Int, columns: Int, rows: Int): Int {
        val base: Byte = 16
        val size = columns * rows * 4
        var total = size + base
        var offset = auxOffset()

        if (extra >= 0) {
            total += 4
        }

        auxWrite(
            ByteBuffer.allocate(12)
                .putInt(total)
                .putInt(type)
                .putInt(0x00)
                .array()
        )

        if (extra >= 0) {
            offset += 4
            auxWrite(extra)
        }

        auxWrite(rows)
        auxSkip(size)
        return offset + base
    }

    @Throws(IOException::class)
    private fun auxWrite(value: Int) {
        auxWrite(ByteBuffer.allocate(4).putInt(value).array())
    }

    @Throws(IOException::class)
    private fun auxWrite(buffer: ByteArray) {
        when {
            moovSimulation -> writeOffset += buffer.size
            auxBuffer == null -> outWrite(buffer, buffer.size)
            else -> auxBuffer!!.put(buffer)
        }
    }

    @Throws(IOException::class)
    private fun auxSeek(offset: Int) {
        when {
            moovSimulation -> writeOffset = offset.toLong()
            auxBuffer == null -> outSeek(offset.toLong())
            else -> auxBuffer!!.position(offset)
        }
    }

    @Throws(IOException::class)
    private fun auxSkip(amount: Int) {
        when {
            moovSimulation -> writeOffset += amount
            auxBuffer == null -> outSkip(amount.toLong())
            else -> auxBuffer!!.position(auxBuffer!!.position() + amount)
        }
    }

    private fun auxOffset(): Int {
        return auxBuffer?.position() ?: writeOffset.toInt()
    }

    @Throws(IOException::class)
    private fun makeFtyp(): Int {
        var size = 16 + (compatibleBrands.size * 4)
        if (overrideMainBrand != 0) {
            size += 4
        }

        val buffer = ByteBuffer.allocate(size)
        buffer.putInt(size)
        buffer.putInt(0x66747970) // "ftyp"

        if (overrideMainBrand == 0) {
            buffer.putInt(0x6D703432) // "mp42"
            buffer.putInt(512)
        } else {
            buffer.putInt(overrideMainBrand)
            buffer.putInt(0)
            buffer.putInt(0x6D703432)
        }

        for (brand in compatibleBrands) {
            buffer.putInt(brand)
        }

        outWrite(buffer.array())
        return size
    }

    private fun makeMdat(refSize: Long, is64: Boolean): ByteArray {
        val size = refSize + if (is64) 16 else 8
        val buffer = ByteBuffer.allocate(if (is64) 16 else 8)
            .putInt(if (is64) 0x01 else size.toInt())
            .putInt(0x6D646174) // mdat
        if (is64) {
            buffer.putLong(size)
        }
        return buffer.array()
    }

    @Throws(IOException::class)
    private fun makeMvhd(longestTrack: Long) {
        auxWrite(byteArrayOf(0x00, 0x00, 0x00, 0x78, 0x6D, 0x76, 0x68, 0x64, 0x01, 0x00, 0x00, 0x00))
        auxWrite(
            ByteBuffer.allocate(28)
                .putLong(time)
                .putLong(time)
                .putInt(DEFAULT_TIMESCALE.toInt())
                .putLong(longestTrack)
                .array()
        )
        auxWrite(
            byteArrayOf(
                0x00, 0x01, 0x00, 0x00, 0x01, 0x00,
                0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x00,
                0x40, 0x00, 0x00, 0x00
            )
        )
        auxWrite(ByteArray(24))
        auxWrite(ByteBuffer.allocate(4).putInt(tracks!!.size + 1).array())
    }

    @Throws(IOException::class)
    private fun makeMoov(
        defaultMediaTime: IntArray,
        tablesInfo: Array<TablesInfo>,
        is64: Boolean
    ): Int {
        val start = auxOffset()
        auxWrite(byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x6D, 0x6F, 0x6F, 0x76))

        val trks = tracks!!
        var longestTrack: Long = 0
        val durations = LongArray(trks.size)

        for (i in durations.indices) {
            durations[i] = ceil(
                (trks[i].trak.tkhd.duration.toDouble() / trks[i].trak.mdia.mdhdTimeScale) *
                    DEFAULT_TIMESCALE
            ).toLong()
            if (durations[i] > longestTrack) {
                longestTrack = durations[i]
            }
        }

        makeMvhd(longestTrack)

        for (i in trks.indices) {
            if (trks[i].trak.tkhd.matrix.size != 36) {
                throw RuntimeException("bad track matrix length (expected 36) in track n°$i")
            }
            makeTrak(i, durations[i], defaultMediaTime[i], tablesInfo[i], is64)
        }

        return lengthFor(start)
    }

    @Throws(IOException::class)
    private fun makeTrak(
        index: Int,
        duration: Long,
        @Suppress("UNUSED_PARAMETER") defaultMediaTime: Int,
        tables: TablesInfo,
        is64: Boolean
    ) {
        val start = auxOffset()
        val trk = tracks!![index]

        auxWrite(
            byteArrayOf(
                0x00, 0x00, 0x00, 0x00, 0x74, 0x72, 0x61, 0x6B,
                0x00, 0x00, 0x00, 0x68, 0x74, 0x6B, 0x68, 0x64, 0x01, 0x00, 0x00, 0x03
            )
        )

        val buffer = ByteBuffer.allocate(48)
        buffer.putLong(time)
        buffer.putLong(time)
        buffer.putInt(index + 1)
        buffer.position(24)
        buffer.putLong(duration)
        buffer.position(40)
        buffer.putShort(trk.trak.tkhd.bLayer)
        buffer.putShort(trk.trak.tkhd.bAlternateGroup)
        buffer.putShort(trk.trak.tkhd.bVolume)
        auxWrite(buffer.array())

        auxWrite(trk.trak.tkhd.matrix)
        auxWrite(
            ByteBuffer.allocate(8)
                .putInt(trk.trak.tkhd.bWidth)
                .putInt(trk.trak.tkhd.bHeight)
                .array()
        )

        auxWrite(
            byteArrayOf(
                0x00, 0x00, 0x00, 0x24, 0x65, 0x64, 0x74, 0x73,
                0x00, 0x00, 0x00, 0x1C, 0x65, 0x6C, 0x73, 0x74,
                0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x01
            )
        )

        val elst = trk.trak.edstElst
        val mediaTime: Int
        val bMediaRate: Int
        if (elst == null) {
            mediaTime = 0x00
            bMediaRate = 0x00010000
        } else {
            mediaTime = elst.mediaTime.toInt()
            bMediaRate = elst.bMediaRate
        }

        auxWrite(
            ByteBuffer.allocate(12)
                .putInt(duration.toInt())
                .putInt(mediaTime)
                .putInt(bMediaRate)
                .array()
        )

        makeMdia(trk.trak.mdia, tables, is64, trk.kind == TrackKind.Audio)
        lengthFor(start)
    }

    @Throws(IOException::class)
    private fun makeMdia(
        mdia: Mdia,
        tablesInfo: TablesInfo,
        is64: Boolean,
        isAudio: Boolean
    ) {
        val startMdia = auxOffset()
        auxWrite(byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x6D, 0x64, 0x69, 0x61))
        auxWrite(mdia.mdhd)
        auxWrite(makeHdlr(mdia.hdlr))

        val startMinf = auxOffset()
        auxWrite(byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x6D, 0x69, 0x6E, 0x66))
        auxWrite(mdia.minf.mhd)
        auxWrite(mdia.minf.dinf)

        val startStbl = auxOffset()
        auxWrite(byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x73, 0x74, 0x62, 0x6C))
        auxWrite(mdia.minf.stblStsd)

        if (moovSimulation) {
            make(0x73747473, -1, 2, 1)
            if (tablesInfo.stss > 0) make(0x73747373, -1, 1, tablesInfo.stss)
            if (tablesInfo.ctts > 0) make(0x63747473, -1, 2, tablesInfo.ctts)
            make(0x73747363, -1, 3, tablesInfo.stsc)
            make(0x7374737A, tablesInfo.stszDefault, 1, tablesInfo.stsz)
            make(if (is64) 0x636F3634 else 0x7374636F, -1, if (is64) 2 else 1, tablesInfo.stco)
        } else {
            tablesInfo.stts = make(0x73747473, -1, 2, 1)
            if (tablesInfo.stss > 0) {
                tablesInfo.stss = make(0x73747373, -1, 1, tablesInfo.stss)
            }
            if (tablesInfo.ctts > 0) {
                tablesInfo.ctts = make(0x63747473, -1, 2, tablesInfo.ctts)
            }
            tablesInfo.stsc = make(0x73747363, -1, 3, tablesInfo.stsc)
            tablesInfo.stsz = make(0x7374737A, tablesInfo.stszDefault, 1, tablesInfo.stsz)
            tablesInfo.stco = make(
                if (is64) 0x636F3634 else 0x7374636F,
                -1,
                if (is64) 2 else 1,
                tablesInfo.stco
            )
        }

        if (isAudio) {
            auxWrite(makeSgpd())
            tablesInfo.sbgp = makeSbgp()
        }

        lengthFor(startStbl)
        lengthFor(startMinf)
        lengthFor(startMdia)
    }

    private fun makeHdlr(hdlr: Hdlr): ByteArray {
        val buffer = ByteBuffer.wrap(
            byteArrayOf(
                0x00, 0x00, 0x00, 0x21, 0x68, 0x64, 0x6C, 0x72,
                0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                0x00
            )
        )
        buffer.position(12)
        buffer.putInt(hdlr.type)
        buffer.putInt(hdlr.subType)
        buffer.put(hdlr.bReserved)
        return buffer.array()
    }

    @Throws(IOException::class)
    private fun makeSbgp(): Int {
        val offset = auxOffset()
        auxWrite(
            byteArrayOf(
                0x00, 0x00, 0x00, 0x1C,
                0x73, 0x62, 0x67, 0x70,
                0x00, 0x00, 0x00, 0x00,
                0x72, 0x6F, 0x6C, 0x6C,
                0x00, 0x00, 0x00, 0x01,
                0x00, 0x00, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x01
            )
        )
        return offset + 0x14
    }

    private fun makeSgpd(): ByteArray {
        val buffer = ByteBuffer.wrap(
            byteArrayOf(
                0x00, 0x00, 0x00, 0x1A,
                0x73, 0x67, 0x70, 0x64,
                0x01, 0x00, 0x00, 0x00,
                0x72, 0x6F, 0x6C, 0x6C,
                0x00, 0x00, 0x00, 0x02,
                0x00, 0x00, 0x00, 0x01,
                0xFF.toByte(), 0xFF.toByte()
            )
        )
        return buffer.array()
    }

    internal class TablesInfo {
        var stts: Int = 0
        var stsc: Int = 0
        var stscBEntries: IntArray? = null
        var ctts: Int = 0
        var stsz: Int = 0
        var stszDefault: Int = 0
        var stss: Int = 0
        var stco: Int = 0
        var sbgp: Int = 0
    }

    companion object {
        private const val EPOCH_OFFSET = 2082844800
        private const val DEFAULT_TIMESCALE: Short = 1000
        private const val SAMPLES_PER_CHUNK_INIT: Byte = 2
        private const val SAMPLES_PER_CHUNK: Byte = 6
        private const val THRESHOLD_FOR_CO64 = 0xFFFEFFFFL
        private const val THRESHOLD_MOOV_LENGTH = (256 * 1024) + (2048 * 1024)
    }
}
