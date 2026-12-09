package za.co.hbit.scandeck.export

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import za.co.hbit.scandeck.library.ScanNames

/** Hands the app's own files to the Android share sheet. Works before and after Save. */
object Sharer {

    fun pdf(context: Context, name: String, file: File) =
        open(context, name, listOf(uri(context, file, ScanNames.pdf(name))), "application/pdf")

    fun images(context: Context, name: String, files: List<File>) {
        val uris = files.mapIndexed { i, file -> uri(context, file, ScanNames.jpeg(name, i, files.size)) }
        open(context, name, uris, "image/jpeg")
    }

    /** The receiving app sees [displayName], not the internal file name. */
    private fun uri(context: Context, file: File, displayName: String): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.files", file, displayName)

    private fun open(context: Context, subject: String, uris: List<Uri>, mime: String) {
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
        send.type = mime
        send.putExtra(Intent.EXTRA_SUBJECT, subject)
        // The clip data carries the read grant to every file, through the chooser too.
        val clip = ClipData.newRawUri(subject, uris[0])
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        send.clipData = clip
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, null))
    }
}
