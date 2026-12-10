package za.co.hbit.scandeck.ocr

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import za.co.hbit.scandeck.library.PageImaging

/**
 * Reads the printed text on pages, on the phone itself: ML Kit's Latin model is part of the
 * app, so nothing is downloaded and the pictures never leave the phone.
 */
@Suppress("UNUSED_PARAMETER")
class TextReader(context: Context) {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /** The text of all [pages], line by line, pages one after the other. Blocks the thread. */
    fun read(pages: List<File>, checkCancelled: () -> Unit): String = pages.joinToString("\n\n") { page ->
        checkCancelled()
        PageImaging.inTextTiles(page) { bitmap ->
            checkCancelled()
            val text = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)))
            text.textBlocks.joinToString("\n") { block -> block.lines.joinToString("\n") { it.text } }
        }.filter { it.isNotBlank() }.joinToString("\n")
    }.trim()
}
