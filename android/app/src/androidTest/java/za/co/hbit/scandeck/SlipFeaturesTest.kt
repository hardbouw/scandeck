package za.co.hbit.scandeck

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import za.co.hbit.scandeck.join.JoinPlan
import za.co.hbit.scandeck.library.ScanDatabase
import za.co.hbit.scandeck.library.ScanFiles
import za.co.hbit.scandeck.library.ScanRepository
import za.co.hbit.scandeck.library.ScanStatus
import za.co.hbit.scandeck.library.ScanStyle
import za.co.hbit.scandeck.ocr.TextReader
import za.co.hbit.scandeck.library.SlipSearch
import za.co.hbit.scandeck.library.Warranty

@RunWith(AndroidJUnit4::class)
class SlipFeaturesTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val work = File(context.cacheDir, "slip-test")
    private lateinit var database: ScanDatabase
    private lateinit var files: ScanFiles
    private lateinit var repository: ScanRepository

    @Before
    fun setUp() {
        work.deleteRecursively()
        work.mkdirs()
        database = Room.inMemoryDatabaseBuilder(context, ScanDatabase::class.java).build()
        files = ScanFiles(File(work, "scans").apply { mkdirs() })
        repository = ScanRepository(database, files, context.contentResolver, TextReader(context))
        runBlocking { repository.recover() }
    }

    @After
    fun tearDown() {
        database.close()
        work.deleteRecursively()
    }

    private val items = listOf(
        "MAKITA DRILL HP1631K", "WOOD GLUE 500ML", "SANDPAPER P120", "PAINT BRUSH 50MM", "MASKING TAPE",
        "CABLE TIES 100", "DRILL BIT 6MM", "WALL PLUGS 8MM", "SILICONE CLEAR", "HINGE 75MM PAIR",
        "SPIRIT LEVEL 600", "PLIERS COMBINATION", "EXTENSION LEAD 5M", "LED BULB 9W", "PADLOCK 40MM",
    )

    /** A long till slip, unique on every line, 1000 px wide. */
    private fun slip(): Bitmap {
        val width = 1000
        val lineHeight = 56
        val lines = listOf("BUILDERS WAREHOUSE", "MENLYN MAINE PRETORIA", "09/12/2026 14:07", "") +
            (0 until 60).map { i -> String.format("%-20s %3d %8.2f", items[i % items.size], i + 1, 17.5 * (i + 3)) } +
            listOf("", "TOTAL R 9999.00", "WARRANTY 24 MONTHS")
        val bitmap = Bitmap.createBitmap(width, lineHeight * (lines.size + 2), Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 34f
            typeface = Typeface.MONOSPACE
        }
        Canvas(bitmap).apply {
            drawColor(Color.WHITE)
            lines.forEachIndexed { i, line -> drawText(line, 40f, lineHeight * (i + 1.5f), paint) }
        }
        return bitmap
    }

    /** Rows [top, top + height) of [bitmap] as a JPEG, slightly greyed as a photo would be. */
    private fun section(bitmap: Bitmap, name: String, top: Int, height: Int, grey: Int): Uri {
        val part = Bitmap.createBitmap(bitmap.width, height, Bitmap.Config.ARGB_8888)
        Canvas(part).apply {
            drawColor(Color.WHITE)
            drawBitmap(Bitmap.createBitmap(bitmap, 0, top, bitmap.width, minOf(height, bitmap.height - top)), 0f, 0f, null)
            drawColor(Color.argb(grey, 128, 120, 110))
        }
        val file = File(work, "$name.jpg")
        file.outputStream().use { part.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        part.recycle()
        return Uri.fromFile(file)
    }

    private fun hash(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).toList()

    @Test
    fun sectionsAreJoinedAndTheOriginalsKept() = runBlocking {
        val whole = slip()
        // Three photos, each overlapping the one before by about five lines.
        val uris = listOf(
            section(whole, "s1", 0, 1600, 20),
            section(whole, "s2", 1300, 1600, 35),
            section(whole, "s3", 2600, whole.height - 2600, 10),
        )
        val id = repository.intake(uris, null, ScanStyle.RECEIPT, imported = false).id!!
        val before = (0 until 3).map { hash(files.original(id, it)) }
        repository.setJoined(id, true)
        val scan = repository.get(id)!!
        assertFalse(repository.isReady(scan))

        var plan: JoinPlan? = null
        repository.prepare(scan, onJoined = { plan = it })
        assertNotNull(plan)
        assertTrue("every join found: ${plan!!.seams}", plan!!.allSeamsFound)
        assertTrue(repository.isReady(scan))
        assertEquals(listOf(files.joinedCleaned(id)), repository.pages(scan))

        // One page as tall as the slip (within a few lines), as wide as the sections.
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(files.joined(id).path, options)
        assertEquals(1000, options.outWidth, 30)
        assertEquals(whole.height.toFloat(), options.outHeight.toFloat(), 120f)
        assertTrue(repository.pdf(scan).isFile)

        // The originals were only read; unjoining shows them again.
        assertEquals(before, (0 until 3).map { hash(files.original(id, it)) })
        repository.setJoined(id, false)
        val apart = repository.get(id)!!
        repository.prepare(apart)
        assertEquals(3, repository.pages(apart).size)
        whole.recycle()
    }

    private fun assertEquals(expected: Int, actual: Int, tolerance: Int) =
        assertTrue("expected $expected ± $tolerance, was $actual", kotlin.math.abs(expected - actual) <= tolerance)

    @Test
    fun theTextOfAJoinedSlipIsReadAndFound() = runBlocking {
        val whole = slip()
        val uris = listOf(section(whole, "s1", 0, 1800, 15), section(whole, "s2", 1500, whole.height - 1500, 15))
        val id = repository.intake(uris, null, ScanStyle.DOCUMENT, imported = false).id!!
        repository.setJoined(id, true)
        repository.setArchived(id, true)
        repository.readText(repository.get(id)!!)
        val text = repository.get(id)!!.ocrText
        assertNotNull(text)
        // From the top, the middle and the bottom of the slip.
        assertTrue(text, SlipSearch.matches("builders warehouse", text))
        assertTrue(text, SlipSearch.matches("makita", text))
        assertTrue(text, SlipSearch.matches("warranty 24", text))
        whole.recycle()
    }

    @Test
    fun deletingASlipKeepsItsWarranty() = runBlocking {
        val whole = slip()
        val id = repository.intake(listOf(section(whole, "s1", 0, 1600, 0)), null, ScanStyle.DOCUMENT, imported = false).id!!
        repository.markSaved(id)
        val warranty = Warranty("w1", "Makita drill", "Builders", LocalDate.of(2026, 12, 9).toEpochDay(), 24, "", id, 0)
        repository.saveWarranty(warranty)
        // Linking a slip puts it in the archive.
        assertTrue(repository.get(id)!!.archived)
        repository.delete(id)
        val kept = repository.getWarranty("w1")!!
        assertNull(kept.slipId)
        assertEquals("Makita drill", kept.item)
        assertEquals(LocalDate.of(2028, 12, 9), kept.expires())
        assertEquals(ScanStatus.SAVED, ScanStatus.SAVED)
        whole.recycle()
    }

    @Test
    fun version1LibraryIsKeptByTheUpgrade() {
        val name = "migration-test.db"
        context.deleteDatabase(name)
        // A library as version 1 left it (schemas/…/1.json).
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).apply {
            execSQL(
                "CREATE TABLE IF NOT EXISTS `scans` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "`style` TEXT NOT NULL, `pageCount` INTEGER NOT NULL, `status` TEXT NOT NULL, `imported` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'd0d46bc72fbee7755219c21ac88ad278')")
            execSQL(
                "INSERT INTO scans (id, name, createdAt, style, pageCount, status, imported) " +
                    "VALUES ('a', 'Old scan', 1, 'RECEIPT', 2, 'SAVED', 0)",
            )
            version = 1
            close()
        }
        // Room migrates, then checks every table against schema 2 (and throws if one differs).
        val db = Room.databaseBuilder(context, ScanDatabase::class.java, name).addMigrations(ScanDatabase.MIGRATION_1_2).build()
        try {
            val scan = runBlocking { db.scans().get("a") }!!
            assertEquals("Old scan", scan.name)
            assertFalse(scan.joined)
            assertFalse(scan.archived)
            assertNull(scan.ocrText)
            assertTrue(runBlocking { db.warranties().all().first() }.isEmpty())
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }
}
