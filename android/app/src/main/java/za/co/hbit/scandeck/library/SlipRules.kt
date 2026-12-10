package za.co.hbit.scandeck.library

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

// Rules for the slips archive and warranties, free of Android imports so they are unit-tested on the JVM.

object SlipSearch {
    /** Lower case, one space between words, and 12,50 written as 12.50 (tills print both). */
    fun normalize(text: String): String = text.lowercase(Locale.ROOT)
        .replace(Regex("(?<=\\d),(?=\\d)"), ".")
        .replace(Regex("\\s+"), " ")
        .trim()

    /** True when every word of [query] is in one of [fields]. An empty query matches everything. */
    fun matches(query: String, vararg fields: String?): Boolean {
        val terms = normalize(query).split(' ').filter { it.isNotEmpty() }
        if (terms.isEmpty()) return true
        val haystack = fields.filterNotNull().joinToString("\n") { normalize(it) }
        return terms.all { haystack.contains(it) }
    }

    /** The first line of [text] holding a word of [query], to show why a slip matched. */
    fun matchingLine(query: String, text: String?): String? {
        if (text.isNullOrBlank()) return null
        val terms = normalize(query).split(' ').filter { it.isNotEmpty() }
        if (terms.isEmpty()) return null
        return text.lineSequence().map { it.trim() }.firstOrNull { line ->
            val n = normalize(line)
            terms.any { n.contains(it) }
        }
    }
}

/** Guesses from a slip's text, offered as starting values that the user can change. */
object SlipGuess {
    private val months = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "mrt" to 3, "apr" to 4, "may" to 5, "mei" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "okt" to 10, "nov" to 11, "dec" to 12, "des" to 12,
    )
    private val isoDate = Regex("\\b(20\\d{2})[-/.](\\d{1,2})[-/.](\\d{1,2})\\b")
    /** Day first, as printed in South Africa. */
    private val dayFirst = Regex("\\b(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{4}|\\d{2})\\b")
    private val named = Regex("\\b(\\d{1,2})[ -]?([A-Za-z]{3})[A-Za-z]*[ ,\\-]*(\\d{4}|\\d{2})\\b")

    /**
     * The purchase date printed on the slip: the first date that is real, not after [today]
     * and not before 2000. Null when there is none.
     */
    fun date(text: String, today: LocalDate): LocalDate? {
        data class Found(val at: Int, val date: LocalDate)
        val found = mutableListOf<Found>()
        fun add(at: Int, y: Int, m: Int, d: Int) {
            val year = if (y < 100) 2000 + y else y
            val date = runCatching { LocalDate.of(year, m, d) }.getOrNull() ?: return
            if (date.year >= 2000 && !date.isAfter(today)) found += Found(at, date)
        }
        isoDate.findAll(text).forEach { add(it.range.first, it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3].toInt()) }
        dayFirst.findAll(text).forEach { add(it.range.first, it.groupValues[3].toInt(), it.groupValues[2].toInt(), it.groupValues[1].toInt()) }
        named.findAll(text).forEach { m ->
            val month = months[m.groupValues[2].lowercase(Locale.ROOT)] ?: return@forEach
            add(m.range.first, m.groupValues[3].toInt(), month, m.groupValues[1].toInt())
        }
        return found.minByOrNull { it.at }?.date
    }

    /** The shop's name: the first line near the top with a real word in it. */
    fun store(text: String): String? = text.lineSequence()
        .take(6)
        .map { it.trim() }
        .firstOrNull { line -> line.count { it.isLetter() } >= 3 && !line.any { it.isDigit() && line.count(Char::isDigit) > line.length / 2 } }
        ?.take(WarrantyRules.MAX_TEXT)
}

enum class WarrantyState { ACTIVE, ENDING_SOON, EXPIRED }

object WarrantyRules {
    const val MAX_TEXT = 60
    const val MAX_NOTES = 500
    const val MAX_MONTHS = 600
    /** A warranty ending within this many days is shown as ending soon. */
    const val SOON_DAYS = 30L
    val COMMON_MONTHS = listOf(6, 12, 24, 36, 60)

    fun expires(purchased: LocalDate, months: Int): LocalDate = purchased.plusMonths(months.toLong())

    /** Days left until (and including) the last day; negative once it has passed. */
    fun daysLeft(expires: LocalDate, today: LocalDate): Long = ChronoUnit.DAYS.between(today, expires)

    fun state(expires: LocalDate, today: LocalDate): WarrantyState {
        val left = daysLeft(expires, today)
        return when {
            left < 0 -> WarrantyState.EXPIRED
            left <= SOON_DAYS -> WarrantyState.ENDING_SOON
            else -> WarrantyState.ACTIVE
        }
    }

    /** Months typed by hand: digits only, 1 to [MAX_MONTHS], or null. */
    fun months(input: String): Int? = input.trim().toIntOrNull()?.takeIf { it in 1..MAX_MONTHS }
}

/** Where to cut a tall picture into pieces the text reader can handle. */
object TextTiles {
    /**
     * Rows to cut at, so no piece is taller than [tile] rows. Each cut is put on the lightest
     * row (fewest dark pixels in [rowInk]) in the lower part of its piece, so it falls between
     * lines of print rather than through one. Returns the start rows of the pieces, from 0.
     */
    fun starts(rowInk: IntArray, tile: Int): List<Int> {
        require(tile > 1)
        val starts = mutableListOf(0)
        var start = 0
        while (rowInk.size - start > tile) {
            val from = start + tile * 3 / 4
            val to = start + tile - 1
            var best = to
            for (r in from..to) if (rowInk[r] < rowInk[best]) best = r
            start = best
            starts += start
        }
        return starts
    }
}
