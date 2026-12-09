package za.co.hbit.scandeck.library

import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ScanRulesTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val time = LocalDateTime.of(2026, 3, 7, 5, 9)

    @Test
    fun defaultNamesAreBuiltFromNumbers() {
        assertEquals("2026-03-07_0509_Scan", ScanNames.default(time, ScanStyle.DOCUMENT))
        assertEquals("2026-03-07_0509_Receipt", ScanNames.default(time, ScanStyle.RECEIPT))
        assertEquals("2026-12-31_2359_Scan", ScanNames.default(LocalDateTime.of(2026, 12, 31, 23, 59), ScanStyle.DOCUMENT))
    }

    @Test
    fun onlySafeCharactersSurvive() {
        assertEquals("abc DEF-12_ê", ScanNames.clean("a/b\\c: D.E*F-1?2_ê\"<>|\n"))
        assertEquals("", ScanNames.clean("../.."))
        assertEquals(ScanNames.MAX_LENGTH, ScanNames.clean("x".repeat(500)).length)
    }

    @Test
    fun anEmptyNameFallsBack() {
        assertEquals("fallback", ScanNames.final("   ", "fallback"))
        assertEquals("fallback", ScanNames.final("///", "fallback"))
        assertEquals("Fuel slip", ScanNames.final("  Fuel slip ", "fallback"))
    }

    @Test
    fun theNameFollowsTheStyleUntilEdited() {
        val automatic = ScanNames.default(time, ScanStyle.DOCUMENT)
        assertEquals(
            "2026-03-07_0509_Receipt",
            ScanNames.afterStyleChange(automatic, time, ScanStyle.DOCUMENT, ScanStyle.RECEIPT),
        )
        assertEquals("Fuel slip", ScanNames.afterStyleChange("Fuel slip", time, ScanStyle.DOCUMENT, ScanStyle.RECEIPT))
    }

    @Test
    fun pagesGetSuffixesOnlyWhenThereAreSeveral() {
        assertEquals("a.pdf", ScanNames.pdf("a"))
        assertEquals("a.jpg", ScanNames.jpeg("a", 0, 1))
        assertEquals("a_p01.jpg", ScanNames.jpeg("a", 0, 3))
        assertEquals("a_p12.jpg", ScanNames.jpeg("a", 11, 20))
    }

    @Test
    fun draftBecomesSavedBecomesDeleted() {
        assertTrue(ScanStatus.DRAFT.canBecome(ScanStatus.SAVED))
        assertTrue(ScanStatus.DRAFT.canBecome(ScanStatus.DELETED))
        assertTrue(ScanStatus.SAVED.canBecome(ScanStatus.SAVED))
        assertTrue(ScanStatus.SAVED.canBecome(ScanStatus.DELETED))
        assertFalse(ScanStatus.SAVED.canBecome(ScanStatus.DRAFT))
        assertFalse(ScanStatus.DRAFT.canBecome(ScanStatus.DRAFT))
        ScanStatus.entries.forEach { assertFalse(ScanStatus.DELETED.canBecome(it)) }
    }

    @Test
    fun orphanFoldersWithPagesComeBackAndDeletedOnesDoNot() {
        val files = ScanFiles(temp.root)
        fun scan(id: String, pages: Int) {
            files.dir(id).mkdirs()
            repeat(pages) { files.original(id, it).writeText("x") }
        }
        scan("known", 1)
        scan("orphan", 2)
        scan("empty", 0)
        scan("gone", 1)
        files.markDeleted("gone")

        assertEquals(listOf("orphan"), files.orphans(setOf("known")))
        assertEquals(2, files.pageCount("orphan"))
        assertTrue(File(temp.root, "gone.del").exists())
        files.purgeDeleted()
        assertFalse(File(temp.root, "gone.del").exists())
        assertTrue(files.original("known", 0).exists())
    }

    @Test
    fun aFailedWriteLeavesNothingBehind() {
        val target = File(temp.root, "page.jpg")
        runCatching {
            writeAtomically(target) {
                it.write(1)
                throw IOException("disk full")
            }
        }
        assertFalse(target.exists())
        assertEquals(0, temp.root.listFiles()!!.size)
    }
}
