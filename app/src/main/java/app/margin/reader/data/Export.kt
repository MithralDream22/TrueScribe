package app.margin.reader.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import app.margin.reader.pdf.MuDoc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object Export {
    private fun safeName(title: String) =
        title.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").trim().take(80).ifEmpty { "Document" }

    fun suggestedName(e: BookEntry) = "${safeName(e.title)} annotated.pdf"

    /**
     * Merges the app's ink into a copy of the PDF. Uses an already open document when given,
     * otherwise opens one just for the export.
     */
    suspend fun annotatedPdf(context: Context, e: BookEntry, open: MuDoc? = null, ink: InkStore? = null, crops: Map<Int, FloatArray>? = null): File {
        require(e.format == BookFormat.PDF) { "Annotations can only be merged into PDF files" }
        val store = ink ?: InkStore(Library.inkFile(e, 11f)).also { withContext(Dispatchers.IO) { it.load() } }
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, suggestedName(e))
        val doc = open ?: MuDoc.open(Library.bookFile(e).absolutePath, null)
        try {
            doc.exportWithInk(out, store.snapshot(), crops ?: Library.loadMeta(e.id).crops)
        } finally {
            if (open == null) doc.close()
        }
        return out
    }

    suspend fun copyTo(context: Context, file: File, dest: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(dest, "w")?.use { out -> file.inputStream().use { it.copyTo(out) } }
            ?: error("Cannot write to the chosen location")
    }

    fun share(context: Context, file: File, mime: String) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    suspend fun shareOriginal(context: Context, e: BookEntry) {
        val src = Library.bookFile(e)
        // Share under the original file name rather than the internal id.
        val named = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            File(dir, e.fileName.ifBlank { src.name }.replace('/', '_')).also { src.copyTo(it, overwrite = true) }
        }
        share(context, named, if (e.format == BookFormat.PDF) "application/pdf" else "application/epub+zip")
    }
}
