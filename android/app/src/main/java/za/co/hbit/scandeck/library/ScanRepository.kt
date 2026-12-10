package za.co.hbit.scandeck.library

import android.content.ContentResolver
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import za.co.hbit.scandeck.join.JoinPlan
import za.co.hbit.scandeck.ocr.TextReader
import za.co.hbit.scandeck.pdf.PdfWriter
import za.co.hbit.scandeck.pdf.readJpegInfo

/** [id] is null when nothing could be copied. */
data class IntakeResult(val id: String?, val copied: Int, val expected: Int)

/** The files a scan is shown and exported from, for whether its sections are joined or not. */
private class Layout(val sources: List<File>, val cleaned: List<File>, val cleanedPdf: File, val plainPdf: File)

/** The library: rows in Room, files under filesDir/scans/<id>/. */
class ScanRepository(
    private val database: ScanDatabase,
    val files: ScanFiles,
    private val resolver: ContentResolver,
    private val textReader: TextReader,
) {
    private val dao = database.scans()
    private val warrantyDao = database.warranties()
    val scans: Flow<List<Scan>> = dao.all()
    val warranties: Flow<List<Warranty>> = warrantyDao.all()

    /** Row changes, one at a time and in the order asked for. */
    private val rows = Mutex()
    /** Picture work, one page at a time: never two full-size pages in memory. */
    private val processing = Mutex()
    private val recovered = CompletableDeferred<Unit>()

    /** Run once at start, before anything is added. */
    suspend fun recover() = withContext(Dispatchers.IO) {
        try {
            files.purgeDeleted()
            for (id in files.orphans(dao.ids().toSet())) {
                val created = files.original(id, 0).lastModified()
                val scan = Scan(id, "", created, ScanStyle.DOCUMENT, files.pageCount(id), ScanStatus.DRAFT, imported = false)
                runCatching { PageImaging.makeThumbnail(files.original(id, 0), files.thumbnail(id)) }
                dao.insert(scan.copy(name = scan.defaultName()))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Could not look for unfinished scans", e)
        } finally {
            recovered.complete(Unit)
        }
    }

    /**
     * Copies a scan into the library as a draft. The sources are temporary (Play services'
     * cache, or another app's grant), so this runs before anything is shown.
     */
    suspend fun intake(pages: List<Uri>, pdf: Uri?, style: ScanStyle, imported: Boolean): IntakeResult =
        withContext(Dispatchers.IO) {
            recovered.await()
            val id = UUID.randomUUID().toString()
            val dir = files.dir(id)
            if (!dir.mkdirs()) throw IOException("Could not create the scan folder")
            var copied = 0
            try {
                for (uri in pages) {
                    val target = files.original(id, copied)
                    if (imported) importPicture(uri, target) else copy(uri, target)
                    copied++
                }
            } catch (e: Exception) {
                Log.e(TAG, "Could not copy a page", e)
            }
            if (copied == 0) {
                // Made just now and still without a page.
                dir.deleteRecursively()
                return@withContext IntakeResult(null, 0, pages.size)
            }
            // The scanner's PDF only matches if every page came across.
            if (pdf != null && copied == pages.size) {
                runCatching { copy(pdf, files.originalPdf(id)) }.onFailure { Log.e(TAG, "Could not copy the PDF", it) }
            }
            runCatching { PageImaging.makeThumbnail(files.original(id, 0), files.thumbnail(id)) }
                .onFailure { Log.e(TAG, "Could not make a thumbnail", it) }
            val scan = Scan(id, "", System.currentTimeMillis(), style, copied, ScanStatus.DRAFT, imported)
            rows.withLock { dao.insert(scan.copy(name = scan.defaultName())) }
            IntakeResult(id, copied, pages.size)
        }

    private fun copy(source: Uri, target: File) {
        val stream = resolver.openInputStream(source) ?: throw IOException("Cannot open $source")
        stream.copyAtomicallyTo(target)
    }

    /**
     * A picture from another app: kept byte for byte if it is an upright JPEG, otherwise saved
     * as one (so the PDF writer can embed it). The source itself is never touched.
     */
    private fun importPicture(source: Uri, target: File) {
        copy(source, target)
        val upright = runCatching {
            val info = readJpegInfo(target.readBytes())
            val rotated = resolver.openInputStream(source)!!.use { android.media.ExifInterface(it) }
                .getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1) > 1
            info.components != 4 && !rotated
        }.getOrDefault(false)
        if (upright) return
        val bitmap = PageImaging.decode(ImageDecoder.createSource(resolver, source), 24_000_000)
        try {
            // Replaces only the copy made two steps up.
            writeAtomically(target) { PageImaging.writeJpeg(bitmap, 95, it) }
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun get(id: String): Scan? = dao.get(id)

    private suspend fun change(id: String, edit: (Scan) -> Scan) = rows.withLock {
        dao.get(id)?.let { dao.update(edit(it)) }
    }

    suspend fun rename(id: String, name: String) {
        change(id) { it.copy(name = ScanNames.clean(name)) }
    }

    suspend fun setStyle(id: String, style: ScanStyle) {
        change(id) {
            it.copy(style = style, name = ScanNames.afterStyleChange(it.name, it.createdLocal(), it.style, style))
        }
    }

    suspend fun markSaved(id: String) {
        change(id) { if (it.status.canBecome(ScanStatus.SAVED)) it.copy(status = ScanStatus.SAVED, name = it.fileName()) else it }
    }

    /** Removes the scan from the app. Copies exported to the phone are not touched. */
    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        processing.withLock {
            rows.withLock {
                val scan = dao.get(id) ?: return@withContext
                check(scan.status.canBecome(ScanStatus.DELETED))
                val gone = files.markDeleted(id)
                // A warranty keeps its details; only its link to this slip goes.
                database.deleteScan(id)
                gone?.deleteRecursively()
            }
        }
    }

    private fun layout(scan: Scan): Layout = if (scan.joined) {
        Layout(
            listOf(files.joined(scan.id)), listOf(files.joinedCleaned(scan.id)),
            files.joinedCleanedPdf(scan.id), files.joinedPdf(scan.id),
        )
    } else {
        Layout(
            List(scan.pageCount) { files.original(scan.id, it) }, List(scan.pageCount) { files.cleaned(scan.id, it) },
            files.cleanedPdf(scan.id), files.originalPdf(scan.id),
        )
    }

    /** True when the files for the scan's style (and joining) are all there. */
    fun isReady(scan: Scan): Boolean {
        val layout = layout(scan)
        if (!layout.sources.all { it.isFile }) return false
        return when (scan.style) {
            ScanStyle.DOCUMENT -> true
            ScanStyle.RECEIPT -> layout.cleanedPdf.isFile && layout.cleaned.all { it.isFile }
        }
    }

    /**
     * Makes whatever the scan's style and joining still lack. Finished files are kept, never
     * rewritten. [onJoining] is called before the sections are joined and [onJoined] with the
     * result; [onPage] is told which page (from 1) is being cleaned. Can be cancelled.
     */
    suspend fun prepare(
        scan: Scan,
        onJoining: () -> Unit = {},
        onJoined: (JoinPlan) -> Unit = {},
        onPage: (Int) -> Unit = {},
    ) = withContext(Dispatchers.Default) {
        val layout = layout(scan)
        if (scan.style == ScanStyle.DOCUMENT && layout.sources.all { it.isFile }) return@withContext
        processing.withLock {
            if (scan.joined && !files.joined(scan.id).isFile) {
                onJoining()
                val originals = List(scan.pageCount) { files.original(scan.id, it) }
                onJoined(PageImaging.joinPages(originals, files.joined(scan.id)) { ensureActive() })
            }
            if (scan.style == ScanStyle.DOCUMENT) return@withLock
            layout.sources.forEachIndexed { i, source ->
                ensureActive()
                val target = layout.cleaned[i]
                if (target.isFile) return@forEachIndexed
                onPage(i + 1)
                PageImaging.cleanPage(source, target) { ensureActive() }
            }
            ensureActive()
            if (!layout.cleanedPdf.isFile) writePdf(layout.cleanedPdf, layout.cleaned)
        }
    }

    /** The JPEG of each page, in the scan's style. For Document that is the original (or joined) page itself. */
    fun pages(scan: Scan): List<File> = layout(scan).let { if (scan.style == ScanStyle.RECEIPT) it.cleaned else it.sources }

    /** The pages before the receipt filter: the originals, or the joined page. */
    fun unfiltered(scan: Scan): List<File> = layout(scan).sources

    /** The scan's PDF, made first if needed. */
    suspend fun pdf(scan: Scan): File {
        prepare(scan)
        val layout = layout(scan)
        if (scan.style == ScanStyle.RECEIPT) return layout.cleanedPdf
        // Normally the scanner's own PDF. Built here for shared pictures and joined pages, which have none.
        val pdf = layout.plainPdf
        if (!pdf.isFile) processing.withLock {
            withContext(Dispatchers.IO) { writePdf(pdf, pages(scan)) }
        }
        return pdf
    }

    /** Joins the sections into one page, or shows them as they were. The originals stay either way. */
    suspend fun setJoined(id: String, joined: Boolean) {
        // The text was read from the other layout; read it again.
        change(id) { if (it.joined == joined) it else it.copy(joined = joined, ocrText = null) }
    }

    // ── The slips archive ───────────────────────────────────────────────────────

    suspend fun setArchived(id: String, archived: Boolean) {
        change(id) { it.copy(archived = archived) }
    }

    /**
     * Reads the text on the scan's pages (made first if needed) and keeps it with the scan. Only
     * stored if the scan has not changed meanwhile. Can be cancelled.
     */
    suspend fun readText(scan: Scan) {
        prepare(scan)
        val text = withContext(Dispatchers.Default) {
            processing.withLock { textReader.read(pages(scan)) { ensureActive() } }
        }
        change(scan.id) { now -> if (now.joined == scan.joined && now.style == scan.style) now.copy(ocrText = text) else now }
    }

    // ── Warranties ──────────────────────────────────────────────────────────────

    suspend fun getWarranty(id: String): Warranty? = warrantyDao.get(id)

    /** Adds or changes a warranty. A slip it points to goes into the archive, so it can be found. */
    suspend fun saveWarranty(warranty: Warranty) = rows.withLock {
        val clean = warranty.copy(
            item = warranty.item.trim().take(WarrantyRules.MAX_TEXT),
            store = warranty.store.trim().take(WarrantyRules.MAX_TEXT),
            notes = warranty.notes.trim().take(WarrantyRules.MAX_NOTES),
            slipId = warranty.slipId?.takeIf { dao.get(it) != null },
        )
        if (warrantyDao.get(clean.id) == null) warrantyDao.insert(clean) else warrantyDao.update(clean)
        clean.slipId?.let { slip -> dao.get(slip)?.let { if (!it.archived) dao.update(it.copy(archived = true)) } }
    }

    /** Removes the warranty only. Its slip stays in the archive. */
    suspend fun deleteWarranty(id: String) = rows.withLock { warrantyDao.delete(id) }

    private fun writePdf(target: File, pages: List<File>) = writeAtomically(target) { out ->
        val writer = PdfWriter(out)
        for (page in pages) writer.addPage(page.readBytes())
        writer.finish()
    }

    private companion object {
        const val TAG = "ScanDeck"
    }
}
