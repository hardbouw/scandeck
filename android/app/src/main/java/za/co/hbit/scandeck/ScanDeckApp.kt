package za.co.hbit.scandeck

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import za.co.hbit.scandeck.export.Exporter
import za.co.hbit.scandeck.library.ScanDatabase
import za.co.hbit.scandeck.library.ScanFiles
import za.co.hbit.scandeck.library.ScanRepository
import za.co.hbit.scandeck.ocr.TextReader
import za.co.hbit.scandeck.settings.SettingsStore

class ScanDeckApp : Application() {
    /** For work that must finish even if the screen that started it is closed. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settings by lazy { SettingsStore(this) }
    val exporter by lazy { Exporter(contentResolver) }
    val repository by lazy {
        ScanRepository(ScanDatabase.open(this), ScanFiles(filesDir.resolve("scans")), contentResolver, TextReader(this))
    }

    override fun onCreate() {
        super.onCreate()
        scope.launch { repository.recover() }
    }
}
