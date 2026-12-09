package za.co.hbit.scandeck.library

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale

/**
 * Where a scan's files live: `<root>/<id>/orig-01.jpg …, orig.pdf, thumb.jpg` and, for the
 * receipt style, `out-01.jpg …, out.pdf` beside them. Originals are written once and never
 * changed. Page indexes here are 0-based; file names count from 1.
 */
class ScanFiles(private val root: File) {
    fun dir(id: String) = File(root, id)
    fun original(id: String, index: Int) = File(dir(id), pageName("orig", index))
    fun originalPdf(id: String) = File(dir(id), "orig.pdf")
    fun cleaned(id: String, index: Int) = File(dir(id), pageName("out", index))
    fun cleanedPdf(id: String) = File(dir(id), "out.pdf")
    fun thumbnail(id: String) = File(dir(id), "thumb.jpg")

    private fun pageName(prefix: String, index: Int) = String.format(Locale.ROOT, "%s-%02d.jpg", prefix, index + 1)

    /** How many complete original pages a folder holds. */
    fun pageCount(id: String): Int {
        var n = 0
        while (original(id, n).isFile) n++
        return n
    }

    /**
     * Moves a scan's folder out of the way before its row is removed, so that a kill in
     * between can't bring a deleted scan back as a draft.
     */
    fun markDeleted(id: String): File? {
        val dir = dir(id)
        if (!dir.exists()) return null
        val gone = File(root, id + DELETED_SUFFIX)
        if (!dir.renameTo(gone)) throw IOException("Could not remove the scan's files")
        return gone
    }

    /** Finishes deletions that were interrupted. */
    fun purgeDeleted() {
        root.listFiles()?.filter { it.name.endsWith(DELETED_SUFFIX) }?.forEach { it.deleteRecursively() }
    }

    /**
     * Folders with pages but no library row: the app was killed between copying a scan and
     * recording it. Nothing is silently discarded, so these come back as drafts.
     */
    fun orphans(knownIds: Set<String>): List<String> = root.listFiles()
        ?.filter { it.isDirectory && !it.name.endsWith(DELETED_SUFFIX) && it.name !in knownIds }
        ?.map { it.name }
        ?.filter { pageCount(it) > 0 }
        .orEmpty()

    private companion object {
        const val DELETED_SUFFIX = ".del"
    }
}

/**
 * Writes a file so that it is either complete or absent: into `<name>.part` first, then
 * renamed. Removes only the part file if anything goes wrong.
 */
fun writeAtomically(target: File, write: (OutputStream) -> Unit) {
    val part = File(target.parentFile, target.name + ".part")
    try {
        FileOutputStream(part).use { stream ->
            write(stream)
            stream.flush()
            stream.fd.sync()
        }
        if (!part.renameTo(target)) throw IOException("Could not finish ${target.name}")
    } finally {
        part.delete()
    }
}

fun InputStream.copyAtomicallyTo(target: File) = writeAtomically(target) { out -> use { it.copyTo(out) } }
