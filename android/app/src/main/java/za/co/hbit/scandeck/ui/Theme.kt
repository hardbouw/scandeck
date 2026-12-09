package za.co.hbit.scandeck.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// ScanDeck's colours. The shared About section uses the same ones (about/AboutKit.kt).
private val Accent = Color(0xFF63D8E8)
private val Background = Color(0xFF0F1316)
private val Panel = Color(0xFF161C20)
private val Raised = Color(0xFF1C2429)
private val Border = Color(0xFF2D383E)

private val colors = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF00252B),
    primaryContainer = Color(0xFF0F4E58),
    onPrimaryContainer = Color(0xFFD5F6FB),
    secondary = Accent,
    onSecondary = Color(0xFF00252B),
    secondaryContainer = Color(0xFF1E3A40),
    onSecondaryContainer = Color(0xFFD5F6FB),
    background = Background,
    onBackground = Color(0xFFF1F3F4),
    surface = Background,
    onSurface = Color(0xFFF1F3F4),
    surfaceVariant = Raised,
    onSurfaceVariant = Color(0xFFA3AEB4),
    surfaceContainerLowest = Background,
    surfaceContainerLow = Panel,
    surfaceContainer = Panel,
    surfaceContainerHigh = Raised,
    surfaceContainerHighest = Raised,
    outline = Color(0xFF5A6A72),
    outlineVariant = Border,
)

@Composable
fun ScanDeckTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = colors, content = content)
