package za.co.hbit.scandeck.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.File
import za.co.hbit.scandeck.R
import za.co.hbit.scandeck.library.Scan
import za.co.hbit.scandeck.library.ScanRepository
import za.co.hbit.scandeck.library.ScanStyle

/**
 * The pages to show: cleaned when the receipt style is ready (and not Before), else the
 * originals, or the joined page once it exists.
 */
fun previewPages(repository: ScanRepository, scan: Scan, ready: Boolean, before: Boolean): List<File> {
    if (scan.style == ScanStyle.RECEIPT && ready && !before) return repository.pages(scan)
    val plain = repository.unfiltered(scan)
    return if (plain.all { it.isFile }) plain else List(scan.pageCount) { repository.files.original(scan.id, it) }
}

@Composable
fun SwitchRow(title: String, help: String?, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (help != null) {
                Text(help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

/** Join the sections of a long slip; keep the scan in the slips archive. */
@Composable
fun SlipOptions(scan: Scan, viewModel: MainViewModel, enabled: Boolean) {
    if (scan.pageCount > 1) {
        SwitchRow(
            stringResource(R.string.join_pages),
            stringResource(R.string.join_pages_help),
            scan.joined,
            { viewModel.setJoined(scan, it) },
            enabled,
        )
    }
    SwitchRow(
        stringResource(R.string.keep_in_archive),
        stringResource(R.string.keep_in_archive_help),
        scan.archived,
        { viewModel.setArchived(scan, it) },
        enabled,
    )
}

/** What the slip says, as read on the phone: folded away until asked for. */
@Composable
fun SlipText(scan: Scan, viewModel: MainViewModel) {
    if (!scan.archived) return
    var open by rememberSaveable(scan.id) { mutableStateOf(false) }
    val text = scan.ocrText
    when {
        viewModel.readingText == scan.id -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.reading_text), style = MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        text == null -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.text_not_read),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { viewModel.readTextAgain(scan) }) { Text(stringResource(R.string.read_text)) }
        }
        text.isBlank() -> Text(
            stringResource(R.string.no_text_found),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        else -> Column {
            TextButton(onClick = { open = !open }) {
                Text(stringResource(if (open) R.string.hide_slip_text else R.string.show_slip_text))
            }
            if (open) {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    SelectionContainer {
                        Text(text, Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
