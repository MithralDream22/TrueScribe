package app.margin.reader.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import app.margin.reader.pdf.MuDoc
import app.margin.reader.pdf.ReflowLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

enum class BookFormat { PDF, EPUB }

data class BookEntry(
    val id: String,
    val title: String,
    val fileName: String,      // name the user imported it as
    val format: BookFormat,
    val sizeBytes: Long,
    val addedAt: Long,
    val lastOpenedAt: Long = 0L,
    val favorite: Boolean = false,
    val pageCount: Int = 0,
    val lastPage: Int = 0,
    val annotated: Boolean = false,
) {
    val progress: Float get() = if (pageCount <= 1) 0f else lastPage.toFloat() / (pageCount - 1)
}

/** A user-made shelf, e.g. "Lectures" or "Papers". A file can be in several. */
data class Shelf(val id: String, val name: String, val color: Int, val bookIds: Set<String>)

data class Bookmark(
    val id: String,
    val mark: Long,          // MuPDF location bookmark; survives EPUB re-layout
    val page: Int,           // page at the time it was saved (PDF: authoritative)
    val title: String,
    val createdAt: Long,
)

/** Per-document reader state stored as small JSON (meta/<id>.json). */
data class DocMeta(
    val bookmarks: List<Bookmark> = emptyList(),
    val positionMark: Long = -1L,
    val lastPage: Int = 0,
    val em: Float = 11f,                 // EPUB font size
    val layoutAspect: Float = 0f,        // EPUB page height / width, fixed at first open
    val continuous: Boolean = false,     // false = page-by-page swiping
    /** Page crops as margins (left, top, right, bottom), fractions of the page; applied in the reader, never to the file. */
    val crops: Map<Int, FloatArray> = emptyMap(),
    /** The source this file stands for, for the citations of its quotations. */
    val source: SourceInfo? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("positionMark", positionMark)
        put("lastPage", lastPage)
        put("em", em.toDouble())
        put("layoutAspect", layoutAspect.toDouble())
        put("continuous", continuous)
        put("crops", JSONObject().apply {
            crops.forEach { (page, m) -> put(page.toString(), JSONArray().apply { m.forEach { put(it.toDouble()) } }) }
        })
        source?.let { put("source", it.toJson()) }
        put("bookmarks", JSONArray().apply {
            bookmarks.forEach { b ->
                put(JSONObject().apply {
                    put("id", b.id); put("mark", b.mark); put("page", b.page)
                    put("title", b.title); put("createdAt", b.createdAt)
                })
            }
        })
    }

    companion object {
        fun fromJson(o: JSONObject): DocMeta {
            val arr = o.optJSONArray("bookmarks") ?: JSONArray()
            val cropObj = o.optJSONObject("crops")
            val crops = HashMap<Int, FloatArray>()
            cropObj?.keys()?.forEach { k ->
                val a = cropObj.optJSONArray(k) ?: return@forEach
                val page = k.toIntOrNull() ?: return@forEach
                if (a.length() == 4) crops[page] = FloatArray(4) { i -> a.optDouble(i, 0.0).toFloat() }
            }
            val bms = (0 until arr.length()).map { i ->
                val b = arr.getJSONObject(i)
                Bookmark(b.optString("id", UUID.randomUUID().toString()), b.optLong("mark", -1L), b.optInt("page"), b.optString("title"), b.optLong("createdAt"))
            }
            return DocMeta(
                bookmarks = bms,
                positionMark = o.optLong("positionMark", -1L),
                lastPage = o.optInt("lastPage", 0),
                em = o.optDouble("em", 11.0).toFloat(),
                layoutAspect = o.optDouble("layoutAspect", 0.0).toFloat(),
                continuous = o.optBoolean("continuous", false),
                crops = crops,
                source = o.optJSONObject("source")?.let { SourceInfo.fromJson(it) },
            )
        }
    }
}

/**
 * The app's own file library. Imported documents are copied into private storage, so they
 * open instantly, survive the source app revoking access, and get stable ids for ink files.
 */
object Library {
    private lateinit var root: File
    private val _books = MutableStateFlow<List<BookEntry>>(emptyList())
    val books: StateFlow<List<BookEntry>> = _books.asStateFlow()
    private val _collections = MutableStateFlow<List<Shelf>>(emptyList())
    val collections: StateFlow<List<Shelf>> = _collections.asStateFlow()

    const val EPUB_LAYOUT_WIDTH = 450f

    fun init(context: Context) {
        root = context.filesDir
        listOf("books", "meta", "ink", "thumbs").forEach { File(root, it).mkdirs() }
        _books.value = readIndex()
        _collections.value = readCollections()
    }

    // ------------------------------------------------------------------ collections

    private val collectionsFile get() = File(root, "collections.json")

    private fun readCollections(): List<Shelf> {
        val f = collectionsFile
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val ids = o.optJSONArray("books") ?: JSONArray()
                Shelf(o.getString("id"), o.optString("name"), o.optInt("color"), (0 until ids.length()).map { ids.getString(it) }.toSet())
            }
        } catch (e: Exception) { emptyList() }
    }

    private suspend fun mutateCollections(block: (List<Shelf>) -> List<Shelf>) {
        var snapshot: List<Shelf> = emptyList()
        _collections.update { block(it).also { n -> snapshot = n } }
        withContext(Dispatchers.IO) {
            val arr = JSONArray()
            snapshot.forEach { c ->
                arr.put(JSONObject().apply {
                    put("id", c.id); put("name", c.name); put("color", c.color)
                    put("books", JSONArray().apply { c.bookIds.forEach { put(it) } })
                })
            }
            val tmp = File(root, "collections.json.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(collectionsFile)) { collectionsFile.delete(); tmp.renameTo(collectionsFile) }
        }
    }

    suspend fun createCollection(name: String, color: Int, firstBook: String? = null): Shelf {
        val c = Shelf(UUID.randomUUID().toString().take(12), name.trim().ifEmpty { "Collection" }, color, setOfNotNull(firstBook))
        mutateCollections { it + c }
        return c
    }

    suspend fun renameCollection(id: String, name: String) =
        mutateCollections { list -> list.map { if (it.id == id) it.copy(name = name.trim().ifEmpty { it.name }) else it } }

    suspend fun deleteCollection(id: String) = mutateCollections { list -> list.filterNot { it.id == id } }

    suspend fun setInCollection(collectionId: String, bookId: String, inside: Boolean) = mutateCollections { list ->
        list.map { if (it.id != collectionId) it else it.copy(bookIds = if (inside) it.bookIds + bookId else it.bookIds - bookId) }
    }

    /** Every text-marker highlight in the library, newest change first. */
    suspend fun allHighlights(): List<Pair<BookEntry, TextHighlight>> = withContext(Dispatchers.IO) {
        _books.value.flatMap { b ->
            val f = notesFile(b.id)
            if (!f.exists()) emptyList() else try { HighlightStore(f).load().map { b to it } } catch (e: Exception) { emptyList() }
        }.sortedByDescending { it.second.updatedAt }
    }

    fun bookFile(e: BookEntry) = File(root, "books/${e.id}.${if (e.format == BookFormat.PDF) "pdf" else "epub"}")
    fun thumbFile(id: String) = File(root, "thumbs/$id.png")
    private fun metaFile(id: String) = File(root, "meta/$id.json")
    fun notesFile(id: String) = File(root, "meta/$id.notes.json")
    private val indexFile get() = File(root, "library.json")

    /** Ink file; EPUBs get one per font size because pages re-flow. */
    fun inkFile(e: BookEntry, em: Float): File =
        if (e.format == BookFormat.PDF) File(root, "ink/${e.id}.mink")
        else File(root, "ink/${e.id}_em${(em * 10).toInt()}.mink")

    fun get(id: String): BookEntry? = _books.value.firstOrNull { it.id == id }

    // ------------------------------------------------------------------ index persistence

    private fun readIndex(): List<BookEntry> {
        val f = indexFile
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val e = BookEntry(
                    id = o.getString("id"),
                    title = o.optString("title"),
                    fileName = o.optString("fileName"),
                    format = if (o.optString("format") == "EPUB") BookFormat.EPUB else BookFormat.PDF,
                    sizeBytes = o.optLong("size"),
                    addedAt = o.optLong("addedAt"),
                    lastOpenedAt = o.optLong("lastOpenedAt"),
                    favorite = o.optBoolean("favorite"),
                    pageCount = o.optInt("pageCount"),
                    lastPage = o.optInt("lastPage"),
                    annotated = o.optBoolean("annotated"),
                )
                e.takeIf { bookFile(it).exists() }
            }
        } catch (e: Exception) { emptyList() }
    }

    @Synchronized
    private fun writeIndex(list: List<BookEntry>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id); put("title", e.title); put("fileName", e.fileName)
                put("format", e.format.name); put("size", e.sizeBytes); put("addedAt", e.addedAt)
                put("lastOpenedAt", e.lastOpenedAt); put("favorite", e.favorite)
                put("pageCount", e.pageCount); put("lastPage", e.lastPage); put("annotated", e.annotated)
            })
        }
        val tmp = File(root, "library.json.tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(indexFile)) { indexFile.delete(); tmp.renameTo(indexFile) }
    }

    private suspend fun mutate(block: (List<BookEntry>) -> List<BookEntry>) {
        var snapshot: List<BookEntry> = emptyList()
        _books.update { block(it).also { n -> snapshot = n } }
        withContext(Dispatchers.IO) { writeIndex(snapshot) }
    }

    suspend fun updateEntry(id: String, block: (BookEntry) -> BookEntry) =
        mutate { list -> list.map { if (it.id == id) block(it) else it } }

    suspend fun setFavorite(id: String, fav: Boolean) = updateEntry(id) { it.copy(favorite = fav) }
    suspend fun rename(id: String, title: String) = updateEntry(id) { it.copy(title = title.trim().ifEmpty { it.title }) }

    suspend fun delete(id: String) {
        val e = get(id) ?: return
        mutate { list -> list.filterNot { it.id == id } }
        if (_collections.value.any { id in it.bookIds }) mutateCollections { list -> list.map { it.copy(bookIds = it.bookIds - id) } }
        withContext(Dispatchers.IO) {
            bookFile(e).delete(); thumbFile(id).delete(); metaFile(id).delete(); notesFile(id).delete()
            File(root, "ink").listFiles()?.filter { it.name.startsWith(id) }?.forEach { it.delete() }
        }
    }

    // ------------------------------------------------------------------ per-document meta

    suspend fun loadMeta(id: String): DocMeta = withContext(Dispatchers.IO) {
        val f = metaFile(id)
        if (!f.exists()) DocMeta() else try { DocMeta.fromJson(JSONObject(f.readText())) } catch (e: Exception) { DocMeta() }
    }

    suspend fun saveMeta(id: String, meta: DocMeta) = withContext(Dispatchers.IO) {
        val f = metaFile(id)
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(meta.toJson().toString())
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    // ------------------------------------------------------------------ import

    /**
     * Copies a document into the library (or finds the existing copy) and returns its entry.
     */
    suspend fun import(context: Context, uri: Uri, screenAspect: Float): BookEntry = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        var name = "Document"
        var size = -1L
        try {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { name = it }
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
        } catch (_: Exception) {}
        if (name == "Document") uri.lastPathSegment?.substringAfterLast('/')?.let { name = it }

        val mime = cr.getType(uri) ?: ""
        val format = when {
            name.endsWith(".epub", true) || mime.contains("epub") -> BookFormat.EPUB
            else -> BookFormat.PDF
        }

        // Same file imported before? Reuse it so favorites, ink and bookmarks are kept.
        _books.value.firstOrNull { it.fileName == name && (size < 0 || it.sizeBytes == size) }?.let { return@withContext it }

        val id = UUID.randomUUID().toString().replace("-", "").take(16)
        val tmpEntry = BookEntry(id, name, name, format, 0, System.currentTimeMillis())
        val dest = bookFile(tmpEntry)
        cr.openInputStream(uri).use { input ->
            requireNotNull(input) { "Cannot read this file" }
            FileOutputStream(dest).use { out -> input.copyTo(out, 1 shl 16) }
        }

        // Read title, page count and a cover thumbnail.
        val layout = if (format == BookFormat.EPUB) ReflowLayout(EPUB_LAYOUT_WIDTH, EPUB_LAYOUT_WIDTH * screenAspect, 11f) else null
        var title = name.substringBeforeLast('.')
        var pages = 0
        try {
            val doc = MuDoc.open(dest.absolutePath, layout)
            pages = doc.pageCount
            doc.title()?.let { title = it }
            doc.renderThumb(0, 360)?.let { bmp ->
                FileOutputStream(thumbFile(id)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bmp.recycle()
            }
            doc.close()
        } catch (e: Throwable) {
            dest.delete()
            throw IllegalArgumentException("This file could not be opened (${e.message ?: "unsupported format"})")
        }
        if (format == BookFormat.EPUB) {
            saveMeta(id, DocMeta(layoutAspect = screenAspect))
        }
        val entry = tmpEntry.copy(title = title, sizeBytes = dest.length(), pageCount = pages)
        mutate { it + entry }
        entry
    }
}
