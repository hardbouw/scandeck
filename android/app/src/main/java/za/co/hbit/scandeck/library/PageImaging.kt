package za.co.hbit.scandeck.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import za.co.hbit.scandeck.clean.CleanParams
import za.co.hbit.scandeck.clean.ReceiptCleaner
import za.co.hbit.scandeck.join.Gray
import za.co.hbit.scandeck.join.JoinParams
import za.co.hbit.scandeck.join.JoinPlan
import za.co.hbit.scandeck.join.SlipJoiner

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

    // ── Joining sections ────────────────────────────────────────────────────────

    /** Widest the joined page is made, and the most pixels it may have (one Bitmap in memory). */
    private const val JOIN_MAX_WIDTH = 1800
    private const val JOIN_MAX_PIXELS = 16_000_000
    /** JPEG can't be taller than this. */
    private const val JPEG_MAX_SIDE = 65_000

    /** Width and height of a picture file, without decoding it. */
    fun size(file: File): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) throw IOException("Not a picture: ${file.name}")
        return options.outWidth to options.outHeight
    }

    /** Decodes [file] at exactly [width] wide, the height in proportion. */
    private fun decodeAtWidth(file: File, width: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            val height = (info.size.height.toLong() * width / info.size.width).toInt().coerceAtLeast(1)
            decoder.setTargetSize(width, height)
        }

    private fun gray(bitmap: Bitmap): Gray {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = ByteArray(width * height)
        val strip = IntArray(width * STRIP_ROWS)
        for (y in 0 until height step STRIP_ROWS) {
            val rows = min(STRIP_ROWS, height - y)
            bitmap.getPixels(strip, 0, width, 0, y, width, rows)
            ReceiptCleaner.luminance(strip, width * rows, pixels, y * width)
        }
        return Gray(width, height, pixels)
    }

    /**
     * Joins the sections [sources] (top to bottom) into one page at [target]. The sources are
     * only read. Returns the plan, which says which joins were found.
     */
    fun joinPages(sources: List<File>, target: File, checkCancelled: () -> Unit): JoinPlan {
        val unit = JoinParams.MATCH_WIDTH
        val sections = sources.map { file ->
            checkCancelled()
            val bitmap = decodeAtWidth(file, unit)
            try { gray(bitmap) } finally { bitmap.recycle() }
        }
        val plan = SlipJoiner.plan(sections, checkCancelled)

        // As sharp as the narrowest section, within the limits.
        var factor = sources.minOf { size(it).first }.coerceAtMost(JOIN_MAX_WIDTH).toDouble() / unit
        factor = min(factor, sqrt(JOIN_MAX_PIXELS / (plan.width * plan.height)))
        factor = min(factor, JPEG_MAX_SIDE / plan.height)
        val width = (plan.width * factor).roundToInt().coerceAtLeast(1)
        val height = (plan.height * factor).roundToInt().coerceAtLeast(1)

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(result)
            canvas.drawColor(Color.WHITE)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            // Last section first: each one then covers the top of the one below it, up to its join.
            for (slice in plan.slices.asReversed()) {
                checkCancelled()
                if (slice.srcBottom <= 0) continue
                val t = slice.transform
                // Decoded at about the size it is drawn, so drawing only turns it.
                val drawnWidth = (unit * t.scale * factor).roundToInt().coerceAtLeast(1)
                val page = decodeAtWidth(sources[slice.page], drawnWidth)
                try {
                    val k = unit.toDouble() / page.width
                    // Page pixels → section units → joined units → output pixels.
                    val matrix = Matrix().apply {
                        setValues(
                            floatArrayOf(
                                (t.a * k * factor).toFloat(), (t.b * k * factor).toFloat(), (t.tx * factor).toFloat(),
                                (t.c * k * factor).toFloat(), (t.d * k * factor).toFloat(), (t.ty * factor).toFloat(),
                                0f, 0f, 1f,
                            ),
                        )
                    }
                    canvas.save()
                    canvas.concat(matrix)
                    canvas.clipRect(0f, 0f, page.width.toFloat(), (slice.srcBottom / k).toFloat().coerceAtMost(page.height.toFloat()))
                    canvas.drawBitmap(page, 0f, 0f, paint)
                    canvas.restore()
                } finally {
                    page.recycle()
                }
            }
            checkCancelled()
            writeAtomically(target) { writeJpeg(result, 92, it) }
        } finally {
            result.recycle()
        }
        return plan
    }

    // ── Pieces for the text reader ──────────────────────────────────────────────

    /** Read at this width at most: plenty for till-roll print, light on memory. */
    private const val OCR_MAX_WIDTH = 1600
    /** Pieces are at most this many times as tall as wide. */
    private const val OCR_TILE_SHAPE = 1.6

    /**
     * Gives [read] the page in pieces no taller than about 1.6 times its width, cut between lines
     * of print. A tall joined slip read in one go would be shrunk until its print is unreadable.
     */
    fun <T> inTextTiles(file: File, read: (Bitmap) -> T): List<T> {
        val (w, _) = size(file)
        val page = decodeAtWidth(file, min(w, OCR_MAX_WIDTH))
        try {
            val tile = (page.width * OCR_TILE_SHAPE).roundToInt()
            if (page.height <= tile) return listOf(read(page))
            val ink = rowInk(page)
            val starts = za.co.hbit.scandeck.library.TextTiles.starts(ink, tile)
            return starts.mapIndexed { i, start ->
                val end = if (i + 1 < starts.size) starts[i + 1] else page.height
                val piece = Bitmap.createBitmap(page, 0, start, page.width, end - start)
                try { read(piece) } finally { if (piece !== page) piece.recycle() }
            }
        } finally {
            page.recycle()
        }
    }

    /** How many dark pixels each row has. */
    private fun rowInk(bitmap: Bitmap): IntArray {
        val row = IntArray(bitmap.width)
        val gray = ByteArray(bitmap.width)
        return IntArray(bitmap.height) { y ->
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            ReceiptCleaner.luminance(row, bitmap.width, gray, 0)
            gray.count { (it.toInt() and 0xFF) < 128 }
        }
    }
}
