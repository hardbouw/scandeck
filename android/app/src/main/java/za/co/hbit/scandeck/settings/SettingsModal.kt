package za.co.hbit.scandeck.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import za.co.hbit.scandeck.R
import za.co.hbit.scandeck.ScanDeckApp
import za.co.hbit.scandeck.ui.FullScreenModal
import za.co.hbit.scandeck.ui.MainViewModel
import za.co.hbit.scandeck.ui.ModalHeader
import za.co.hbit.scandeck.ui.StyleSelector

@Composable
fun SettingsModal(viewModel: MainViewModel, onClose: () -> Unit, onAbout: () -> Unit) {
    val app = LocalContext.current.applicationContext as ScanDeckApp
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // "" follows the phone.
    val language = AppCompatDelegate.getApplicationLocales()[0]?.language.orEmpty()

    FullScreenModal(onDismiss = onClose) {
        Column(Modifier.fillMaxSize()) {
            ModalHeader(stringResource(R.string.settings), onClose)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Heading(R.string.default_style)
                StyleSelector(settings.defaultStyle, { scope.launch { app.settings.setDefaultStyle(it) } })

                Heading(R.string.save_puts)
                Column(Modifier.selectableGroup()) {
                    for ((what, label) in listOf(
                        SaveWhat.BOTH to R.string.save_both,
                        SaveWhat.PDF to R.string.save_pdf_only,
                        SaveWhat.JPEG to R.string.save_jpeg_only,
                    )) {
                        Choice(stringResource(label), settings.saveWhat == what) { scope.launch { app.settings.setSaveWhat(what) } }
                    }
                }

                Heading(R.string.language)
                Column(Modifier.selectableGroup()) {
                    for ((tag, label) in listOf(
                        "" to R.string.language_system,
                        "en" to R.string.language_english,
                        "af" to R.string.language_afrikaans,
                    )) {
                        Choice(stringResource(label), language == tag) {
                            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                        }
                    }
                }

                OutlinedButton(onClick = onAbout, Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Text(stringResource(R.string.about))
                }
            }
        }
    }
}

@Composable
private fun Heading(text: Int) {
    Text(
        stringResource(text),
        Modifier.padding(top = 8.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, Modifier.padding(start = 12.dp))
    }
}
