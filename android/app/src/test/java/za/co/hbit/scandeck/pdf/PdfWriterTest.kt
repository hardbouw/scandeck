package za.co.hbit.scandeck.pdf

import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class PdfWriterTest {

    private fun jpeg(width: Int, height: Int, type: Int = BufferedImage.TYPE_INT_RGB): ByteArray {
        val image = BufferedImage(width, height, type)
        val g = image.createGraphics()
        g.color = Color.WHITE
        g.fillRect(0, 0, width, height)
        g.color = Color.DARK_GRAY
        g.fillRect(width / 4, height / 4, width / 2, height / 10)
        g.dispose()
        return ByteArrayOutputStream().also { ImageIO.write(image, "jpg", it) }.toByteArray()
    }

    /** One page shaped like A4 and one like a till slip. */
    private fun twoPages(): ByteArray {
        val out = ByteArrayOutputStream()
        PdfWriter(out).apply {
            addPage(jpeg(1240, 1754))
            addPage(jpeg(600, 2400))
            finish()
        }
        return out.toByteArray()
    }

    @Test
    fun readsJpegSizeAndChannels() {
        assertEquals(JpegInfo(320, 200, 3), readJpegInfo(jpeg(320, 200)))
        assertEquals(JpegInfo(64, 48, 1), readJpegInfo(jpeg(64, 48, BufferedImage.TYPE_BYTE_GRAY)))
    }

    @Test
    fun pageSizesFollowTheShapeOfThePicture() {
        assertEquals(PageSize(595f, 842f), PageSizes.forImage(1240, 1754))
        assertEquals(PageSize(842f, 595f), PageSizes.forImage(1754, 1240))
        // Within 10 % of A4's proportions.
        assertEquals(PageSize(595f, 842f), PageSizes.forImage(1000, 1300))
        assertEquals(PageSize(227f, 908f), PageSizes.forImage(600, 2400))
        assertEquals(PageSize(227f, 227f), PageSizes.forImage(500, 500))
    }

    @Test
    fun writesAValidTwoPageFile() {
        val pdf = twoPages()
        val text = pdf.toString(Charsets.ISO_8859_1)
        assertTrue(text.startsWith("%PDF-"))
        assertTrue(text.trimEnd().endsWith("%%EOF"))
        assertTrue(text.contains("/Type /Pages /Count 2"))
        assertEquals(2, Regex("/Type /Page /Parent").findAll(text).count())
        assertTrue(text.contains("/MediaBox [0 0 595.00 842.00]"))
        assertTrue(text.contains("/MediaBox [0 0 227.00 908.00]"))
        assertEquals(2, Regex("/Filter /DCTDecode").findAll(text).count())

        // Every cross-reference offset must point at the object it names.
        val start = text.substringAfterLast("startxref\n").substringBefore('\n').toInt()
        assertTrue(text.substring(start).startsWith("xref\n0 "))
        val entries = text.substring(start).lines().drop(3).takeWhile { it.endsWith(" n ") }
        assertEquals(8, entries.size)
        entries.forEachIndexed { index, entry ->
            val offset = entry.substringBefore(' ').toInt()
            assertTrue("object ${index + 1}", text.startsWith("${index + 1} 0 obj", offset))
        }
    }

    @Test
    fun theJpegIsEmbeddedUnchanged() {
        val page = jpeg(300, 900)
        val out = ByteArrayOutputStream()
        PdfWriter(out).apply { addPage(page); finish() }
        val latin = Charsets.ISO_8859_1
        assertTrue(out.toByteArray().toString(latin).contains(page.toString(latin)))
    }

    private fun run(vararg command: String): Pair<Int, String>? {
        val tool = listOf("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin")
            .map { File(it, command[0]) }.firstOrNull { it.canExecute() } ?: return null
        val process = ProcessBuilder(listOf(tool.path) + command.drop(1)).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        return process.waitFor() to output
    }

    private fun tempPdf() = File.createTempFile("scandeck", ".pdf").apply {
        deleteOnExit()
        writeBytes(twoPages())
    }

    @Test
    fun passesQpdfCheck() {
        val result = run("qpdf", "--check", tempPdf().path)
        assumeTrue("qpdf is not installed", result != null)
        println(result!!.second)
        assertEquals(result.second, 0, result.first)
    }

    @Test
    fun pdfinfoReadsBothPages() {
        val result = run("pdfinfo", "-f", "1", "-l", "2", tempPdf().path)
        assumeTrue("pdfinfo is not installed", result != null)
        println(result!!.second)
        assertEquals(result.second, 0, result.first)
        assertTrue(result.second.contains(Regex("Pages:\\s+2")))
        assertTrue(result.second.contains(Regex("Page\\s+1 size:\\s+595 x 842")))
        assertTrue(result.second.contains(Regex("Page\\s+2 size:\\s+227 x 908")))
    }
}
