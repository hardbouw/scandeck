package za.co.hbit.scandeck.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import za.co.hbit.scandeck.library.ScanStyle

/** What Save puts on the phone. */
enum class SaveWhat { BOTH, PDF, JPEG }

data class Settings(val defaultStyle: ScanStyle = ScanStyle.DOCUMENT, val saveWhat: SaveWhat = SaveWhat.BOTH)

private val Context.store by preferencesDataStore("settings")

class SettingsStore(private val context: Context) {
    private val styleKey = stringPreferencesKey("default_style")
    private val saveKey = stringPreferencesKey("save_what")

    val settings: Flow<Settings> = context.store.data.map { p ->
        Settings(
            defaultStyle = ScanStyle.entries.firstOrNull { it.name == p[styleKey] } ?: ScanStyle.DOCUMENT,
            saveWhat = SaveWhat.entries.firstOrNull { it.name == p[saveKey] } ?: SaveWhat.BOTH,
        )
    }

    suspend fun setDefaultStyle(style: ScanStyle) {
        context.store.edit { it[styleKey] = style.name }
    }

    suspend fun setSaveWhat(what: SaveWhat) {
        context.store.edit { it[saveKey] = what.name }
    }
}
