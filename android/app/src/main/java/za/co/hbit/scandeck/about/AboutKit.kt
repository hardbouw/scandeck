package za.co.hbit.scandeck.about

// The small building blocks AboutScreen.kt uses, copied out of Disk Scout's Theme.kt,
// Components.kt and DualPaneScreen.kt and renamed with an "About" prefix so they can't
// clash with an app's own Card, Chip or Palette. To match another app's look, change the
// colours in AboutPalette; nothing else needs to change.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** ScanDeck's dark theme (ui/Theme.kt). [green] is the accent, here a light blue. */
object AboutPalette {
    val background = Color(0xFF0F1316)
    val panel = Color(0xFF161C20)
    val panelBorder = Color(0xFF2D383E)
    val line = Color(0xFF273137)
    val control = Color(0xFF1F272C)
    val controlBorder = Color(0xFF343F46)
    val text = Color(0xFFF1F3ED)
    val textSoft = Color(0xFFE0E5DE)
    val muted = Color(0xFF8D958D)
    val dim = Color(0xFF6F7A70)
    /** The accent: chips, links, version pill, bullets. Swap for each app's brand colour. */
    val green = Color(0xFF63D8E8)
}

fun aboutMono(size: Int, color: Color = AboutPalette.muted) =
    TextStyle(fontFamily = FontFamily.Monospace, fontSize = size.sp, color = color)

/** A full-width panel: 13 dp corners, 1 dp border. Every section sits in one. */
@Composable
fun AboutCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(AboutPalette.panel)
            .border(1.dp, AboutPalette.panelBorder, RoundedCornerShape(13.dp)),
    ) { content() }
}

/** Small upper-case monospace heading in the accent colour. */
@Composable
fun AboutEyebrow(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier, style = aboutMono(10, AboutPalette.green), letterSpacing = 1.4.sp)
}

/** A pill-shaped link button. */
@Composable
fun AboutChip(text: String, highlight: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Text(
        text,
        Modifier
            .clip(shape)
            .background(if (highlight) AboutPalette.green.copy(alpha = 0.14f) else AboutPalette.control)
            .border(1.dp, if (highlight) AboutPalette.green.copy(alpha = 0.5f) else AboutPalette.controlBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        color = if (highlight) AboutPalette.green else AboutPalette.textSoft,
        fontSize = 12.sp,
        maxLines = 1,
    )
}

/** A 40 dp accent-tinted button with a glyph, used for "Request bank details". */
@Composable
fun AboutActionButton(
    text: String,
    modifier: Modifier = Modifier,
    glyph: String = "◉",
    onClick: () -> Unit,
) {
    val color = AboutPalette.green
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier
            .height(40.dp)
            .clip(shape)
            .background(color.copy(alpha = 0.1f))
            .border(1.dp, color.copy(alpha = 0.38f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(glyph, color = color, fontSize = 12.sp)
        Spacer(Modifier.width(8.dp))
        Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
