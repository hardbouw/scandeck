package za.co.hbit.scandeck.join

import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.util.Random
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A long synthetic slip photographed in overlapping sections: each section is a window on the
 * slip, a little bigger or smaller, turned, shifted and lit differently. Joined results go to
 * android/app/filter-samples/ for people to look at.
 */
class SlipJoinerTest {

    private val width = JoinParams.MATCH_WIDTH

    private val lines = listOf(
        "HBIT HARDWARE  PTY LTD", "12 MAIN ROAD, PRETORIA", "TAX INVOICE 004417", "",
        "SCREWS 4X40 200PC     89.90", "WOOD GLUE 500ML       64.50", "SANDPAPER P120        18.00",
        "PAINT BRUSH 50MM      32.95", "MASKING TAPE          27.00", "CABLE TIES 100        45.00",
        "DRILL BIT 6MM         22.50", "WALL PLUGS 8MM        15.75", "SILICONE CLEAR        58.90",
        "HINGE 75MM PAIR       36.40", "SPIRIT LEVEL 600     149.00", "PLIERS COMBINATION    99.95",
    )

    /** Line [i] of the slip: the header once, then items that never repeat exactly (as on a real slip). */
    private fun line(i: Int): String {
        if (i < lines.size) return lines[i]
        val random = Random(i.toLong())
        val item = lines[4 + random.nextInt(12)].take(16).trimEnd()
        val qty = 1 + random.nextInt(9)
        val price = random.nextInt(99_999) / 100.0
        return String.format(java.util.Locale.ROOT, "%-16s x%d %9.2f", item, qty, price)
    }

    /** The whole slip, black print on white, [height] rows. Rows from [blankFrom] to [blankTo] stay empty. */
    private fun slip(height: Int, blankFrom: Int = Int.MAX_VALUE, blankTo: Int = Int.MAX_VALUE): Gray {
        val image = BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY)
        val g = image.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.color = Color.WHITE
        g.fillRect(0, 0, width, height)
        g.color = Color.BLACK
        val size = width / 28
        g.font = Font(Font.MONOSPACED, Font.BOLD, size)
        var y = size * 2
        var i = 0
        while (y < height - size) {
            if (y !in blankFrom..blankTo) g.drawString(line(i), width / 14, y)
            y += size * 8 / 5
            i++
        }
        g.dispose()
        return toGray(image)
    }

    private fun toGray(image: BufferedImage): Gray {
        val pixels = ByteArray(image.width * image.height)
        for (y in 0 until image.height) for (x in 0 until image.width) {
            val rgb = image.getRGB(x, y)
            val v = (299 * ((rgb shr 16) and 0xFF) + 587 * ((rgb shr 8) and 0xFF) + 114 * (rgb and 0xFF) + 500) / 1000
            pixels[y * image.width + x] = v.toByte()
        }
        return Gray(image.width, image.height, pixels)
    }

    /** Brings a picture to the matched width, as the app does before matching. */
    private fun atMatchWidth(file: String): Gray {
        val source = ImageIO.read(javaClass.getResource("/join/$file")!!)
        val height = (source.height.toLong() * width / source.width).toInt()
        val scaled = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        scaled.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            drawImage(source, 0, 0, width, height, null)
            dispose()
        }
        return toGray(scaled)
    }

    /**
     * A photo of part of the slip: section pixel (x, y) shows the slip at
     * (left, top) + R(degrees)·(x, y) / scale.
     */
    private class Shot(val top: Double, val left: Double, val scale: Double, val rows: Int, val light: Int, val degrees: Double = 0.0) {
        /** Section → slip. */
        val toSlip: Affine get() = Affine.of(1 / scale, Math.toRadians(degrees), left, top)
    }

    private fun section(slip: Gray, shot: Shot, seed: Long): Gray {
        val random = Random(seed)
        val t = shot.toSlip
        val out = ByteArray(width * shot.rows)
        for (y in 0 until shot.rows) for (x in 0 until width) {
            val sx = t.x(x.toDouble(), y.toDouble()).roundToInt()
            val sy = t.y(x.toDouble(), y.toDouble()).roundToInt()
            val v = if (sx in 0 until slip.width && sy in 0 until slip.height) slip[sx, sy] else 255
            // Paper is never pure white in a photo, and every shot is lit a little differently.
            val lit = v * (200 + shot.light) / 255 + 20 + random.nextInt(7) - 3
            out[y * width + x] = lit.coerceIn(0, 255).toByte()
        }
        return Gray(width, shot.rows, out)
    }

    /** The inverse of a turn-size-move. */
    private fun inverse(t: Affine): Affine {
        val det = t.a * t.d - t.b * t.c
        val a = t.d / det
        val b = -t.b / det
        val c = -t.c / det
        val d = t.a / det
        return Affine(a, b, c, d, -(a * t.tx + b * t.ty), -(c * t.tx + d * t.ty))
    }

    /** Checks that [found] puts points of B where they really are on A (within [tolerance] pixels). */
    private fun assertPlaces(a: Shot, b: Shot, found: Overlap?, tolerance: Double = 3.0) {
        assertNotNull("overlap not found", found)
        val expected = inverse(a.toSlip) * b.toSlip
        val actual = found!!.transform
        for ((x, y) in listOf(60.0 to 0.0, 740.0 to 0.0, 400.0 to 150.0, 60.0 to 300.0, 740.0 to 300.0)) {
            val d = hypot(expected.x(x, y) - actual.x(x, y), expected.y(x, y) - actual.y(x, y))
            assertTrue("point ($x, $y) off by $d: expected $expected, found $actual", d <= tolerance)
        }
    }

    @Test
    fun findsTheOverlapOfShiftedScaledTurnedSections() {
        val slip = slip(3200)
        val shots = listOf(
            Shot(top = 0.0, left = 0.0, scale = 1.0, rows = 1200, light = 30),
            Shot(top = 950.0, left = 12.0, scale = 1.03, rows = 1250, light = 0, degrees = 1.8),
            Shot(top = 1950.0, left = -8.0, scale = 0.98, rows = 1200, light = 45, degrees = -0.8),
        )
        val sections = shots.mapIndexed { i, s -> section(slip, s, i.toLong()) }
        for (i in 0 until shots.size - 1) {
            assertPlaces(shots[i], shots[i + 1], SlipJoiner.find(sections[i], sections[i + 1]))
        }
        val plan = SlipJoiner.plan(sections)
        assertTrue(plan.allSeamsFound)
        // As tall as the part of the slip the shots covered (in the first shot's scale), give or take the turn.
        val last = shots.last()
        val covered = last.top + last.rows / last.scale
        assertEquals(covered, plan.height, 40.0)
        writeSample("joined-3-turned-sections", plan, sections)
    }

    @Test
    fun aSmallOverlapIsStillFound() {
        val slip = slip(2200)
        val a = Shot(0.0, 0.0, 1.0, 1200, 20)
        // 170 rows: about four lines of print.
        val b = Shot(1030.0, 5.0, 1.0, 1100, 10, degrees = 0.7)
        assertPlaces(a, b, SlipJoiner.find(section(slip, a, 1), section(slip, b, 2)))
    }

    @Test
    fun twoSectionsFromTheRealScannerAreJoined() {
        // Neighbouring pages as Play services' scanner returned them on the emulator: cropped to
        // different widths (so about 7% different in size) and straightened with a slightly
        // different keystone. About four lines overlap.
        val a = atMatchWidth("scanner-a.jpg")
        val b = atMatchWidth("scanner-b.jpg")
        val found = SlipJoiner.find(a, b)
        assertNotNull(found)
        assertTrue("score ${found!!.score}", found.score >= JoinParams.MIN_OVERLAP_SCORE)
        val plan = SlipJoiner.plan(listOf(a, b))
        assertTrue(plan.allSeamsFound)
        // Shorter than the two stacked: the repeated lines were left out once.
        assertTrue(plan.height < a.height + b.height - 120)
        writeSample("joined-real-scanner", plan, listOf(a, b))
    }

    @Test
    fun aSectionTheScannerBentIsNotCut() {
        // The section before scanner-a, as the scanner returned it: it curled the last few lines
        // (each tilted 3-6°, differently), so no straight placement fits. It must stay whole.
        val a = atMatchWidth("scanner-bent.jpg")
        val b = atMatchWidth("scanner-a.jpg")
        assertNull(SlipJoiner.find(a, b))
        assertTrue(!SlipJoiner.plan(listOf(a, b)).allSeamsFound)
    }

    @Test
    fun anOverlapOfOnlyTwoLinesIsNotTrusted() {
        val slip = slip(2400)
        val a = Shot(0.0, 0.0, 1.0, 1200, 20)
        val b = Shot(1110.0, 0.0, 1.0, 1200, 20)
        assertNull(SlipJoiner.find(section(slip, a, 1), section(slip, b, 2)))
    }

    @Test
    fun sectionsThatDoNotOverlapAreKeptWhole() {
        val slip = slip(2600)
        val a = Shot(0.0, 0.0, 1.0, 1200, 20)
        val b = Shot(1400.0, 0.0, 1.0, 1200, 20)
        val sections = listOf(section(slip, a, 1), section(slip, b, 2))
        val plan = SlipJoiner.plan(sections)
        assertFalse(plan.allSeamsFound)
        // Nothing is cut: both sections in full, one under the other.
        assertEquals(2400.0, plan.height, 0.5)
        assertEquals(0.0, plan.slices[1].srcTop, 0.0)
        assertEquals(1200.0, plan.slices[0].srcBottom, 0.0)
    }

    @Test
    fun sectionsInTheWrongOrderAreKeptWhole() {
        val slip = slip(2600)
        val a = Shot(0.0, 0.0, 1.0, 1400, 20)
        val b = Shot(1000.0, 0.0, 1.0, 1400, 20)
        // Bottom section first: its top is not in the other one, so nothing may be cut.
        val plan = SlipJoiner.plan(listOf(section(slip, b, 2), section(slip, a, 1)))
        assertFalse(plan.allSeamsFound)
        assertEquals(2800.0, plan.height, 0.5)
    }

    @Test
    fun aBlankOverlapIsNotGuessed() {
        // The top of the second shot is plain paper: there is nothing to line up.
        val slip = slip(2600, blankFrom = 900, blankTo = 1700)
        val a = Shot(0.0, 0.0, 1.0, 1200, 20)
        val b = Shot(950.0, 0.0, 1.0, 1200, 20)
        assertNull(SlipJoiner.find(section(slip, a, 1), section(slip, b, 2)))
    }

    @Test
    fun oneSectionIsLeftAsItIs() {
        val slip = slip(1200)
        val plan = SlipJoiner.plan(listOf(section(slip, Shot(0.0, 0.0, 1.0, 1200, 20), 1)))
        assertEquals(1, plan.slices.size)
        assertEquals(1200.0, plan.height, 0.0)
        assertTrue(plan.seams.isEmpty())
    }

    @Test
    fun cancellingStops() {
        val slip = slip(2400)
        val sections = listOf(section(slip, Shot(0.0, 0.0, 1.0, 1200, 20), 1), section(slip, Shot(900.0, 0.0, 1.0, 1200, 20), 2))
        var thrown = false
        try {
            SlipJoiner.plan(sections) { throw IllegalStateException("stop") }
        } catch (e: IllegalStateException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun affineComposes() {
        val t = Affine.of(1.1, Math.toRadians(10.0), 5.0, 7.0)
        val back = inverse(t) * t
        assertEquals(1.0, back.a, 1e-9)
        assertEquals(0.0, back.tx, 1e-9)
        assertEquals(1.1, t.scale, 1e-9)
        assertEquals(10.0, Math.toDegrees(t.angle), 1e-9)
        assertEquals(5.0 + 1.1 * cos(Math.toRadians(10.0)) * 2, t.x(2.0, 0.0), 1e-9)
        assertEquals(7.0 + 1.1 * sin(Math.toRadians(10.0)) * 2, t.y(2.0, 0.0), 1e-9)
    }

    /** Draws the plan the way the app does (first section on top), for a person to check by eye. */
    private fun writeSample(name: String, plan: JoinPlan, sections: List<Gray>) {
        val w = plan.width.roundToInt()
        val h = plan.height.roundToInt()
        val image = BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY)
        val raster = image.raster
        val inverses = plan.slices.map { inverse(it.transform) }
        for (y in 0 until h) for (x in 0 until w) {
            var v = 255
            for ((i, slice) in plan.slices.withIndex()) {
                val g = sections[slice.page]
                val sx = inverses[i].x(x.toDouble(), y.toDouble())
                val sy = inverses[i].y(x.toDouble(), y.toDouble())
                if (sx < 0 || sx >= g.width || sy < 0 || sy >= slice.srcBottom || sy >= g.height) continue
                v = g[sx.toInt(), sy.toInt()]
                break
            }
            raster.setSample(x, y, 0, v)
        }
        val dir = File("filter-samples").apply { mkdirs() }
        ImageIO.write(image, "png", File(dir, "$name.png"))
    }
}
