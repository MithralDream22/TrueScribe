package app.margin.reader.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import app.margin.reader.data.Categories
import app.margin.reader.data.BookEntry
import app.margin.reader.data.BookFormat
import app.margin.reader.data.Export
import app.margin.reader.data.Library
import app.margin.reader.data.Prefs
import app.margin.reader.data.Shelf
import app.margin.reader.data.TextHighlight
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

enum class LibrarySort(val label: String) { RECENT("Last opened"), ADDED("Date added"), TITLE("Title") }

private val ShelfColors = listOf(0xFF7FC8F8, 0xFFFFB74D, 0xFFC5A3FF, 0xFF9CE37D, 0xFFFF8FB1, 0xFF80CBC4).map { it.toInt() }

private const val FILES = 0
private const val COLLECTIONS = 1
private const val NOTES = 2
private val LibraryNav = listOf(
    NavItem("Files", Ph.Files, Ph.FilesFill), NavItem("Collections", Ph.Folder, Ph.FolderFill), NavItem("Notes", Ph.Notes, Ph.NotesFill),
)

private const val FAVS = "favorites"
private const val ANNOTATED = "annotated"
private const val ALL = "all"

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    importing: Boolean,
    onImport: (List<android.net.Uri>) -> Unit,
    onOpen: (BookEntry) -> Unit,
    onOpenNote: (BookEntry, String) -> Unit,
    snackbar: SnackbarHostState,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val books by Library.books.collectAsState()
    val shelves by Library.collections.collectAsState()
    var filter by rememberSaveable { mutableStateOf(ALL) }
    var sort by rememberSaveable { mutableStateOf(LibrarySort.valueOf(Prefs.librarySort(context))) }
    var grid by rememberSaveable { mutableStateOf(Prefs.libraryGrid(context)) }
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf(FILES) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var openShelf by rememberSaveable { mutableStateOf<String?>(null) }
    var moreMenu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<BookEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<BookEntry?>(null) }
    var shelfTarget by remember { mutableStateOf<BookEntry?>(null) }
    var newShelf by remember { mutableStateOf(false) }
    var editShelf by remember { mutableStateOf<Shelf?>(null) }
    var displayOpen by remember { mutableStateOf(false) }
    val theme = LocalAppTheme.current

    val notes by produceState(emptyList<Pair<BookEntry, TextHighlight>>(), books) { value = Library.allHighlights() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onImport(uris)
    }
    fun pick() = picker.launch(arrayOf("application/pdf", "application/epub+zip"))

    val shelf = if (tab == COLLECTIONS) shelves.firstOrNull { it.id == openShelf } else null
    fun closeSearch() { searchOpen = false; query = "" }
    BackHandler(searchOpen || shelf != null || tab != FILES) {
        when { searchOpen -> closeSearch(); shelf != null -> openShelf = null; else -> tab = FILES }
    }
    val searching = query.isNotBlank()
    val shown = books
        .filter {
            when {
                shelf != null -> it.id in shelf.bookIds && it.title.contains(query, true)
                searching -> it.title.contains(query, true) || it.fileName.contains(query, true)
                filter == FAVS -> it.favorite
                filter == ANNOTATED -> it.annotated
                else -> true
            }
        }
        .let { list ->
            when (sort) {
                LibrarySort.TITLE -> list.sortedBy { it.title.lowercase() }
                LibrarySort.ADDED -> list.sortedByDescending { it.addedAt }
                LibrarySort.RECENT -> list.sortedByDescending { maxOf(it.lastOpenedAt, it.addedAt) }
            }
        }
    val matchingNotes = if (searching) notes.filter { (_, h) -> h.text.contains(query, true) || h.note.contains(query, true) }.take(30) else emptyList()

    val itemActions: @Composable (BookEntry, () -> Unit) -> Unit = { book, dismiss ->
        BookMenu(
            book = book,
            onFavorite = { scope.launch { Library.setFavorite(book.id, !book.favorite) }; dismiss() },
            onShelves = { shelfTarget = book; dismiss() },
            onRename = { renameTarget = book; dismiss() },
            onShare = { scope.launch { Export.shareOriginal(context, book) }; dismiss() },
            onExport = {
                dismiss()
                scope.launch {
                    try { Export.share(context, Export.annotatedPdf(context, book), "application/pdf") }
                    catch (e: Throwable) { snackbar.showSnackbar(e.message ?: "Export failed") }
                }
            },
            onDelete = { deleteTarget = book; dismiss() },
        )
    }
    val fav: (BookEntry) -> Unit = { b -> scope.launch { Library.setFavorite(b.id, !b.favorite) } }

    Column(Modifier.fillMaxSize().background(theme.ground).clearOfSides()) {
        // ---------------- title row
        Spacer(Modifier.height(statusStrip()))
        Row(Modifier.fillMaxWidth().height(64.dp).padding(start = if (shelf != null) 6.dp else 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (shelf != null) IconButton(onClick = { openShelf = null; closeSearch() }) { Icon(Ph.ArrowLeft, "Back to collections") }
            Text(shelf?.name ?: if (tab == FILES) "Library" else LibraryNav[tab].label, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = theme.text,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (tab != COLLECTIONS || shelf != null) IconButton(onClick = { if (searchOpen) closeSearch() else searchOpen = true }) {
                Icon(if (searchOpen) Ph.Close else Ph.Search, if (searchOpen) "Close search" else if (tab == NOTES) "Search notes" else "Search titles and notes", tint = theme.text)
            }
            if (tab != NOTES && (tab == FILES || shelf != null)) Box {
                IconButton(onClick = { sortMenu = true }) { Icon(Ph.Sort, "Sort", tint = theme.text) }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    LibrarySort.entries.forEach { srt ->
                        DropdownMenuItem(
                            text = { Text(srt.label, fontWeight = if (srt == sort) FontWeight.SemiBold else null) },
                            leadingIcon = { if (srt == sort) Icon(Ph.Check, "Chosen", Modifier.size(20.dp)) else Spacer(Modifier.size(20.dp)) },
                            onClick = { sort = srt; Prefs.setLibrarySort(context, srt.name); sortMenu = false },
                        )
                    }
                }
            }
            Box {
                IconButton(onClick = { moreMenu = true }) { Icon(Ph.More, "More", tint = theme.text) }
                DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                    DropdownMenuItem(text = { Text("Display") }, leadingIcon = { Icon(Ph.Display, null) }, onClick = { moreMenu = false; displayOpen = true })
                    DropdownMenuItem(text = { Text(if (grid) "Show as list" else "Show as grid") }, leadingIcon = { Icon(if (grid) Ph.Rows else Ph.Grid, null) },
                        onClick = { grid = !grid; Prefs.setLibraryGrid(context, grid); moreMenu = false })
                    if (shelf != null) DropdownMenuItem(text = { Text("Rename or delete collection") }, leadingIcon = { Icon(Ph.Edit, null) }, onClick = { moreMenu = false; editShelf = shelf })
                }
            }
        }
        if (searchOpen) Box(Modifier.padding(bottom = 12.dp)) { FilterField(query, if (tab == NOTES) "Search notes" else if (shelf != null) "Search this collection" else "Search titles and notes") { query = it } }
        if (importing) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                books.isEmpty() -> EmptyState(hasBooks = false, message = "", onOpen = { pick() })
                tab == NOTES -> AllNotes(notes, query, onOpenNote)
                tab == COLLECTIONS && shelf == null -> CollectionList(shelves, books, onNew = { newShelf = true }, onEdit = { editShelf = it }) { openShelf = it.id; closeSearch() }
                else -> {
                    val plain = tab == FILES && !searching
                    val recent = if (plain && filter == ALL) books.filter { it.lastOpenedAt > 0 }.maxByOrNull { it.lastOpenedAt } else null
                    FileGrid(
                        shown, grid, if (tab == FILES) matchingNotes else emptyList(), itemActions, fav, onOpen, onOpenNote,
                        header = if (!plain) null else ({
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                if (recent != null) ContinueCard(recent) { onOpen(recent) }
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Chip("All", filter == ALL) { filter = ALL }
                                    Chip("Favourites", filter == FAVS, icon = Ph.Star) { filter = if (filter == FAVS) ALL else FAVS }
                                    Chip("With notes", filter == ANNOTATED, icon = Ph.Notes) { filter = if (filter == ANNOTATED) ALL else ANNOTATED }
                                }
                            }
                        }),
                        empty = if (shown.isNotEmpty() || matchingNotes.isNotEmpty()) null else when {
                            searching -> "Nothing matches “$query”."
                            shelf != null -> "This collection is empty. To add a file, open the menu under its cover and choose Collections."
                            filter == FAVS -> "Tap the star on a cover to keep the file here."
                            else -> "Files you write in or save passages from show up here."
                        },
                    )
                }
            }
            if (tab == FILES && books.isNotEmpty()) ExtendedFloatingActionButton(
                onClick = { pick() },
                icon = { Icon(Ph.Plus, null) },
                text = { Text("Open file", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
                containerColor = theme.accent, contentColor = theme.onAccent, shape = RoundedCornerShape(28.dp),
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 76.dp))
        }
        NavBar(LibraryNav, tab) { i -> if (i == tab) openShelf = null; tab = i; closeSearch() }
        AndroidStrip()
    }
    if (displayOpen) DisplaySheet { displayOpen = false }

    renameTarget?.let { book ->
        var text by remember(book.id) { mutableStateOf(book.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { scope.launch { Library.rename(book.id, text) }; renameTarget = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } },
        )
    }
    deleteTarget?.let { book ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Remove from library?") },
            text = { Text("“${book.title}” and its pen and highlighter marks will be deleted from this app. The original file elsewhere on your device is not affected.") },
            confirmButton = { TextButton(onClick = { scope.launch { Library.delete(book.id) }; deleteTarget = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } },
        )
    }
    shelfTarget?.let { book ->
        var name by remember(book.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { shelfTarget = null },
            title = { Text("Collections") },
            text = {
                Column {
                    if (shelves.isEmpty()) Text("No collections yet. Make one below.", style = MaterialTheme.typography.bodyMedium)
                    shelves.forEach { sh ->
                        val inside = book.id in sh.bookIds
                        Row(Modifier.fillMaxWidth().clickable { scope.launch { Library.setInCollection(sh.id, book.id, !inside) } }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = inside, onCheckedChange = { scope.launch { Library.setInCollection(sh.id, book.id, it) } })
                            Box(Modifier.size(10.dp).background(Color(sh.color), CircleShape))
                            Spacer(Modifier.width(8.dp))
                            Text(sh.name)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(name, { name = it }, singleLine = true, placeholder = { Text("New collection") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) scope.launch { Library.createCollection(name, ShelfColors[shelves.size % ShelfColors.size], book.id) }
                    shelfTarget = null
                }) { Text(if (name.isNotBlank()) "Create and add" else "Done") }
            },
        )
    }
    if (newShelf) {
        var name by remember { mutableStateOf("") }
        var color by remember { mutableStateOf(ShelfColors[shelves.size % ShelfColors.size]) }
        AlertDialog(
            onDismissRequest = { newShelf = false },
            title = { Text("New collection") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(name, { name = it }, singleLine = true, placeholder = { Text("e.g. Lectures, Papers") }, modifier = Modifier.fillMaxWidth())
                    ColorRow(ShelfColors, color) { color = it }
                    Text("Add files from the menu under their cover: Collections.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { val c = Library.createCollection(name, color); tab = COLLECTIONS; openShelf = c.id }
                    newShelf = false
                }, enabled = name.isNotBlank()) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { newShelf = false }) { Text("Cancel") } },
        )
    }
    editShelf?.let { sh ->
        var name by remember(sh.id) { mutableStateOf(sh.name) }
        AlertDialog(
            onDismissRequest = { editShelf = null },
            title = { Text("Collection") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { scope.launch { Library.renameCollection(sh.id, name) }; editShelf = null }) { Text("Save") } },
            dismissButton = {
                TextButton(onClick = { scope.launch { Library.deleteCollection(sh.id) }; if (openShelf == sh.id) openShelf = null; editShelf = null }) {
                    Text("Delete collection")
                }
            },
        )
    }
}

// ====================================================================== parts

@Composable
private fun ContinueCard(book: BookEntry, onOpen: () -> Unit) {
    val theme = LocalAppTheme.current
    Surface(onClick = onOpen, shape = RoundedCornerShape(22.dp), color = theme.sheet, contentColor = theme.text, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Continue reading", fontSize = 14.sp, lineHeight = 18.sp, color = theme.muted)
                Text(book.title, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
                ProgressLine(book.progress)
                if (book.pageCount > 0) Text("Page ${book.lastPage + 1} of ${book.pageCount}", fontSize = 14.sp, lineHeight = 18.sp, color = theme.muted, modifier = Modifier.padding(top = 8.dp))
            }
            Icon(Ph.CaretRight, null, tint = theme.muted)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CollectionList(shelves: List<Shelf>, books: List<BookEntry>, onNew: () -> Unit, onEdit: (Shelf) -> Unit, onOpen: (Shelf) -> Unit) {
    val theme = LocalAppTheme.current
    @Composable
    fun row(icon: @Composable () -> Unit, name: String, detail: String?, onLong: (() -> Unit)?, onClick: () -> Unit) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(theme.sheet)
                .combinedClickable(onClick = onClick, onLongClick = onLong, onLongClickLabel = if (onLong != null) "Rename or delete" else null)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            icon()
            Column(Modifier.weight(1f)) {
                Text(name, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, color = theme.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail != null) Text(detail, fontSize = 14.sp, lineHeight = 18.sp, color = theme.muted)
            }
            if (onLong != null) Icon(Ph.CaretRight, null, Modifier.size(20.dp), tint = theme.muted)
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(300.dp), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(shelves, key = { it.id }) { sh ->
            val n = sh.bookIds.count { id -> books.any { it.id == id } }
            row({ Icon(Ph.FolderFill, null, Modifier.size(28.dp), tint = Color(sh.color)) }, sh.name, if (n == 1) "1 file" else "$n files", { onEdit(sh) }) { onOpen(sh) }
        }
        item(key = "new") { row({ Icon(Ph.FolderPlus, null, Modifier.size(28.dp), tint = theme.accent) }, "New collection", null, null, onNew) }
    }
}

/** Every saved passage of every file, under the title of its file. */
@Composable
private fun AllNotes(notes: List<Pair<BookEntry, TextHighlight>>, query: String, onOpenNote: (BookEntry, String) -> Unit) {
    val theme = LocalAppTheme.current
    val list = notes.filter { (_, h) -> query.isBlank() || h.text.contains(query, true) || h.note.contains(query, true) }
    if (list.isEmpty()) {
        EmptyState(hasBooks = true, message = if (notes.isEmpty()) "Select text on a page and pick a category or Note. What you save in any file collects here." else "Nothing matches “$query”.", onOpen = {})
        return
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 860.dp), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            list.groupBy { it.first.id }.values.forEach { group ->
                val book = group.first().first
                item(key = "file:" + book.id) {
                    Text(book.title, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = theme.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                }
                items(group.map { it.second }.sortedWith(compareBy({ it.page }, { it.top })), key = { book.id + it.id }) { h ->
                    PassageCard(h, category = Categories.nameFor(h.color), place = "Page ${h.page + 1}", onOpen = { onOpenNote(book, h.id) })
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = LocalAppTheme.current.text, modifier = modifier)
}

@Composable
private fun ProgressLine(p: Float) {
    val theme = LocalAppTheme.current
    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(theme.line)) {
        Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(theme.accent))
    }
}

@Composable
private fun FileGrid(
    shown: List<BookEntry>,
    grid: Boolean,
    matchingNotes: List<Pair<BookEntry, TextHighlight>>,
    menu: @Composable (BookEntry, () -> Unit) -> Unit,
    onFavorite: (BookEntry) -> Unit,
    onOpen: (BookEntry) -> Unit,
    onOpenNote: (BookEntry, String) -> Unit,
    header: (@Composable () -> Unit)? = null,
    empty: String? = null,
) {
    LazyVerticalGrid(
        columns = if (grid) GridCells.Adaptive(128.dp) else GridCells.Fixed(1),
        contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 96.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(if (grid) 16.dp else 8.dp),
    ) {
        if (header != null) item(key = "header", span = { GridItemSpan(maxLineSpan) }) { header() }
        if (empty != null) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
            Text(empty, style = MaterialTheme.typography.bodyLarge, color = LocalAppTheme.current.muted, modifier = Modifier.padding(vertical = 24.dp))
        }
        if (matchingNotes.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Notes · ${matchingNotes.size}") }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    matchingNotes.forEach { (b, h) ->
                        PassageCard(h, category = Categories.nameFor(h.color), place = "${b.title}, page ${h.page + 1}", onOpen = { onOpenNote(b, h.id) })
                    }
                }
            }
            if (shown.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Files · ${shown.size}") }
        }
        items(shown, key = { it.id }) { book ->
            if (grid) BookCard(book, onOpen = { onOpen(book) }, onToggleFavorite = { onFavorite(book) }, menu = menu)
            else BookRow(book, onOpen = { onOpen(book) }, onToggleFavorite = { onFavorite(book) }, menu = menu)
        }
    }
}

@Composable
private fun EmptyState(hasBooks: Boolean, message: String, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Ph.Books, null, Modifier.size(56.dp), tint = LocalAppTheme.current.muted)
        Spacer(Modifier.height(16.dp))
        Text(
            if (!hasBooks) "Open a PDF or EPUB to start your library.\nFiles are copied into the app so they open instantly." else message,
            style = MaterialTheme.typography.bodyLarge, color = LocalAppTheme.current.muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (!hasBooks) {
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = onOpen) { Text("Open file") }
        }
    }
}

@Composable
private fun rememberThumb(book: BookEntry): ImageBitmap? {
    val v by produceState<ImageBitmap?>(null, book.id) {
        value = withContext(Dispatchers.IO) {
            val f = Library.thumbFile(book.id)
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
        }
    }
    return v
}

@Composable
private fun Cover(book: BookEntry, modifier: Modifier) {
    val theme = LocalAppTheme.current
    val thumb = rememberThumb(book)
    val shape = RoundedCornerShape(10.dp)
    Box(modifier.clip(shape).background(Color.White).border(1.dp, theme.line, shape)) {
        if (thumb != null) Image(thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        else Icon(Ph.File, null, Modifier.align(Alignment.Center).size(36.dp), tint = Themes.Light.muted)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookCard(book: BookEntry, onOpen: () -> Unit, onToggleFavorite: () -> Unit, menu: @Composable (BookEntry, () -> Unit) -> Unit) {
    val theme = LocalAppTheme.current
    var menuOpen by remember { mutableStateOf(false) }
    Column(Modifier.clip(RoundedCornerShape(10.dp)).combinedClickable(onClick = onOpen, onLongClick = { menuOpen = true })) {
        Box {
            Cover(book, Modifier.fillMaxWidth().aspectRatio(0.78f))
            // The star keeps a light disc of its own, so it reads on any cover.
            IconButton(onClick = onToggleFavorite, modifier = Modifier.align(Alignment.TopEnd)) {
                Box(Modifier.size(32.dp).background(Color.White.copy(alpha = 0.9f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(if (book.favorite) Ph.StarFill else Ph.Star, if (book.favorite) "Remove from favourites" else "Add to favourites", Modifier.size(20.dp),
                        tint = if (book.favorite) Color(0xFFB97800) else Themes.Light.muted)
                }
            }
        }
        Text(book.title, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = theme.text, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (book.format == BookFormat.PDF) "PDF" else "EPUB", fontSize = 14.sp, lineHeight = 18.sp, color = theme.muted, maxLines = 1, modifier = Modifier.weight(1f))
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.offset(x = 8.dp).size(40.dp)) { Icon(Ph.More, "More for ${book.title}", Modifier.size(20.dp), tint = theme.muted) }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) { menu(book) { menuOpen = false } }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookRow(book: BookEntry, onOpen: () -> Unit, onToggleFavorite: () -> Unit, menu: @Composable (BookEntry, () -> Unit) -> Unit) {
    val theme = LocalAppTheme.current
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(theme.sheet).combinedClickable(onClick = onOpen, onLongClick = { menuOpen = true })
            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(book, Modifier.width(48.dp).aspectRatio(0.78f))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(book.title, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, color = theme.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(subtitle(book), fontSize = 14.sp, lineHeight = 18.sp, color = theme.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (book.annotated) Icon(Ph.Notes, "Has notes", Modifier.padding(start = 6.dp).size(16.dp), tint = theme.muted)
            }
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(if (book.favorite) Ph.StarFill else Ph.Star, if (book.favorite) "Remove from favourites" else "Add to favourites",
                tint = if (!book.favorite) theme.muted else if (theme.isDark) Color(0xFFFFC94D) else Color(0xFFB97800))
        }
        Box {
            IconButton(onClick = { menuOpen = true }) { Icon(Ph.More, "More for ${book.title}", tint = theme.muted) }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) { menu(book) { menuOpen = false } }
        }
    }
}

private fun subtitle(b: BookEntry): String {
    val parts = arrayListOf(if (b.format == BookFormat.PDF) "PDF" else "EPUB")
    if (b.pageCount > 0) parts += if (b.lastPage > 0) "p. ${b.lastPage + 1} of ${b.pageCount}" else "${b.pageCount} pages"
    if (b.lastOpenedAt > 0) parts += DateFormat.getDateInstance(DateFormat.SHORT).format(Date(b.lastOpenedAt))
    return parts.joinToString(" · ")
}

@Composable
private fun BookMenu(
    book: BookEntry,
    onFavorite: () -> Unit,
    onShelves: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(if (book.favorite) "Remove from favourites" else "Add to favourites") },
        leadingIcon = { Icon(if (book.favorite) Ph.Star else Ph.StarFill, null) },
        onClick = onFavorite,
    )
    DropdownMenuItem(text = { Text("Collections…") }, leadingIcon = { Icon(Ph.Books, null) }, onClick = onShelves)
    DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Ph.Edit, null) }, onClick = onRename)
    DropdownMenuItem(text = { Text("Share original file") }, leadingIcon = { Icon(Ph.Share, null) }, onClick = onShare)
    if (book.format == BookFormat.PDF && book.annotated) {
        DropdownMenuItem(text = { Text("Share PDF with annotations") }, leadingIcon = { Icon(Ph.Pen, null) }, onClick = onExport)
    }
    HorizontalDivider()
    DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Ph.Trash, null) }, onClick = onDelete)
}
