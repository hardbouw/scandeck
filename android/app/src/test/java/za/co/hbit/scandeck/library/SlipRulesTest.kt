package za.co.hbit.scandeck.library

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SlipRulesTest {
    private val today = LocalDate.of(2026, 12, 10)

    private val slip = """
        BUILDERS WAREHOUSE
        Menlyn Maine, Pretoria
        Tax Invoice 0044171
        09/12/2026 14:07
        MAKITA DRILL HP1631K   1 299,00
        TOTAL                  1 299,00
    """.trimIndent()

    @Test
    fun searchNeedsEveryWordSomewhere() {
        assertTrue(SlipSearch.matches("makita builders", "2026-12-09_1407_Receipt", slip))
        assertTrue(SlipSearch.matches("  MAKITA   ", null, slip))
        assertFalse(SlipSearch.matches("makita bosch", "x", slip))
        assertTrue(SlipSearch.matches("", "anything"))
    }

    @Test
    fun aCommaAmountIsFoundWithAPoint() {
        assertTrue(SlipSearch.matches("299.00", slip))
        assertTrue(SlipSearch.matches("299,00", slip))
    }

    @Test
    fun theMatchingLineIsShown() {
        assertEquals("MAKITA DRILL HP1631K   1 299,00", SlipSearch.matchingLine("drill", slip))
        assertNull(SlipSearch.matchingLine("drill", null))
        assertNull(SlipSearch.matchingLine("", slip))
    }

    @Test
    fun findsTheDateInEachCommonForm() {
        assertEquals(LocalDate.of(2026, 12, 9), SlipGuess.date(slip, today))
        assertEquals(LocalDate.of(2026, 3, 4), SlipGuess.date("Date: 2026-03-04", today))
        assertEquals(LocalDate.of(2026, 11, 5), SlipGuess.date("05.11.26 10:22", today))
        assertEquals(LocalDate.of(2025, 10, 7), SlipGuess.date("7 Okt 2025", today))
        assertEquals(LocalDate.of(2026, 1, 21), SlipGuess.date("21-January-2026", today))
    }

    @Test
    fun ignoresDatesThatCannotBeThePurchase() {
        // In the future, not a real day, or a phone number.
        assertNull(SlipGuess.date("Valid until 31/12/2027", today))
        assertNull(SlipGuess.date("31/02/2026", today))
        assertNull(SlipGuess.date("Tel 012 345 6789", today))
        // The first real one wins over a later (return-by) date.
        assertEquals(LocalDate.of(2026, 12, 1), SlipGuess.date("01/12/2026\nReturn by 08/12/2026", today))
    }

    @Test
    fun theStoreIsTheFirstLineWithWords() {
        assertEquals("BUILDERS WAREHOUSE", SlipGuess.store(slip))
        assertEquals("Game Menlyn", SlipGuess.store("  \n0123456789\nGame Menlyn\n"))
        assertNull(SlipGuess.store("12\n34"))
    }

    @Test
    fun warrantyEndsMonthsAfterThePurchase() {
        val bought = LocalDate.of(2025, 1, 31)
        assertEquals(LocalDate.of(2026, 1, 31), WarrantyRules.expires(bought, 12))
        // A shorter month keeps the last day.
        assertEquals(LocalDate.of(2025, 2, 28), WarrantyRules.expires(bought, 1))
    }

    @Test
    fun warrantyState() {
        assertEquals(WarrantyState.ACTIVE, WarrantyRules.state(today.plusDays(31), today))
        assertEquals(WarrantyState.ENDING_SOON, WarrantyRules.state(today.plusDays(30), today))
        assertEquals(WarrantyState.ENDING_SOON, WarrantyRules.state(today, today))
        assertEquals(WarrantyState.EXPIRED, WarrantyRules.state(today.minusDays(1), today))
        assertEquals(-1L, WarrantyRules.daysLeft(today.minusDays(1), today))
    }

    @Test
    fun monthsTyped() {
        assertEquals(24, WarrantyRules.months(" 24 "))
        assertNull(WarrantyRules.months("0"))
        assertNull(WarrantyRules.months("abc"))
        assertNull(WarrantyRules.months("601"))
    }

    @Test
    fun tallPicturesAreCutBetweenLines() {
        // Print on every row except a gap every 50 rows.
        val ink = IntArray(1000) { if (it % 50 in 45..49) 0 else 40 }
        val starts = TextTiles.starts(ink, 300)
        assertEquals(0, starts.first())
        for (i in 1 until starts.size) {
            assertTrue("cut at a gap", starts[i] % 50 in 45..49)
            assertTrue("piece not too tall", starts[i] - starts[i - 1] <= 300)
        }
        assertTrue(1000 - starts.last() <= 300)
        assertEquals(listOf(0), TextTiles.starts(IntArray(200), 300))
    }
}
