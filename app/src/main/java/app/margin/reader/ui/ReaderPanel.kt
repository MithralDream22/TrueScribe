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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Share
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import app.margin.reader.data.TextHighlight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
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
import androidx.compose.ui.draw.rotate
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
import app.margin.reader.data.Bookmark
import app.margin.reader.pdf.OutlineNode
import app.margin.reader.reader.PanelTab
import app.margin.reader.reader.ReaderController
import kotlinx.coroutines.delay

/**
 * One panel for everything navigational: contents, bookmarks, full-text search and page thumbnails.
 * It opens from the left so the non-writing hand can drive it while the pen stays on the page.
 */
private fun tabIcon(tab: PanelTab) = when (tab) {
    PanelTab.CONTENTS -> Icons.Filled.List
    PanelTab.BOOKMARKS -> Icons.Filled.Bookmark
    PanelTab.NOTES -> Icons.Filled.Comment
    PanelTab.SEARCH -> Icons.Filled.Search
    PanelTab.PAGES -> Icons.Filled.GridView
}

private fun tabLabel(tab: PanelTab) = when (tab) {
    PanelTab.CONTENTS -> "Contents"
    PanelTab.BOOKMARKS -> "Marks"
    PanelTab.NOTES -> "Notes"
    PanelTab.SEARCH -> "Search"
    PanelTab.PAGES -> "Pages"
}

@Composable
private fun TabContent(ctrl: ReaderController, afterNavigate: () -> Unit) {
    when (ctrl.panelTab) {
        PanelTab.CONTENTS -> ContentsTab(ctrl, afterNavigate)
        PanelTab.BOOKMARKS -> BookmarksTab(ctrl, afterNavigate)
        PanelTab.NOTES -> NotesTab(ctrl, afterNavigate)
        PanelTab.SEARCH -> SearchTab(ctrl, afterNavigate)
        PanelTab.PAGES -> PagesTab(ctrl, afterNavigate)
    }
}

@Composable
fun SidePanel(ctrl: ReaderController, compact: Boolean, modifier: Modifier, docked: Boolean = false) {
    if (docked) { DockedSidePanel(ctrl, modifier); return }
    val afterNavigate: () -> Unit = { if (compact) ctrl.panelOpen = false }
    Surface(modifier.fillMaxHeight(), color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp) {
        Column(Modifier.statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(ctrl.entry.title, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = { ctrl.panelOpen = false }) { Icon(Icons.Filled.Close, "Close panel") }
            }
            ScrollableTabRow(selectedTabIndex = ctrl.panelTab.ordinal, containerColor = MaterialTheme.colorScheme.surface, edgePadding = 0.dp) {
                PanelTab.entries.forEach { tab ->
                    Tab(
                        selected = ctrl.panelTab == tab,
                        onClick = { ctrl.panelTab = tab },
                        icon = { Icon(tabIcon(tab), null) },
                        text = { Text(tabLabel(tab), maxLines = 1) },
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) { TabContent(ctrl, afterNavigate) }
        }
    }
}

/**
 * Tablet: the panel sits beside the page and pushes it aside instead of covering it, with its
 * sections in a slim rail. It stays open while you read and write.
 */
@Composable
private fun DockedSidePanel(ctrl: ReaderController, modifier: Modifier) {
    val theme = LocalAppTheme.current
    Surface(modifier.fillMaxHeight(), color = theme.sheet, contentColor = theme.text) {
        Row(Modifier.navigationBarsPadding()) {
            Column(
                Modifier.width(68.dp).fillMaxHeight().background(theme.field).padding(top = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PanelTab.entries.forEach { tab ->
                    val on = ctrl.panelTab == tab
                    Column(
                        Modifier.size(width = 56.dp, height = 58.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (on) theme.accent else Color.Transparent)
                            .clickable { ctrl.panelTab = tab },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(tabIcon(tab), null, Modifier.size(22.dp), tint = if (on) theme.onAccent else theme.muted)
                        Text(tabLabel(tab), style = MaterialTheme.typography.labelSmall, color = if (on) theme.onAccent else theme.muted, maxLines = 1)
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight()) { TabContent(ctrl) {} }
            Box(Modifier.width(1.dp).fillMaxHeight().background(theme.line))
        }
    }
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
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { expanded = rows.filter { it.hasChildren }.map { it.id }.toSet() }) { Text("Expand all") }
            TextButton(onClick = { expanded = rows.getOrNull(currentId)?.ancestors?.toSet() ?: emptySet() }) { Text("Collapse") }
        }
        LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
            items(visible, key = { it.id }) { r ->
                val isCurrent = r.id == currentId
                val open = r.id in expanded
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f) else Color.Transparent)
                        .clickable(enabled = r.node.page >= 0) { ctrl.goTo(r.node.page); afterNavigate() }
                        .padding(start = (4 + r.node.depth.coerceAtMost(6) * 16).dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (r.hasChildren) {
                        IconButton(onClick = { expanded = if (open) expanded - r.id else expanded + r.id }) {
                            Icon(Icons.Filled.ChevronRight, if (open) "Collapse" else "Expand",
                                modifier = Modifier.rotate(if (open) 90f else 0f))
                        }
                    } else Spacer(Modifier.width(48.dp))
                    Text(
                        r.node.title,
                        style = if (r.node.depth == 0) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isCurrent) FontWeight.Bold else null,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                    )
                    if (r.node.page >= 0) {
                        Text("${r.node.page + 1}", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
                    }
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
        FilledTonalButton(onClick = { ctrl.toggleBookmark() }, modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Icon(if (ctrl.isBookmarked) Icons.Filled.BookmarkRemove else Icons.Filled.BookmarkAdd, null)
            Spacer(Modifier.width(8.dp))
            Text(if (ctrl.isBookmarked) "Remove bookmark on page ${ctrl.page + 1}" else "Bookmark page ${ctrl.page + 1}")
        }
        val marks = ctrl.meta.bookmarks
        if (marks.isEmpty()) {
            EmptyHint("No bookmarks yet.\nTap the ribbon in the top bar to mark the page you're on — it's named after its chapter automatically.")
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(marks, key = { it.id }) { b ->
                    val isHere = b.page == ctrl.page
                    Row(
                        Modifier.fillMaxWidth()
                            .background(if (isHere) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f) else Color.Transparent)
                            .clickable { ctrl.goTo(b.page); afterNavigate() }
                            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Bookmark, null, tint = MaterialTheme.colorScheme.secondary)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(b.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val chapter = ctrl.chapterFor(b.page)?.title
                            Text(
                                "Page ${b.page + 1}" + if (chapter != null && chapter != b.title) " · $chapter" else "",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { renaming = b }) { Icon(Icons.Filled.Edit, "Rename bookmark") }
                        IconButton(onClick = { ctrl.deleteBookmark(b) }) { Icon(Icons.Filled.Delete, "Delete bookmark") }
                    }
                }
            }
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
 * Every text-marker highlight that has a note (or, optionally, all highlights), in reading order.
 * Each entry links straight back to its passage in the document.
 */
@Composable
private fun NotesTab(ctrl: ReaderController, afterNavigate: () -> Unit) {
    var onlyNotes by remember { mutableStateOf(true) }
    var confirmDelete by remember { mutableStateOf<TextHighlight?>(null) }
    val all = ctrl.sortedHighlights()
    val withNotes = all.filter { it.hasNote }
    val list = if (onlyNotes) withNotes else all
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = onlyNotes, onClick = { onlyNotes = true }, label = { Text("Notes  ${withNotes.size}") })
            Spacer(Modifier.width(8.dp))
            FilterChip(selected = !onlyNotes, onClick = { onlyNotes = false }, label = { Text("All highlights  ${all.size}") })
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { ctrl.notesWorkspace = true; ctrl.panelOpen = false }, enabled = all.isNotEmpty()) { Text("Beside page") }
            IconButton(onClick = { ctrl.shareNotes(onlyNotes) }, enabled = list.isNotEmpty()) {
                Icon(Icons.Filled.Share, "Share notes with links")
            }
        }
        if (list.isEmpty()) {
            EmptyHint(
                if (onlyNotes && all.isNotEmpty()) "None of your highlights has a note yet.\nTap a highlight in the document and choose Add note."
                else "Mark text with the text marker (or long-press a word), then tap the mark to add a note. Notes are collected here with a link back to their passage."
            )
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(list, key = { it.id }) { h ->
                    NoteCard(
                        ctrl, h,
                        onOpen = { ctrl.focusHighlight(h.id); afterNavigate() },
                        onEdit = { ctrl.noteEditorFor = h.id },
                        onDelete = { if (h.hasNote) confirmDelete = h else ctrl.deleteHighlight(h.id) },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
    confirmDelete?.let { h ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete highlight and note?") },
            text = { Text(h.note, maxLines = 6, overflow = TextOverflow.Ellipsis) },
            confirmButton = { TextButton(onClick = { ctrl.deleteHighlight(h.id); confirmDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun NoteCard(ctrl: ReaderController, h: TextHighlight, onOpen: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 6.dp)) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(Color(h.color), RoundedCornerShape(2.dp)))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                "“${h.text}”", style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 6, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClick = onOpen),
            )
            if (h.hasNote) {
                Text(h.note, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp).clickable(onClick = onEdit))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The hyperlink back to the passage.
                Row(
                    Modifier.weight(1f).clickable(onClick = onOpen).padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Link, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    val chapter = ctrl.chapterFor(h.page)?.title
                    Text(
                        "Page ${h.page + 1}" + if (chapter != null) " · $chapter" else "",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        textDecoration = TextDecoration.Underline, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, if (h.hasNote) "Edit note" else "Add note") }
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete highlight") }
            }
        }
    }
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
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (ctrl.searchQuery.isNotEmpty()) IconButton(onClick = { ctrl.clearSearch(); lastRun = "" }) { Icon(Icons.Filled.Close, "Clear") }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { lastRun = ctrl.searchQuery.trim(); ctrl.runSearch(); keyboard?.hide() }),
            modifier = Modifier.fillMaxWidth().padding(12.dp).focusRequester(focus),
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
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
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
                val highlight = MaterialTheme.colorScheme.secondaryContainer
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
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                        .background(if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f) else Color.Transparent)
                        .clickable { ctrl.selectHit(i); keyboard?.hide(); afterNavigate() }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}

// ====================================================================== pages

private enum class PageFilter(val label: String) { ALL("All"), BOOKMARKED("Bookmarked"), ANNOTATED("Annotated") }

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
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PageFilter.entries.forEach { f ->
                FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
            }
        }
        if (pages.isEmpty()) {
            EmptyHint(if (filter == PageFilter.BOOKMARKED) "No bookmarked pages yet." else "No pages with pen or highlighter marks yet.")
        } else LazyVerticalGrid(
            columns = GridCells.Adaptive(96.dp),
            state = gridState,
            contentPadding = PaddingValues(12.dp),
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
                Icon(Icons.Filled.Bookmark, "Bookmarked", tint = MaterialTheme.colorScheme.secondary,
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
