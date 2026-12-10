package za.co.hbit.scandeck.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import za.co.hbit.scandeck.R
import za.co.hbit.scandeck.library.Scan
import za.co.hbit.scandeck.library.ScanFiles
import za.co.hbit.scandeck.library.ScanStatus
import za.co.hbit.scandeck.library.SlipSearch
import za.co.hbit.scandeck.library.Warranty
import java.time.LocalDate

/** What the main screen lists. */
enum class LibraryTab { SCANS, SLIPS, WARRANTIES }

// Narrow, so an automatic name fits on one line of a 360 dp phone.
private val THUMB_WIDTH = 36.dp
private val PAGES_WIDTH = 56.dp
private val STYLE_WIDTH = 62.dp
private val THUMB_GAP = 8.dp

/** The main screen: every scan, newest first, and the Scan button. */
@Composable
fun LibraryScreen(
    scans: List<Scan>?,
    warranties: List<Warranty>?,
    tab: LibraryTab,
    onTab: (LibraryTab) -> Unit,
    files: ScanFiles,
    installing: Installing?,
    scanEnabled: Boolean,
    onScan: () -> Unit,
    onOpen: (Scan) -> Unit,
    onOpenWarranty: (Warranty) -> Unit,
    onAddWarranty: () -> Unit,
    onSettings: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val landscape = isLandscape()
    val shown = when (tab) {
        LibraryTab.SCANS -> scans.orEmpty().filter { it.fileName().contains(query.trim(), ignoreCase = true) }
        LibraryTab.SLIPS -> scans.orEmpty().filter { it.archived && SlipSearch.matches(query, it.fileName(), it.ocrText) }
        LibraryTab.WARRANTIES -> emptyList()
    }
    val today = LocalDate.now()
    val shownWarranties = sortWarranties(
        warranties.orEmpty().filter { w ->
            val slipText = scans?.firstOrNull { it.id == w.slipId }?.ocrText
            SlipSearch.matches(query, w.item, w.store, w.notes, slipText)
        },
        today,
    )

    val scanButton: @Composable (Modifier) -> Unit = { modifier ->
        if (tab == LibraryTab.WARRANTIES) {
            Button(onClick = onAddWarranty, modifier.heightIn(min = 52.dp)) {
                Text(stringResource(R.string.add_warranty), style = MaterialTheme.typography.titleMedium)
            }
        } else {
            Button(onClick = onScan, modifier.heightIn(min = 52.dp), enabled = scanEnabled) {
                Icon(painterResource(R.drawable.ic_scan), contentDescription = null, Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.scan), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
    val search: @Composable (Modifier) -> Unit = { modifier ->
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = modifier,
            singleLine = true,
            placeholder = {
                val hint = when (tab) {
                    LibraryTab.SCANS -> R.string.search_by_name
                    LibraryTab.SLIPS -> R.string.search_slips
                    LibraryTab.WARRANTIES -> R.string.search_warranties
                }
                Text(stringResource(hint), maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
        )
    }
    val settings: @Composable () -> Unit = {
        IconButton(onClick = onSettings) {
            Icon(painterResource(R.drawable.ic_settings), contentDescription = stringResource(R.string.settings))
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(LocalSnackbar.current) },
        bottomBar = {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp)) {
                if (installing != null) InstallingBanner(installing)
                // In landscape the button sits in the top row, to leave room for the list.
                if (!landscape) scanButton(Modifier.fillMaxWidth().padding(vertical = 10.dp))
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                if (landscape) {
                    search(Modifier.weight(1f).padding(horizontal = 12.dp))
                    scanButton(Modifier)
                } else {
                    Spacer(Modifier.weight(1f))
                }
                settings()
            }
            if (!landscape) search(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            Tabs(tab, onTab)

            when {
                scans == null -> Unit
                tab == LibraryTab.WARRANTIES -> when {
                    warranties == null -> Unit
                    warranties.isEmpty() -> Hint(stringResource(R.string.warranties_empty))
                    shownWarranties.isEmpty() -> Hint(stringResource(R.string.no_matches))
                    else -> LazyColumn(Modifier.fillMaxSize()) {
                        items(shownWarranties, key = { it.id }) { w ->
                            WarrantyRow(w, scans.firstOrNull { it.id == w.slipId }, files, onClick = { onOpenWarranty(w) })
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
                tab == LibraryTab.SLIPS && scans.none { it.archived } -> Hint(stringResource(R.string.archive_empty))
                scans.isEmpty() -> Hint(stringResource(R.string.empty_help))
                shown.isEmpty() -> Hint(stringResource(R.string.no_matches))
                else -> {
                    TableHeader()
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(shown, key = { it.id }) { scan ->
                            val line = if (tab == LibraryTab.SLIPS) SlipSearch.matchingLine(query, scan.ocrText) else null
                            TableRow(scan, files, line, onClick = { onOpen(scan) })
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Tabs(tab: LibraryTab, onTab: (LibraryTab) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        LibraryTab.entries.forEachIndexed { index, t ->
            val label = when (t) {
                LibraryTab.SCANS -> R.string.tab_scans
                LibraryTab.SLIPS -> R.string.tab_slips
                LibraryTab.WARRANTIES -> R.string.tab_warranties
            }
            SegmentedButton(
                selected = t == tab,
                onClick = { onTab(t) },
                shape = SegmentedButtonDefaults.itemShape(index, LibraryTab.entries.size),
                icon = {},
            ) { Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun InstallingBanner(installing: Installing) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.scanner_installing), style = MaterialTheme.typography.bodyMedium)
        val percent = installing.percent
        if (percent == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else LinearProgressIndicator(progress = { percent / 100f }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Hint(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun TableHeader() {
    val style = MaterialTheme.typography.labelMedium
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Spacer(Modifier.width(THUMB_WIDTH + THUMB_GAP))
        Text(stringResource(R.string.column_name), Modifier.weight(1f), style = style, color = color)
        Text(stringResource(R.string.column_pages), Modifier.width(PAGES_WIDTH), style = style, color = color, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
        Text(stringResource(R.string.column_style), Modifier.width(STYLE_WIDTH), style = style, color = color, maxLines = 1)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun TableRow(scan: Scan, files: ScanFiles, matchingLine: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val thumbnail = rememberPicture(files.thumbnail(scan.id), 120_000)
        Box(
            Modifier.size(THUMB_WIDTH, 48.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            if (thumbnail != null) Image(thumbnail, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Spacer(Modifier.width(THUMB_GAP))
        Column(Modifier.weight(1f)) {
            Text(scan.fileName(), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(formatDate(scan.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            if (matchingLine != null) {
                Text("“$matchingLine”", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (scan.status == ScanStatus.DRAFT) {
                Text(stringResource(R.string.draft), style = MaterialTheme.typography.labelSmall, color = Color(0xFFFFC94D))
            }
        }
        Text("${scan.shownPageCount()}", Modifier.width(PAGES_WIDTH), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Text(styleLabel(scan.style), Modifier.width(STYLE_WIDTH), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
