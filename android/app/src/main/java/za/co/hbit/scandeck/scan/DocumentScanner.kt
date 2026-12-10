package za.co.hbit.scandeck.scan

import android.app.Activity
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.util.Log
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate.InstallState
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult

/** What happens while the scanner is being opened. */
sealed interface ScannerEvent {
    /** Launch this; the scanner is Play services' own screen, so no camera permission is needed. */
    data class Ready(val intent: IntentSender) : ScannerEvent
    /** The scanner is still downloading. [percent] is null until it is known. */
    data class Installing(val percent: Int?) : ScannerEvent
    data object Installed : ScannerEvent
    /** [stillInstalling] when the failure only means "not here yet". */
    data class Failed(val stillInstalling: Boolean, val code: Int?) : ScannerEvent
    /** Play services could not download the scanner; tapping Scan again retries. */
    data class InstallFailed(val code: Int?) : ScannerEvent
}

data class ScannedPages(val pages: List<Uri>, val pdf: Uri?)

object DocumentScanner {
    private const val TAG = "ScanDeck"
    const val PAGE_LIMIT = 20

    private val options = GmsDocumentScannerOptions.Builder()
        .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
        .setGalleryImportAllowed(true)
        .setPageLimit(PAGE_LIMIT)
        .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG, GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
        .build()

    /** Asks Play services for the scanner module first if the phone doesn't have it yet. */
    fun open(activity: Activity, onEvent: (ScannerEvent) -> Unit) {
        val scanner = GmsDocumentScanning.getClient(options)
        // The application context: the install can outlive this activity (rotation).
        val modules = ModuleInstall.getClient(activity.applicationContext)
        fun start() {
            scanner.getStartScanIntent(activity)
                .addOnSuccessListener { onEvent(ScannerEvent.Ready(it)) }
                .addOnFailureListener {
                    Log.e(TAG, "Scanner did not start", it)
                    val code = (it as? MlKitException)?.errorCode
                    onEvent(ScannerEvent.Failed(stillInstalling = code == MlKitException.UNAVAILABLE, code = code))
                }
        }
        modules.areModulesAvailable(scanner)
            .addOnSuccessListener { response ->
                if (response.areModulesAvailable()) {
                    start()
                    return@addOnSuccessListener
                }
                onEvent(ScannerEvent.Installing(null))
                val listener = object : InstallStatusListener {
                    override fun onInstallStatusUpdated(update: com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate) {
                        when (update.installState) {
                            InstallState.STATE_COMPLETED -> {
                                modules.unregisterListener(this)
                                onEvent(ScannerEvent.Installed)
                            }
                            InstallState.STATE_FAILED, InstallState.STATE_CANCELED -> {
                                modules.unregisterListener(this)
                                Log.w(TAG, "Scanner module install ended: state ${update.installState}, error ${update.errorCode}")
                                onEvent(ScannerEvent.InstallFailed(update.errorCode))
                            }
                            else -> {
                                val progress = update.progressInfo
                                val total = progress?.totalBytesToDownload ?: 0L
                                val percent = if (total > 0) (progress!!.bytesDownloaded * 100 / total).toInt() else null
                                onEvent(ScannerEvent.Installing(percent))
                            }
                        }
                    }
                }
                val request = ModuleInstallRequest.newBuilder().addApi(scanner).setListener(listener).build()
                modules.installModules(request)
                    .addOnSuccessListener { if (it.areModulesAlreadyInstalled()) onEvent(ScannerEvent.Installed) }
                    .addOnFailureListener {
                        Log.e(TAG, "Scanner module install failed", it)
                        modules.unregisterListener(listener)
                        onEvent(ScannerEvent.InstallFailed(null))
                    }
            }
            // Can't tell: let the scanner itself say what is wrong.
            .addOnFailureListener { start() }
    }

    /** The pages and PDF as Play services' temporary files, or null if there are none. */
    fun result(data: Intent?): ScannedPages? {
        val result = GmsDocumentScanningResult.fromActivityResultIntent(data) ?: return null
        val pages = result.pages?.map { it.imageUri }.orEmpty()
        return if (pages.isEmpty()) null else ScannedPages(pages, result.pdf?.uri)
    }
}
