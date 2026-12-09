package za.co.hbit.scandeck.library

import java.time.LocalDateTime
import java.util.Locale

// The rules of the library, free of Android imports so they are unit-tested on the JVM.

enum class ScanStyle(val nameSuffix: String) {
    DOCUMENT("Scan"),
    RECEIPT("Receipt"),
}

/** DELETED is never stored: deleting removes the row. */
enum class ScanStatus {
    DRAFT,
    SAVED,
    DELETED;

    /** draft -> saved -> deleted; a draft may be discarded; a saved scan may be saved again. */
    fun canBecome(next: ScanStatus): Boolean = when (this) {
        DRAFT -> next == SAVED || next == DELETED
        SAVED -> next == SAVED || next == DELETED
        DELETED -> false
    }
}

object ScanNames {
    const val MAX_LENGTH = 80

    /** `YYYY-MM-DD_HHmm_Scan`, built from numbers so it is the same in every language. */
    fun default(time: LocalDateTime, style: ScanStyle): String = String.format(
        Locale.ROOT, "%04d-%02d-%02d_%02d%02d_%s",
        time.year, time.monthValue, time.dayOfMonth, time.hour, time.minute, style.nameSuffix,
    )

    /** Keeps letters, digits, space, - and _. Used while typing. */
    fun clean(input: String): String =
        input.filter { it.isLetterOrDigit() || it == ' ' || it == '-' || it == '_' }.take(MAX_LENGTH)

    /** The name actually stored: never empty, never only spaces. */
    fun final(input: String, fallback: String): String = clean(input).trim().ifEmpty { fallback }

    /** The pre-filled name follows the style until the user changes it. */
    fun afterStyleChange(name: String, time: LocalDateTime, from: ScanStyle, to: ScanStyle): String =
        if (name == default(time, from)) default(time, to) else name

    fun pdf(name: String): String = "$name.pdf"

    /** `name.jpg` for one page, else `name_p01.jpg`, `name_p02.jpg`, … */
    fun jpeg(name: String, index: Int, pageCount: Int): String =
        if (pageCount == 1) "$name.jpg" else String.format(Locale.ROOT, "%s_p%02d.jpg", name, index + 1)
}
