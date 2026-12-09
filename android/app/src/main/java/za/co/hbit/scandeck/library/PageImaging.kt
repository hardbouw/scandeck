package za.co.hbit.scandeck.library

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlin.math.min
import za.co.hbit.scandeck.clean.CleanParams
import za.co.hbit.scandeck.clean.ReceiptCleaner

/** The thin Android layer around the pure filter: Bitmap decoding and JPEG encoding. */
object PageImaging {
    private const val STRIP_ROWS = 64

    /** Decodes upright (EXIF applied), scaled down to at most [maxPixels]. */
    fun decode(source: ImageDecoder.Source, maxPixels: Int): Bitmap =
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // Software memory, so the pixels can be read.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            val (w, h) = ReceiptCleaner.workingSize(info.size.width, info.size.height, maxPixels)
            if (w != info.size.width || h != info.size.height) decoder.setTargetSize(w, h)
        }

    fun decode(file: File, maxPixels: Int): Bitmap = decode(ImageDecoder.createSource(file), maxPixels)

    fun writeJpeg(bitmap: Bitmap, quality: Int, out: OutputStream) {
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) throw IOException("Could not encode the picture")
    }

    fun makeThumbnail(source: File, target: File) {
        val bitmap = decode(source, 120_000)
        try {
            writeAtomically(target) { writeJpeg(bitmap, 80, it) }
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Runs the receipt filter over one page. Only this page is in memory, and each full-size
     * Bitmap is released as soon as its pixels have been used.
     */
    fun cleanPage(source: File, target: File, checkCancelled: () -> Unit) {
        val original = decode(source, CleanParams.MAX_WORKING_PIXELS)
        val width = original.width
        val height = original.height
        val gray: ByteArray
        val strip = IntArray(width * STRIP_ROWS)
        try {
            gray = ByteArray(width * height)
            for (y in 0 until height step STRIP_ROWS) {
                checkCancelled()
                val rows = min(STRIP_ROWS, height - y)
                original.getPixels(strip, 0, width, 0, y, width, rows)
                ReceiptCleaner.luminance(strip, width * rows, gray, y * width)
            }
        } finally {
            original.recycle()
        }
        val cleaned = ReceiptCleaner.clean(gray, width, height, checkCancelled)
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            for (y in 0 until height step STRIP_ROWS) {
                checkCancelled()
                val rows = min(STRIP_ROWS, height - y)
                for (i in 0 until width * rows) {
                    val v = cleaned[y * width + i].toInt() and 0xFF
                    strip[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                }
                result.setPixels(strip, 0, width, 0, y, width, rows)
            }
            writeAtomically(target) { writeJpeg(result, CleanParams.OUTPUT_JPEG_QUALITY, it) }
        } finally {
            result.recycle()
        }
    }
}
