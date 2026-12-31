package app.margin.reader.reader

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.RectF
import androidx.compose.ui.unit.IntRect
import app.margin.reader.data.HighlightStore
import app.margin.reader.data.plain
import app.margin.reader.data.TextHighlight
import app.margin.reader.data.Citations
import app.margin.reader.data.CiteStyle
import app.margin.reader.data.QuotesFile
import app.margin.reader.data.Rich
import app.margin.reader.data.SourceInfo
import app.margin.reader.pdf.TextSelection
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
import app.margin.reader.pdf.PageBox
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

enum class PanelTab { CONTENTS, BOOKMARKS, NOTES, SEARCH, PAGES }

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

    // Text-marker highlights & notes
    val highlights = mutableStateListOf<TextHighlight>()
    private val highlightStore = HighlightStore(Library.notesFile(initial.id))
    var selection by mutableStateOf<TextSelection?>(null)
        private set
    var selectionFinal by mutableStateOf(false)
        private set
    var activeHighlightId by mutableStateOf<String?>(null)
        private set
    /** Where the selection toolbar / highlight popup should point (view pixels). */
    var overlayAnchor by mutableStateOf<IntRect?>(null)
        private set
    /** Highlight whose note editor is open. */
    var noteEditorFor by mutableStateOf<String?>(null)
    /** Highlight to reveal once the document is open (deep links from the Notes view or shared notes). */
    var pendingFocusId: String? = null

    val activeHighlight: TextHighlight? get() = highlights.firstOrNull { it.id == activeHighlightId }

    private val thumbCache = LruCache<Int, ImageBitmap>(120)
    private var saveJob: Job? = null

    val isEpub get() = entry.format == BookFormat.EPUB
    val bookmarkedPages: Set<Int> get() = meta.bookmarks.map { it.page }.toSet()
    val isBookmarked get() = page in bookmarkedPages

    // Tool wheel at the pen tip (view pixels); null = closed.
    var wheelAt by mutableStateOf<androidx.compose.ui.geometry.Offset?>(null)

    /** Notes and the page side by side. */
    /** The notes dock at the bottom of the page: open or fully closed, and Half or Tall. */
    var notesWorkspace by mutableStateOf(false)
    var notesTall by mutableStateOf(false)

    /** Opens the notes dock on a mark you tapped on the page, with its card selected. */
    fun openNotesFor(id: String) {
        val h = highlights.firstOrNull { it.id == id } ?: return
        panelOpen = false
        notesWorkspace = true
        activeHighlightId = h.id
        view.activeHighlightId = h.id
        popupHiddenFor = h.id
    }

    /** A mark shown in the dock keeps its ring on the page but not its popup, until tapped again. */
    var popupHiddenFor by mutableStateOf<String?>(null)

    /** After a jump (link, outline, note, search, scrubber): where you were, for the Back chip. */
    var backPage by mutableStateOf<Int?>(null)
        private set
    private var jumpTarget = -1

    init {
        view.tools = tools
        view.penButtonWheel = Prefs.penButtonWheel(context)
        view.marginBadges = Prefs.marginBadges(context)
    }

    fun setPenButtonWheel(on: Boolean) { Prefs.setPenButtonWheel(context, on); view.penButtonWheel = on }
    var marginBadges by mutableStateOf(Prefs.marginBadges(context))
        private set
    fun showMarginBadges(on: Boolean) { marginBadges = on; Prefs.setMarginBadges(context, on); view.marginBadges = on }

    /** Remember where we jump from, so a Back chip can return there. */
    private fun noteJump(to: Int) {
        if (to < 0 || kotlin.math.abs(to - page) <= 1) return
        backPage = page
        jumpTarget = to
    }

    fun goBack() {
        val b = backPage ?: return
        val here = page
        backPage = here
        jumpTarget = b
        view.goToPage(b, animate = false)
    }

    fun dismissBack() { backPage = null; jumpTarget = -1 }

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
            view.setDocument(d, store, start, m.continuous, croppedBoxes(d.boxes))
            view.bookmarkedPages = bookmarkedPages
            annotatedPages = store.annotatedPages()
            refreshUndo()
            loading = false

            Library.updateEntry(entry.id) { it.copy(lastOpenedAt = System.currentTimeMillis(), pageCount = d.pageCount) }

            highlights.clear()
            highlights.addAll(withContext(Dispatchers.IO) { highlightStore.load() })
            if (isEpub) relocateHighlights()
            pushHighlights()
            pendingFocusId?.let { id -> pendingFocusId = null; delay(150); focusHighlight(id) }

            outline = d.outline()
            flatOutline = flatten(outline)
            if (isEpub) refreshBookmarkPages()
            // Real page sizes, measured in the background so the first page shows immediately.
            if (!d.reflowable) d.measureAllPages { boxes -> view.updateBoxes(croppedBoxes(boxes)) }
            // Passages saved before every one of them could be quoted don't know their half of a double page yet
            if (!isEpub && highlights.any { it.startsRight == null }) {
                for (i in highlights.indices) if (highlights[i].startsRight == null) highlights[i] = withSides(highlights[i])
                saveHighlights()
            }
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
        val annotated = (store?.totalStrokes() ?: 0) > 0 || highlights.isNotEmpty()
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

    override fun onPageChanged(page: Int) {
        this.page = page
        // Reading on past the jump target retires the Back chip.
        if (backPage != null && jumpTarget >= 0 && kotlin.math.abs(page - jumpTarget) > 2) dismissBack()
    }

    override fun onLinkJump(page: Int) = noteJump(page)

    override fun onToolWheel(x: Float, y: Float) {
        wheelAt = androidx.compose.ui.geometry.Offset(x, y)
    }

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

    override fun onSelectionChanged(selection: TextSelection?, final: Boolean) {
        this.selection = selection
        selectionFinal = final
        if (selection != null) activeHighlightId = null
    }

    override fun onTextMarked(selection: TextSelection) {
        createHighlight(selection, noteColor, openNote = false)
    }

    /** The category colour last used for a mark; Note and Link use it too. */
    private var lastMarkColor by mutableStateOf<Int?>(null)
    val noteColor: Int
        get() = lastMarkColor?.takeIf { app.margin.reader.data.Categories.forColour(it) != null }
            ?: app.margin.reader.data.Categories.list.firstOrNull()?.color ?: tools.textColor

    /** Marks the selected passage with a category colour, optionally opening the note editor under it. */
    fun markSelection(sel: TextSelection, color: Int, openNote: Boolean) {
        lastMarkColor = color
        // The same passage twice would be the same quotation twice, so a saved one only changes
        highlights.firstOrNull { it.page == sel.page && it.text == sel.text }?.let { old ->
            view.clearSelection()
            if (openNote) { focusHighlight(old.id); noteEditorFor = old.id } else setHighlightColor(old.id, color)
            return
        }
        createHighlight(sel, color, openNote = openNote)
    }

    override fun onHighlightTapped(id: String?) {
        popupHiddenFor = null
        activeHighlightId = id
    }

    override fun onOverlayAnchor(rect: RectF?) {
        overlayAnchor = rect?.let { IntRect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt()) }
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

    fun setPageTint(t: PageTint?) {
        if (view.pageTint != t) view.pageTint = t
    }

    fun setContinuous(value: Boolean) {
        meta = meta.copy(continuous = value)
        view.setContinuous(value)
        scope.launch { Library.saveMeta(entry.id, meta) }
    }

    fun goTo(p: Int) { noteJump(p); view.goToPage(p, animate = false) }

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
            view.clearSelection()
            relocateHighlights()
            pushHighlights()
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
        noteJump(hit.page)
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

    // ================================================================== text highlights & notes

    /** Highlights that can be drawn in the current layout (EPUB ones are tied to a font size). */
    private fun renderable(h: TextHighlight) = !isEpub || (h.em == meta.em && h.quads.isNotEmpty())

    private fun pushHighlights() {
        view.textHighlights = highlights.filter { renderable(it) }.groupBy { it.page }
        view.activeHighlightId = activeHighlightId
    }

    private fun saveHighlights() {
        val snapshot = highlights.toList()
        val annotated = snapshot.isNotEmpty() || (ink?.totalStrokes() ?: 0) > 0
        MarginApp.appScope.launch {
            withContext(Dispatchers.IO) { highlightStore.save(snapshot) }
            Library.updateEntry(entry.id) { it.copy(annotated = annotated) }
        }
    }

    fun createHighlight(sel: TextSelection, color: Int, openNote: Boolean, then: ((TextHighlight) -> Unit)? = null) {
        scope.launch {
            val mark = doc?.markForPage(sel.page) ?: -1L
            val h = withSides(TextHighlight(
                id = UUID.randomUUID().toString(),
                page = sel.page,
                quads = sel.quads,
                text = sel.text,
                color = color,
                mark = mark,
                em = if (isEpub) meta.em else 0f,
            ))
            highlights.add(h)
            view.clearSelection()
            pushHighlights()
            saveHighlights()
            if (openNote) {
                activeHighlightId = h.id
                view.activeHighlightId = h.id
                noteEditorFor = h.id
            }
            then?.invoke(h)
        }
    }

    private fun updateHighlight(id: String, block: (TextHighlight) -> TextHighlight) {
        val i = highlights.indexOfFirst { it.id == id }
        if (i < 0) return
        highlights[i] = block(highlights[i]).copy(updatedAt = System.currentTimeMillis())
        pushHighlights()
        saveHighlights()
    }

    fun setHighlightColor(id: String, color: Int) = updateHighlight(id) { it.copy(color = color) }

    fun setHighlightNote(id: String, note: String) = updateHighlight(id) { it.copy(note = note.trim()) }

    // ---------------------------------------------------------------- quotations

    /** The dock's Quotes list instead of all notes; the source and export sheets. */
    var quotesTab by mutableStateOf(false)
    var sourceOpen by mutableStateOf(false)
    var quoteExportOpen by mutableStateOf(false)
    /** The passage just saved with Quote, for the message with its citation. The flag tells whether it is new and can be undone. */
    var quoteSaved by mutableStateOf<Pair<String, Boolean>?>(null)
    var citeStyle by mutableStateOf(Prefs.citeStyle(context))
        private set
    val source: SourceInfo get() = meta.source ?: SourceInfo()

    fun chooseCiteStyle(s: CiteStyle) { citeStyle = s; Prefs.setCiteStyle(context, s) }

    fun setSource(s: SourceInfo) {
        meta = meta.copy(source = s)
        val m = meta
        MarginApp.appScope.launch { Library.saveMeta(entry.id, m) }
    }

    private fun withSides(h: TextHighlight): TextHighlight {
        val box = doc?.boxes?.getOrNull(h.page) ?: return h
        return h.withSides(box.x0, box.w)
    }

    /** Saves the selected passage and shows its citation. A passage that is already saved keeps its category and note. */
    fun quoteSelection(sel: TextSelection) {
        val old = highlights.firstOrNull { it.page == sel.page && it.text == sel.text }
        if (old != null) { view.clearSelection(); quoteSaved = old.id to false; return }
        createHighlight(sel, noteColor, openNote = false) { h -> quoteSaved = h.id to true }
    }

    fun setQuoteText(id: String, text: String) = updateHighlight(id) { it.copy(quoteText = text.trim().takeIf { t -> t != QuotesFile.joinDivided(it.text) }.orEmpty()) }
    fun setQuotePage(id: String, page: String) = updateHighlight(id) { it.copy(quotePage = page.trim().takeIf { p -> p != it.copy(quotePage = "").printedPage(source) }.orEmpty()) }
    fun undoQuote() {
        val (id, new) = quoteSaved ?: return
        if (new) deleteHighlight(id)
        quoteSaved = null
    }
    fun citationFor(h: TextHighlight): Rich = Citations.inText(source, h.printedPage(source), citeStyle)
    /** The citation for exported notes; empty while the source has no details yet. */
    private fun exportCitation(h: TextHighlight): String = if (source.named) citationFor(h).plain else ""

    /** Removes a highlight and returns it so the UI can offer Undo. */
    fun deleteHighlight(id: String): TextHighlight? {
        val h = highlights.firstOrNull { it.id == id } ?: return null
        highlights.remove(h)
        if (activeHighlightId == id) dismissPopup()
        pushHighlights()
        saveHighlights()
        return h
    }

    fun restoreHighlight(h: TextHighlight) {
        if (highlights.any { it.id == h.id }) return
        highlights.add(h)
        pushHighlights()
        saveHighlights()
    }

    fun dismissPopup() {
        activeHighlightId = null
        view.activeHighlightId = null
    }

    fun clearSelection() = view.clearSelection()

    /** The "hyperlink" from the Notes view back into the document. */
    fun focusHighlight(id: String) {
        val h = highlights.firstOrNull { it.id == id } ?: return
        noteJump(h.page)
        if (renderable(h)) {
            view.focusHighlight(h)
            activeHighlightId = h.id
        } else {
            // EPUB highlight made at another text size and not found: go to its place.
            scope.launch {
                val p = if (h.mark != -1L) doc?.pageForMark(h.mark) ?: h.page else h.page
                view.goToPage(p)
            }
        }
    }

    fun copyText(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(entry.title, text))
    }

    fun searchFor(text: String) {
        view.clearSelection()
        searchQuery = text.take(80)
        panelTab = PanelTab.SEARCH
        panelOpen = true
        runSearch()
    }

    fun linkFor(h: TextHighlight): String = "truescribe://note/${entry.id}/${h.id}"

    fun sortedHighlights(): List<TextHighlight> = highlights.sortedWith(compareBy({ it.page }, { it.top }))

    /** Tag of a highlight: the name of the text-marker preset with its colour, if any. */
    fun tagFor(h: TextHighlight): String = app.margin.reader.data.Categories.nameFor(h.color)

    enum class NotesFormat(val label: String) { MARKDOWN("Markdown"), CSV("CSV (spreadsheet)"), ANKI("Anki flashcards") }

    /** Exports notes as Markdown, CSV or an Anki import file (tab separated: passage, note, tags). */
    fun exportNotes(list: List<TextHighlight>, format: NotesFormat) {
        if (list.isEmpty()) return
        if (format == NotesFormat.MARKDOWN) { shareText(markdownFor(list), "text/plain"); return }
        fun csv(v: String) = "\"" + v.replace("\"", "\"\"") + "\""
        fun tsv(v: String) = v.replace('\t', ' ').replace("\r", "").replace("\n", "<br>")
        val body = when (format) {
            NotesFormat.CSV -> buildString {
                append("page,chapter,tag,passage,note,link,citation\n")
                for (h in list) {
                    append(h.page + 1).append(',').append(csv(chapterFor(h.page)?.title ?: "")).append(',')
                        .append(csv(tagFor(h))).append(',').append(csv(h.text)).append(',')
                        .append(csv(h.note)).append(',').append(csv(linkFor(h))).append(',').append(csv(exportCitation(h))).append('\n')
                }
            }
            else -> buildString {
                append("#separator:tab\n#html:true\n#tags column:3\n")
                val deck = entry.title.replace(Regex("[^A-Za-z0-9]+"), "_").trim('_').take(40)
                for (h in list) {
                    val front = tsv(h.text)
                    val back = tsv(h.note.ifBlank { "" }) + "<br><small>${tsv(entry.title)} · p. ${h.page + 1}${exportCitation(h).let { if (it.isEmpty()) "" else " · ${tsv(it)}" }}</small>"
                    val tags = listOf(deck, tagFor(h).replace(' ', '_')).filter { it.isNotBlank() }.joinToString(" ")
                    append(front).append('\t').append(back).append('\t').append(tags).append('\n')
                }
            }
        }
        val ext = if (format == NotesFormat.CSV) "csv" else "txt"
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val f = File(dir, entry.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60) + " notes." + ext)
        f.writeText(body)
        Export.share(context, f, if (format == NotesFormat.CSV) "text/csv" else "text/plain")
    }

    private fun shareText(text: String, mime: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_SUBJECT, "${entry.title} — notes")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Opens a dictionary or web definition for the selected word or phrase. */
    fun define(text: String) {
        view.clearSelection()
        val q = text.trim().take(80)
        val i = Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, "define $q").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { context.startActivity(i) } catch (_: Exception) {
            try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode("define $q"))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        }
    }

    /** Marks the selection (so the link has something to land on) and copies a truescribe:// link to it. */
    fun copyLinkTo(sel: TextSelection) {
        val existing = highlights.firstOrNull { h -> h.page == sel.page && h.text == sel.text }
        if (existing != null) { copyText(linkFor(existing)); view.clearSelection(); return }
        createHighlight(sel, noteColor, openNote = false) { h -> copyText(linkFor(h)) }
    }

    private fun markdownFor(list: List<TextHighlight>): String = buildString {
        append("# ").append(entry.title).append(" — notes\n\n")
        for (h in list) {
            val chapter = chapterFor(h.page)?.title
            append("> ").append(h.text).append(exportCitation(h).let { if (it.isEmpty()) "" else " $it" }).append("\n\n")
            if (h.hasNote) append(h.note).append("\n\n")
            val tag = tagFor(h)
            append("[Page ${h.page + 1}${if (chapter != null) " · $chapter" else ""}](${linkFor(h)})")
            if (tag.isNotBlank()) append("  `").append(tag).append('`')
            append("\n\n---\n\n")
        }
    }

    /** All notes as Markdown, each with a truescribe:// link back to its passage. */
    fun shareNotes(onlyWithNotes: Boolean) {
        val list = sortedHighlights().filter { !onlyWithNotes || it.hasNote }
        if (list.isEmpty()) return
        shareText(markdownFor(list), "text/plain")
    }

    /** EPUB: re-attach highlights made at another font size by finding their text again. */
    private suspend fun relocateHighlights() {
        val d = doc ?: return
        val em = meta.em
        var changed = false
        for (i in highlights.indices) {
            val h = highlights[i]
            if (h.em == em) continue
            val near = if (h.mark != -1L) d.pageForMark(h.mark).takeIf { it >= 0 } ?: h.page else h.page
            val found = d.locateText(h.text, near) ?: continue
            highlights[i] = h.copy(page = found.first, quads = found.second, em = em)
            changed = true
        }
        if (changed) saveHighlights()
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

    // ================================================================== page cropping

    var cropOpen by mutableStateOf(false)
    val canCrop: Boolean get() = !isEpub && doc != null

    /** Page boxes as the reader shows them: each page shrunk by its crop. */
    private fun croppedBoxes(raw: Array<PageBox>, crops: Map<Int, FloatArray> = meta.crops): Array<PageBox> {
        if (isEpub || crops.isEmpty()) return raw
        return Array(raw.size) { i ->
            val b = raw[i]
            val m = crops[i]
            if (m == null) b
            else PageBox(b.x0 + m[0] * b.w, b.y0 + m[1] * b.h, (b.w * (1f - m[0] - m[2])).coerceAtLeast(1f), (b.h * (1f - m[1] - m[3])).coerceAtLeast(1f))
        }
    }

    /** Replaces all crops at once (the crop editor's Apply) and returns the previous set for Undo. */
    fun applyCrops(newCrops: Map<Int, FloatArray>): Map<Int, FloatArray> {
        val d = doc ?: return emptyMap()
        val previous = meta.crops
        meta = meta.copy(crops = newCrops.filterValues { m -> m.any { it > 0.0005f } })
        view.updateBoxes(croppedBoxes(d.boxes), goTo = page, contentChanged = true)
        val m = meta
        scope.launch { Library.saveMeta(entry.id, m) }
        return previous
    }

    /** Renders an uncropped page for the crop editor. */
    suspend fun renderPage(p: Int, widthPx: Int): ImageBitmap? = doc?.renderThumb(p, widthPx)?.asImageBitmap()

    /**
     * Margins (l, t, r, b as fractions) that hug the page's ink. Works for text and scanned pages
     * alike because it looks at the rendered pixels.
     */
    suspend fun contentMargins(p: Int): FloatArray? {
        val bmp = doc?.renderThumb(p, 260) ?: return null
        return withContext(Dispatchers.Default) {
            val w = bmp.width
            val h = bmp.height
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val c = px[y * w + x]
                    val lum = (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
                    if (lum < 225) {
                        if (x < x0) x0 = x
                        if (x > x1) x1 = x
                        if (y < y0) y0 = y
                        if (y > y1) y1 = y
                    }
                }
            }
            bmp.recycle()
            if (x1 < 0) null
            else {
                val pad = 0.015f
                floatArrayOf(
                    (x0.toFloat() / w - pad).coerceIn(0f, 0.45f),
                    (y0.toFloat() / h - pad).coerceIn(0f, 0.45f),
                    (1f - (x1 + 1f) / w - pad).coerceIn(0f, 0.45f),
                    (1f - (y1 + 1f) / h - pad).coerceIn(0f, 0.45f),
                )
            }
        }
    }

    // ================================================================== export

    suspend fun exportAnnotated(): File {
        val store = ink
        if (store != null && store.dirty) { val snap = store.snapshot(); withContext(Dispatchers.IO) { store.save(snap) } }
        return Export.annotatedPdf(context, entry, doc, store, meta.crops)
    }
}
