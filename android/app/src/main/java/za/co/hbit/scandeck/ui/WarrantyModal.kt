package za.co.hbit.scandeck.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import za.co.hbit.scandeck.R
import za.co.hbit.scandeck.library.Scan
import za.co.hbit.scandeck.library.ScanFiles
import za.co.hbit.scandeck.library.SlipGuess
import za.co.hbit.scandeck.library.SlipSearch
import za.co.hbit.scandeck.library.Warranty
import za.co.hbit.scandeck.library.WarrantyRules
import za.co.hbit.scandeck.library.WarrantyState

private val SOON = Color(0xFFFFC94D)

/** `dd MMM yyyy`, the month in the app's language. */
@Composable
fun formatDay(day: LocalDate): String {
    val language = if (LocalConfiguration.current.locales[0].language == "af") "af" else "en"
    return DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.forLanguageTag("$language-ZA")).format(day)
}

/** "Ends 09 Dec 2027 · 364 days left", "Ended 01 Jan 2026" and the colour for it. */
@Composable
private fun warrantyLine(warranty: Warranty, today: LocalDate): Pair<String, Color> {
    val expires = warranty.expires()
    val left = WarrantyRules.daysLeft(expires, today).toInt()
    return when (WarrantyRules.state(expires, today)) {
        WarrantyState.EXPIRED -> stringResource(R.string.warranty_ended, formatDay(expires)) to MaterialTheme.colorScheme.error
        WarrantyState.ENDING_SOON -> stringResource(R.string.warranty_ends, formatDay(expires)) + " · " +
            androidx.compose.ui.res.pluralStringResource(R.plurals.days_left, left, left) to SOON
        WarrantyState.ACTIVE -> stringResource(R.string.warranty_ends, formatDay(expires)) to MaterialTheme.colorScheme.onSurfaceVariant
    }
}

/** Ending soonest first; ended ones last, the most recent of those first. */
fun sortWarranties(list: List<Warranty>, today: LocalDate): List<Warranty> {
    val (ended, running) = list.partition { it.expires().isBefore(today) }
    return running.sortedBy { it.expires() } + ended.sortedByDescending { it.expires() }
}

@Composable
fun WarrantyRow(warranty: Warranty, slip: Scan?, files: ScanFiles, onClick: () -> Unit) {
    val today = LocalDate.now()
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SlipThumbnail(slip, files)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(warranty.item, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOf(warranty.store, formatDay(warranty.purchased())).filter { it.isNotBlank() }.joinToString(" · ")
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val (line, color) = warrantyLine(warranty, today)
            Text(line, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1)
        }
    }
}

@Composable
private fun SlipThumbnail(slip: Scan?, files: ScanFiles) {
    Box(Modifier.size(36.dp, 48.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        if (slip != null) {
            val thumbnail = rememberPicture(files.thumbnail(slip.id), 120_000)
            if (thumbnail != null) Image(thumbnail, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

/** In a scan's view: the warranties that point at it. */
@Composable
fun WarrantiesOfSlip(linked: List<Warranty>, onOpen: (String) -> Unit) {
    if (linked.isEmpty()) return
    val today = LocalDate.now()
    Column {
        Text(stringResource(R.string.warranties), style = MaterialTheme.typography.labelLarge)
        for (w in linked) {
            val (line, color) = warrantyLine(w, today)
            Column(Modifier.fillMaxWidth().clickable { onOpen(w.id) }.padding(vertical = 6.dp)) {
                Text(w.item, style = MaterialTheme.typography.bodyMedium)
                Text(line, style = MaterialTheme.typography.bodySmall, color = color)
            }
        }
    }
}

/**
 * Adds or changes a warranty. A new one from a slip starts with the shop and date read from
 * the slip, which the user can change.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WarrantyModal(
    existing: Warranty?,
    fromSlip: Scan?,
    scans: List<Scan>,
    viewModel: MainViewModel,
    onOpenSlip: (String) -> Unit,
    onClose: () -> Unit,
) {
    val key = existing?.id ?: "new"
    val today = LocalDate.now()
    var item by rememberSaveable(key) { mutableStateOf(existing?.item ?: "") }
    var store by rememberSaveable(key) {
        mutableStateOf(existing?.store ?: fromSlip?.ocrText?.let { SlipGuess.store(it) } ?: "")
    }
    var purchasedOn by rememberSaveable(key) {
        mutableLongStateOf(
            existing?.purchasedOn
                ?: fromSlip?.ocrText?.let { SlipGuess.date(it, today) }?.toEpochDay()
                ?: fromSlip?.createdLocal()?.toLocalDate()?.toEpochDay()
                ?: today.toEpochDay(),
        )
    }
    var months by rememberSaveable(key) { mutableStateOf((existing?.months ?: 12).toString()) }
    var notes by rememberSaveable(key) { mutableStateOf(existing?.notes ?: "") }
    var slipId by rememberSaveable(key) { mutableStateOf(existing?.slipId ?: fromSlip?.id) }
    var pickDate by rememberSaveable(key) { mutableStateOf(false) }
    var pickSlip by rememberSaveable(key) { mutableStateOf(false) }
    var askDelete by rememberSaveable(key) { mutableStateOf(false) }

    val slip = scans.firstOrNull { it.id == slipId }
    val validMonths = WarrantyRules.months(months)
    val canSave = item.isNotBlank() && validMonths != null

    FullScreenModal(onDismiss = onClose) {
        Column(Modifier.fillMaxSize().imePadding()) {
            ModalHeader(stringResource(if (existing == null) R.string.new_warranty else R.string.warranty), onClose)
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    item, { item = it.take(WarrantyRules.MAX_TEXT) }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.warranty_item)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                OutlinedTextField(
                    store, { store = it.take(WarrantyRules.MAX_TEXT) }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.warranty_store)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.warranty_bought), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatDay(LocalDate.ofEpochDay(purchasedOn)), style = MaterialTheme.typography.bodyLarge)
                    }
                    OutlinedButton(onClick = { pickDate = true }) { Text(stringResource(R.string.change)) }
                }
                OutlinedTextField(
                    months, { v -> months = v.filter { it.isDigit() }.take(3) }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.warranty_months)) }, singleLine = true,
                    isError = validMonths == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (m in WarrantyRules.COMMON_MONTHS) {
                        FilterChip(validMonths == m, { months = m.toString() }, { Text(monthsLabel(m)) })
                    }
                }
                if (validMonths != null) {
                    val draft = Warranty("", item, store, purchasedOn, validMonths, notes, slipId, 0)
                    val (line, color) = warrantyLine(draft, today)
                    Text(line, style = MaterialTheme.typography.bodyMedium, color = color, fontWeight = FontWeight.SemiBold)
                }
                OutlinedTextField(
                    notes, { notes = it.take(WarrantyRules.MAX_NOTES) }, Modifier.fillMaxWidth().heightIn(min = 96.dp),
                    label = { Text(stringResource(R.string.warranty_notes)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(stringResource(R.string.warranty_slip), style = MaterialTheme.typography.labelLarge)
                if (slip != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SlipThumbnail(slip, viewModel.repository.files)
                        Spacer(Modifier.width(8.dp))
                        Text(slip.fileName(), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onOpenSlip(slip.id) }) { Text(stringResource(R.string.open_slip)) }
                        TextButton(onClick = { slipId = null }) { Text(stringResource(R.string.remove_slip)) }
                    }
                } else {
                    Text(stringResource(R.string.no_slip_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick = { pickSlip = true }) { Text(stringResource(R.string.choose_slip)) }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        viewModel.saveWarranty(
                            Warranty(
                                id = existing?.id ?: UUID.randomUUID().toString(),
                                item = item, store = store, purchasedOn = purchasedOn, months = validMonths!!,
                                notes = notes, slipId = slipId, createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                            ),
                        )
                        onClose()
                    },
                    Modifier.weight(1f),
                    enabled = canSave,
                ) { Text(stringResource(R.string.save)) }
                if (existing != null) {
                    TextButton(onClick = { askDelete = true }) {
                        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        if (pickDate) {
            val state = rememberDatePickerState(
                initialSelectedDateMillis = LocalDate.ofEpochDay(purchasedOn).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            )
            DatePickerDialog(
                onDismissRequest = { pickDate = false },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { purchasedOn = Math.floorDiv(it, 86_400_000L) }
                        pickDate = false
                    }) { Text(stringResource(R.string.ok)) }
                },
                dismissButton = { TextButton(onClick = { pickDate = false }) { Text(stringResource(R.string.cancel)) } },
            ) { DatePicker(state) }
        }
        if (pickSlip) {
            SlipPicker(
                scans.filter { it.archived },
                viewModel.repository.files,
                onPick = { picked ->
                    slipId = picked.id
                    pickSlip = false
                    // Fill only what is still empty or untouched.
                    val text = picked.ocrText
                    if (text != null) {
                        if (store.isBlank()) SlipGuess.store(text)?.let { store = it }
                        if (existing == null) SlipGuess.date(text, today)?.let { purchasedOn = it.toEpochDay() }
                    }
                },
                onDismiss = { pickSlip = false },
            )
        }
        if (askDelete) {
            ConfirmDialog(
                title = stringResource(R.string.delete_warranty_question),
                text = stringResource(R.string.delete_warranty_explanation),
                confirm = stringResource(R.string.delete),
                dismiss = stringResource(R.string.cancel),
                onConfirm = { askDelete = false; existing?.let { viewModel.deleteWarranty(it.id) }; onClose() },
                onDismiss = { askDelete = false },
            )
        }
    }
}

@Composable
private fun monthsLabel(months: Int): String =
    if (months % 12 == 0) androidx.compose.ui.res.pluralStringResource(R.plurals.years, months / 12, months / 12)
    else androidx.compose.ui.res.pluralStringResource(R.plurals.months, months, months)

/** Chooses a slip from the archive, searchable by name and text. */
@Composable
private fun SlipPicker(slips: List<Scan>, files: ScanFiles, onPick: (Scan) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.choose_slip)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text(stringResource(R.string.search_slips), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
                val shown = slips.filter { SlipSearch.matches(query, it.fileName(), it.ocrText) }
                if (shown.isEmpty()) {
                    Text(
                        stringResource(if (slips.isEmpty()) R.string.archive_empty else R.string.no_matches),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(shown, key = { it.id }) { slip ->
                            Row(
                                Modifier.fillMaxWidth().clickable { onPick(slip) }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SlipThumbnail(slip, files)
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(slip.fileName(), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    SlipSearch.matchingLine(query, slip.ocrText)?.let {
                                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
