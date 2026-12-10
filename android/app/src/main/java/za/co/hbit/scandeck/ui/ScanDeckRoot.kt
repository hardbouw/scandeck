package za.co.hbit.scandeck.ui

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import za.co.hbit.scandeck.R
import za.co.hbit.scandeck.about.AboutModal
import za.co.hbit.scandeck.library.ScanStatus
import za.co.hbit.scandeck.scan.DocumentScanner
import za.co.hbit.scandeck.settings.SettingsModal

/** The library with its modals on top. There is no navigation: only what is open. */
@Composable
fun ScanDeckRoot(viewModel: MainViewModel) {
    val scans by viewModel.scans.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    val snackbar = remember { SnackbarHostState() }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    val warranties by viewModel.warranties.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(LibraryTab.SCANS) }
    /** The warranty being edited: its id, or NEW_WARRANTY plus the slip it starts from. */
    var warrantyEdit by rememberSaveable { mutableStateOf<String?>(null) }

    // Registered whatever is on screen, so a result still arrives after the app was killed.
    val scanner = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        viewModel.openingScanner = false
        // Cancelled in the scanner: back to the library, nothing saved, nothing said.
        if (result.resultCode == Activity.RESULT_OK) {
            val scanned = DocumentScanner.result(result.data)
            if (scanned == null) viewModel.message(R.string.copy_failed) else viewModel.intake(scanned.pages, scanned.pdf)
        }
    }
    LaunchedEffect(Unit) {
        for (intent in viewModel.scannerIntents) {
            scanner.launch(IntentSenderRequest.Builder(intent).build())
        }
    }
    LaunchedEffect(context) {
        for (message in viewModel.messages) {
            snackbar.currentSnackbarData?.dismiss()
            launch { snackbar.showSnackbar(message.text(context), withDismissAction = true, duration = SnackbarDuration.Long) }
        }
    }

    CompositionLocalProvider(LocalSnackbar provides snackbar) {
        LibraryScreen(
            scans = scans,
            warranties = warranties,
            tab = tab,
            onTab = { tab = it },
            files = viewModel.repository.files,
            installing = viewModel.installing,
            scanEnabled = !viewModel.openingScanner && !viewModel.importing,
            onScan = {
                // One download at a time: a second tap only says it is still coming.
                if (viewModel.installing != null) {
                    viewModel.message(R.string.scanner_installing)
                } else if (activity != null) {
                    viewModel.openingScanner = true
                    DocumentScanner.open(activity, viewModel::onScannerEvent)
                }
            },
            onOpen = { viewing = it.id },
            onOpenWarranty = { warrantyEdit = it.id },
            onAddWarranty = { warrantyEdit = NEW_WARRANTY },
            onSettings = { showSettings = true },
        )

        // A draft comes first: it stays on screen until it is saved or discarded.
        val draft = scans?.firstOrNull { it.status == ScanStatus.DRAFT }
        if (draft != null) {
            key(draft.id) { ReviewModal(draft, viewModel) }
        } else {
            // Whichever of these two opened last is on top.
            warrantyEdit?.let { edit ->
                val existing = warranties?.firstOrNull { it.id == edit }
                val fromSlip = edit.removePrefix(NEW_WARRANTY).takeIf { edit.startsWith(NEW_WARRANTY) && it.isNotEmpty() }
                    ?.let { id -> scans?.firstOrNull { it.id == id } }
                if (existing != null || edit.startsWith(NEW_WARRANTY)) {
                    key(edit) {
                        WarrantyModal(
                            existing, fromSlip, scans.orEmpty(), viewModel,
                            onOpenSlip = { viewing = it },
                            onClose = { warrantyEdit = null },
                        )
                    }
                }
            }
            scans?.firstOrNull { it.id == viewing }?.let { scan ->
                key(scan.id) {
                    ViewModal(
                        scan, viewModel,
                        linked = warranties.orEmpty().filter { it.slipId == scan.id },
                        onAddWarranty = { warrantyEdit = NEW_WARRANTY + scan.id },
                        onOpenWarranty = { warrantyEdit = it },
                        onClose = { viewing = null },
                    )
                }
            }
        }
        if (showSettings) {
            SettingsModal(viewModel, onClose = { showSettings = false }, onAbout = { showAbout = true })
        }
        if (showAbout) AboutModal(onClose = { showAbout = false })
        if (viewModel.importing) Busy(stringResource(R.string.importing))
    }
}

private const val NEW_WARRANTY = "new:"

@Composable
private fun Busy(text: String) {
    Dialog(onDismissRequest = {}) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator()
                Text(text, Modifier.padding(start = 16.dp))
            }
        }
    }
}
