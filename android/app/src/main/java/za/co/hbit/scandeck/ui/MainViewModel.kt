package za.co.hbit.scandeck.ui

import android.app.Application
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.util.Log
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import za.co.hbit.scandeck.R
import za.co.hbit.scandeck.ScanDeckApp
import za.co.hbit.scandeck.export.ExportResult
import za.co.hbit.scandeck.export.Sharer
import za.co.hbit.scandeck.library.Scan
import za.co.hbit.scandeck.library.ScanStatus
import za.co.hbit.scandeck.library.ScanStyle
import za.co.hbit.scandeck.library.Warranty
import za.co.hbit.scandeck.scan.ScannerEvent
import za.co.hbit.scandeck.settings.SaveWhat
import za.co.hbit.scandeck.settings.Settings

/**
 * A message as resource ids, turned into words by the screen so it is in the chosen language.
 * With [quantity] the id is a plural.
 */
data class Part(val res: Int, val quantity: Int?, val args: List<Any>)

data class UiMessage(val parts: List<Part>) {
    fun text(context: Context): String = parts.joinToString(" ") { part ->
        val args = part.args.toTypedArray()
        if (part.quantity == null) context.getString(part.res, *args)
        else context.resources.getQuantityString(part.res, part.quantity, *args)
    }
}

private fun line(@StringRes res: Int, vararg args: Any) = Part(res, null, args.toList())
private fun plural(@PluralsRes res: Int, count: Int) = Part(res, count, listOf(count))

/** Work on a scan's pages: joining its sections ([joining]), or cleaning page [page] of [total]. */
data class Cleaning(val id: String, val page: Int, val total: Int, val joining: Boolean = false)

/** Shown above the Scan button while the scanner module downloads. */
data class Installing(val percent: Int?)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ScanDeckApp
    val repository = app.repository

    /** Null until the database has answered. */
    val scans: StateFlow<List<Scan>?> = repository.scans.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val settings: StateFlow<Settings> = app.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    val messages = Channel<UiMessage>(Channel.BUFFERED)
    val scannerIntents = Channel<IntentSender>(Channel.BUFFERED)

    var openingScanner by mutableStateOf(false)
    var installing by mutableStateOf<Installing?>(null)
        private set
    var importing by mutableStateOf(false)
        private set
    var savingId by mutableStateOf<String?>(null)
        private set
    var cleaning by mutableStateOf<Cleaning?>(null)
        private set
    private var cleaningJob: Job? = null

    val warranties: StateFlow<List<Warranty>?> = repository.warranties.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    /** The scan whose text is being read, if any. */
    var readingText by mutableStateOf<String?>(null)
        private set
    private var readJob: Job? = null
    /** Scan, joining and style already tried this session: a failure is not retried in a loop. */
    private val textTried = mutableSetOf<String>()

    init {
        viewModelScope.launch { scans.collect { startReadingText(it.orEmpty()) } }
    }

    fun message(@StringRes res: Int, vararg args: Any) {
        messages.trySend(UiMessage(listOf(line(res, *args))))
    }

    // ── Scanning ────────────────────────────────────────────────────────────────

    fun onScannerEvent(event: ScannerEvent) {
        when (event) {
            is ScannerEvent.Ready -> {
                installing = null
                scannerIntents.trySend(event.intent)
            }
            // The banner above the Scan button says it is installing.
            is ScannerEvent.Installing -> {
                installing = Installing(event.percent)
                openingScanner = false
            }
            ScannerEvent.Installed -> {
                installing = null
                openingScanner = false
                message(R.string.scanner_ready)
            }
            is ScannerEvent.InstallFailed -> {
                installing = null
                openingScanner = false
                if (event.code != null && event.code != 0) message(R.string.scanner_install_failed_code, event.code)
                else message(R.string.scanner_install_failed)
            }
            is ScannerEvent.Failed -> {
                installing = null
                openingScanner = false
                when {
                    event.stillInstalling -> message(R.string.scanner_installing)
                    event.code != null -> message(R.string.scanner_failed_code, event.code)
                    else -> message(R.string.scanner_failed)
                }
            }
        }
    }

    /** Copies what the scanner (or another app) handed over into a draft. */
    fun intake(pages: List<Uri>, pdf: Uri?, imported: Boolean = false) {
        importing = true
        app.scope.launch {
            try {
                val style = app.settings.settings.first().defaultStyle
                val result = repository.intake(pages, pdf, style, imported)
                when {
                    result.id == null -> message(R.string.copy_failed)
                    result.copied < result.expected -> message(R.string.copy_partial, result.copied, result.expected)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Could not keep the scan", e)
                message(R.string.copy_failed)
            } finally {
                importing = false
            }
        }
    }

    // ── Cleaning ────────────────────────────────────────────────────────────────

    /** Starts the receipt filter if the scan still needs it. */
    fun ensureReady(scan: Scan) {
        if (repository.isReady(scan)) return
        if (cleaningJob?.isActive == true && cleaning?.id == scan.id) return
        cleaningJob?.cancel()
        val total = scan.shownPageCount()
        cleaning = Cleaning(scan.id, 1, total, joining = scan.joined)
        cleaningJob = viewModelScope.launch {
            var joining = false
            try {
                repository.prepare(
                    scan,
                    onJoining = { joining = true; cleaning = Cleaning(scan.id, 1, total, joining = true) },
                    onJoined = { plan ->
                        joining = false
                        val missed = plan.seams.count { !it }
                        if (missed > 0) message(R.string.join_seams_missed, missed, plan.seams.size)
                    },
                    onPage = { page -> cleaning = Cleaning(scan.id, page, total) },
                )
                cleaning = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Includes running out of memory: the originals are untouched.
                Log.e(TAG, if (joining) "Joining failed" else "Cleaning failed", e)
                cleaning = null
                if (joining) {
                    repository.setJoined(scan.id, false)
                    message(R.string.join_failed)
                } else {
                    repository.setStyle(scan.id, ScanStyle.DOCUMENT)
                    message(R.string.clean_failed)
                }
            }
        }
    }

    /** Cancelling a join shows the sections apart again; cancelling cleaning goes back to Document. */
    fun cancelPreparing(scan: Scan) {
        if (cleaning?.id == scan.id && cleaning?.joining == true) setJoined(scan, false) else cancelCleaning(scan)
    }

    fun setJoined(scan: Scan, joined: Boolean) {
        stopCleaning(scan.id)
        viewModelScope.launch { repository.setJoined(scan.id, joined) }
    }

    private fun stopCleaning(id: String) {
        if (cleaning?.id != id) return
        cleaningJob?.cancel()
        cleaning = null
    }

    fun setStyle(scan: Scan, style: ScanStyle) {
        if (style == ScanStyle.DOCUMENT) stopCleaning(scan.id)
        viewModelScope.launch { repository.setStyle(scan.id, style) }
    }

    /** Cancelling goes back to the Document style, which needs no work. */
    fun cancelCleaning(scan: Scan) = setStyle(scan, ScanStyle.DOCUMENT)

    // ── The slips archive ───────────────────────────────────────────────────────

    fun setArchived(scan: Scan, archived: Boolean) {
        viewModelScope.launch { repository.setArchived(scan.id, archived) }
    }

    /** Reads the text of archived, saved scans, one at a time, in the background. */
    private fun startReadingText(scans: List<Scan>) {
        if (readJob?.isActive == true) return
        val next = scans.firstOrNull {
            it.archived && it.ocrText == null && it.status == ScanStatus.SAVED && key(it) !in textTried
        } ?: return
        textTried += key(next)
        readingText = next.id
        readJob = viewModelScope.launch {
            try {
                repository.readText(next)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.e(TAG, "Could not read the text", e)
                message(R.string.read_text_failed)
            } finally {
                readingText = null
            }
            // This job is done: let the next one start.
            readJob = null
            startReadingText(this@MainViewModel.scans.value.orEmpty())
        }
    }

    private fun key(scan: Scan) = "${scan.id}/${scan.joined}/${scan.style}"

    /** Tries again to read a scan whose text could not be read. */
    fun readTextAgain(scan: Scan) {
        textTried -= key(scan)
        startReadingText(scans.value.orEmpty())
    }

    // ── Warranties ──────────────────────────────────────────────────────────────

    fun saveWarranty(warranty: Warranty) {
        app.scope.launch {
            try {
                repository.saveWarranty(warranty)
            } catch (e: Exception) {
                Log.e(TAG, "Could not save the warranty", e)
                message(R.string.warranty_save_failed)
            }
        }
    }

    fun deleteWarranty(id: String) {
        app.scope.launch {
            try {
                repository.deleteWarranty(id)
            } catch (e: Exception) {
                Log.e(TAG, "Could not delete the warranty", e)
                message(R.string.delete_failed)
            }
        }
    }

    // ── The library ─────────────────────────────────────────────────────────────

    fun rename(id: String, name: String) {
        viewModelScope.launch { repository.rename(id, name) }
    }

    /** Marks the scan saved and puts copies on the phone. */
    fun save(id: String) {
        if (savingId != null) return
        savingId = id
        app.scope.launch {
            try {
                val scan = repository.get(id) ?: return@launch
                val what = app.settings.settings.first().saveWhat
                repository.prepare(scan)
                val result = app.exporter.save(scan.fileName(), what, { repository.pdf(scan) }, repository.pages(scan))
                repository.markSaved(id)
                messages.trySend(describe(result, what))
            } catch (e: Throwable) {
                Log.e(TAG, "Save failed", e)
                message(R.string.save_failed)
            } finally {
                savingId = null
            }
        }
    }

    private fun describe(result: ExportResult, what: SaveWhat): UiMessage {
        val parts = mutableListOf<Part>()
        val pdf = result.pdfSaved == true
        val pages = result.pagesSaved
        when {
            pages > 0 && pdf -> parts += plural(R.plurals.saved_pages_and_pdf, pages)
            pages > 0 -> parts += plural(R.plurals.saved_pages, pages)
            pdf -> parts += line(R.string.saved_pdf)
        }
        if (what != SaveWhat.PDF && result.pagesFailed > 0) parts += plural(R.plurals.pages_failed, result.pagesFailed)
        if (result.pdfSaved == false) parts += line(R.string.pdf_failed)
        if (pages == 0 && !pdf) parts += line(R.string.still_in_library)
        return UiMessage(parts)
    }

    fun delete(id: String) {
        stopCleaning(id)
        app.scope.launch {
            try {
                repository.delete(id)
            } catch (e: Exception) {
                Log.e(TAG, "Delete failed", e)
                message(R.string.delete_failed)
            }
        }
    }

    /** [context] must be the activity: the share sheet opens over it. */
    fun share(context: Context, scan: Scan, asImages: Boolean) {
        viewModelScope.launch {
            try {
                if (asImages) {
                    repository.prepare(scan)
                    Sharer.images(context, scan.fileName(), repository.pages(scan))
                } else {
                    Sharer.pdf(context, scan.fileName(), repository.pdf(scan))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.e(TAG, "Share failed", e)
                message(R.string.share_failed)
            }
        }
    }

    private companion object {
        const val TAG = "ScanDeck"
    }
}
