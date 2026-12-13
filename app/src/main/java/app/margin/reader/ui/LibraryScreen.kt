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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

enum class LibraryFilter(val label: String) { RECENT("Recent"), FAVORITES("Favorites"), ANNOTATED("Annotated"), ALL("All files") }
enum class LibrarySort(val label: String) { RECENT("Last opened"), ADDED("Date added"), TITLE("Title") }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    importing: Boolean,
    onImport: (List<android.net.Uri>) -> Unit,
    onOpen: (BookEntry) -> Unit,
    snackbar: SnackbarHostState,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val books by Library.books.collectAsState()
    var filter by rememberSaveable { mutableStateOf(LibraryFilter.RECENT) }
    var sort by rememberSaveable { mutableStateOf(LibrarySort.valueOf(Prefs.librarySort(context))) }
    var grid by rememberSaveable { mutableStateOf(Prefs.libraryGrid(context)) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<BookEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<BookEntry?>(null) }
    var appearanceOpen by remember { mutableStateOf(false) }
    val theme = LocalAppTheme.current

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onImport(uris)
    }
    fun pick() = picker.launch(arrayOf("application/pdf", "application/epub+zip"))

    // If "Recent" would be empty (fresh install), show everything instead.
    val effectiveFilter = if (filter == LibraryFilter.RECENT && books.none { it.lastOpenedAt > 0 }) LibraryFilter.ALL else filter
    val shown = books
        .filter {
            when (effectiveFilter) {
                LibraryFilter.RECENT -> it.lastOpenedAt > 0
                LibraryFilter.FAVORITES -> it.favorite
                LibraryFilter.ANNOTATED -> it.annotated
                LibraryFilter.ALL -> true
            }
        }
        .filter { query.isBlank() || it.title.contains(query, true) || it.fileName.contains(query, true) }
        .let { list ->
            when {
                effectiveFilter == LibraryFilter.RECENT -> list.sortedByDescending { it.lastOpenedAt }
                sort == LibrarySort.TITLE -> list.sortedBy { it.title.lowercase() }
                sort == LibrarySort.ADDED -> list.sortedByDescending { it.addedAt }
                else -> list.sortedByDescending { maxOf(it.lastOpenedAt, it.addedAt) }
            }
        }

    Box(Modifier.fillMaxSize()) {
    ThemedBackground(theme)
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (searchOpen) {
                        TextField(
                            value = query, onValueChange = { query = it },
                            placeholder = { Text("Search your files") }, singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else Text("TrueScribe", fontWeight = FontWeight.SemiBold)
                },
                actions = {
                    IconButton(onClick = { searchOpen = !searchOpen; if (!searchOpen) query = "" }) {
                        Icon(if (searchOpen) Icons.Filled.Close else Icons.Filled.Search, "Search files")
                    }
                    Box {
                        IconButton(onClick = { sortMenu = true }) { Icon(Icons.Filled.Sort, "Sort") }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            LibrarySort.entries.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(s.label, fontWeight = if (s == sort) FontWeight.Bold else null) },
                                    onClick = { sort = s; Prefs.setLibrarySort(context, s.name); sortMenu = false },
                                )
                            }
                        }
                    }
                    IconButton(onClick = { grid = !grid; Prefs.setLibraryGrid(context, grid) }) {
                        Icon(if (grid) Icons.Filled.ViewAgenda else Icons.Filled.GridView, if (grid) "List view" else "Grid view")
                    }
                    IconButton(onClick = { appearanceOpen = true }) { Icon(Icons.Filled.Palette, "Appearance and themes") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = theme.bar, titleContentColor = theme.text,
                    actionIconContentColor = theme.text, navigationIconContentColor = theme.text,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { pick() },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text("Open file") },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = Color.Transparent,
        contentColor = theme.text,
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LibraryFilter.entries.forEach { f ->
                    val count = when (f) {
                        LibraryFilter.RECENT -> books.count { it.lastOpenedAt > 0 }
                        LibraryFilter.FAVORITES -> books.count { it.favorite }
                        LibraryFilter.ANNOTATED -> books.count { it.annotated }
                        LibraryFilter.ALL -> books.size
                    }
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text(if (count > 0) "${f.label}  $count" else f.label) },
                        leadingIcon = {
                            Icon(
                                when (f) {
                                    LibraryFilter.RECENT -> Icons.Filled.History
                                    LibraryFilter.FAVORITES -> Icons.Filled.Star
                                    LibraryFilter.ANNOTATED -> Icons.Filled.Draw
                                    LibraryFilter.ALL -> Icons.Filled.LibraryBooks
                                }, null, Modifier.size(18.dp),
                            )
                        },
                    )
                }
            }
            if (importing) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))

            if (shown.isEmpty()) {
                EmptyState(filter = effectiveFilter, hasBooks = books.isNotEmpty(), searching = query.isNotBlank(), onOpen = { pick() })
            } else {
                val itemActions: @Composable (BookEntry, () -> Unit) -> Unit = { book, dismiss ->
                    BookMenu(
                        book = book,
                        onFavorite = { scope.launch { Library.setFavorite(book.id, !book.favorite) }; dismiss() },
                        onRename = { renameTarget = book; dismiss() },
                        onShare = { scope.launch { Export.shareOriginal(context, book) }; dismiss() },
                        onExport = {
                            dismiss()
                            scope.launch {
                                try {
                                    val f = Export.annotatedPdf(context, book)
                                    Export.share(context, f, "application/pdf")
                                } catch (e: Throwable) {
                                    snackbar.showSnackbar(e.message ?: "Export failed")
                                }
                            }
                        },
                        onDelete = { deleteTarget = book; dismiss() },
                    )
                }
                if (grid) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(150.dp),
                        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        items(shown, key = { it.id }) { book ->
                            BookCard(book, onOpen = { onOpen(book) },
                                onToggleFavorite = { scope.launch { Library.setFavorite(book.id, !book.favorite) } },
                                menu = itemActions)
                        }
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                        items(shown, key = { it.id }) { book ->
                            BookRow(book, onOpen = { onOpen(book) },
                                onToggleFavorite = { scope.launch { Library.setFavorite(book.id, !book.favorite) } },
                                menu = itemActions)
                            HorizontalDivider(Modifier.padding(start = 88.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }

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
}

@Composable
private fun EmptyState(filter: LibraryFilter, hasBooks: Boolean, searching: Boolean, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.LibraryBooks, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(16.dp))
        val msg = when {
            searching -> "No files match your search."
            !hasBooks -> "Open a PDF or EPUB to start your library.\nFiles are copied into the app so they open instantly."
            filter == LibraryFilter.FAVORITES -> "Tap the star on any file to keep it here."
            filter == LibraryFilter.ANNOTATED -> "Files you write or highlight in show up here."
            else -> "Nothing here yet."
        }
        Text(msg, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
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
    DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, onClick = onRename)
    DropdownMenuItem(text = { Text("Share original file") }, leadingIcon = { Icon(Icons.Filled.Share, null) }, onClick = onShare)
    if (book.format == BookFormat.PDF && book.annotated) {
        DropdownMenuItem(text = { Text("Share PDF with annotations") }, leadingIcon = { Icon(Icons.Filled.Draw, null) }, onClick = onExport)
    }
    HorizontalDivider()
    DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Filled.Delete, null) }, onClick = onDelete)
}
