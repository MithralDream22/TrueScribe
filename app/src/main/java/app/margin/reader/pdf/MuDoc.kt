package app.margin.reader.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.util.LruCache
import app.margin.reader.data.Stroke
import app.margin.reader.data.ToolKind
import com.artifex.mupdf.fitz.Cookie
import com.artifex.mupdf.fitz.DisplayList
import com.artifex.mupdf.fitz.Document
import com.artifex.mupdf.fitz.Matrix
import com.artifex.mupdf.fitz.Outline
import com.artifex.mupdf.fitz.PDFAnnotation
import com.artifex.mupdf.fitz.PDFPage
import com.artifex.mupdf.fitz.Page
import com.artifex.mupdf.fitz.Point
import com.artifex.mupdf.fitz.Quad
import com.artifex.mupdf.fitz.Rect
import com.artifex.mupdf.fitz.StructuredText
import com.artifex.mupdf.fitz.android.AndroidDrawDevice
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

/**
 * MuPDF is not thread safe, so every call into it goes through this single thread.
 */
object MuThread {
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "mupdf").apply { isDaemon = true }
    }
    val dispatcher = executor.asCoroutineDispatcher()
}

/** Page geometry in MuPDF page space (points, y down). */
data class PageBox(val x0: Float, val y0: Float, val w: Float, val h: Float)

data class OutlineNode(
    val title: String,
    val page: Int,
    val depth: Int,
    val children: List<OutlineNode>,
)

/** One search hit: a list of quads, each quad = 8 floats (ul, ur, ll, lr). */
class SearchHit(val page: Int, val indexOnPage: Int, val quads: List<FloatArray>, val snippet: String, val matchStart: Int, val matchLength: Int)

/** A run of selected document text on one page. Points are page space, in reading order. */
class TextSelection(
    val page: Int,
    val quads: List<FloatArray>,
    val text: String,
    val ax: Float, val ay: Float,
    val bx: Float, val by: Float,
)

/** Reflowable (EPUB) layout parameters. Width is fixed; height follows the screen aspect. */
data class ReflowLayout(val width: Float, val height: Float, val em: Float)

class MuDoc private constructor(
    val path: String,
    private val doc: Document,
) {
    val isPdf: Boolean = path.lowercase().endsWith(".pdf")
    val reflowable: Boolean = try { doc.isReflowable } catch (e: Throwable) { false }

    @Volatile var pageCount: Int = 0
        private set

    /** Page boxes. Filled with the first page's size at open, refined in the background. */
    @Volatile var boxes: Array<PageBox> = emptyArray()
        private set

    private val pageCache = object : LruCache<Int, CachedPage>(6) {
        override fun entryRemoved(evicted: Boolean, key: Int, oldValue: CachedPage, newValue: CachedPage?) {
            // Always invoked on the MuPDF thread because the cache is only touched there.
            oldValue.destroy()
        }
    }

    private class CachedPage(val page: Page, val list: DisplayList?) {
        fun destroy() {
            try { list?.destroy() } catch (_: Throwable) {}
            try { page.destroy() } catch (_: Throwable) {}
        }
    }

    private val textCache = object : LruCache<Int, StructuredText>(4) {
        override fun entryRemoved(evicted: Boolean, key: Int, oldValue: StructuredText, newValue: StructuredText?) {
            try { oldValue.destroy() } catch (_: Throwable) {}
        }
    }

    // ---------------------------------------------------------------- MuPDF-thread helpers

    private fun text(index: Int): StructuredText {
        textCache.get(index)?.let { return it }
        val st = cached(index).page.toStructuredText()
        textCache.put(index, st)
        return st
    }

    private fun quadArray(q: Quad) = floatArrayOf(q.ul_x, q.ul_y, q.ur_x, q.ur_y, q.ll_x, q.ll_y, q.lr_x, q.lr_y)

    private fun cached(index: Int): CachedPage {
        pageCache.get(index)?.let { return it }
        val page = doc.loadPage(index)
        val list = try { page.toDisplayList() } catch (e: Throwable) { null }
        val c = CachedPage(page, list)
        pageCache.put(index, c)
        return c
    }

    private fun boxOf(page: Page): PageBox {
        val r = page.bounds
        return PageBox(r.x0, r.y0, (r.x1 - r.x0).coerceAtLeast(1f), (r.y1 - r.y0).coerceAtLeast(1f))
    }

    private fun initPages() {
        textCache.evictAll()
        pageCache.evictAll()
        pageCount = doc.countPages()
        if (pageCount <= 0) { boxes = emptyArray(); return }
        val first = boxOf(cached(0).page)
        boxes = Array(pageCount) { first }
    }

    // ---------------------------------------------------------------- public API (suspend)

    /**
     * Measures every page in chunks so the reader can show the first pages immediately.
     * [onChanged] receives the refined array (after the first chunk and at the end).
     */
    suspend fun measureAllPages(onChanged: (Array<PageBox>) -> Unit) {
        val n = pageCount
        var i = 1
        var pending = false
        while (i < n) {
            val end = minOf(n, i + 24)
            val changed = withContext(MuThread.dispatcher) {
                if (n != pageCount) return@withContext false
                val arr = boxes.copyOf()
                var any = false
                for (k in i until end) {
                    val p = try { doc.loadPage(k) } catch (e: Throwable) { null } ?: continue
                    val b = boxOf(p)
                    p.destroy()
                    if (b != arr[k]) { arr[k] = b; any = true }
                }
                if (any) boxes = arr
                any
            }
            if (changed) pending = true
            // Report early for the first pages (what the user is looking at), then once at the end.
            if (pending && (i == 1 || end == n)) { onChanged(boxes); pending = false }
            i = end
        }
    }

    /** Re-flows an EPUB. Returns the page that shows [keepPage]'s content afterwards. */
    suspend fun relayout(layout: ReflowLayout, keepPage: Int): Int = withContext(MuThread.dispatcher) {
        if (!reflowable) return@withContext keepPage
        val mark = try { doc.makeBookmark(doc.locationFromPageNumber(keepPage.coerceAtLeast(0))) } catch (e: Throwable) { -1L }
        doc.layout(layout.width, layout.height, layout.em)
        initPages()
        if (mark == -1L) 0 else try { doc.pageNumberFromLocation(doc.findBookmark(mark)).coerceIn(0, pageCount - 1) } catch (e: Throwable) { 0 }
    }

    /** Stable position marker that survives EPUB re-layout. */
    suspend fun markForPage(page: Int): Long = withContext(MuThread.dispatcher) {
        try { doc.makeBookmark(doc.locationFromPageNumber(page)) } catch (e: Throwable) { -1L }
    }

    suspend fun pageForMark(mark: Long): Int = withContext(MuThread.dispatcher) {
        try { doc.pageNumberFromLocation(doc.findBookmark(mark)).coerceIn(0, pageCount - 1) } catch (e: Throwable) { -1 }
    }

    /**
     * Renders part of a page. ([px],[py]) is the top-left of the patch in page pixel space at
     * [scale] pixels per point. Must be called on [MuThread].
     */
    fun renderBlocking(
        index: Int, scale: Float, px: Int, py: Int, w: Int, h: Int, cookie: Cookie?,
        originX: Float? = null, originY: Float? = null,
    ): Bitmap? {
        if (index !in 0 until pageCount || w <= 0 || h <= 0) return null
        val c = try { cached(index) } catch (e: Throwable) { return null }
        val full = boxes.getOrNull(index) ?: return null
        // A cropped page renders from its crop origin instead of the page corner.
        val box = PageBox(originX ?: full.x0, originY ?: full.y0, full.w, full.h)
        val bmp = try { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) } catch (e: OutOfMemoryError) { return null }
        bmp.eraseColor(Color.WHITE)
        val ctm = Matrix(scale, 0f, 0f, scale, -box.x0 * scale, -box.y0 * scale)
        val dev = AndroidDrawDevice(bmp, px, py, false)
        try {
            if (c.list != null) c.list.run(dev, ctm, cookie) else c.page.run(dev, ctm, cookie)
            dev.close()
        } catch (e: Throwable) {
            dev.destroy()
            bmp.recycle()
            return null
        }
        dev.destroy()
        return bmp
    }

    suspend fun renderThumb(index: Int, width: Int): Bitmap? = withContext(MuThread.dispatcher) {
        val box = boxes.getOrNull(index) ?: return@withContext null
        val scale = width / box.w
        renderBlocking(index, scale, 0, 0, width, (box.h * scale).toInt().coerceAtLeast(1), null)
    }

    suspend fun outline(): List<OutlineNode> = withContext(MuThread.dispatcher) {
        val raw: Array<Outline>? = try { doc.loadOutline() } catch (e: Throwable) { null }
        var budget = 5000
        fun convert(items: Array<Outline>?, depth: Int): List<OutlineNode> {
            if (items == null || depth > 12) return emptyList()
            val out = ArrayList<OutlineNode>()
            for (o in items) {
                if (budget-- <= 0) break
                val page = try { doc.pageNumberFromLocation(doc.resolveLink(o)) } catch (e: Throwable) { -1 }
                out += OutlineNode(o.title?.trim().orEmpty().ifEmpty { "Untitled" }, page, depth, convert(o.down, depth + 1))
            }
            return out
        }
        convert(raw, 0)
    }

    // ---------------------------------------------------------------- text selection

    /**
     * The word under a page-space point, or null when there is no text there (e.g. a scanned
     * page without an OCR layer, or white space between paragraphs).
     */
    suspend fun wordAt(index: Int, x: Float, y: Float): TextSelection? = withContext(MuThread.dispatcher) {
        if (index !in 0 until pageCount) return@withContext null
        try {
            val st = text(index)
            val a = Point(x, y); val b = Point(x, y)
            val q = st.snapSelection(a, b, StructuredText.SELECT_WORDS) ?: return@withContext null
            val tol = 4f
            val x0 = minOf(q.ul_x, q.ll_x) - tol; val x1 = maxOf(q.ur_x, q.lr_x) + tol
            val y0 = minOf(q.ul_y, q.ur_y) - tol; val y1 = maxOf(q.ll_y, q.lr_y) + tol
            if (x < x0 || x > x1 || y < y0 || y > y1 || x1 - x0 <= 2 * tol) return@withContext null
            buildSelection(st, index, a.x, a.y, b.x, b.y)
        } catch (e: Throwable) { null }
    }

    /** Text between two page-space points (reading order). Optionally snapped to whole words. */
    suspend fun selectRange(index: Int, ax: Float, ay: Float, bx: Float, by: Float, words: Boolean): TextSelection? =
        withContext(MuThread.dispatcher) {
            if (index !in 0 until pageCount) return@withContext null
            try {
                val st = text(index)
                val a = Point(ax, ay); val b = Point(bx, by)
                if (words) st.snapSelection(a, b, StructuredText.SELECT_WORDS)
                buildSelection(st, index, a.x, a.y, b.x, b.y)
            } catch (e: Throwable) { null }
        }

    private fun buildSelection(st: StructuredText, index: Int, ax: Float, ay: Float, bx: Float, by: Float): TextSelection? {
        val a = Point(ax, ay); val b = Point(bx, by)
        val quads = st.highlight(a, b)?.map { quadArray(it) } ?: emptyList()
        if (quads.isEmpty()) return null
        val txt = st.copy(a, b) ?: ""
        return TextSelection(index, quads, txt.replace(Regex("\\s+"), " ").trim(), ax, ay, bx, by)
    }

    /**
     * Finds [text] on or near [nearPage]; used to re-attach EPUB highlights after a re-flow.
     */
    suspend fun locateText(text: String, nearPage: Int, radius: Int = 2): Pair<Int, List<FloatArray>>? =
        withContext(MuThread.dispatcher) {
            val needle = text.take(400)
            if (needle.isBlank()) return@withContext null
            val order = ArrayList<Int>()
            order += nearPage
            for (d in 1..radius) { order += nearPage + d; order += nearPage - d }
            for (p in order) {
                if (p !in 0 until pageCount) continue
                val hits = try { cached(p).page.search(needle) } catch (e: Throwable) { null } ?: continue
                val first = hits.firstOrNull() ?: continue
                return@withContext Pair(p, first.map { quadArray(it) })
            }
            null
        }

    /** Link under a page-space point: an internal page number, or an external URI. */
    suspend fun linkAt(index: Int, x: Float, y: Float): Pair<Int?, String?>? = withContext(MuThread.dispatcher) {
        if (index !in 0 until pageCount) return@withContext null
        val links = try { cached(index).page.links } catch (e: Throwable) { null } ?: return@withContext null
        val hit = links.firstOrNull { l ->
            val b = l.bounds
            x >= b.x0 && x <= b.x1 && y >= b.y0 && y <= b.y1
        } ?: return@withContext null
        val uri = hit.uri ?: return@withContext null
        if (hit.isExternal) Pair(null, uri)
        else Pair(try { doc.pageNumberFromLocation(doc.resolveLink(hit)) } catch (e: Throwable) { null }, null)
    }

    suspend fun title(): String? = withContext(MuThread.dispatcher) {
        try { doc.getMetaData(Document.META_INFO_TITLE)?.takeIf { it.isNotBlank() } } catch (e: Throwable) { null }
    }

    /** Searches a single page. Returns hits with a short text snippet for each. */
    suspend fun searchPage(index: Int, needle: String): List<SearchHit> = withContext(MuThread.dispatcher) {
        if (index !in 0 until pageCount) return@withContext emptyList()
        val page = try { cached(index).page } catch (e: Throwable) { return@withContext emptyList() }
        val quadsPerHit = try { page.search(needle) } catch (e: Throwable) { null } ?: return@withContext emptyList()
        if (quadsPerHit.isEmpty()) return@withContext emptyList()
        val text = try {
            val st = page.toStructuredText()
            val t = st.asText() ?: ""
            st.destroy()
            t.replace('\n', ' ').replace(Regex("\\s+"), " ")
        } catch (e: Throwable) { "" }
        val starts = ArrayList<Int>()
        var from = 0
        while (true) {
            val k = text.indexOf(needle, from, ignoreCase = true)
            if (k < 0) break
            starts += k
            from = k + maxOf(1, needle.length)
        }
        quadsPerHit.mapIndexed { i, quads ->
            val qs = quads.map { q -> floatArrayOf(q.ul_x, q.ul_y, q.ur_x, q.ur_y, q.ll_x, q.ll_y, q.lr_x, q.lr_y) }
            val s = starts.getOrNull(i) ?: starts.firstOrNull()
            if (s != null) {
                val a = (s - 48).coerceAtLeast(0)
                val b = (s + needle.length + 64).coerceAtMost(text.length)
                val prefix = if (a > 0) "…" else ""
                val snippet = prefix + text.substring(a, b) + if (b < text.length) "…" else ""
                SearchHit(index, i, qs, snippet, prefix.length + (s - a), needle.length)
            } else {
                SearchHit(index, i, qs, "", 0, 0)
            }
        }
    }

    /**
     * Writes a copy of the PDF with the app's ink merged in as standard PDF ink annotations.
     * The original file is never modified.
     */
    suspend fun exportWithInk(dest: File, inkByPage: Map<Int, List<Stroke>>, crops: Map<Int, FloatArray> = emptyMap()) = withContext(MuThread.dispatcher) {
        require(isPdf) { "Only PDF documents can be exported with annotations" }
        val copy = Document.openDocument(path)
        try {
            val pdf = copy.asPDF() ?: error("Not a PDF")
            for ((pageIndex, strokes) in inkByPage) {
                if (strokes.isEmpty() || pageIndex !in 0 until pdf.countPages()) continue
                val page = pdf.loadPage(pageIndex) as PDFPage
                for (s in strokes) {
                    if (!s.kind.isInk) continue
                    val annot = page.createAnnotation(PDFAnnotation.TYPE_INK)
                    val c = s.color
                    annot.setColor(floatArrayOf(Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f))
                    annot.setOpacity(if (s.kind == ToolKind.HIGHLIGHTER) 0.45f * Color.alpha(c) / 255f else Color.alpha(c) / 255f)
                    annot.setBorderWidth(if (s.kind == ToolKind.PEN) s.width * s.averagePressureFactor() else s.width)
                    val pts = s.points
                    val n = pts.size / 3
                    val arr = Array(n) { i -> Point(pts[i * 3], pts[i * 3 + 1]) }
                    annot.setInkList(arrayOf(arr))
                    annot.update()
                }
                page.update()
                page.destroy()
            }
            // Crops become the pages' CropBox, so every PDF reader shows them.
            for ((pageIndex, m) in crops) {
                if (pageIndex !in 0 until pdf.countPages() || m.size < 4) continue
                val page = pdf.loadPage(pageIndex) as PDFPage
                val b = page.bounds
                val w = b.x1 - b.x0; val h = b.y1 - b.y0
                page.setCropBox(Rect(b.x0 + m[0] * w, b.y0 + m[1] * h, b.x1 - m[2] * w, b.y1 - m[3] * h))
                page.destroy()
            }
            dest.parentFile?.mkdirs()
            pdf.save(dest.absolutePath, "garbage,compress")
            if (pdf !== copy) pdf.destroy()
        } finally {
            copy.destroy()
        }
    }

    suspend fun close() = withContext(MuThread.dispatcher) {
        textCache.evictAll()
        pageCache.evictAll()
        doc.destroy()
    }

    companion object {
        /** Opens a document; for reflowable formats [layout] is applied before counting pages. */
        suspend fun open(path: String, layout: ReflowLayout?): MuDoc = withContext(MuThread.dispatcher) {
            val d = Document.openDocument(path)
            val m = MuDoc(path, d)
            if (m.reflowable && layout != null) d.layout(layout.width, layout.height, layout.em)
            m.initPages()
            m
        }
    }
}
