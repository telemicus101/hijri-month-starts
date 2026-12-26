package app.hijricalendar.share

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.view.Menu
import android.view.View
import android.widget.PopupMenu
import android.widget.Toast
import app.hijricalendar.R
import java.io.IOException
import java.io.OutputStream
import kotlin.concurrent.thread

/** Shares or saves what [paper] makes. Nothing leaves the phone before the person picks an app or a folder. */
class ShareMenu(private val activity: Activity, private val fileName: () -> String, private val paper: () -> Paper) {
    fun open(anchor: View) = PopupMenu(activity, anchor).apply {
        for ((title, action) in listOf(
            R.string.share_text to ::shareText, R.string.share_pdf to ::sharePdf, R.string.save_pdf to ::choosePlaceForPdf,
        )) menu.add(Menu.NONE, title, Menu.NONE, title).setOnMenuItemClickListener {
            action()
            true
        }
    }.show()

    private fun shareText() {
        val paper = paper()
        offer(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, paper.title).putExtra(Intent.EXTRA_TEXT, paper.toText(activity.getString(R.string.list_separator), activity.getString(R.string.part_separator))))
    }

    private fun sharePdf() {
        val file = SharedFiles.create(activity, fileName())
        write(paper(), { file.outputStream() }) {
            val address = SharedFiles.addressOf(activity, file)
            offer(
                Intent(Intent.ACTION_SEND).setType(SharedFiles.PDF).putExtra(Intent.EXTRA_STREAM, address)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri("", address) },
            )
        }
    }

    private fun offer(intent: Intent) = activity.startActivity(Intent.createChooser(intent, null))

    private fun choosePlaceForPdf() {
        val request = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(SharedFiles.PDF).putExtra(Intent.EXTRA_TITLE, fileName())
        try {
            activity.startActivityForResult(request, SAVE_PDF)
        } catch (_: ActivityNotFoundException) {
            say(R.string.pdf_failed)
        }
    }

    /** Whether the result was for this menu. */
    fun onResult(requestCode: Int, address: Uri?): Boolean {
        if (requestCode != SAVE_PDF) return false
        if (address != null) write(paper(), { activity.contentResolver.openOutputStream(address) }) { say(R.string.pdf_saved) }
        return true
    }

    private fun write(paper: Paper, open: () -> OutputStream?, onDone: () -> Unit) {
        thread {
            val isWritten = try {
                open()?.use { PaperPdf(activity).write(paper, it) } != null
            } catch (_: IOException) {
                false
            } catch (_: SecurityException) {
                false
            }
            activity.runOnUiThread { if (!activity.isDestroyed) if (isWritten) onDone() else say(R.string.pdf_failed) }
        }
    }

    private fun say(message: Int) = Toast.makeText(activity, message, Toast.LENGTH_LONG).show()

    private companion object {
        const val SAVE_PDF = 70
    }
}
