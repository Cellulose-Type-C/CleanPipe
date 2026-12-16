package org.cleanpipe.ui.playmode

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Pure-Kotlin ISO/IEC 18004 QR Code encoder (Byte mode, Error Correction Level M, Versions 1..10)
 * plus a crisp borderless Compose canvas card for Live Jam room invites.
 */
@Composable
internal fun JamQrCodeCard(
    content: String,
    size: Dp = 188.dp,
    modifier: Modifier = Modifier
) {
    val matrix = remember(content) {
        if (content.isBlank()) null else JamQrEncoder.encode(content)
    } ?: return

    Box(
        modifier = modifier
            .shadow(8.dp, RoundedCornerShape(18.dp), clip = false)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White)
            .padding(14.dp)
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val count = matrix.size
            val cellSize = this.size.minDimension / count.toFloat()
            for (y in 0 until count) {
                val row = matrix[y]
                for (x in 0 until count) {
                    if (row[x]) {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(x * cellSize, y * cellSize),
                            size = Size(cellSize + 0.4f, cellSize + 0.4f)
                        )
                    }
                }
            }
        }
    }
}

internal object JamQrEncoder {
    // Error Correction Level M parameters for QR versions 1..10:
    // totalCodewords, ecCodewordsPerBlock, group1Blocks, group1DataCw, group2Blocks, group2DataCw
    private data class VersionSpec(
        val version: Int,
        val totalCodewords: Int,
        val ecPerBlock: Int,
        val g1Blocks: Int,
        val g1DataCw: Int,
        val g2Blocks: Int,
        val g2DataCw: Int,
        val alignments: IntArray
    ) {
        val totalDataCodewords: Int get() = g1Blocks * g1DataCw + g2Blocks * g2DataCw
        val dimension: Int get() = version * 4 + 17
    }

    private val VERSIONS = arrayOf(
        VersionSpec(1, 26, 10, 1, 16, 0, 0, intArrayOf()),
        VersionSpec(2, 44, 16, 1, 28, 0, 0, intArrayOf(6, 18)),
        VersionSpec(3, 70, 26, 1, 44, 0, 0, intArrayOf(6, 22)),
        VersionSpec(4, 100, 18, 2, 32, 0, 0, intArrayOf(6, 26)),
        VersionSpec(5, 134, 24, 2, 43, 0, 0, intArrayOf(6, 30)),
        VersionSpec(6, 172, 16, 4, 27, 0, 0, intArrayOf(6, 34)),
        VersionSpec(7, 196, 18, 4, 31, 0, 0, intArrayOf(6, 22, 38)),
        VersionSpec(8, 242, 22, 2, 38, 2, 39, intArrayOf(6, 24, 42)),
        VersionSpec(9, 292, 22, 3, 36, 2, 37, intArrayOf(6, 26, 46)),
        VersionSpec(10, 346, 26, 4, 43, 1, 44, intArrayOf(6, 28, 50))
    )

    // Precomputed GF(256) exp/log tables with primitive polynomial 0x11D
    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            gfExp[i] = gfExp[i - 255]
        }
    }

    fun encode(text: String): Array<BooleanArray>? {
        val data = text.encodeToByteArray()
        val spec = VERSIONS.firstOrNull { v ->
            val countBits = if (v.version <= 9) 8 else 16
            val neededBits = 4 + countBits + data.size * 8
            neededBits <= v.totalDataCodewords * 8
        } ?: return null

        val dataCodewords = buildDataCodewords(data, spec)
        val fullCodewords = interleaveWithEc(dataCodewords, spec)
        val dim = spec.dimension
        val isFunction = Array(dim) { BooleanArray(dim) }
        val baseMatrix = Array(dim) { BooleanArray(dim) }

        drawFunctionPatterns(baseMatrix, isFunction, spec)
        placeDataBits(baseMatrix, isFunction, fullCodewords)

        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        var bestMatrix: Array<BooleanArray>? = null

        for (mask in 0 until 8) {
            val candidate = Array(dim) { y -> baseMatrix[y].copyOf() }
            applyMask(candidate, isFunction, mask)
            drawFormatBits(candidate, mask)
            if (spec.version >= 7) {
                drawVersionBits(candidate, spec.version)
            }
            val penalty = computePenalty(candidate)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
                bestMatrix = candidate
            }
        }
        return bestMatrix ?: baseMatrix.also { drawFormatBits(it, bestMask) }
    }

    private fun buildDataCodewords(data: ByteArray, spec: VersionSpec): ByteArray {
        val bits = ArrayList<Int>(spec.totalDataCodewords * 8)
        fun appendBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) {
                bits.add((value ushr i) and 1)
            }
        }
        // Byte mode indicator = 0100
        appendBits(0b0100, 4)
        val countBits = if (spec.version <= 9) 8 else 16
        appendBits(data.size, countBits)
        for (b in data) {
            appendBits(b.toInt() and 0xFF, 8)
        }
        val capacityBits = spec.totalDataCodewords * 8
        val terminator = minOf(4, capacityBits - bits.size)
        appendBits(0, terminator)
        while (bits.size % 8 != 0) bits.add(0)

        val out = ByteArray(spec.totalDataCodewords)
        var byteIdx = 0
        var i = 0
        while (i < bits.size) {
            var v = 0
            for (b in 0 until 8) {
                v = (v shl 1) or bits[i + b]
            }
            out[byteIdx++] = v.toByte()
            i += 8
        }
        var padToggle = true
        while (byteIdx < out.size) {
            out[byteIdx++] = (if (padToggle) 0xEC else 0x11).toByte()
            padToggle = !padToggle
        }
        return out
    }

    private fun interleaveWithEc(data: ByteArray, spec: VersionSpec): ByteArray {
        val blocks = ArrayList<ByteArray>(spec.g1Blocks + spec.g2Blocks)
        val ecBlocks = ArrayList<ByteArray>(spec.g1Blocks + spec.g2Blocks)
        val generator = rsGeneratorPoly(spec.ecPerBlock)

        var offset = 0
        repeat(spec.g1Blocks) {
            val block = data.copyOfRange(offset, offset + spec.g1DataCw)
            offset += spec.g1DataCw
            blocks.add(block)
            ecBlocks.add(rsComputeEc(block, generator))
        }
        repeat(spec.g2Blocks) {
            val block = data.copyOfRange(offset, offset + spec.g2DataCw)
            offset += spec.g2DataCw
            blocks.add(block)
            ecBlocks.add(rsComputeEc(block, generator))
        }

        val result = ByteArray(spec.totalCodewords)
        var outIdx = 0
        val maxDataLen = maxOf(spec.g1DataCw, spec.g2DataCw)
        for (i in 0 until maxDataLen) {
            for (b in blocks) {
                if (i < b.size) result[outIdx++] = b[i]
            }
        }
        for (i in 0 until spec.ecPerBlock) {
            for (ec in ecBlocks) {
                result[outIdx++] = ec[i]
            }
        }
        return result
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return gfExp[gfLog[a] + gfLog[b]]
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val root = gfExp[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], root)
            }
            poly = next
        }
        return poly
    }

    private fun rsComputeEc(data: ByteArray, generator: IntArray): ByteArray {
        val ecLen = generator.size - 1
        val remainder = IntArray(ecLen)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor remainder[0]
            for (i in 0 until ecLen - 1) {
                remainder[i] = remainder[i + 1]
            }
            remainder[ecLen - 1] = 0
            if (factor != 0) {
                for (i in 0 until ecLen) {
                    remainder[i] = remainder[i] xor gfMul(generator[i + 1], factor)
                }
            }
        }
        return ByteArray(ecLen) { remainder[it].toByte() }
    }

    private fun drawFunctionPatterns(
        matrix: Array<BooleanArray>,
        isFunction: Array<BooleanArray>,
        spec: VersionSpec
    ) {
        val dim = spec.dimension
        fun setFn(x: Int, y: Int, dark: Boolean) {
            if (x in 0 until dim && y in 0 until dim) {
                matrix[y][x] = dark
                isFunction[y][x] = true
            }
        }

        // Finder patterns + separators at top-left, top-right, bottom-left
        val finderCoords = arrayOf(0 to 0, (dim - 7) to 0, 0 to (dim - 7))
        for ((fx, fy) in finderCoords) {
            for (dy in -1..7) {
                for (dx in -1..7) {
                    val x = fx + dx
                    val y = fy + dy
                    if (x !in 0 until dim || y !in 0 until dim) continue
                    val dist = maxOf(kotlin.math.abs(dx - 3), kotlin.math.abs(dy - 3))
                    val dark = (dx in 0..6 && dy in 0..6) && (dist == 0 || dist == 1 || dist == 3)
                    setFn(x, y, dark)
                }
            }
        }

        // Timing patterns
        for (i in 8 until dim - 8) {
            setFn(i, 6, i % 2 == 0)
            setFn(6, i, i % 2 == 0)
        }

        // Alignment patterns
        val aligns = spec.alignments
        for (ay in aligns) {
            for (ax in aligns) {
                val overlapsTopLeft = ax <= 8 && ay <= 8
                val overlapsTopRight = ax >= dim - 9 && ay <= 8
                val overlapsBottomLeft = ax <= 8 && ay >= dim - 9
                if (overlapsTopLeft || overlapsTopRight || overlapsBottomLeft) continue
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                        setFn(ax + dx, ay + dy, dist != 1)
                    }
                }
            }
        }

        // Reserve format info areas + dark module
        for (i in 0..8) {
            if (i != 6) {
                setFn(8, i, false)
                setFn(i, 8, false)
            }
        }
        for (i in 0 until 8) {
            setFn(dim - 1 - i, 8, false)
        }
        for (i in 0 until 7) {
            setFn(8, dim - 1 - i, false)
        }
        setFn(8, dim - 8, true)

        // Reserve version info areas for versions >= 7
        if (spec.version >= 7) {
            for (y in 0 until 6) {
                for (x in 0 until 3) {
                    setFn(dim - 11 + x, y, false)
                    setFn(y, dim - 11 + x, false)
                }
            }
        }
    }

    private fun placeDataBits(
        matrix: Array<BooleanArray>,
        isFunction: Array<BooleanArray>,
        codewords: ByteArray
    ) {
        val dim = matrix.size
        var bitIdx = 0
        val totalBits = codewords.size * 8
        var upward = true
        var right = dim - 1
        while (right >= 1) {
            if (right == 6) right--
            for (vert in 0 until dim) {
                val y = if (upward) dim - 1 - vert else vert
                for (j in 0..1) {
                    val x = right - j
                    if (!isFunction[y][x]) {
                        val dark = if (bitIdx < totalBits) {
                            ((codewords[bitIdx ushr 3].toInt() ushr (7 - (bitIdx and 7))) and 1) != 0
                        } else {
                            false
                        }
                        matrix[y][x] = dark
                        bitIdx++
                    }
                }
            }
            upward = !upward
            right -= 2
        }
    }

    private fun applyMask(
        matrix: Array<BooleanArray>,
        isFunction: Array<BooleanArray>,
        mask: Int
    ) {
        val dim = matrix.size
        for (y in 0 until dim) {
            for (x in 0 until dim) {
                if (isFunction[y][x]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> ((y / 2) + (x / 3)) % 2 == 0
                    5 -> ((x * y) % 2) + ((x * y) % 3) == 0
                    6 -> (((x * y) % 2) + ((x * y) % 3)) % 2 == 0
                    else -> (((x + y) % 2) + ((x * y) % 3)) % 2 == 0
                }
                if (invert) matrix[y][x] = !matrix[y][x]
            }
        }
    }

    private fun drawFormatBits(matrix: Array<BooleanArray>, mask: Int) {
        val dim = matrix.size
        // EC Level M = 00
        val data = (0b00 shl 3) or mask
        var rem = data
        repeat(10) {
            rem = (rem shl 1) xor ((rem ushr 9) * 0x537)
        }
        val bits = ((data shl 10) or rem) xor 0x5412

        fun bit(i: Int): Boolean = ((bits ushr i) and 1) != 0

        for (i in 0..5) matrix[i][8] = bit(i)
        matrix[7][8] = bit(6)
        matrix[8][8] = bit(7)
        matrix[8][7] = bit(8)
        for (i in 9..14) matrix[8][14 - i] = bit(i)

        for (i in 0..7) matrix[8][dim - 1 - i] = bit(i)
        for (i in 8..14) matrix[dim - 15 + i][8] = bit(i)
        matrix[dim - 8][8] = true
    }

    private fun drawVersionBits(matrix: Array<BooleanArray>, version: Int) {
        val dim = matrix.size
        var rem = version
        repeat(12) {
            rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25)
        }
        val bits = (version shl 12) or rem
        for (i in 0 until 18) {
            val dark = ((bits ushr i) and 1) != 0
            val a = dim - 11 + (i % 3)
            val b = i / 3
            matrix[b][a] = dark
            matrix[a][b] = dark
        }
    }

    private fun computePenalty(matrix: Array<BooleanArray>): Int {
        val dim = matrix.size
        var penalty = 0
        // Adjacent same-color runs in rows and columns
        for (y in 0 until dim) {
            var runColor = matrix[y][0]
            var runLen = 1
            for (x in 1 until dim) {
                if (matrix[y][x] == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = matrix[y][x]
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        for (x in 0 until dim) {
            var runColor = matrix[0][x]
            var runLen = 1
            for (y in 1 until dim) {
                if (matrix[y][x] == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = matrix[y][x]
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        // 2x2 blocks of same color
        for (y in 0 until dim - 1) {
            for (x in 0 until dim - 1) {
                val c = matrix[y][x]
                if (c == matrix[y][x + 1] && c == matrix[y + 1][x] && c == matrix[y + 1][x + 1]) {
                    penalty += 3
                }
            }
        }
        // Dark module balance
        var darkCount = 0
        for (y in 0 until dim) {
            for (x in 0 until dim) {
                if (matrix[y][x]) darkCount++
            }
        }
        val total = dim * dim
        val k = kotlin.math.abs(darkCount * 20 - total * 10) / total
        penalty += k * 10
        return penalty
    }
}
