package za.co.hbit.scandeck

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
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
    }
}
