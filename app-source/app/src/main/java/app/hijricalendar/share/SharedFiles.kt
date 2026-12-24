package app.hijricalendar.share

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

/** Lets the app that the person shares a PDF with read that one file, and nothing else. The files are only kept for a day. */
class SharedFiles : ContentProvider() {
    override fun onCreate() = true

    private fun find(uri: Uri): File? = folder(context!!).listFiles()?.find { it.name == uri.lastPathSegment }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("Only for reading")
        return ParcelFileDescriptor.open(find(uri) ?: throw FileNotFoundException(uri.toString()), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = PDF

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, values: Array<String>?, order: String?): Cursor {
        val columns = (projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE))
            .filter { it == OpenableColumns.DISPLAY_NAME || it == OpenableColumns.SIZE }
        return MatrixCursor(columns.toTypedArray()).apply {
            find(uri)?.let { file -> addRow(columns.map { if (it == OpenableColumns.SIZE) file.length() else file.name }) }
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, arguments: Array<String>?) = 0
    override fun delete(uri: Uri, selection: String?, arguments: Array<String>?) = 0

    companion object {
        const val PDF = "application/pdf"
        private const val DAY = 86_400_000L

        private fun folder(context: Context) = File(context.cacheDir, "shared").apply { mkdirs() }

        /** An empty file to fill, in place of any older one with this [name]. */
        fun create(context: Context, name: String): File {
            val folder = folder(context)
            folder.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - DAY }?.forEach(File::delete)
            return File(folder, name)
        }

        fun addressOf(context: Context, file: File): Uri =
            Uri.Builder().scheme("content").authority("${context.packageName}.shared").appendPath(file.name).build()
    }
}
