package za.co.hbit.scandeck.clean

import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.util.Random
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Synthetic receipts built as plain arrays: printed text (rendered to a mask, so the test
 * knows which pixels are print and which are paper) lit and crumpled by a formula.
 * Before/after pictures go to android/app/filter-samples/ for people to look at.
 */
class ReceiptCleanerTest {

    private class Sample(val width: Int, val height: Int, val gray: ByteArray, val text: BooleanArray, val paper: BooleanArray)

    private val lines = listOf(
        "HBIT HARDWARE  PTY LTD", "12 MAIN ROAD, PRETORIA", "TAX INVOICE 004417", "",
        "SCREWS 4X40 200PC     89.90", "WOOD GLUE 500ML       64.50", "SANDPAPER P120        18.00",
        "PAINT BRUSH 50MM      32.95", "MASKING TAPE          27.00", "",
        "SUBTOTAL             232.35", "VAT 15%               34.85", "TOTAL           R    267.20", "",
        "CARD ************4412", "09 Dec 2026  14:07", "THANK YOU - COME AGAIN",
    )

    /**
     * @param inkReflectance how bright the print is compared with the paper (1 = invisible).
     * @param light the light falling on a pixel, 0..1.
     */
    private fun sample(
        width: Int, height: Int, inkReflectance: Double, noise: Int = 3,
        light: (x: Int, y: Int) -> Double,
    ): Sample {
        val mask = BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY)
        val g = mask.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.color = Color.WHITE
        val size = width / 30
        g.font = Font(Font.MONOSPACED, Font.BOLD, size)
        var y = size * 3
        var i = 0
        while (y < height - size * 2) {
            g.drawString(lines[i % lines.size], width / 14, y)
            y += size * 8 / 5
            i++
        }
        g.dispose()
        val m = mask.raster.getSamples(0, 0, width, height, 0, null as IntArray?)

        val random = Random(7)
        val gray = ByteArray(width * height)
        val text = BooleanArray(width * height)
        val paper = BooleanArray(width * height)
        for (py in 0 until height) {
            for (px in 0 until width) {
                val k = py * width + px
                val ink = m[k] / 255.0
                val reflectance = 0.92 * (1 - ink * (1 - inkReflectance))
                val v = 255 * reflectance * light(px, py) + random.nextInt(noise * 2 + 1) - noise
                gray[k] = v.roundToInt().coerceIn(0, 255).toByte()
                text[k] = m[k] > 230
                paper[k] = m[k] == 0
            }
        }
        return Sample(width, height, gray, text, paper)
    }

    private fun ByteArray.values(select: BooleanArray, within: (Int) -> Boolean = { true }): IntArray {
        var n = 0
        for (i in indices) if (select[i] && within(i)) n++
        val out = IntArray(n)
        var j = 0
        for (i in indices) if (select[i] && within(i)) out[j++] = this[i].toInt() and 0xFF
        out.sort()
        return out
    }

    private fun IntArray.median() = this[size / 2]
    private fun IntArray.percentile(f: Double) = this[((size - 1) * f).toInt()]

    private fun save(name: String, gray: ByteArray, width: Int, height: Int) {
        val image = BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY)
        image.raster.setDataElements(0, 0, width, height, gray)
        val dir = File("filter-samples").apply { mkdirs() }
        ImageIO.write(image, "png", File(dir, "$name.png"))
    }

    private fun check(name: String, s: Sample) {
        val original = s.gray.copyOf()
        val out = ReceiptCleaner.clean(s.gray, s.width, s.height)
        save("$name-before", s.gray, s.width, s.height)
        save("$name-after", out, s.width, s.height)

        assertTrue("the input must not change", original.contentEquals(s.gray))
        assertEquals(s.width * s.height, out.size)

        val paperBefore = s.gray.values(s.paper)
        val textBefore = s.gray.values(s.text)
        val paperAfter = out.values(s.paper)
        val textAfter = out.values(s.text)
        val contrastBefore = paperBefore.median() - textBefore.median()
        val contrastAfter = paperAfter.median() - textAfter.median()
        println(
            "$name: paper ${paperBefore.median()} -> ${paperAfter.median()}, text ${textBefore.median()} -> " +
                "${textAfter.median()} (p90 ${textAfter.percentile(0.9)}), contrast $contrastBefore -> $contrastAfter, " +
                "paper p5 ${paperAfter.percentile(0.05)}",
        )
        assertTrue("$name paper median ${paperAfter.median()}", paperAfter.median() >= 240)
        assertTrue("$name text median ${textAfter.median()}", textAfter.median() <= 80)
        assertTrue("$name text p90 ${textAfter.percentile(0.9)}", textAfter.percentile(0.9) <= 80)
        assertTrue("$name contrast $contrastBefore -> $contrastAfter", contrastAfter >= 2 * contrastBefore)
        assertTrue("$name paper should be mostly white", paperAfter.percentile(0.05) >= 225)
    }

    private fun sidesDifference(gray: ByteArray, s: Sample): Int {
        val left = gray.values(s.paper) { it % s.width < s.width / 3 }.median()
        val right = gray.values(s.paper) { it % s.width > s.width * 2 / 3 }.median()
        return abs(left - right)
    }

    @Test
    fun fadedTextUnderAStrongLightingGradient() {
        val s = sample(1000, 1400, inkReflectance = 0.68) { x, _ -> 1.0 - 0.55 * x / 1000 }
        assertTrue("the sample should start uneven", sidesDifference(s.gray, s) > 60)
        check("a-faded-gradient", s)
        val out = ReceiptCleaner.clean(s.gray, s.width, s.height)
        assertTrue("left/right difference ${sidesDifference(out, s)}", sidesDifference(out, s) <= 5)
    }

    @Test
    fun crumpledPaperWithAShadowBand() {
        val s = sample(1000, 1500, inkReflectance = 0.55) { x, y ->
            val crumple = 0.86 + 0.09 * sin(x / 61.0 + y / 143.0) + 0.06 * sin(y / 47.0 - x / 117.0 + PI / 3)
            // A soft-edged diagonal shadow, as from a hand or the phone.
            val d = (x * 0.5 + y) - 900.0
            val edge = ((200 - abs(d)) / 90).coerceIn(0.0, 1.0)
            crumple * (1 - 0.38 * edge)
        }
        check("b-crumpled-shadow", s)
    }

    @Test
    fun tallReceiptFinishesQuickly() {
        val s = sample(1200, 6000, inkReflectance = 0.6) { x, y ->
            (0.9 - 0.3 * y / 6000) * (0.93 + 0.07 * sin(y / 90.0 + x / 170.0))
        }
        val start = System.nanoTime()
        ReceiptCleaner.clean(s.gray, s.width, s.height)
        val seconds = (System.nanoTime() - start) / 1e9
        println("1200x6000 cleaned in %.2f s".format(seconds))
        assertTrue("took $seconds s", seconds < 5)
        check("c-tall-receipt", s)
    }

    @Test
    fun aSolidBlackLogoStaysDark() {
        val width = 1000
        val height = 1400
        val logo = { x: Int, y: Int -> x in 350 until 650 && y in 100 until 260 }
        val gray = ByteArray(width * height) { i -> (if (logo(i % width, i / width)) 25 else 210).toByte() }
        val out = ReceiptCleaner.clean(gray, width, height)
        // The very middle is the hardest part: furthest from any paper.
        assertTrue("middle of the logo is ${out[180 * width + 500].toInt() and 0xFF}", (out[180 * width + 500].toInt() and 0xFF) <= 80)
    }

    @Test
    fun blankPaperStaysWhite() {
        val width = 400
        val height = 600
        val random = Random(1)
        val gray = ByteArray(width * height) { (180 + random.nextInt(7)).toByte() }
        val out = ReceiptCleaner.clean(gray, width, height)
        assertTrue(out.all { (it.toInt() and 0xFF) >= 240 })
    }

    @Test
    fun tinyAndOddSizesDoNotCrash() {
        for ((w, h) in listOf(1 to 1, 3 to 17, 9 to 8, 801 to 5)) {
            assertEquals(w * h, ReceiptCleaner.clean(ByteArray(w * h) { 100 }, w, h).size)
        }
    }

    @Test
    fun workingSizeIsCappedAtTwelveMegapixels() {
        assertEquals(1200 to 6000, ReceiptCleaner.workingSize(1200, 6000))
        assertEquals(4000 to 3000, ReceiptCleaner.workingSize(4000, 3000))
        val (w, h) = ReceiptCleaner.workingSize(8160, 6120)
        assertTrue(w.toLong() * h <= CleanParams.MAX_WORKING_PIXELS)
        assertEquals(8160.0 / 6120, w.toDouble() / h, 0.002)
    }

    @Test
    fun luminanceUsesTheUsualWeights() {
        val gray = ByteArray(4)
        ReceiptCleaner.luminance(intArrayOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt(), -1), 4, gray, 0)
        assertEquals(listOf(76, 150, 29, 255), gray.map { it.toInt() and 0xFF })
    }
}
