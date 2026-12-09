package za.co.hbit.scandeck.clean

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Every number the "Receipt clean" filter uses. Tune them against the samples the tests write. */
object CleanParams {
    // Luminance weights (ITU-R BT.601).
    const val RED_WEIGHT = 299
    const val GREEN_WEIGHT = 587
    const val BLUE_WEIGHT = 114

    /** Largest working area. Bigger photos are scaled down, keeping their shape. */
    const val MAX_WORKING_PIXELS = 12_000_000

    /** The paper brightness is estimated on a picture this many times smaller. */
    const val BACKGROUND_DOWNSCALE = 8
    /** Taken from each block, so dark text doesn't pull the estimate down. */
    const val BACKGROUND_PERCENTILE = 0.90f
    const val BLUR_PASSES = 3
    /**
     * Blur radius as a part of the short side of the small picture. Smaller follows the edge of
     * a shadow more closely; larger keeps big dark print from counting as paper.
     */
    const val BLUR_RADIUS_FRACTION = 1f / 30f
    /**
     * A second, much wider estimate that the paper brightness may not fall far below. It keeps a
     * solid black logo or bar black: without it, its middle would pass for dark paper and turn white.
     */
    const val FLOOR_RADIUS_FRACTION = 1f / 4f
    const val BACKGROUND_FLOOR = 0.5f

    const val BLACK_PERCENTILE = 0.02f
    const val WHITE_PERCENTILE = 0.98f
    /** Highest white point (part of full scale), so paper texture and creases clip to white. */
    const val WHITE_CEILING = 0.92f
    /**
     * Highest black point. Without it a page with very little (or no) print would have its
     * 2nd percentile in the paper itself, and the paper would turn black.
     */
    const val BLACK_CEILING = 0.62f
    /** Above 1 darkens the mid-tones, which thickens faded thermal print. */
    const val GAMMA = 1.3f

    const val OUTPUT_JPEG_QUALITY = 85
}

/**
 * Cleans a photo of a receipt: removes shadows and uneven light, whitens the paper and
 * darkens faded print. Plain arrays only, so it runs (and is tested) without Android.
 * The result stays greyscale: a hard black/white threshold would destroy faint print.
 */
object ReceiptCleaner {

    /** Converts [count] ARGB pixels to grey, written to [gray] from [offset]. */
    fun luminance(argb: IntArray, count: Int, gray: ByteArray, offset: Int) {
        for (i in 0 until count) {
            val p = argb[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            gray[offset + i] = ((CleanParams.RED_WEIGHT * r + CleanParams.GREEN_WEIGHT * g +
                CleanParams.BLUE_WEIGHT * b + 500) / 1000).toByte()
        }
    }

    /** The size to work at: unchanged up to [maxPixels], else scaled down keeping the shape. */
    fun workingSize(width: Int, height: Int, maxPixels: Int = CleanParams.MAX_WORKING_PIXELS): Pair<Int, Int> {
        val pixels = width.toLong() * height
        if (pixels <= maxPixels) return width to height
        val scale = sqrt(maxPixels.toDouble() / pixels)
        return max(1, (width * scale).toInt()) to max(1, (height * scale).toInt())
    }

    /**
     * @param gray one byte per pixel, row by row. Not changed.
     * @param checkCancelled called often; throw from it to stop.
     * @return a new array of the same size.
     */
    fun clean(gray: ByteArray, width: Int, height: Int, checkCancelled: () -> Unit = {}): ByteArray {
        require(width > 0 && height > 0 && gray.size == width * height) { "Bad image size" }
        val background = estimateBackground(gray, width, height, checkCancelled)
        val out = ByteArray(gray.size)
        val histogram = divideByBackground(gray, width, height, background, out, checkCancelled)
        stretch(out, histogram, checkCancelled)
        return out
    }

    private class Small(val values: FloatArray, val width: Int, val height: Int)

    /** The brightness of the bare paper, on a small copy of the picture. */
    private fun estimateBackground(gray: ByteArray, width: Int, height: Int, checkCancelled: () -> Unit): Small {
        val f = CleanParams.BACKGROUND_DOWNSCALE
        val sw = (width + f - 1) / f
        val sh = (height + f - 1) / f
        val values = FloatArray(sw * sh)
        val block = IntArray(f * f)
        for (sy in 0 until sh) {
            checkCancelled()
            val yEnd = min(height, (sy + 1) * f)
            for (sx in 0 until sw) {
                val xEnd = min(width, (sx + 1) * f)
                var n = 0
                for (y in sy * f until yEnd) {
                    for (x in sx * f until xEnd) block[n++] = gray[y * width + x].toInt() and 0xFF
                }
                block.sort(0, n)
                values[sy * sw + sx] = block[((n - 1) * CleanParams.BACKGROUND_PERCENTILE).roundToInt()].toFloat()
            }
        }
        val wide = values.copyOf()
        blur(values, sw, sh, CleanParams.BLUR_RADIUS_FRACTION, checkCancelled)
        blur(wide, sw, sh, CleanParams.FLOOR_RADIUS_FRACTION, checkCancelled)
        for (i in values.indices) values[i] = max(values[i], wide[i] * CleanParams.BACKGROUND_FLOOR)
        return Small(values, sw, sh)
    }

    private fun blur(values: FloatArray, width: Int, height: Int, fraction: Float, checkCancelled: () -> Unit) {
        val radius = max(1, (min(width, height) * fraction).roundToInt())
        val scratch = FloatArray(values.size)
        repeat(CleanParams.BLUR_PASSES) {
            checkCancelled()
            // Across the rows into scratch, then down the columns back into values.
            for (y in 0 until height) blurLine(values, scratch, y * width, 1, width, radius)
            for (x in 0 until width) blurLine(scratch, values, x, width, height, radius)
        }
    }

    /** A running-sum box blur of one row or column; the edge pixels are repeated outwards. */
    private fun blurLine(from: FloatArray, to: FloatArray, start: Int, step: Int, length: Int, radius: Int) {
        fun at(i: Int) = from[start + step * i.coerceIn(0, length - 1)]
        var sum = 0f
        for (i in -radius..radius) sum += at(i)
        val size = (2 * radius + 1).toFloat()
        for (i in 0 until length) {
            to[start + step * i] = sum / size
            sum += at(i + radius + 1) - at(i - radius)
        }
    }

    /** out = gray / background, with the background scaled back up smoothly. Returns the histogram. */
    private fun divideByBackground(
        gray: ByteArray, width: Int, height: Int, background: Small, out: ByteArray, checkCancelled: () -> Unit,
    ): IntArray {
        val f = CleanParams.BACKGROUND_DOWNSCALE.toFloat()
        val left = IntArray(width)
        val right = IntArray(width)
        val across = FloatArray(width)
        for (x in 0 until width) {
            val p = ((x + 0.5f) / f - 0.5f).coerceIn(0f, (background.width - 1).toFloat())
            left[x] = p.toInt()
            right[x] = min(left[x] + 1, background.width - 1)
            across[x] = p - left[x]
        }
        val histogram = IntArray(256)
        val row = FloatArray(background.width)
        for (y in 0 until height) {
            if (y % 64 == 0) checkCancelled()
            val p = ((y + 0.5f) / f - 0.5f).coerceIn(0f, (background.height - 1).toFloat())
            val top = p.toInt()
            val bottom = min(top + 1, background.height - 1)
            val down = p - top
            for (sx in 0 until background.width) {
                val a = background.values[top * background.width + sx]
                val b = background.values[bottom * background.width + sx]
                row[sx] = a + (b - a) * down
            }
            val offset = y * width
            for (x in 0 until width) {
                val bg = max(row[left[x]] + (row[right[x]] - row[left[x]]) * across[x], 1f)
                val v = ((gray[offset + x].toInt() and 0xFF) * 255f / bg).roundToInt().coerceIn(0, 255)
                out[offset + x] = v.toByte()
                histogram[v]++
            }
        }
        return histogram
    }

    /** Contrast stretch plus gamma, applied in place. */
    private fun stretch(image: ByteArray, histogram: IntArray, checkCancelled: () -> Unit) {
        val white = min(percentile(histogram, image.size, CleanParams.WHITE_PERCENTILE), (255 * CleanParams.WHITE_CEILING).roundToInt())
        val black = min(
            percentile(histogram, image.size, CleanParams.BLACK_PERCENTILE),
            min((255 * CleanParams.BLACK_CEILING).roundToInt(), white - 1),
        )
        val range = max(1, white - black).toFloat()
        val table = ByteArray(256) { v ->
            val t = ((v - black) / range).coerceIn(0f, 1f)
            (t.pow(CleanParams.GAMMA) * 255).roundToInt().toByte()
        }
        checkCancelled()
        for (i in image.indices) image[i] = table[image[i].toInt() and 0xFF]
    }

    private fun percentile(histogram: IntArray, total: Int, fraction: Float): Int {
        val target = (total * fraction.toDouble()).toLong()
        var seen = 0L
        for (v in 0..255) {
            seen += histogram[v]
            if (seen > target) return v
        }
        return 255
    }
}
