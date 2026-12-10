package za.co.hbit.scandeck

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import za.co.hbit.scandeck.export.Exporter
import za.co.hbit.scandeck.library.ScanDatabase
import za.co.hbit.scandeck.library.ScanFiles
import za.co.hbit.scandeck.library.ScanRepository
import za.co.hbit.scandeck.library.ScanStatus
import za.co.hbit.scandeck.library.ScanStyle
import za.co.hbit.scandeck.ocr.TextReader
import za.co.hbit.scandeck.settings.SaveWhat

/**
 * The Android half of the app on a real runtime, with its normal (small) heap: copying a scan
 * in, cleaning, the PDF, MediaStore exports and deleting. Run on an emulator only.
 */
@RunWith(AndroidJUnit4::class)
class ScanPipelineTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val resolver: ContentResolver = context.contentResolver
    private val work = File(context.cacheDir, "pipeline-test")
    private lateinit var database: ScanDatabase
    private lateinit var files: ScanFiles
    private lateinit var repository: ScanRepository

    @Before
    fun setUp() {
        work.deleteRecursively()
        work.mkdirs()
        database = Room.inMemoryDatabaseBuilder(context, ScanDatabase::class.java).build()
        files = ScanFiles(File(work, "scans").apply { mkdirs() })
        repository = ScanRepository(database, files, resolver, TextReader(context))
        runBlocking { repository.recover() }
    }

    @After
    fun tearDown() {
        database.close()
        work.deleteRecursively()
        // Only what this test saved.
        exported("scandeck-test").forEach { resolver.delete(it.first, null, null) }
    }

    private fun picture(name: String, width: Int, height: Int): Uri {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.rgb(190, 188, 182))
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(120, 120, 120)
                textSize = width / 24f
            }
            var y = paint.textSize * 2
            while (y < height) {
                drawText("TOTAL  R 267.20  $name", width / 12f, y, paint)
                y += paint.textSize * 1.6f
            }
        }
        val file = File(work, "$name.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        bitmap.recycle()
        return Uri.fromFile(file)
    }

    private fun size(file: File): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        return options.outWidth to options.outHeight
    }

    private fun hash(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).toList()

    /** Entries in MediaStore whose names start with [prefix], with their name and folder. */
    private fun exported(prefix: String): List<Pair<Uri, String>> {
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val columns = arrayOf(
            MediaStore.MediaColumns._ID, MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DISPLAY_NAME,
        )
        val found = mutableListOf<Pair<Uri, String>>()
        resolver.query(collection, columns, "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?", arrayOf("$prefix%"), null)!!.use {
            while (it.moveToNext()) {
                found += MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY, it.getLong(0)) to
                    it.getString(1) + it.getString(2)
            }
        }
        return found
    }

    @Test
    fun twentyPagesAndATallReceiptDoNotRunOutOfMemory() = runBlocking {
        val pages = List(18) { picture("page$it", 3000, 4000) } +
            picture("tall", 1200, 6000) + picture("huge", 8160, 6120)
        val result = repository.intake(pages, null, ScanStyle.RECEIPT, imported = false)
        assertEquals(20, result.copied)
        val scan = repository.get(result.id!!)!!
        val originals = (0 until 20).map { hash(files.original(scan.id, it)) }

        val seen = mutableListOf<Int>()
        val start = System.currentTimeMillis()
        repository.prepare(scan, onPage = { seen += it })
        Log.i("ScanDeckTest", "Cleaned 20 pages in ${System.currentTimeMillis() - start} ms")

        assertEquals((1..20).toList(), seen)
        assertTrue(repository.isReady(scan))
        assertEquals(3000 to 4000, size(files.cleaned(scan.id, 0)))
        // Under 12 megapixels, so processed at full size.
        assertEquals(1200 to 6000, size(files.cleaned(scan.id, 18)))
        val (w, h) = size(files.cleaned(scan.id, 19))
        assertTrue("capped to 12 MP, was ${w}x$h", w * h <= 12_000_000 && w * h > 11_000_000)
        val pdf = files.cleanedPdf(scan.id).readBytes().toString(Charsets.ISO_8859_1)
        assertTrue(pdf.startsWith("%PDF-") && pdf.contains("/Count 20"))
        // The originals are never modified.
        assertEquals(originals, (0 until 20).map { hash(files.original(scan.id, it)) })
    }

    @Test
    fun cancellingCleaningLeavesNoHalfFiles() = runBlocking {
        val pages = List(4) { picture("c$it", 3000, 4000) }
        val scan = repository.get(repository.intake(pages, null, ScanStyle.RECEIPT, imported = false).id!!)!!
        var reachedSecond = false
        val job = launch {
            try {
                repository.prepare(scan, onPage = { if (it == 2) reachedSecond = true })
            } catch (e: CancellationException) {
                throw e
            }
        }
        while (!reachedSecond) kotlinx.coroutines.delay(5)
        job.cancelAndJoin()
        assertTrue(!repository.isReady(scan))
        assertTrue(files.dir(scan.id).listFiles()!!.none { it.name.endsWith(".part") })
        // Starting again finishes the job.
        repository.prepare(scan)
        assertTrue(repository.isReady(scan))
    }

    @Test
    fun savingNeverReplacesAndDeletingKeepsTheExports() = runBlocking {
        val pages = List(2) { picture("s$it", 900, 1270) }
        val id = repository.intake(pages, null, ScanStyle.DOCUMENT, imported = true).id!!
        repository.rename(id, "scandeck-test")
        val scan = repository.get(id)!!
        assertEquals(ScanStatus.DRAFT, scan.status)
        val exporter = Exporter(resolver)

        repeat(2) {
            val result = exporter.save(scan.fileName(), SaveWhat.BOTH, { repository.pdf(scan) }, repository.pages(scan))
            assertEquals(2, result.pagesSaved)
            assertEquals(0, result.pagesFailed)
            assertEquals(true, result.pdfSaved)
        }
        repository.markSaved(id)
        assertEquals(ScanStatus.SAVED, repository.get(id)!!.status)

        val names = exported("scandeck-test").map { it.second }.sorted()
        assertEquals(
            listOf(
                "Documents/ScanDeck/scandeck-test (1).pdf",
                "Documents/ScanDeck/scandeck-test.pdf",
                "Pictures/ScanDeck/scandeck-test_p01 (1).jpg",
                "Pictures/ScanDeck/scandeck-test_p01.jpg",
                "Pictures/ScanDeck/scandeck-test_p02 (1).jpg",
                "Pictures/ScanDeck/scandeck-test_p02.jpg",
            ),
            names,
        )

        repository.delete(id)
        assertEquals(null, repository.get(id))
        assertTrue(!files.dir(id).exists())
        assertEquals(6, exported("scandeck-test").size)
    }

    @Test
    fun pagesLeftByAKillComeBackAsADraft() = runBlocking {
        val dir = files.dir("left-over").apply { mkdirs() }
        picture("k", 600, 800).path!!.let { File(it).copyTo(File(dir, "orig-01.jpg")) }
        val again = ScanRepository(database, files, resolver, TextReader(context))
        again.recover()
        val scan = again.get("left-over")!!
        assertEquals(ScanStatus.DRAFT, scan.status)
        assertEquals(1, scan.pageCount)
        assertTrue(files.thumbnail("left-over").isFile)
    }
}
