package za.co.hbit.scandeck

import android.content.ContentResolver
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import za.co.hbit.scandeck.ui.MainViewModel
import za.co.hbit.scandeck.ui.ScanDeckRoot
import za.co.hbit.scandeck.ui.ScanDeckTheme

class MainActivity : AppCompatActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is dark in every system theme, so the bar icons are always light.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        setContent { ScanDeckTheme { ScanDeckRoot(viewModel) } }

        // Only a fresh share: not after rotation, nor when reopened from the recent apps.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) {
            takeSharedPicture(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeSharedPicture(intent)
    }

    private fun takeSharedPicture(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND) return
        val picture = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: return
        // content: only. A file: path could point into this app's own storage.
        if (picture.scheme != ContentResolver.SCHEME_CONTENT) return
        viewModel.intake(listOf(picture), pdf = null, imported = true)
    }
}
