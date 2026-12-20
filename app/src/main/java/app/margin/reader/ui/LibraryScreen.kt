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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.margin.reader.data.BookEntry
import app.margin.reader.data.BookFormat
import app.margin.reader.data.Export
import app.margin.reader.data.Library
import app.margin.reader.data.Prefs
import app.margin.reader.data.Shelf
import app.margin.reader.data.TextHighlight
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Checkbox
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

enum class LibrarySort(val label: String) { RECENT("Last opened"), ADDED("Date added"), TITLE("Title") }

private val ShelfColors = listOf(0xFF7FC8F8, 0xFFFFB74D, 0xFFC5A3FF, 0xFF9CE37D, 0xFFFF8FB1, 0xFF80CBC4).map { it.toInt() }

private const val HOME = "home"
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
    var filter by rememberSaveable { mutableStateOf(HOME) }
    var sort by rememberSaveable { mutableStateOf(LibrarySort.valueOf(Prefs.librarySort(context))) }
    var grid by rememberSaveable { mutableStateOf(Prefs.libraryGrid(context)) }
    var query by rememberSaveable { mutableStateOf("") }
    var sortMenu by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<BookEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<BookEntry?>(null) }
    var shelfTarget by remember { mutableStateOf<BookEntry?>(null) }
    var newShelf by remember { mutableStateOf(false) }
    var editShelf by remember { mutableStateOf<Shelf?>(null) }
    var appearanceOpen by remember { mutableStateOf(false) }
    val theme = LocalAppTheme.current

    val notes by produceState(emptyList<Pair<BookEntry, TextHighlight>>(), books) { value = Library.allHighlights() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onImport(uris)
    }
    fun pick() = picker.launch(arrayOf("application/pdf", "application/epub+zip"))

    val shelf = shelves.firstOrNull { "shelf:" + it.id == filter }
    if (filter.startsWith("shelf:") && shelf == null) filter = HOME
    val searching = query.isNotBlank()
    val shown = books
        .filter {
            when {
                searching -> it.title.contains(query, true) || it.fileName.contains(query, true)
                filter == FAVS -> it.favorite
                filter == ANNOTATED -> it.annotated
                shelf != null -> it.id in shelf.bookIds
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

    Box(Modifier.fillMaxSize()) {
        ThemedBackground(theme)
        Column(Modifier.fillMaxSize()) {
            // ---------------- top: one search for titles and notes
            Surface(color = theme.bar, contentColor = theme.text) {
                Row(Modifier.statusBarsPadding().fillMaxWidth().height(68.dp).padding(start = 16.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("TrueScribe", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(12.dp))
                    Row(
                        Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(22.dp)).background(theme.field).padding(start = 14.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Search, null, Modifier.size(20.dp), tint = theme.muted)
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) Text("Search titles and notes", color = theme.muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                            BasicTextField(
                                value = query, onValueChange = { query = it }, singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = theme.text),
                                cursorBrush = SolidColor(theme.accent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }, modifier = Modifier.size(36.dp)) { Icon(Icons.Filled.Close, "Clear search", Modifier.size(18.dp)) }
                    }
                    Box {
                        IconButton(onClick = { sortMenu = true }) { Icon(Icons.Filled.Sort, "Sort") }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            LibrarySort.entries.forEach { srt ->
                                DropdownMenuItem(
                                    text = { Text(srt.label, fontWeight = if (srt == sort) FontWeight.Bold else null) },
                                    onClick = { sort = srt; Prefs.setLibrarySort(context, srt.name); sortMenu = false },
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text(if (grid) "Show as list" else "Show as grid") }, onClick = { grid = !grid; Prefs.setLibraryGrid(context, grid); sortMenu = false })
                        }
                    }
                    IconButton(onClick = { appearanceOpen = true }) { Icon(Icons.Filled.Palette, "Appearance and themes") }
                }
            }
            // ---------------- collections and filters
            if (!searching) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ShelfChip("Home", null, filter == HOME) { filter = HOME }
                    ShelfChip("All files · ${books.size}", null, filter == ALL) { filter = ALL }
                    ShelfChip("★ Favorites · ${books.count { it.favorite }}", null, filter == FAVS) { filter = FAVS }
                    ShelfChip("✎ Annotated · ${books.count { it.annotated }}", null, filter == ANNOTATED) { filter = ANNOTATED }
                    shelves.forEach { sh ->
                        ShelfChip("${sh.name} · ${sh.bookIds.count { id -> books.any { it.id == id } }}", Color(sh.color), filter == "shelf:" + sh.id,
                            onLongClick = { editShelf = sh }) { filter = "shelf:" + sh.id }
                    }
                    ShelfChip("+ New collection", null, false, dashed = true) { newShelf = true }
                }
            }
            if (importing) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))

            when {
                books.isEmpty() -> EmptyState(hasBooks = false, message = "", onOpen = { pick() })
                filter == HOME && !searching -> HomeView(books, notes, itemActions, fav, onOpen, onOpenNote)
                shown.isEmpty() && matchingNotes.isEmpty() -> EmptyState(
                    hasBooks = true,
                    message = when {
                        searching -> "No titles or notes match “$query”."
                        filter == FAVS -> "Tap the star on any file to keep it here."
                        filter == ANNOTATED -> "Files you write or highlight in show up here."
                        shelf != null -> "This collection is empty. Use a file's ⋮ menu → Collections to add it."
                        else -> "Nothing here yet."
                    },
                    onOpen = { pick() },
                )
                else -> FileGrid(shown, grid, matchingNotes, itemActions, fav, onOpen, onOpenNote)
            }
        }
        ExtendedFloatingActionButton(
            onClick = { pick() },
            icon = { Icon(Icons.Filled.Add, null) },
            text = { Text("Open file") },
            containerColor = theme.accent, contentColor = theme.onAccent,
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp),
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 88.dp))
    }
    if (appearanceOpen) AppearanceSheet { appearanceOpen = false }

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
                    Text("Add files from their ⋮ menu → Collections.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { val c = Library.createCollection(name, color); filter = "shelf:" + c.id }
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
                TextButton(onClick = { scope.launch { Library.deleteCollection(sh.id) }; if (filter == "shelf:" + sh.id) filter = HOME; editShelf = null }) {
                    Text("Delete collection")
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfChip(label: String, dot: Color?, on: Boolean, dashed: Boolean = false, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val theme = LocalAppTheme.current
    Row(
        Modifier.height(40.dp).clip(RoundedCornerShape(20.dp))
            .background(if (on) theme.soft else if (dashed) Color.Transparent else theme.sheet)
            .border(1.dp, if (on) Color.Transparent else theme.line, RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = if (onLongClick != null) "Rename or delete" else null)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) { Box(Modifier.size(10.dp).background(dot, CircleShape)); Spacer(Modifier.width(6.dp)) }
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) theme.onSoft else if (dashed) theme.muted else theme.text,
            fontWeight = if (on) FontWeight.SemiBold else null)
    }
}

// ====================================================================== home

@Composable
private fun HomeView(
    books: List<BookEntry>,
    notes: List<Pair<BookEntry, TextHighlight>>,
    menu: @Composable (BookEntry, () -> Unit) -> Unit,
    onFavorite: (BookEntry) -> Unit,
    onOpen: (BookEntry) -> Unit,
    onOpenNote: (BookEntry, String) -> Unit,
) {
    val theme = LocalAppTheme.current
    val recents = books.filter { it.lastOpenedAt > 0 }.sortedByDescending { it.lastOpenedAt }
    val favorites = books.filter { it.favorite }.sortedByDescending { maxOf(it.lastOpenedAt, it.addedAt) }
    val rest = if (favorites.isEmpty()) books.sortedByDescending { maxOf(it.lastOpenedAt, it.addedAt) } else favorites
    val withNotes = notes.filter { it.second.hasNote }.take(8)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        LazyVerticalGrid(
            columns = GridCells.Adaptive(140.dp),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 110.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (recents.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Continue reading") }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    val hero = recents.first()
                    val lastNote = notes.firstOrNull { it.first.id == hero.id && it.second.hasNote }?.second
                    if (wide) {
                        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            HeroCard(hero, lastNote, Modifier.weight(2f).fillMaxHeight()) { onOpen(hero) }
                            if (recents.size > 1) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                recents.drop(1).take(2).forEach { b -> MiniCard(b, Modifier.fillMaxWidth().weight(1f)) { onOpen(b) } }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            HeroCard(hero, lastNote, Modifier.fillMaxWidth()) { onOpen(hero) }
                            recents.drop(1).take(2).forEach { b -> MiniCard(b, Modifier.fillMaxWidth()) { onOpen(b) } }
                        }
                    }
                }
            }
            if (withNotes.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Recent notes") }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        withNotes.forEach { (b, h) -> NoteTile(b, h, Modifier.width(250.dp)) { onOpenNote(b, h.id) } }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.Bottom) {
                    SectionTitle(if (favorites.isEmpty()) "Your files" else "Favorites", Modifier.weight(1f))
                    Text(if (favorites.isEmpty()) "Star a file to pin it here" else "Sorted by last opened",
                        style = MaterialTheme.typography.bodySmall, color = theme.muted)
                }
            }
            items(rest, key = { it.id }) { book -> BookCard(book, onOpen = { onOpen(book) }, onToggleFavorite = { onFavorite(book) }, menu = menu) }
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = LocalAppTheme.current.text, modifier = modifier)
}

@Composable
private fun HeroCard(book: BookEntry, lastNote: TextHighlight?, modifier: Modifier, onOpen: () -> Unit) {
    val theme = LocalAppTheme.current
    Surface(modifier.clickable(onClick = onOpen), shape = RoundedCornerShape(20.dp), color = theme.sheet, contentColor = theme.text, shadowElevation = 3.dp) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Cover(book, Modifier.width(104.dp).aspectRatio(0.72f).shadow(3.dp, RoundedCornerShape(6.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(book.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (book.pageCount > 0) Text("Page ${book.lastPage + 1} of ${book.pageCount}", style = MaterialTheme.typography.bodySmall, color = theme.muted)
                ProgressLine(book.progress)
                if (lastNote != null) {
                    Text("Last note", style = MaterialTheme.typography.labelSmall, color = theme.muted, modifier = Modifier.padding(top = 4.dp))
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        Box(Modifier.width(3.dp).fillMaxHeight().background(Color(lastNote.color), RoundedCornerShape(2.dp)))
                        Text(lastNote.note, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 8.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.clip(RoundedCornerShape(20.dp)).background(theme.accent).clickable(onClick = onOpen).padding(horizontal = 18.dp, vertical = 10.dp)) {
                    Text(if (book.lastPage > 0) "Resume on page ${book.lastPage + 1}" else "Open", color = theme.onAccent,
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun MiniCard(book: BookEntry, modifier: Modifier, onOpen: () -> Unit) {
    val theme = LocalAppTheme.current
    Surface(modifier.clickable(onClick = onOpen), shape = RoundedCornerShape(18.dp), color = theme.sheet, contentColor = theme.text) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(book.title + if (book.format == BookFormat.EPUB) " · EPUB" else "", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle(book), style = MaterialTheme.typography.bodySmall, color = theme.muted, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            ProgressLine(book.progress)
        }
    }
}

@Composable
private fun ProgressLine(p: Float) {
    val theme = LocalAppTheme.current
    Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(theme.line)) {
        Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).height(5.dp).clip(RoundedCornerShape(3.dp)).background(theme.accent))
    }
}

@Composable
private fun NoteTile(book: BookEntry, h: TextHighlight, modifier: Modifier, onOpen: () -> Unit) {
    val theme = LocalAppTheme.current
    Surface(modifier.clickable(onClick = onOpen), shape = RoundedCornerShape(16.dp), color = theme.sheet, contentColor = theme.text) {
        Row(Modifier.height(IntrinsicSize.Min).padding(12.dp)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(Color(h.color), RoundedCornerShape(2.dp)))
            Column(Modifier.padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("“${h.text}”", style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = theme.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (h.hasNote) Text(h.note, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${book.title} · p. ${h.page + 1}", style = MaterialTheme.typography.labelSmall, color = theme.accent, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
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
) {
    LazyVerticalGrid(
        columns = if (grid) GridCells.Adaptive(150.dp) else GridCells.Fixed(1),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 110.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(if (grid) 20.dp else 4.dp),
    ) {
        if (matchingNotes.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Notes · ${matchingNotes.size}") }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    matchingNotes.forEach { (b, h) -> NoteTile(b, h, Modifier.width(250.dp)) { onOpenNote(b, h.id) } }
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
        Icon(Icons.Filled.LibraryBooks, null, Modifier.size(56.dp), tint = LocalAppTheme.current.muted)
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
    val thumb = rememberThumb(book)
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(Color.White)) {
        if (thumb != null) {
            Image(thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(Icons.Filled.Description, null, Modifier.align(Alignment.Center).size(36.dp), tint = Color(0xFFB0AAA0))
        }
        Surface(
            Modifier.align(Alignment.BottomStart).padding(6.dp),
            shape = RoundedCornerShape(4.dp),
            color = Color(0xCC1F3A5F),
        ) {
            Text(if (book.format == BookFormat.PDF) "PDF" else "EPUB", color = Color.White,
                style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookCard(book: BookEntry, onOpen: () -> Unit, onToggleFavorite: () -> Unit, menu: @Composable (BookEntry, () -> Unit) -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    Column(Modifier.combinedClickable(onClick = onOpen, onLongClick = { menuOpen = true })) {
        Box {
            Cover(book, Modifier.fillMaxWidth().aspectRatio(0.72f).shadow(3.dp, RoundedCornerShape(6.dp)))
            IconButton(onClick = onToggleFavorite, modifier = Modifier.align(Alignment.TopEnd)) {
                Icon(
                    if (book.favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                    if (book.favorite) "Remove from favorites" else "Add to favorites",
                    tint = if (book.favorite) Color(0xFFF2B01E) else Color(0x99000000),
                )
            }
        }
        if (book.progress > 0f) {
            LinearProgressIndicator(progress = { book.progress }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp))
        }
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(top = 6.dp)) {
                Text(book.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(subtitle(book), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(36.dp)) { Icon(Icons.Filled.MoreVert, "More") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) { menu(book) { menuOpen = false } }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookRow(book: BookEntry, onOpen: () -> Unit, onToggleFavorite: () -> Unit, menu: @Composable (BookEntry, () -> Unit) -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onOpen, onLongClick = { menuOpen = true }).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(book, Modifier.width(56.dp).aspectRatio(0.72f))
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle(book), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (book.progress > 0f) LinearProgressIndicator(progress = { book.progress }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp))
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(if (book.favorite) Icons.Filled.Star else Icons.Filled.StarBorder, "Favorite",
                tint = if (book.favorite) Color(0xFFF2B01E) else MaterialTheme.colorScheme.outline)
        }
        Box {
            IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, "More") }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) { menu(book) { menuOpen = false } }
        }
    }
}

private fun subtitle(b: BookEntry): String {
    val parts = ArrayList<String>()
    if (b.pageCount > 0) parts += if (b.lastPage > 0) "p. ${b.lastPage + 1} of ${b.pageCount}" else "${b.pageCount} pages"
    if (b.lastOpenedAt > 0) parts += DateFormat.getDateInstance(DateFormat.SHORT).format(Date(b.lastOpenedAt))
    if (b.annotated) parts += "✎"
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
        text = { Text(if (book.favorite) "Remove from favorites" else "Add to favorites") },
        leadingIcon = { Icon(if (book.favorite) Icons.Filled.StarBorder else Icons.Filled.Star, null) },
        onClick = onFavorite,
    )
    DropdownMenuItem(text = { Text("Collections…") }, leadingIcon = { Icon(Icons.Filled.LibraryBooks, null) }, onClick = onShelves)
    DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, onClick = onRename)
    DropdownMenuItem(text = { Text("Share original file") }, leadingIcon = { Icon(Icons.Filled.Share, null) }, onClick = onShare)
    if (book.format == BookFormat.PDF && book.annotated) {
        DropdownMenuItem(text = { Text("Share PDF with annotations") }, leadingIcon = { Icon(Icons.Filled.Draw, null) }, onClick = onExport)
    }
    HorizontalDivider()
    DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Filled.Delete, null) }, onClick = onDelete)
}
