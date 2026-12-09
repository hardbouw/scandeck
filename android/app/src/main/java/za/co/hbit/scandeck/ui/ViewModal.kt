package za.co.hbit.scandeck.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import za.co.hbit.scandeck.R
import za.co.hbit.scandeck.library.Scan
import za.co.hbit.scandeck.library.ScanStyle

/** A saved scan: its pages and everything that can be done with it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ViewModal(scan: Scan, viewModel: MainViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    var page by rememberSaveable(scan.id) { mutableIntStateOf(0) }
    var askDelete by rememberSaveable(scan.id) { mutableStateOf(false) }
    var newName by rememberSaveable(scan.id) { mutableStateOf<String?>(null) }
    val saving = viewModel.savingId == scan.id

    FullScreenModal(onDismiss = onClose) {
        val repository = viewModel.repository
        val cleaning = viewModel.cleaning?.takeIf { it.id == scan.id }
        val ready = remember(scan, cleaning) { repository.isReady(scan) }
        LaunchedEffect(scan.id, scan.style) { viewModel.ensureReady(scan) }

        Column(Modifier.fillMaxSize()) {
            ModalHeader(
                title = scan.fileName(),
                onClose = onClose,
                subtitle = formatDate(scan.createdAt) + " · " +
                    pluralStringResource(R.plurals.page_count, scan.pageCount, scan.pageCount),
            )
            PreviewAndControls(
                preview = { modifier ->
                    val receipt = scan.style == ScanStyle.RECEIPT
                    val shown = if (!receipt || ready) repository.pages(scan)
                    else List(scan.pageCount) { repository.files.original(scan.id, it) }
                    PageViewer(shown, page, { page = it }, modifier) {
                        if (receipt && !ready) CleaningOverlay(cleaning) { viewModel.cancelCleaning(scan) }
                    }
                },
                controls = { modifier ->
                    Column(modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Changing the style cleans from the kept originals. Earlier exports stay as they are.
                        StyleSelector(scan.style, { viewModel.setStyle(scan, it) }, enabled = !saving)
                        if (saving) {
                            Text(stringResource(R.string.saving))
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        val enabled = ready && !saving
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { viewModel.share(context, scan, asImages = false) }, enabled = enabled) {
                                Text(stringResource(R.string.share_pdf))
                            }
                            OutlinedButton(onClick = { viewModel.share(context, scan, asImages = true) }, enabled = enabled) {
                                Text(stringResource(R.string.share_images))
                            }
                            OutlinedButton(onClick = { viewModel.save(scan.id) }, enabled = enabled) {
                                Text(stringResource(R.string.save_again))
                            }
                            OutlinedButton(onClick = { newName = scan.fileName() }, enabled = !saving) {
                                Text(stringResource(R.string.rename))
                            }
                            TextButton(onClick = { askDelete = true }, enabled = !saving) {
                                Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                },
            )
        }

        newName?.let { name ->
            AlertDialog(
                onDismissRequest = { newName = null },
                title = { Text(stringResource(R.string.rename)) },
                text = { NameField(name, { newName = it }) },
                confirmButton = {
                    TextButton(onClick = { viewModel.rename(scan.id, name.trim()); newName = null }, enabled = name.isNotBlank()) {
                        Text(stringResource(R.string.save))
                    }
                },
                dismissButton = { TextButton(onClick = { newName = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        if (askDelete) {
            ConfirmDialog(
                title = stringResource(R.string.delete_question),
                text = scan.fileName() + "\n\n" + stringResource(R.string.delete_explanation),
                confirm = stringResource(R.string.delete),
                dismiss = stringResource(R.string.cancel),
                onConfirm = { askDelete = false; onClose(); viewModel.delete(scan.id) },
                onDismiss = { askDelete = false },
            )
        }
    }
}
