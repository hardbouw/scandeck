package za.co.hbit.scandeck.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import za.co.hbit.scandeck.R
import za.co.hbit.scandeck.library.PageImaging

/** A picture decoded off the main thread, no bigger than [maxPixels]. */
@Composable
fun rememberPicture(file: File, maxPixels: Int): ImageBitmap? {
    val picture by produceState<ImageBitmap?>(null, file.path, maxPixels) {
        value = null
        value = withContext(Dispatchers.IO) {
            runCatching { PageImaging.decode(file, maxPixels).asImageBitmap() }.getOrNull()
        }
    }
    return picture
}

/** The page stepper ‹ 1 / 3 › over a large preview that can be pinched to zoom. */
@Composable
fun PageViewer(
    pages: List<File>,
    page: Int,
    onPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val index = page.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().height(44.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { onPage(index - 1) }, enabled = index > 0) {
                Icon(painterResource(R.drawable.ic_previous), contentDescription = stringResource(R.string.previous_page))
            }
            Text(stringResource(R.string.page_of, index + 1, pages.size), style = MaterialTheme.typography.bodyLarge)
            IconButton(onClick = { onPage(index + 1) }, enabled = index < pages.size - 1) {
                Icon(painterResource(R.drawable.ic_next), contentDescription = stringResource(R.string.next_page))
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().background(MaterialTheme.colorScheme.surfaceContainer)) {
            pages.getOrNull(index)?.let { ZoomablePicture(it, stringResource(R.string.page_number, index + 1)) }
            overlay()
        }
    }
}

@Composable
private fun ZoomablePicture(file: File, description: String) {
    // About 4 megapixels: sharp when zoomed, light on memory.
    val picture = rememberPicture(file, 4_000_000)
    // Zoom and position survive a switch between Before and After of the same page.
    val page = file.name.substringAfter('-')
    var scale by remember(page) { mutableFloatStateOf(1f) }
    var offset by remember(page) { mutableStateOf(Offset.Zero) }

    fun clamp(candidate: Offset, zoom: Float, width: Int, height: Int): Offset {
        val x = width * (zoom - 1) / 2
        val y = height * (zoom - 1) / 2
        return Offset(candidate.x.coerceIn(-x, x), candidate.y.coerceIn(-y, y))
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(page) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 6f)
                    offset = clamp(offset * zoom + pan, scale, size.width, size.height)
                }
            }
            .pointerInput(page) {
                detectTapGestures(onDoubleTap = {
                    scale = if (scale > 1f) 1f else 2.5f
                    offset = Offset.Zero
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        if (picture == null) {
            CircularProgressIndicator()
        } else {
            Image(
                picture,
                contentDescription = description,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
                contentScale = ContentScale.Fit,
            )
        }
    }
}
