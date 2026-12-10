package za.co.hbit.scandeck.about

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import za.co.hbit.scandeck.R
import za.co.hbit.scandeck.ui.FullScreenModal
import za.co.hbit.about.AboutScreen

/** The shared About section in a full-screen modal, with a close button above it. */
@Composable
fun AboutModal(onClose: () -> Unit) {
    val context = LocalContext.current
    FullScreenModal(onDismiss = onClose) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f))
                IconButton(onClick = onClose) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.close), Modifier.size(24.dp))
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AboutScreen(AppAbout, onMessage = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() })
            }
        }
    }
}
