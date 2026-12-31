package app.margin.reader.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import app.margin.reader.data.TextHighlight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import app.margin.reader.data.Bookmark
import app.margin.reader.pdf.OutlineNode
import app.margin.reader.reader.FullView
import app.margin.reader.data.Categories
import app.margin.reader.reader.ReaderController
import kotlinx.coroutines.delay

// Full views take the page's place: contents (with pages and bookmarks), notes, and search.

/** Lists stay a comfortable width on a wide screen. */
private val ViewWidth = 860.dp

@Composable
private fun ViewBody(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize().background(LocalAppTheme.current.ground), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = ViewWidth).fillMaxSize()) { content() }
    }
}

private enum class ContentsPart(val label: String) { CHAPTERS("Chapters"), PAGES("Pages"), BOOKMARKS("Bookmarks") }

@Composable
fun ContentsView(ctrl: ReaderController, modifier: Modifier = Modifier) {
    var part by rememberSaveable { mutableStateOf(ContentsPart.CHAPTERS) }
    val back = { ctrl.fullView = FullView.PAGE }
    Column(modifier) {
        ViewHeader("Contents", ctrl.entry.title, "Back to the page", back) {
            IconButton(onClick = { ctrl.fullView = FullView.SEARCH }) { Icon(Ph.Search, "Search text") }
        }
        ViewBody(Modifier.weight(1f)) {
            Column {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ContentsPart.entries.forEach { p -> Chip(p.label, part == p) { part = p } }
                }
                when (part) {
                    ContentsPart.CHAPTERS -> ContentsTab(ctrl, back)
                    ContentsPart.PAGES -> PagesTab(ctrl, back)
                    ContentsPart.BOOKMARKS -> BookmarksTab(ctrl, back)
                }
            }
        }
    }
}

/** Finding text in the document: the field sits in the header, the matches below it. */
@Composable
fun SearchView(ctrl: ReaderController, modifier: Modifier = Modifier) {
    val back = { ctrl.fullView = FullView.PAGE }
    Column(modifier) {
        ViewHeader("Search", ctrl.entry.title, "Back to the page", back) {}
        ViewBody(Modifier.weight(1f)) { SearchTab(ctrl, back) }
    }
}

/** White rounded card that runs to the bottom of a full view and scrolls inside. */
@Composable
private fun ListCard(content: @Composable () -> Unit) {
    val theme = LocalAppTheme.current
    Surface(Modifier.fillMaxSize().padding(horizontal = 16.dp), shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp), color = theme.sheet, contentColor = theme.text) { content() }
}

// ====================================================================== contents

private class TocRow(val node: OutlineNode, val id: Int, val ancestors: List<Int>, val hasChildren: Boolean)

@Composable
private fun ContentsTab(ctrl: ReaderController, afterNavigate: () -> Unit) {
    val outline = ctrl.outline
    val rows = remember(outline) {
        val out = ArrayList<TocRow>()
        fun walk(list: List<OutlineNode>, ancestors: List<Int>) {
            for (n in list) {
                val id = out.size
                out += TocRow(n, id, ancestors, n.children.isNotEmpty())
                walk(n.children, ancestors + id)
            }
        }
        walk(outline, emptyList())
        out
    }
    if (rows.isEmpty()) {
        EmptyHint("This document has no table of contents.\nUse Pages or Search to find your way, and bookmark the places you return to.")
        return
    }
    // Current chapter = last entry starting at or before the current page.
    val currentId = remember(rows, ctrl.page) {
        var best: TocRow? = null
        for (r in rows) if (r.node.page in 0..ctrl.page && (best == null || r.node.page >= best.node.page)) best = r
        best?.id ?: -1
    }
    var expanded by remember(rows) {
        val initial = HashSet<Int>()
        if (rows.size <= 60) rows.filter { it.hasChildren }.forEach { initial += it.id }
        rows.getOrNull(currentId)?.ancestors?.let { initial.addAll(it) }
        mutableStateOf<Set<Int>>(initial)
    }
    val visible = rows.filter { r -> r.ancestors.all { it in expanded } }
    val listState = rememberLazyListState()
    LaunchedEffect(rows) {
        val idx = visible.indexOfFirst { it.id == currentId }
        if (idx > 2) listState.scrollToItem(idx - 2)
    }
    val nested = rows.any { it.hasChildren }
    val theme = LocalAppTheme.current
    ListCard {
        LazyColumn(state = listState, contentPadding = PaddingValues(6.dp)) {
            if (nested) item(key = "all") {
                val open = rows.filter { it.hasChildren }.all { it.id in expanded }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { expanded = if (open) rows.getOrNull(currentId)?.ancestors?.toSet() ?: emptySet() else rows.filter { it.hasChildren }.map { it.id }.toSet() }) {
                        Text(if (open) "Fold sections" else "Unfold sections")
                    }
                }
            }
            items(visible, key = { it.id }) { r ->
                val isCurrent = r.id == currentId
                val open = r.id in expanded
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (isCurrent) theme.soft else Color.Transparent)
                        .clickable(enabled = r.node.page >= 0) { ctrl.goTo(r.node.page); afterNavigate() }
                        .padding(start = ((if (nested) 0 else 14) + r.node.depth.coerceAtMost(6) * 20).dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (r.hasChildren) {
                        IconButton(onClick = { expanded = if (open) expanded - r.id else expanded + r.id }) {
                            Icon(if (open) Ph.CaretDown else Ph.CaretRight, if (open) "Fold this section" else "Unfold this section", Modifier.size(20.dp), tint = theme.muted)
                        }
                    } else if (nested) Spacer(Modifier.width(48.dp))
                    val color = if (isCurrent) theme.onSoft else theme.text
                    Text(
                        r.node.title,
                        fontSize = if (r.node.depth == 0) 17.sp else 16.sp, lineHeight = 22.sp,
                        fontWeight = if (isCurrent) FontWeight.SemiBold else null, color = color,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(vertical = 11.dp),
                    )
                    if (r.node.page >= 0) Text("${r.node.page + 1}", fontSize = 16.sp, fontWeight = if (isCurrent) FontWeight.SemiBold else null,
                        color = if (isCurrent) color else theme.muted, modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
    }
}

// ====================================================================== bookmarks

@Composable
private fun BookmarksTab(ctrl: ReaderController, afterNavigate: () -> Unit) {
    var renaming by remember { mutableStateOf<Bookmark?>(null) }
    Column {
        FilledTonalButton(onClick = { ctrl.toggleBookmark() }, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp).height(48.dp)) {
            Icon(if (ctrl.isBookmarked) Ph.BookmarkFill else Ph.Bookmark, null)
            Spacer(Modifier.width(8.dp))
            Text(if (ctrl.isBookmarked) "Remove bookmark on page ${ctrl.page + 1}" else "Bookmark page ${ctrl.page + 1}")
        }
        val marks = ctrl.meta.bookmarks
        if (marks.isEmpty()) {
            EmptyHint("No bookmarks yet.\nTap the bookmark in the top bar to keep the page you are on. It gets the name of its chapter.")
        } else {
            ListCard { LazyColumn(contentPadding = PaddingValues(6.dp)) {
                items(marks, key = { it.id }) { b ->
                    val isHere = b.page == ctrl.page
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(if (isHere) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable { ctrl.goTo(b.page); afterNavigate() }
                            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Ph.BookmarkFill, null, tint = LocalAppTheme.current.bookmark)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(b.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val chapter = ctrl.chapterFor(b.page)?.title
                            Text(
                                "Page ${b.page + 1}" + if (chapter != null && chapter != b.title) " · $chapter" else "",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { renaming = b }) { Icon(Ph.Edit, "Rename bookmark") }
                        IconButton(onClick = { ctrl.deleteBookmark(b) }) { Icon(Ph.Trash, "Delete bookmark") }
                    }
                }
            } }
        }
    }
    renaming?.let { b ->
        var text by remember(b.id) { mutableStateOf(b.title) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename bookmark") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { ctrl.renameBookmark(b, text); renaming = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
}

// ====================================================================== notes

/**
 * Every saved passage under the heading of its chapter, in reading order: category and page, your note,
 * then the passage. A tap goes to its place on the page.
 */
@Composable
fun NotesView(ctrl: ReaderController, modifier: Modifier = Modifier, onDeleted: (TextHighlight) -> Unit = {}) {
    var filter by rememberSaveable { mutableStateOf<String?>(null) }   // null = all, "" = no category, else its name
    var onlyNotes by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var editCats by remember { mutableStateOf(false) }
    val all = ctrl.sortedHighlights()
    val q = if (searching) query.trim() else ""
    val list = all.filter { h ->
        (!onlyNotes || h.hasNote) && (filter == null || ctrl.tagFor(h) == filter) && (q.isEmpty() || h.text.contains(q, true) || h.note.contains(q, true))
    }
    Column(modifier) {
        ViewHeader("Notes", ctrl.entry.title, "Back to the page", { ctrl.fullView = FullView.PAGE }) {
            IconButton(onClick = { searching = !searching; if (!searching) query = "" }, enabled = all.isNotEmpty()) { Icon(if (searching) Ph.Close else Ph.Search, if (searching) "Close search" else "Search notes") }
            IconButton(onClick = { ctrl.notesExportOpen = true }, enabled = all.isNotEmpty()) { Icon(Ph.Export, "Export notes") }
        }
        ViewBody(Modifier.weight(1f)) {
            Column {
                if (searching) FilterField(query, "Search notes") { query = it }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("All", filter == null && !onlyNotes) { filter = null; onlyNotes = false }
                    Categories.list.distinctBy { it.name }.forEach { c -> Chip(c.name, filter == c.name, dot = Color(c.color)) { filter = if (filter == c.name) null else c.name } }
                    if (all.any { ctrl.tagFor(it).isBlank() }) Chip("Untagged", filter == "") { filter = if (filter == "") null else "" }
                    Chip("With notes", onlyNotes) { onlyNotes = !onlyNotes }
                    Chip("Edit categories", false, icon = Ph.Edit) { editCats = true }
                }
                if (list.isEmpty()) EmptyHint(
                    if (all.isEmpty()) "Select text on a page and pick a category or Note. Everything you save collects here."
                    else "Nothing matches.",
                ) else LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    var last: String? = null
                    for (h in list) {
                        val chapter = ctrl.chapterFor(h.page)?.title ?: ""
                        if (chapter.isNotBlank() && chapter != last) item(key = "chapter:" + h.id) {
                            Text(chapter, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = LocalAppTheme.current.text, modifier = Modifier.padding(top = 6.dp))
                        }
                        last = chapter
                        item(key = h.id) {
                            PassageCard(
                                h, category = ctrl.tagFor(h), place = "Page ${h.page + 1}",
                                onOpen = { ctrl.fullView = FullView.PAGE; ctrl.focusHighlight(h.id) },
                                onEdit = { ctrl.noteEditorFor = h.id },
                                onCopy = { ctrl.copyText(h.text) },
                                onDelete = { ctrl.deleteHighlight(h.id)?.let(onDeleted) },
                            )
                        }
                    }
                }
            }
        }
    }
    if (editCats) CategoryEditor { editCats = false }
}

/** One saved passage. Without the editing actions (in the library) it only opens. */
@Composable
internal fun PassageCard(
    h: TextHighlight, category: String, place: String, modifier: Modifier = Modifier,
    onOpen: () -> Unit, onEdit: (() -> Unit)? = null, onCopy: (() -> Unit)? = null, onDelete: (() -> Unit)? = null,
) {
    val theme = LocalAppTheme.current
    var menu by remember { mutableStateOf(false) }
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = theme.sheet, contentColor = theme.text) {
        Column(Modifier.clickable(onClick = onOpen).padding(start = 16.dp, end = 16.dp, top = if (onEdit != null) 4.dp else 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).background(Color(h.color), CircleShape))
                Spacer(Modifier.width(8.dp))
                if (category.isNotBlank()) { Text(category, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1); Spacer(Modifier.width(8.dp)) }
                Text(place, fontSize = 14.sp, color = theme.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (onEdit != null) Box {
                    IconButton(onClick = { menu = true }, modifier = Modifier.offset(x = 12.dp).size(40.dp)) { Icon(Ph.Dots, "Edit, copy or delete", tint = theme.muted) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(if (h.hasNote) "Edit note" else "Add note") }, leadingIcon = { Icon(Ph.WriteNote, null) }, onClick = { menu = false; onEdit() })
                        if (onCopy != null) DropdownMenuItem(text = { Text("Copy passage") }, leadingIcon = { Icon(Ph.Copy, null) }, onClick = { menu = false; onCopy() })
                        if (onDelete != null) DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Ph.Trash, null) }, onClick = { menu = false; onDelete() })
                    }
                }
            }
            if (h.hasNote) Text(h.note, fontSize = 17.sp, lineHeight = 24.sp)
            Text("“${h.text}”", fontFamily = FontFamily.Serif, fontSize = 16.sp, lineHeight = 23.sp, color = theme.muted, maxLines = 12, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun FilterField(value: String, hint: String, onChange: (String) -> Unit) {
    val theme = LocalAppTheme.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (value.isEmpty()) focus.requestFocus() }
    OutlinedTextField(
        value, onChange, singleLine = true, placeholder = { Text(hint) }, leadingIcon = { Icon(Ph.Search, null) },
        trailingIcon = { if (value.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Ph.Close, "Clear") } },
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = theme.sheet, focusedContainerColor = theme.sheet, unfocusedBorderColor = theme.line),
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).focusRequester(focus),
    )
}

// ====================================================================== search

@Composable
private fun SearchTab(ctrl: ReaderController, afterNavigate: () -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { if (ctrl.searchQuery.isBlank()) { delay(250); focus.requestFocus() } }
    // Search as you type (debounced); Enter searches immediately.
    var lastRun by remember { mutableStateOf(ctrl.searchQuery.trim()) }
    LaunchedEffect(ctrl.searchQuery) {
        val q = ctrl.searchQuery.trim()
        if (q == lastRun) return@LaunchedEffect
        delay(450)
        lastRun = q
        ctrl.runSearch()
    }
    Column {
        OutlinedTextField(
            value = ctrl.searchQuery,
            onValueChange = { ctrl.searchQuery = it },
            placeholder = { Text("Find in document") },
            leadingIcon = { Icon(Ph.Search, null) },
            trailingIcon = {
                if (ctrl.searchQuery.isNotEmpty()) IconButton(onClick = { ctrl.clearSearch(); lastRun = "" }) { Icon(Ph.Close, "Clear") }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { lastRun = ctrl.searchQuery.trim(); ctrl.runSearch(); keyboard?.hide() }),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = LocalAppTheme.current.sheet, focusedContainerColor = LocalAppTheme.current.sheet, unfocusedBorderColor = LocalAppTheme.current.line),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).focusRequester(focus),
        )
        if (ctrl.searching) LinearProgressIndicator(progress = { ctrl.searchProgress }, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))
        val results = ctrl.searchResults
        val pagesWithHits = results.map { it.page }.distinct().size
        val q = ctrl.searchQuery.trim()
        if (q.length >= 2 && (results.isNotEmpty() || !ctrl.searching)) {
            Text(
                when {
                    results.isEmpty() -> "No matches. Scanned PDFs need a text layer (OCR) to be searchable."
                    else -> "${results.size} match${if (results.size == 1) "" else "es"} on $pagesWithHits page${if (pagesWithHits == 1) "" else "s"}"
                },
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        if (results.isNotEmpty()) ListCard { LazyColumn(contentPadding = PaddingValues(6.dp)) {
            itemsIndexed(results, key = { _, h -> "${h.page}:${h.indexOnPage}" }) { i, hit ->
                if (i == 0 || results[i - 1].page != hit.page) {
                    val chapter = ctrl.chapterFor(hit.page)?.title
                    Text(
                        "Page ${hit.page + 1}" + if (chapter != null) " · $chapter" else "",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
                    )
                }
                val active = i == ctrl.activeHit
                val highlight = if (LocalAppTheme.current.isDark) Color(0xFF6B5510) else Color(0xFFFFE27A)
                val text = remember(hit, highlight) {
                    buildAnnotatedString {
                        val s = hit.snippet.ifEmpty { "Match on page ${hit.page + 1}" }
                        val a = hit.matchStart.coerceIn(0, s.length)
                        val b = (hit.matchStart + hit.matchLength).coerceIn(a, s.length)
                        append(s.substring(0, a))
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, background = highlight)) { append(s.substring(a, b)) }
                        append(s.substring(b))
                    }
                }
                Text(
                    text,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .clickable { ctrl.selectHit(i); keyboard?.hide(); afterNavigate() }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        } }
    }
}

// ====================================================================== pages

private enum class PageFilter(val label: String) { ALL("All"), BOOKMARKED("Bookmarked"), ANNOTATED("With handwriting") }

@Composable
private fun PagesTab(ctrl: ReaderController, afterNavigate: () -> Unit) {
    var filter by remember { mutableStateOf(PageFilter.ALL) }
    val marked = ctrl.bookmarkedPages
    val inked = ctrl.annotatedPages
    val pages: List<Int> = when (filter) {
        PageFilter.ALL -> (0 until ctrl.pageCount).toList()
        PageFilter.BOOKMARKED -> marked.sorted()
        PageFilter.ANNOTATED -> inked.sorted()
    }
    val gridState = rememberLazyGridState()
    LaunchedEffect(filter) {
        val idx = pages.indexOfFirst { it >= ctrl.page }
        if (idx > 0) gridState.scrollToItem(idx)
    }
    Column {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PageFilter.entries.forEach { f ->
                FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
            }
        }
        if (pages.isEmpty()) {
            EmptyHint(if (filter == PageFilter.BOOKMARKED) "No bookmarked pages yet." else "No pages with pen or highlighter marks yet.")
        } else LazyVerticalGrid(
            columns = GridCells.Adaptive(110.dp),
            state = gridState,
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(pages, key = { it }) { p ->
                PageThumb(ctrl, p, p == ctrl.page, p in marked, p in inked) { ctrl.goTo(p); afterNavigate() }
            }
        }
    }
}

@Composable
private fun PageThumb(ctrl: ReaderController, page: Int, current: Boolean, bookmarked: Boolean, inked: Boolean, onClick: () -> Unit) {
    val img by produceState<ImageBitmap?>(ctrl.cachedThumb(page), page) {
        if (value == null) value = ctrl.thumb(page)
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth()
                .aspectRatio(ctrl.pageAspect(page).coerceIn(0.3f, 3f))
                .border(if (current) 3.dp else 1.dp, if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp))
                .padding(if (current) 3.dp else 1.dp)
                .background(Color.White),
        ) {
            img?.let { Image(it, "Page ${page + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            if (bookmarked) {
                Icon(Ph.BookmarkFill, "Bookmarked", tint = Themes.Light.bookmark,
                    modifier = Modifier.align(Alignment.TopEnd).size(20.dp))
            }
            if (inked) {
                Box(Modifier.align(Alignment.BottomEnd).padding(4.dp).size(8.dp).background(Color(0xFFE4572E), CircleShape))
            }
        }
        Text("${page + 1}", style = MaterialTheme.typography.labelMedium,
            fontWeight = if (current) FontWeight.Bold else null, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun EmptyHint(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.TopCenter) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
