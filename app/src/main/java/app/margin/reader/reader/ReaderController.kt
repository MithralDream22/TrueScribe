package app.margin.reader.reader

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.margin.reader.MarginApp
import app.margin.reader.data.BookEntry
import app.margin.reader.data.BookFormat
import app.margin.reader.data.Bookmark
import app.margin.reader.data.DocMeta
import app.margin.reader.data.Export
import app.margin.reader.data.InkStore
import app.margin.reader.data.Library
import app.margin.reader.data.Prefs
import app.margin.reader.pdf.MuDoc
import app.margin.reader.pdf.OutlineNode
import app.margin.reader.pdf.ReflowLayout
import app.margin.reader.pdf.SearchHit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class PanelTab { CONTENTS, BOOKMARKS, SEARCH, PAGES }

/**
 * State and actions for one open document. Owns the [ReaderView], the MuPDF document and the ink.
 */
class ReaderController(private val context: Context, initial: BookEntry) : ReaderView.Listener {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val view = ReaderView(context).also { it.listener = this }

    var entry by mutableStateOf(initial)
        private set
    private var doc: MuDoc? = null
    private var ink: InkStore? = null

    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var meta by mutableStateOf(DocMeta())
        private set

    var page by mutableIntStateOf(0)
        private set
    var pageCount by mutableIntStateOf(0)
        private set
    var chromeVisible by mutableStateOf(true)
    var panelOpen by mutableStateOf(false)
    var panelTab by mutableStateOf(PanelTab.CONTENTS)

    var tools by mutableStateOf(Prefs.loadTools(context))
        private set
    var darkPages by mutableStateOf(Prefs.darkPages(context))
        private set
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set
    var annotatedPages by mutableStateOf<Set<Int>>(emptySet())
        private set

    var outline by mutableStateOf<List<OutlineNode>>(emptyList())
        private set
    private var flatOutline: List<OutlineNode> = emptyList()

    // Search
    var searchQuery by mutableStateOf("")
    val searchResults = mutableStateListOf<SearchHit>()
    var searching by mutableStateOf(false)
        private set
    var searchProgress by mutableFloatStateOf(0f)
        private set
    var activeHit by mutableIntStateOf(-1)
        private set
    private var searchJob: Job? = null
    private val hitsByPage = HashMap<Int, MutableList<FloatArray>>()

    private val thumbCache = LruCache<Int, ImageBitmap>(120)
    private var saveJob: Job? = null

    val isEpub get() = entry.format == BookFormat.EPUB
    val bookmarkedPages: Set<Int> get() = meta.bookmarks.map { it.page }.toSet()
    val isBookmarked get() = page in bookmarkedPages

    init {
        view.tools = tools
        view.darkPages = darkPages
    }

    // ================================================================== lifecycle

    fun open() = scope.launch {
        try {
            val m = Library.loadMeta(entry.id)
            meta = m
            val file = Library.bookFile(entry)
            val layout = if (isEpub) epubLayout(m) else null
            val d = MuDoc.open(file.absolutePath, layout)
            doc = d
            val store = InkStore(Library.inkFile(entry, m.em))
            withContext(Dispatchers.IO) { store.load() }
            ink = store

            var start = m.lastPage
            if (isEpub && m.positionMark != -1L) d.pageForMark(m.positionMark).let { if (it >= 0) start = it }
            start = start.coerceIn(0, maxOf(0, d.pageCount - 1))
            pageCount = d.pageCount
            page = start
            view.setDocument(d, store, start, m.continuous)
            view.bookmarkedPages = bookmarkedPages
            annotatedPages = store.annotatedPages()
            refreshUndo()
            loading = false

            Library.updateEntry(entry.id) { it.copy(lastOpenedAt = System.currentTimeMillis(), pageCount = d.pageCount) }

            outline = d.outline()
            flatOutline = flatten(outline)
            if (isEpub) refreshBookmarkPages()
            // Real page sizes, measured in the background so the first page shows immediately.
            if (!d.reflowable) d.measureAllPages { boxes -> view.updateBoxes(boxes) }
        } catch (e: Throwable) {
            error = e.message ?: "This document could not be opened"
            loading = false
        }
    }

    private fun epubLayout(m: DocMeta): ReflowLayout {
        val dm = context.resources.displayMetrics
        val aspect = if (m.layoutAspect > 0f) m.layoutAspect
        else maxOf(dm.heightPixels, dm.widthPixels).toFloat() / minOf(dm.heightPixels, dm.widthPixels)
        if (m.layoutAspect <= 0f) meta = m.copy(layoutAspect = aspect)
        val w = Library.EPUB_LAYOUT_WIDTH
        return ReflowLayout(w, w * aspect, m.em)
    }

    /** Writes everything; safe to call often (e.g. when the app goes to the background). */
    fun flush() {
        val store = ink
        val snapshot = if (store != null && store.dirty) store.snapshot() else null
        val e = entry
        val d = doc
        val p = page
        val annotated = (store?.totalStrokes() ?: 0) > 0
        MarginApp.appScope.launch {
            val mark = d?.markForPage(p) ?: -1L
            val m = meta.copy(lastPage = p, positionMark = mark)
            meta = m
            Library.saveMeta(e.id, m)
            if (snapshot != null && store != null) withContext(Dispatchers.IO) { store.save(snapshot) }
            Library.updateEntry(e.id) { it.copy(lastPage = p, annotated = annotated, lastOpenedAt = System.currentTimeMillis()) }
        }
    }

    fun close() {
        searchJob?.cancel()
        flush()
        val d = doc
        doc = null
        scope.cancel()
        if (d != null) MarginApp.appScope.launch { delay(400); d.close() }
    }

    // ================================================================== ReaderView.Listener

    override fun onPageChanged(page: Int) { this.page = page }

    override fun onCenterTap() { chromeVisible = !chromeVisible }

    override fun onInkChanged() {
        refreshUndo()
        annotatedPages = ink?.annotatedPages() ?: emptySet()
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(1500)
            val store = ink ?: return@launch
            val snap = store.snapshot()
            withContext(Dispatchers.IO) { store.save(snap) }
        }
    }

    override fun onExternalLink(uri: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {}
    }

    private fun refreshUndo() {
        canUndo = ink?.canUndo == true
        canRedo = ink?.canRedo == true
    }

    // ================================================================== tools & view options

    fun updateTools(t: ToolConfig) {
        tools = t
        view.tools = t
        Prefs.saveTools(context, t)
    }

    /** Removes every stroke on the current page (one undo step). */
    fun clearPage() {
        val store = ink ?: return
        val strokes = store.strokes(page).toList()
        if (strokes.isEmpty()) return
        store.remove(page, strokes)
        view.invalidate()
        onInkChanged()
    }

    fun hasInkOnPage() = page in annotatedPages

    fun undo() { view.undo() }
    fun redo() { view.redo() }

    fun toggleDarkPages() {
        darkPages = !darkPages
        view.darkPages = darkPages
        Prefs.setDarkPages(context, darkPages)
    }

    fun setContinuous(value: Boolean) {
        meta = meta.copy(continuous = value)
        view.setContinuous(value)
        scope.launch { Library.saveMeta(entry.id, meta) }
    }

    fun goTo(p: Int) = view.goToPage(p, animate = false)

    /** EPUB only: re-flow at a new font size. Ink is kept per font size. */
    fun setFontSize(em: Float) {
        val d = doc ?: return
        if (!isEpub || em == meta.em) return
        scope.launch {
            ink?.let { s -> if (s.dirty) { val snap = s.snapshot(); withContext(Dispatchers.IO) { s.save(snap) } } }
            meta = meta.copy(em = em)
            val newPage = d.relayout(epubLayout(meta), page)
            val store = InkStore(Library.inkFile(entry, em))
            withContext(Dispatchers.IO) { store.load() }
            ink = store
            view.setInkStore(store)
            pageCount = d.pageCount
            thumbCache.evictAll()
            view.updateBoxes(d.boxes, goTo = newPage, contentChanged = true)
            page = newPage
            annotatedPages = store.annotatedPages()
            refreshUndo()
            outline = d.outline()
            flatOutline = flatten(outline)
            refreshBookmarkPages()
            if (searchQuery.isNotBlank()) runSearch()
            Library.saveMeta(entry.id, meta)
        }
    }

    // ================================================================== outline helpers

    private fun flatten(nodes: List<OutlineNode>): List<OutlineNode> {
        val out = ArrayList<OutlineNode>()
        fun walk(list: List<OutlineNode>) { for (n in list) { out += n; walk(n.children) } }
        walk(nodes)
        return out
    }

    /** The deepest outline entry that starts at or before [page]. */
    fun chapterFor(page: Int): OutlineNode? {
        var best: OutlineNode? = null
        for (n in flatOutline) if (n.page in 0..page && (best == null || n.page >= best.page)) best = n
        return best
    }

    // ================================================================== bookmarks

    fun toggleBookmark() {
        val p = page
        val existing = meta.bookmarks.filter { it.page == p }
        if (existing.isNotEmpty()) {
            setBookmarks(meta.bookmarks - existing.toSet())
            return
        }
        scope.launch {
            val mark = doc?.markForPage(p) ?: -1L
            val title = chapterFor(p)?.title ?: "Page ${p + 1}"
            setBookmarks(meta.bookmarks + Bookmark(UUID.randomUUID().toString(), mark, p, title, System.currentTimeMillis()))
        }
    }

    fun renameBookmark(b: Bookmark, title: String) =
        setBookmarks(meta.bookmarks.map { if (it.id == b.id) it.copy(title = title.trim().ifEmpty { it.title }) else it })

    fun deleteBookmark(b: Bookmark) = setBookmarks(meta.bookmarks.filterNot { it.id == b.id })

    private fun setBookmarks(list: List<Bookmark>) {
        meta = meta.copy(bookmarks = list.sortedBy { it.page })
        view.bookmarkedPages = bookmarkedPages
        val m = meta
        scope.launch { Library.saveMeta(entry.id, m) }
    }

    private suspend fun refreshBookmarkPages() {
        val d = doc ?: return
        val updated = meta.bookmarks.map { b ->
            if (b.mark == -1L) b else { val p = d.pageForMark(b.mark); if (p >= 0) b.copy(page = p) else b }
        }
        setBookmarks(updated)
    }

    // ================================================================== search

    fun runSearch() {
        searchJob?.cancel()
        searchResults.clear()
        hitsByPage.clear()
        activeHit = -1
        view.setSearchHits(emptyMap(), null)
        val q = searchQuery.trim()
        val d = doc ?: return
        if (q.length < 2) { searching = false; return }
        searching = true
        searchProgress = 0f
        searchJob = scope.launch {
            val n = d.pageCount
            for (i in 0 until n) {
                val hits = d.searchPage(i, q)
                if (hits.isNotEmpty()) {
                    searchResults.addAll(hits)
                    hitsByPage.getOrPut(i) { ArrayList() }.addAll(hits.flatMap { it.quads })
                    view.setSearchHits(HashMap(hitsByPage), activeHitPair())
                    // Jump to the first hit at or after the current page automatically.
                    if (activeHit == -1 && i >= page) selectHit(searchResults.size - hits.size)
                }
                searchProgress = (i + 1f) / n
            }
            if (activeHit == -1 && searchResults.isNotEmpty()) selectHit(0)
            searching = false
        }
    }

    private fun activeHitPair(): Pair<Int, List<FloatArray>>? =
        searchResults.getOrNull(activeHit)?.let { Pair(it.page, it.quads) }

    fun selectHit(index: Int) {
        val hit = searchResults.getOrNull(index) ?: return
        activeHit = index
        view.setSearchHits(HashMap(hitsByPage), Pair(hit.page, hit.quads))
        view.focusHit(hit.page, hit.quads)
    }

    fun nextHit() { if (searchResults.isNotEmpty()) selectHit((activeHit + 1).mod(searchResults.size)) }
    fun prevHit() { if (searchResults.isNotEmpty()) selectHit((activeHit - 1).mod(searchResults.size)) }

    fun clearSearch() {
        searchJob?.cancel()
        searchQuery = ""
        searchResults.clear()
        hitsByPage.clear()
        activeHit = -1
        searching = false
        view.setSearchHits(emptyMap(), null)
    }

    // ================================================================== thumbnails

    fun cachedThumb(p: Int): ImageBitmap? = thumbCache.get(p)

    suspend fun thumb(p: Int): ImageBitmap? {
        thumbCache.get(p)?.let { return it }
        val d = doc ?: return null
        val bmp = d.renderThumb(p, 200) ?: return null
        val img = bmp.asImageBitmap()
        thumbCache.put(p, img)
        return img
    }

    fun pageAspect(p: Int): Float {
        val b = doc?.boxes?.getOrNull(p) ?: return 0.75f
        return b.w / b.h
    }

    // ================================================================== export

    suspend fun exportAnnotated(): File {
        val store = ink
        if (store != null && store.dirty) { val snap = store.snapshot(); withContext(Dispatchers.IO) { store.save(snap) } }
        return Export.annotatedPdf(context, entry, doc, store)
    }
}
