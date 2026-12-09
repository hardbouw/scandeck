package za.co.hbit.scandeck.pdf

import java.io.IOException
import java.io.OutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** A page in PDF points (1/72 inch). */
data class PageSize(val width: Float, val height: Float)

data class JpegInfo(val width: Int, val height: Int, val components: Int)

object PageSizes {
    const val A4_SHORT = 595f
    const val A4_LONG = 842f
    /** 80 mm, the width of a till roll. */
    const val RECEIPT_WIDTH = 227f
    const val A4_TOLERANCE = 0.10f
    private const val MIN_SIDE = 3f
    private const val MAX_SIDE = 14_400f

    /** A4 for pictures shaped roughly like A4, else 80 mm wide with the picture's proportions. */
    fun forImage(width: Int, height: Int): PageSize {
        val shape = max(width, height).toFloat() / min(width, height)
        val a4 = A4_LONG / A4_SHORT
        return if (abs(shape - a4) / a4 <= A4_TOLERANCE) {
            if (height >= width) PageSize(A4_SHORT, A4_LONG) else PageSize(A4_LONG, A4_SHORT)
        } else {
            PageSize(RECEIPT_WIDTH, (RECEIPT_WIDTH * height / width).coerceIn(MIN_SIDE, MAX_SIDE))
        }
    }
}

/** Reads the size and number of colour channels from a JPEG's frame header. */
fun readJpegInfo(jpeg: ByteArray): JpegInfo {
    fun byte(i: Int): Int {
        if (i >= jpeg.size) throw IOException("Truncated JPEG")
        return jpeg[i].toInt() and 0xFF
    }
    if (byte(0) != 0xFF || byte(1) != 0xD8) throw IOException("Not a JPEG")
    var i = 2
    while (i < jpeg.size) {
        if (byte(i) != 0xFF) throw IOException("Bad JPEG marker")
        val marker = byte(i + 1)
        when {
            marker == 0xFF -> i += 1 // fill byte
            marker == 0x01 || marker in 0xD0..0xD8 -> i += 2 // markers without a length
            else -> {
                val length = (byte(i + 2) shl 8) or byte(i + 3)
                // SOF0..SOF15, except the three markers in that range that are not frame headers.
                if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                    return JpegInfo(
                        width = (byte(i + 7) shl 8) or byte(i + 8),
                        height = (byte(i + 5) shl 8) or byte(i + 6),
                        components = byte(i + 9),
                    )
                }
                i += 2 + length
            }
        }
    }
    throw IOException("JPEG has no frame header")
}

/**
 * A small PDF writer: one page per JPEG, the JPEG bytes embedded unchanged (DCTDecode), so
 * files stay as small as the pictures. Pages are written as they are added; only one needs
 * to be in memory at a time. Call [addPage] for each, then [finish] once.
 */
class PdfWriter(private val out: OutputStream) {
    private var position = 0L
    private val offsets = HashMap<Int, Long>()
    private val pages = mutableListOf<Int>()
    private var nextObject = FIRST_PAGE_OBJECT
    private var finished = false

    init {
        write("%PDF-1.4\n")
        // A comment of high bytes tells tools this is a binary file.
        write(byteArrayOf('%'.code.toByte(), 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), '\n'.code.toByte()))
    }

    fun addPage(jpeg: ByteArray) {
        check(!finished)
        val info = readJpegInfo(jpeg)
        val colorSpace = when (info.components) {
            1 -> "/DeviceGray"
            3 -> "/DeviceRGB"
            else -> throw IOException("Unsupported JPEG with ${info.components} channels")
        }
        val size = PageSizes.forImage(info.width, info.height)
        // Fit inside the page without stretching, centred.
        val scale = min(size.width / info.width, size.height / info.height)
        val w = info.width * scale
        val h = info.height * scale
        val page = nextObject++
        val content = nextObject++
        val image = nextObject++
        pages += page

        startObject(page)
        write(
            "<< /Type /Page /Parent $PAGES_OBJECT 0 R /MediaBox [0 0 ${num(size.width)} ${num(size.height)}] " +
                "/Resources << /XObject << /Im0 $image 0 R >> >> /Contents $content 0 R >>\n",
        )
        endObject()

        val drawing = "q\n${num(w)} 0 0 ${num(h)} ${num((size.width - w) / 2)} ${num((size.height - h) / 2)} cm\n/Im0 Do\nQ\n"
        startObject(content)
        write("<< /Length ${drawing.length} >>\nstream\n${drawing}endstream\n")
        endObject()

        startObject(image)
        write(
            "<< /Type /XObject /Subtype /Image /Width ${info.width} /Height ${info.height} " +
                "/ColorSpace $colorSpace /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpeg.size} >>\nstream\n",
        )
        write(jpeg)
        write("\nendstream\n")
        endObject()
    }

    fun finish() {
        check(!finished && pages.isNotEmpty())
        finished = true
        startObject(PAGES_OBJECT)
        write("<< /Type /Pages /Count ${pages.size} /Kids [${pages.joinToString(" ") { "$it 0 R" }}] >>\n")
        endObject()
        startObject(CATALOG_OBJECT)
        write("<< /Type /Catalog /Pages $PAGES_OBJECT 0 R >>\n")
        endObject()

        val xref = position
        write("xref\n0 $nextObject\n")
        // Every entry is exactly 20 bytes.
        write("0000000000 65535 f \n")
        for (id in 1 until nextObject) write(String.format(Locale.ROOT, "%010d 00000 n \n", offsets.getValue(id)))
        write("trailer\n<< /Size $nextObject /Root $CATALOG_OBJECT 0 R >>\nstartxref\n$xref\n%%EOF\n")
        out.flush()
    }

    private fun startObject(id: Int) {
        offsets[id] = position
        write("$id 0 obj\n")
    }

    private fun endObject() = write("endobj\n")

    private fun write(text: String) = write(text.toByteArray(Charsets.ISO_8859_1))

    private fun write(bytes: ByteArray) {
        out.write(bytes)
        position += bytes.size
    }

    /** PDF numbers use a dot, whatever the phone's language. */
    private fun num(value: Float): String = String.format(Locale.ROOT, "%.2f", value)

    private companion object {
        const val CATALOG_OBJECT = 1
        const val PAGES_OBJECT = 2
        const val FIRST_PAGE_OBJECT = 3
    }
}
