package org.vaachak.study.core

/** Deliberately limited, single-scan, baseline 8-bit JPEG structural admission.
 * No metadata beyond minimal JFIF, no progressive/arithmetic modes or restart markers.
 * The entropy stream is not decoded here. Android decoder/render qualification is separate.
 */
internal object BoundedJpeg {
    private const val BITS_PER_BYTE = 8
    private const val BITS_PER_NIBBLE = 4
    private const val NIBBLE_MASK = 15
    private const val MARKER_PREFIX = 255
    private const val SOI = 216
    private const val EOI = 217
    private const val SOS = 218
    private const val DQT = 219
    private const val APP0 = 224
    private const val SOF0 = 192
    private const val DHT = 196
    private const val MIN_JPEG_BYTES = 16
    private const val MAX_SEGMENTS = 64
    private const val JFIF_PAYLOAD_BYTES = 14
    private val jfifSignature = listOf('J'.code, 'F'.code, 'I'.code, 'F'.code, 0)
    private const val MAX_TABLE_ID = 3
    private const val QUANT_TABLE_BYTES = 64
    private const val FRAME_FIXED_BYTES = 6
    private const val RGB_COMPONENTS = 3
    private const val FRAME_COMPONENT_BYTES = 3
    private const val MAX_SAMPLING_BLOCKS = 6
    private const val MIN_HUFFMAN_BYTES = 17
    private const val AC_TABLE_FLAG = 16
    private const val MAX_HUFFMAN_CODE_LENGTH = 16
    private const val MAX_HUFFMAN_SYMBOLS = 256
    private const val MAX_DC_SYMBOL = 11
    private const val AC_ZERO_RUN = 240
    private const val MAX_AC_SIZE = 10
    private const val SCAN_FIXED_BYTES = 3
    private const val LAST_SPECTRAL = 63
    private const val ENTROPY_CHECK_INTERVAL = 4096

    private fun requireJpeg(ok: Boolean, reason: String) {
        if (!ok) throw EpubBoundary.Rejected("jpeg-$reason")
    }
    private class Cursor(val bytes: ByteArray) {
        var at = 0
        fun byte(): Int {
            requireJpeg(at < bytes.size, "truncated")
            return bytes[at++].toInt() and MARKER_PREFIX
        }
        fun word(): Int = (byte() shl BITS_PER_BYTE) or byte()
        fun marker(): Int {
            requireJpeg(byte() == MARKER_PREFIX, "marker")
            return byte()
        }
        fun segmentEnd(): Int {
            val size = word()
            requireJpeg(size >= 2 && size - 2 <= bytes.size - at, "segment-length")
            return at + size - 2
        }
    }
    private data class Frame(val pixels: Long, val components: Map<Int, Int>)
    fun pixels(bytes: ByteArray, checkpoint: () -> Unit): Long {
        requireJpeg(bytes.size in MIN_JPEG_BYTES..MAX_ENTRY, "size")
        val input = Cursor(bytes)
        requireJpeg(input.marker() == SOI, "soi")
        val state = Tables()
        var segments = 0
        var scanned = false
        while (!scanned) {
            checkpoint()
            requireJpeg(++segments <= MAX_SEGMENTS, "segment-count")
            val marker = input.marker()
            val end = input.segmentEnd()
            if (marker == SOS) {
                readImageScan(input, end, state, checkpoint)
                scanned = true
            } else {
                readSegment(marker, input, end, state, segments)
                requireJpeg(input.at == end, "segment-end")
            }
        }
        return checkNotNull(state.frame).pixels
    }

    private class Tables {
        var frame: Frame? = null
        val quant = mutableSetOf<Int>()
        val huffman = mutableSetOf<Int>()
        var jfif = false
    }

    private fun readSegment(marker: Int, input: Cursor, end: Int, state: Tables, segments: Int) {
        when (marker) {
            APP0 -> {
                requireJpeg(!state.jfif && segments == 1 && end - input.at == JFIF_PAYLOAD_BYTES, "jfif")
                readJfif(input)
                state.jfif = true
            }
            DQT -> readQuantization(input, end, state.quant)
            SOF0 -> {
                requireJpeg(state.frame == null, "multiple-frame")
                state.frame = readFrame(input, end)
            }
            DHT -> while (input.at < end) readHuffman(input, end, state.huffman)
            else -> throw EpubBoundary.Rejected("jpeg-unsupported-marker")
        }
    }

    private fun readJfif(input: Cursor) {
        for (expected in jfifSignature) requireJpeg(input.byte() == expected, "jfif")
        requireJpeg(input.byte() == 1, "jfif")
        val minorVersion = input.byte()
        requireJpeg(minorVersion <= 2, "jfif")
        val densityUnits = input.byte()
        requireJpeg(densityUnits <= 2, "jfif")
        val xDensity = input.word()
        requireJpeg(xDensity > 0, "jfif")
        val yDensity = input.word()
        requireJpeg(yDensity > 0, "jfif")
        val thumbnailWidth = input.byte()
        requireJpeg(thumbnailWidth == 0, "jfif")
        val thumbnailHeight = input.byte()
        requireJpeg(thumbnailHeight == 0, "jfif")
    }

    private fun readQuantization(input: Cursor, end: Int, quant: MutableSet<Int>) {
        while (input.at < end) {
            val table = input.byte()
            requireJpeg(table in 0..MAX_TABLE_ID && quant.add(table) && end - input.at >= QUANT_TABLE_BYTES,
                "quantization")
            repeat(QUANT_TABLE_BYTES) { requireJpeg(input.byte() != 0, "quantization") }
        }
    }

    private fun readImageScan(input: Cursor, end: Int, state: Tables, checkpoint: () -> Unit) {
        val current = state.frame ?: throw EpubBoundary.Rejected("jpeg-missing-frame")
        requireJpeg(state.quant.containsAll(current.components.values), "quantization-reference")
        readScan(input, end, current, state.huffman)
        readEntropy(input, checkpoint)
    }
    private fun readFrame(input: Cursor, end: Int): Frame {
        requireJpeg(end - input.at >= FRAME_FIXED_BYTES && input.byte() == BITS_PER_BYTE, "precision")
        val height = input.word(); val width = input.word(); val count = input.byte()
        requireJpeg(width in 1..MAX_IMAGE_DIMENSION && height in 1..MAX_IMAGE_DIMENSION &&
            width.toLong() * height <= MAX_IMAGE_PIXELS, "dimensions")
        requireJpeg(count in setOf(1, RGB_COMPONENTS) && end - input.at == count * FRAME_COMPONENT_BYTES, "components")
        val components = linkedMapOf<Int, Int>()
        var blocks = 0
        repeat(count) {
            val id = input.byte(); val sampling = input.byte(); val q = input.byte()
            val h = sampling shr BITS_PER_NIBBLE; val v = sampling and NIBBLE_MASK
            requireJpeg(h in 1..2 && v in 1..2 && q in 0..MAX_TABLE_ID && components.put(id, q) == null, "sampling")
            blocks += h * v
        }
        requireJpeg(blocks <= MAX_SAMPLING_BLOCKS && components.keys == (1..count).toSet(), "component-layout")
        return Frame(width.toLong() * height, components)
    }
    private fun readHuffman(input: Cursor, end: Int, tables: MutableSet<Int>) {
        requireJpeg(end - input.at >= MIN_HUFFMAN_BYTES, "huffman-length")
        val table = input.byte()
        requireJpeg((table in 0..MAX_TABLE_ID || table in AC_TABLE_FLAG..(AC_TABLE_FLAG + MAX_TABLE_ID)) &&
            tables.add(table), "huffman-table")
        var capacity = 1; var symbols = 0
        repeat(MAX_HUFFMAN_CODE_LENGTH) {
            val count = input.byte(); capacity = capacity * 2 - count; symbols += count
            requireJpeg(capacity >= 0, "huffman-tree")
        }
        requireJpeg(symbols in 1..MAX_HUFFMAN_SYMBOLS && end - input.at >= symbols, "huffman-symbols")
        val seen = mutableSetOf<Int>()
        repeat(symbols) {
            val symbol = input.byte()
            val valid = if (table < AC_TABLE_FLAG) symbol <= MAX_DC_SYMBOL else symbol in setOf(0, AC_ZERO_RUN) ||
                (symbol and NIBBLE_MASK) in 1..MAX_AC_SIZE
            requireJpeg(valid && seen.add(symbol), "huffman-symbol")
        }
    }
    private fun readScan(input: Cursor, end: Int, frame: Frame, tables: Set<Int>) {
        val count = input.byte()
        requireJpeg(count == frame.components.size && end - input.at == count * 2 + SCAN_FIXED_BYTES, "scan-components")
        val ids = mutableSetOf<Int>()
        repeat(count) {
            val id = input.byte(); val selectors = input.byte()
            requireJpeg(id in frame.components && ids.add(id) && (selectors shr BITS_PER_NIBBLE) in tables &&
                (AC_TABLE_FLAG or (selectors and NIBBLE_MASK)) in tables, "scan-tables")
        }
        requireJpeg(input.byte() == 0 && input.byte() == LAST_SPECTRAL && input.byte() == 0 && input.at == end,
            "scan-mode")
    }
    private fun readEntropy(input: Cursor, checkpoint: () -> Unit) {
        var data = 0
        var nextCheck = input.at
        while (input.at < input.bytes.size) {
            if (input.at >= nextCheck) { checkpoint(); nextCheck = input.at + ENTROPY_CHECK_INTERVAL }
            val value = input.byte()
            if (value == MARKER_PREFIX) {
                when (input.byte()) {
                    0 -> data++
                    EOI -> { requireJpeg(data > 0 && input.at == input.bytes.size, "eoi"); return }
                    else -> throw EpubBoundary.Rejected("jpeg-entropy-marker")
                }
            } else data++
        }
        throw EpubBoundary.Rejected("jpeg-missing-eoi")
    }
}
