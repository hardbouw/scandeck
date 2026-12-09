package za.co.hbit.scandeck.export

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import za.co.hbit.scandeck.library.ScanNames
import za.co.hbit.scandeck.settings.SaveWhat

/** [pdfSaved] is null when no PDF was asked for. */
data class ExportResult(val pagesSaved: Int, val pagesFailed: Int, val pdfSaved: Boolean?)

/**
 * Puts copies on the phone through MediaStore (no storage permission needed). Nothing is ever
 * replaced: when a name is taken, MediaStore adds its own " (1)".
 */
class Exporter(private val resolver: ContentResolver) {

    suspend fun save(name: String, what: SaveWhat, pdf: suspend () -> File, pages: List<File>): ExportResult =
        withContext(Dispatchers.IO) {
            var saved = 0
            var failed = 0
            if (what != SaveWhat.PDF) {
                val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                pages.forEachIndexed { index, page ->
                    val ok = write(
                        collection, "${Environment.DIRECTORY_PICTURES}/$FOLDER",
                        ScanNames.jpeg(name, index, pages.size), "image/jpeg", page,
                    )
                    if (ok) saved++ else failed++
                }
            }
            val pdfSaved = if (what == SaveWhat.JPEG) null else savePdf(name, pdf)
            ExportResult(saved, failed, pdfSaved)
        }

    private suspend fun savePdf(name: String, pdf: suspend () -> File): Boolean {
        val file = try {
            pdf()
        } catch (e: IOException) {
            Log.e(TAG, "Could not make the PDF", e)
            return false
        }
        // MediaStore.Images refuses PDFs, so this one goes to Documents.
        return write(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            "${Environment.DIRECTORY_DOCUMENTS}/$FOLDER", ScanNames.pdf(name), "application/pdf", file,
        )
    }

    private fun write(collection: Uri, folder: String, name: String, mime: String, source: File): Boolean {
        var created: Uri? = null
        return try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: throw IOException("MediaStore refused $name")
            created = uri
            val out = resolver.openOutputStream(uri) ?: throw IOException("Cannot write $name")
            out.use { source.inputStream().use { input -> input.copyTo(it) } }
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            if (resolver.update(uri, done, null, null) != 1) throw IOException("Could not publish $name")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Could not save $name", e)
            // Only the half-written entry made just above.
            created?.let { runCatching { resolver.delete(it, null, null) } }
            false
        }
    }

    companion object {
        const val FOLDER = "ScanDeck"
        private const val TAG = "ScanDeck"
    }
}
