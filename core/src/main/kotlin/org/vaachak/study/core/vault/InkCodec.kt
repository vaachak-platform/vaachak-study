package org.vaachak.study.core.vault

import java.nio.ByteBuffer
import java.util.Base64

/** Stored only inside the authenticated encrypted details field; fixed wire values, no ordinal persistence. */
internal object InkCodec {
    private const val PREFIX = "ink:v1:"
    private const val PDF_PREFIX = "ink:v2:"
    private const val GEOMETRY_BYTES = 2 * Int.SIZE_BYTES
    private const val CODE_ONE = 1
    private const val CODE_TWO = 2
    private const val CODE_THREE = 3
    private const val BASE64_GROUP = 3
    private const val BASE64_OUTPUT = 4
    private const val HEADER = 3
    private const val STROKE = 4
    private const val POINT = 12
    private const val MAX_RAW = HEADER + GEOMETRY_BYTES + STROKE * InkLimits.MAX_STROKES + POINT * InkLimits.MAX_POINTS
    private const val MAX_ENCODED = BASE64_OUTPUT * ((MAX_RAW + BASE64_GROUP - 1) / BASE64_GROUP)

    fun encode(page: InkPage): String {
        val geometry = page.pdf
        val header = HEADER + if (geometry == null) 0 else GEOMETRY_BYTES
        val bytes = ByteBuffer.allocate(header + page.strokes.size * STROKE + page.pointCount * POINT)
        try {
            bytes.put(if (page.paper == InkPaper.BLANK) CODE_ONE.toByte() else CODE_TWO.toByte())
            bytes.putShort(page.strokes.size.toShort())
            geometry?.let { bytes.putInt(it.sourceWidth).putInt(it.sourceHeight) }
            page.strokes.forEach { writeStroke(bytes, it) }
            val prefix = if (geometry == null) PREFIX else PDF_PREFIX
            return prefix + Base64.getEncoder().encodeToString(bytes.array())
        } finally { bytes.array().fill(0) }
    }

    private fun writeStroke(bytes: ByteBuffer, stroke: InkStroke) {
        bytes.put(if (stroke.tool == InkTool.PEN) CODE_ONE.toByte() else CODE_TWO.toByte())
        val width = when (stroke.width) {
            InkWidth.THIN -> CODE_ONE
            InkWidth.MEDIUM -> CODE_TWO
            InkWidth.THICK -> CODE_THREE
        }
        bytes.put(width.toByte())
        bytes.putShort(stroke.points.size.toShort())
        stroke.points.forEach { bytes.putFloat(it.x).putFloat(it.y).putFloat(it.pressure) }
    }

    fun decode(value: String): InkPage {
        val sizeRange = (PREFIX.length + BASE64_OUTPUT)..(PREFIX.length + MAX_ENCODED)
        val prefix = if (value.startsWith(PDF_PREFIX)) PDF_PREFIX else PREFIX
        require(value.startsWith(prefix) && value.length in sizeRange) {
            "Invalid ink encoding"
        }
        val bytes = Base64.getDecoder().decode(value.substring(prefix.length))
        try {
            require(bytes.size in HEADER..MAX_RAW) { "Invalid ink payload size" }
            require(prefix + Base64.getEncoder().encodeToString(bytes) == value) { "Noncanonical ink encoding" }
            val buffer = ByteBuffer.wrap(bytes)
            val paper = when (buffer.get().toInt()) {
                CODE_ONE -> InkPaper.BLANK
                CODE_TWO -> InkPaper.RULED
                else -> throw IllegalArgumentException("Invalid ink paper")
            }
            val count = buffer.short.toInt()
            require(count in 0..InkLimits.MAX_STROKES) { "Invalid ink stroke count" }
            val geometry = if (prefix == PDF_PREFIX) readGeometry(buffer) else null
            val strokes = ArrayList<InkStroke>(count)
            var points = 0
            repeat(count) {
                val stroke = readStroke(buffer, InkLimits.MAX_POINTS - points)
                points += stroke.points.size
                strokes.add(stroke)
            }
            require(!buffer.hasRemaining()) { "Trailing ink data" }
            return InkPage(paper, strokes, geometry)
        } finally { bytes.fill(0) }
    }

    private fun readGeometry(buffer: ByteBuffer): InkPdfGeometry {
        require(buffer.remaining() >= GEOMETRY_BYTES) { "Truncated PDF geometry" }
        return InkPdfGeometry(buffer.int, buffer.int)
    }

    private fun readStroke(buffer: ByteBuffer, remainingPoints: Int): InkStroke {
        require(buffer.remaining() >= STROKE) { "Truncated ink stroke" }
        val tool = when (buffer.get().toInt()) {
            CODE_ONE -> InkTool.PEN
            CODE_TWO -> InkTool.HIGHLIGHTER
            else -> throw IllegalArgumentException("Invalid ink tool")
        }
        val width = when (buffer.get().toInt()) {
            CODE_ONE -> InkWidth.THIN
            CODE_TWO -> InkWidth.MEDIUM
            CODE_THREE -> InkWidth.THICK
            else -> throw IllegalArgumentException("Invalid ink width")
        }
        val size = buffer.short.toInt()
        require(size in 1..remainingPoints && buffer.remaining() >= size * POINT) { "Invalid ink point count" }
        return InkStroke(tool, width, List(size) { InkPoint(buffer.float, buffer.float, buffer.float) })
    }
}
