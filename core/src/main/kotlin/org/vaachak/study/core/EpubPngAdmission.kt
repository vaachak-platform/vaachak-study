package org.vaachak.study.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.Inflater

private const val PNG_SIGNATURE_BYTES = 8
private const val PNG_CHUNK_OVERHEAD = 8
private const val PNG_TYPE_BYTES = 4
private const val PNG_HEADER_BYTES = 13
private const val PNG_FORMAT_OFFSET = 8
private const val PNG_MAX_CHUNKS = 256
private const val PNG_RGB_CHANNELS = 3
private const val PNG_MAX_FILTER = 4
private const val UNSIGNED_INT_MASK = 0xffffffffL
private const val PNG_BIT_DEPTH: Byte = 8
private const val PNG_COLOR_TRUECOLOR: Byte = 2
private const val PNG_COMPRESSION_DEFLATE: Byte = 0
private const val PNG_FILTER_ADAPTIVE: Byte = 0
private const val PNG_INTERLACE_NONE: Byte = 0
private val pngSignature = "\u0089PNG\r\n\u001a\n".toByteArray(Charsets.ISO_8859_1)
private val pngFormat = byteArrayOf(PNG_BIT_DEPTH, PNG_COLOR_TRUECOLOR, PNG_COMPRESSION_DEFLATE,
    PNG_FILTER_ADAPTIVE, PNG_INTERLACE_NONE)
private data class PngDimensions(val width: Int, val height: Int)

internal fun png(bytes: ByteArray, checkpoint: () -> Unit): Long {
    val input = DataInputStream(ByteArrayInputStream(bytes))
    val magic = ByteArray(PNG_SIGNATURE_BYTES)
    input.readFully(magic)
    need(magic.contentEquals(pngSignature), "png-signature")
    val chunks = PngChunks(input, checkpoint)
    val dimensions = chunks.read()
    verifyInflate(chunks.data.toByteArray(), dimensions, checkpoint)
    return dimensions.width.toLong() * dimensions.height
}

private class PngChunks(private val input: DataInputStream, private val checkpoint: () -> Unit) {
    private var dimensions: PngDimensions? = null
    private var chunks = 0
    private var done = false
    val data = ByteArrayOutputStream()

    fun read(): PngDimensions {
        while (!done) readChunk()
        return checkNotNull(dimensions)
    }

    private fun readChunk() {
        checkpoint()
        chunks++
        val size = input.readInt()
        need(chunks <= PNG_MAX_CHUNKS && size in 0..MAX_ENTRY && size <= input.available() - PNG_CHUNK_OVERHEAD,
            "png-chunk")
        val typeBytes = ByteArray(PNG_TYPE_BYTES)
        input.readFully(typeBytes)
        val type = typeBytes.toString(Charsets.US_ASCII)
        val body = ByteArray(size)
        input.readFully(body)
        val actual = input.readInt().toLong() and UNSIGNED_INT_MASK
        need(CRC32().apply { update(typeBytes); update(body) }.value == actual, "png-crc")
        when (type) {
            "IHDR" -> dimensions = header(body)
            "IDAT" -> {
                need(dimensions != null && data.size() + size <= MAX_ENTRY, "png-data")
                data.write(body)
            }
            "IEND" -> {
                need(dimensions != null && size == 0 && data.size() > 0 && input.available() == 0, "png-end")
                done = true
            }
            else -> throw Rejected("png-chunk-policy")
        }
    }

    private fun header(body: ByteArray): PngDimensions {
        need(chunks == 1 && body.size == PNG_HEADER_BYTES, "png-header")
        val b = ByteBuffer.wrap(body)
        val width = b.int
        val height = b.int
        need(width in 1..MAX_IMAGE_DIMENSION && height in 1..MAX_IMAGE_DIMENSION &&
            width.toLong() * height <= MAX_IMAGE_PIXELS, "png-dimensions-format")
        need(body.copyOfRange(PNG_FORMAT_OFFSET, PNG_HEADER_BYTES).contentEquals(pngFormat), "png-dimensions-format")
        return PngDimensions(width, height)
    }
}

private fun verifyInflate(data: ByteArray, dimensions: PngDimensions, checkpoint: () -> Unit) {
    val row = dimensions.width * PNG_RGB_CHANNELS + 1
    val expected = row * dimensions.height
    var total = 0
    val inflater = Inflater()
    try {
        inflater.setInput(data)
        val buffer = ByteArray(EPUB_BUFFER_SIZE)
        while (!inflater.finished()) {
            checkpoint()
            val n = inflater.inflate(buffer)
            need(n > 0 && total + n <= expected, "png-inflate")
            verifyFilters(buffer, n, total, row)
            total += n
        }
        need(total == expected && inflater.remaining == 0, "png-inflate")
    } finally { inflater.end() }
}

private fun verifyFilters(buffer: ByteArray, count: Int, total: Int, row: Int) {
    for (i in 0 until count) {
        if ((total + i) % row == 0) need(buffer[i].toInt() in 0..PNG_MAX_FILTER, "png-filter")
    }
}
