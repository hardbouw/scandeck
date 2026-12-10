package za.co.hbit.scandeck.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import za.co.hbit.scandeck.R
import za.co.hbit.scandeck.library.Scan
import za.co.hbit.scandeck.library.ScanStyle

/** Orientation of the phone, not of the space left: the keyboard must not flip the layout. */
@Composable
fun isLandscape(): Boolean = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }

/** Preview beside the controls in landscape, above them in portrait. */
@Composable
fun PreviewAndControls(
    modifier: Modifier = Modifier,
    preview: @Composable (Modifier) -> Unit,
    controls: @Composable (Modifier) -> Unit,
) {
    val landscape = isLandscape()
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (landscape) {
            val side = (maxWidth * 0.5f).coerceAtMost(340.dp)
            Row {
                preview(Modifier.weight(1f).fillMaxHeight())
                controls(Modifier.width(side).fillMaxHeight().verticalScroll(rememberScrollState()))
            }
        } else {
            val most = maxHeight * 0.6f
            Column {
                preview(Modifier.weight(1f).fillMaxWidth())
                controls(Modifier.fillMaxWidth().heightIn(max = most).verticalScroll(rememberScrollState()))
            }
        }
    }
}

@Composable
fun CleaningOverlay(cleaning: Cleaning?, onCancel: () -> Unit) {
    if (cleaning == null) return
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(
                Modifier.padding(16.dp).widthIn(max = 280.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val text = if (cleaning.joining) stringResource(R.string.joining)
                else stringResource(R.string.cleaning, cleaning.page, cleaning.total)
                Text(text, textAlign = TextAlign.Center)
                LinearProgressIndicator(Modifier.width(180.dp))
                TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
            }
        }
    }
}

@Composable
private fun BoxScope.BeforeAfter(before: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.align(Alignment.BottomCenter).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        )
        FilterChip(before, { onChange(true) }, { Text(stringResource(R.string.before)) }, colors = colors)
        FilterChip(!before, { onChange(false) }, { Text(stringResource(R.string.after)) }, colors = colors)
    }
}

/** Opens after every scan, and again at start for a draft that was never saved or discarded. */
@Composable
fun ReviewModal(scan: Scan, viewModel: MainViewModel) {
    val context = LocalContext.current
    var askDiscard by rememberSaveable(scan.id) { mutableStateOf(false) }
    var page by rememberSaveable(scan.id) { mutableIntStateOf(0) }
    var before by rememberSaveable(scan.id) { mutableStateOf(false) }
    // Read again when the style changes, because the automatic name follows the style.
    var name by rememberSaveable(scan.id, scan.style) { mutableStateOf(scan.name) }
    var shareMenu by remember { mutableStateOf(false) }
    val saving = viewModel.savingId == scan.id

    FullScreenModal(onDismiss = { if (!saving) askDiscard = true }) {
        val repository = viewModel.repository
        val cleaning = viewModel.cleaning?.takeIf { it.id == scan.id }
        val ready = remember(scan, cleaning) { repository.isReady(scan) }
        LaunchedEffect(scan.id, scan.style, scan.joined) { viewModel.ensureReady(scan) }

        Column(Modifier.fillMaxSize()) {
            Text(
                pluralStringResource(R.plurals.review_title, scan.pageCount, scan.pageCount),
                Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            PreviewAndControls(
                preview = { modifier ->
                    val receipt = scan.style == ScanStyle.RECEIPT
                    val shown = previewPages(repository, scan, ready, before)
                    PageViewer(shown, page, { page = it }, modifier) {
                        if (receipt && ready) BeforeAfter(before) { before = it }
                        if (!ready) CleaningOverlay(cleaning) { viewModel.cancelPreparing(scan) }
                    }
                },
                controls = { modifier ->
                    Column(modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StyleSelector(scan.style, { viewModel.setStyle(scan, it) }, enabled = !saving)
                        SlipOptions(scan, viewModel, enabled = !saving)
                        if (scan.imported) {
                            Text(
                                stringResource(R.string.imported_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        NameField(name, { name = it; viewModel.rename(scan.id, it) }, enabled = !saving)
                        if (saving) {
                            Text(stringResource(R.string.saving))
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            val enabled = ready && !saving
                            Button(onClick = { viewModel.save(scan.id) }, Modifier.weight(1f), enabled = enabled) {
                                Text(stringResource(R.string.save), maxLines = 1)
                            }
                            Box(Modifier.weight(1f)) {
                                OutlinedButton(onClick = { shareMenu = true }, Modifier.fillMaxWidth(), enabled = enabled) {
                                    Text(stringResource(R.string.share), maxLines = 1)
                                }
                                DropdownMenu(expanded = shareMenu, onDismissRequest = { shareMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.share_pdf)) },
                                        onClick = { shareMenu = false; viewModel.share(context, scan, asImages = false) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.share_images)) },
                                        onClick = { shareMenu = false; viewModel.share(context, scan, asImages = true) },
                                    )
                                }
                            }
                            TextButton(
                                onClick = { askDiscard = true },
                                enabled = !saving,
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            ) { Text(stringResource(R.string.discard), maxLines = 1) }
                        }
                    }
                },
            )
        }

        if (askDiscard) {
            ConfirmDialog(
                title = stringResource(R.string.discard_question),
                text = null,
                confirm = stringResource(R.string.discard),
                dismiss = stringResource(R.string.keep),
                // The only path that deletes a draft.
                onConfirm = { askDiscard = false; viewModel.delete(scan.id) },
                onDismiss = { askDiscard = false },
            )
        }
    }
}
