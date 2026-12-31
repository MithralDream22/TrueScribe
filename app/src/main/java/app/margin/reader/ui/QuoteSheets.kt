package app.margin.reader.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.margin.reader.data.BookEntry
import app.margin.reader.data.BookFormat
import app.margin.reader.data.Citations
import app.margin.reader.data.CiteStyle
import app.margin.reader.data.Export
import app.margin.reader.data.Library
import app.margin.reader.data.PageStart
import app.margin.reader.data.QuoteItem
import app.margin.reader.data.QuotesFile
import app.margin.reader.data.Rich
import app.margin.reader.data.SourceField
import app.margin.reader.data.SourceInfo
import app.margin.reader.data.SourceKind
import app.margin.reader.data.TextHighlight
import app.margin.reader.data.plain
import app.margin.reader.reader.ReaderController
import app.margin.reader.pdf.MuDoc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

fun Rich.annotated(): AnnotatedString = buildAnnotatedString {
    for ((t, italic) in this@annotated) if (italic) withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(t) } else append(t)
}

// ====================================================================== after tapping Quote

@Composable
fun QuoteSavedNote(ctrl: ReaderController, id: String, modifier: Modifier) {
    val theme = LocalAppTheme.current
    val h = ctrl.highlights.firstOrNull { it.id == id } ?: return
    LaunchedEffect(id) { delay(7000); if (ctrl.quoteSaved?.first == id) ctrl.quoteSaved = null }
    val bg = if (theme.isDark) Color(0xFFF3ECEF) else Color(0xFF2B2230)
    val fg = if (theme.isDark) Color(0xFF2B2230) else Color.White
    val page = h.printedPage(ctrl.source)
    Surface(modifier.padding(horizontal = 16.dp).widthIn(max = 560.dp), shape = RoundedCornerShape(18.dp), color = bg, contentColor = fg, shadowElevation = 8.dp) {
        Column(Modifier.padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 2.dp)) {
            Text(buildAnnotatedString { append(if (ctrl.quoteSaved?.second == false) "Already saved" else "Saved"); if (ctrl.source.named) { append(": "); append(ctrl.citationFor(h).annotated()) } }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(
                when {
                    !ctrl.source.named -> "Add the source once, and every quote of this file gets its citation."
                    ctrl.isEpub -> if (page.isEmpty()) "An EPUB has no printed page. Add it under Change page." else "Page $page in print"
                    page.isEmpty() -> "This page comes before the first printed page you set."
                    ctrl.source.starts.isEmpty() && h.quotePage.isBlank() -> "Page ${h.page + 1} of this PDF. Set the printed page number under Source."
                    else -> "Page $page in print, page ${h.page + 1} of this PDF"
                },
                style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.85f), modifier = Modifier.padding(top = 2.dp, end = 10.dp),
            )
            Row(Modifier.align(Alignment.End)) {
                if (ctrl.quoteSaved?.second == true) TextButton(onClick = { ctrl.undoQuote() }) { Text("Undo", color = fg) }
                if (!ctrl.source.named) TextButton(onClick = { ctrl.quoteSaved = null; ctrl.sourceOpen = true }) { Text("Add source", color = fg) }
                TextButton(onClick = { ctrl.quoteSaved = null; ctrl.quotesTab = true; ctrl.openNotesFor(id) }) { Text("Open quotes", color = fg) }
            }
        }
    }
}

// ====================================================================== the Quotes list in the dock

@Composable
fun QuotesList(ctrl: ReaderController, tall: Boolean) {
    val theme = LocalAppTheme.current
    val quotes = ctrl.sortedHighlights()
    val shown = if (tall) quotes else quotes.filter { it.page == ctrl.page }
    val state = rememberLazyListState()
    LaunchedEffect(ctrl.activeHighlightId) { shown.indexOfFirst { it.id == ctrl.activeHighlightId }.takeIf { it >= 0 }?.let { state.animateScrollToItem(it + 1) } }
    val empty = if (quotes.isEmpty()) "Select text and pick a category, Note or Quote. Every passage you save collects here with its citation." else "No quotes on this page. Raise the dock to see all ${quotes.size}."
    if (tall) LazyColumn(state = state, contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "source") { SourceCard(ctrl, Modifier.fillMaxWidth()) }
        if (shown.isEmpty()) item(key = "empty") { Text(empty, style = MaterialTheme.typography.bodyMedium, color = theme.muted, modifier = Modifier.padding(8.dp)) }
        items(shown, key = { it.id }) { h -> QuoteCard(ctrl, h, true, Modifier.fillMaxWidth()) }
    } else LazyRow(state = state, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "source") { SourceCard(ctrl, Modifier.width(250.dp).height(176.dp)) }
        if (shown.isEmpty()) item(key = "empty") { Text(empty, style = MaterialTheme.typography.bodyMedium, color = theme.muted, modifier = Modifier.width(260.dp).padding(8.dp)) }
        items(shown, key = { it.id }) { h -> QuoteCard(ctrl, h, false, Modifier.width(300.dp).height(176.dp)) }
    }
}

@Composable
private fun SourceCard(ctrl: ReaderController, modifier: Modifier) {
    val theme = LocalAppTheme.current
    val s = ctrl.source
    Surface(shape = RoundedCornerShape(16.dp), color = theme.soft, contentColor = theme.onSoft, modifier = modifier.clickable { ctrl.sourceOpen = true }) {
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 4.dp)) {
            if (s.named) Text(Citations.entry(s, ctrl.citeStyle).annotated(), style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
            else Text("No source yet. Add author, title and year once, and every quote below gets its citation.", style = MaterialTheme.typography.bodyMedium)
            Text(
                when {
                    ctrl.isEpub -> "An EPUB has no printed pages; add them quote by quote."
                    s.starts.isEmpty() -> "Printed page numbers not set yet"
                    else -> s.starts.minBy { it.pdf }.let { "Page ${it.pdf} of the PDF is page ${it.print}" }
                },
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp), maxLines = 2,
            )
            TextButton(onClick = { ctrl.sourceOpen = true }, contentPadding = PaddingValues(0.dp)) { Text(if (s.named) "Change source" else "Add source", color = theme.onSoft, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun QuoteCard(ctrl: ReaderController, h: TextHighlight, tall: Boolean, modifier: Modifier) {
    val theme = LocalAppTheme.current
    var menu by remember { mutableStateOf(false) }
    var editText by remember { mutableStateOf(false) }
    var editPage by remember { mutableStateOf(false) }
    val selected = h.id == ctrl.activeHighlightId
    val page = h.printedPage(ctrl.source)
    Surface(
        shape = RoundedCornerShape(16.dp), color = if (selected) theme.bar else theme.field,
        border = if (selected) BorderStroke(2.dp, theme.accent) else null,
        modifier = modifier.clickable { ctrl.focusHighlight(h.id); ctrl.popupHiddenFor = h.id },
    ) {
        Column(Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(ctrl.citationFor(h).annotated(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = theme.accent,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (!ctrl.isEpub) Text("PDF page ${h.page + 1}", style = MaterialTheme.typography.labelMedium, color = theme.muted, maxLines = 1, modifier = Modifier.padding(start = 10.dp))
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Change this quote", tint = theme.muted) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Change page…") }, onClick = { menu = false; editPage = true })
                        DropdownMenuItem(text = { Text("Edit text…") }, onClick = { menu = false; editText = true })
                        DropdownMenuItem(text = { Text(if (h.hasNote) "Edit note…" else "Add note…") }, onClick = { menu = false; ctrl.focusHighlight(h.id); ctrl.noteEditorFor = h.id })
                        DropdownMenuItem(text = { Text("Copy with citation") }, onClick = { menu = false; ctrl.copyText("“${h.quoted}” ${ctrl.citationFor(h).plain}") })
                    }
                }
            }
            Text("“${h.quoted}”", style = MaterialTheme.typography.bodyMedium, maxLines = if (tall) 8 else if (h.hasNote) 3 else 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 10.dp))
            if (h.hasNote) Text(h.note, style = MaterialTheme.typography.bodySmall, color = theme.muted, maxLines = if (tall) 4 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 10.dp, top = 4.dp))
            val tag = ctrl.tagFor(h)
            if (tag.isNotBlank()) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(Color(h.color), CircleShape)); Spacer(Modifier.width(6.dp))
                Text(tag, style = MaterialTheme.typography.labelMedium, color = theme.muted)
            }
            if (tall && ctrl.source.named) Text(Citations.entry(ctrl.source, ctrl.citeStyle).annotated(), style = MaterialTheme.typography.bodySmall, color = theme.muted, modifier = Modifier.padding(top = 6.dp, end = 10.dp))
        }
    }
    if (editText) EditDialog("Wording of the quote", h.quoted, "Correct the text as it stands in print. The mark on the page stays.", lines = true, { editText = false }) { ctrl.setQuoteText(h.id, it) }
    if (editPage) EditDialog("Printed page", page, if (ctrl.isEpub) "The page in the printed edition." else "Only for this quote. Leave it empty to count from the source's first page again.", lines = false, { editPage = false }) { ctrl.setQuotePage(h.id, it) }
}

@Composable
private fun EditDialog(title: String, value: String, hint: String, lines: Boolean, onClose: () -> Unit, onSave: (String) -> Unit) {
    var v by remember { mutableStateOf(value) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(v, { v = it }, singleLine = !lines, maxLines = 10, modifier = Modifier.fillMaxWidth())
                Text(hint, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(v); onClose() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

// ====================================================================== source of a file

/** [pageCount] 0 hides the page numbers (EPUB). Closing the sheet in any way saves. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceSheet(
    fileTitle: String, initial: SourceInfo, pageCount: Int, startPage: Int, style: CiteStyle, onStyle: (CiteStyle) -> Unit,
    thumb: (suspend (Int) -> ImageBitmap?)?, onDone: (SourceInfo) -> Unit,
) {
    val theme = LocalAppTheme.current
    var s by remember { mutableStateOf(initial) }
    ModalBottomSheet(onDismissRequest = { onDone(s) }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = theme.sheet.copy(alpha = 1f), contentColor = theme.text) {
        SourceForm(fileTitle, s, { s = it }, pageCount, startPage, style, onStyle, thumb) { onDone(s) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SourceForm(
    fileTitle: String, s: SourceInfo, change: (SourceInfo) -> Unit, pageCount: Int, startPage: Int, style: CiteStyle, onStyle: (CiteStyle) -> Unit,
    thumb: (suspend (Int) -> ImageBitmap?)?, onDone: () -> Unit,
) {
    val theme = LocalAppTheme.current
    var paste by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Source of this file", style = MaterialTheme.typography.titleLarge)
                Text(fileTitle, style = MaterialTheme.typography.bodySmall, color = theme.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Button(onClick = onDone) { Text("Done") }
        }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            Segmented(CiteStyle.entries.map { it.label }, style.ordinal) { onStyle(CiteStyle.entries[it]) }
        }
        Surface(shape = RoundedCornerShape(16.dp), color = theme.field, contentColor = theme.text, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                if (s.named || s.custom.isNotBlank()) Text(Citations.entry(s, style).annotated(), style = MaterialTheme.typography.bodyLarge)
                else Text("The citation appears here as you fill in the details.", style = MaterialTheme.typography.bodyMedium, color = theme.muted)
            }
        }
        OutlinedButton(onClick = { paste = true }) { Text("Paste a citation") }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SourceKind.entries.forEach { k ->
                val on = s.kind == k
                Box(
                    Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(if (on) theme.soft else Color.Transparent)
                        .border(1.dp, if (on) Color.Transparent else theme.line, RoundedCornerShape(20.dp))
                        .clickable(role = Role.RadioButton) { change(s.copy(kind = k)) }.padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(k.label, style = MaterialTheme.typography.labelLarge, color = if (on) theme.onSoft else theme.text) }
            }
        }
        val short = setOf(SourceField.VOLUME, SourceField.ISSUE)
        var i = 0
        val fields = s.kind.fields
        while (i < fields.size) {
            val f = fields[i]
            if (f in short && fields.getOrNull(i + 1) in short) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SourceInput(s, f, Modifier.weight(1f), change); SourceInput(s, fields[i + 1], Modifier.weight(1f), change)
                }
                i += 2
            } else { SourceInput(s, f, Modifier.fillMaxWidth(), change); i++ }
        }
        if (s.custom.isNotBlank()) {
            OutlinedTextField(s.custom, { change(s.copy(custom = it)) }, label = { Text("Citation word for word") }, supportingText = { Text("Used as it stands. *Stars* make italics. Empty it to use the details above.") }, modifier = Modifier.fillMaxWidth())
        }

        if (pageCount > 0) PageNumbers(s, change, pageCount, startPage, style, thumb)
    }
    if (paste) PasteDialog(style, { paste = false }) { p, raw -> change(p.copy(starts = s.starts, twoUp = s.twoUp, custom = raw)) }
}

@Composable
private fun SourceInput(s: SourceInfo, f: SourceField, modifier: Modifier, change: (SourceInfo) -> Unit) {
    val label = if (f == SourceField.CONTAINER) when (s.kind) { SourceKind.ARTICLE -> "Journal"; SourceKind.CHAPTER -> "Title of the collection"; else -> "Name of the website" } else f.label
    // The text in the field keeps a trailing space while you type
    OutlinedTextField(
        s.values[f.key].orEmpty(), { change(s.with(f, it)) }, label = { Text(label) }, singleLine = f != SourceField.TITLE, modifier = modifier,
        placeholder = if (f.hint.isEmpty()) null else { { Text(f.hint, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        keyboardOptions = if (f == SourceField.YEAR) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
    )
}

@Composable
private fun PasteDialog(style: CiteStyle, onClose: () -> Unit, onUse: (SourceInfo, String) -> Unit) {
    val context = LocalContext.current
    var raw by remember {
        val clip = (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)?.primaryClip
        mutableStateOf(clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()?.take(2000).orEmpty())
    }
    var exact by remember { mutableStateOf(false) }
    val found = remember(raw) { Citations.parse(raw) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Paste a citation") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(raw, { raw = it }, maxLines = 8, modifier = Modifier.fillMaxWidth(), placeholder = { Text("MLA, APA, Chicago, BibTeX or RIS") })
                if (found != null) {
                    Text("Read as ${found.kind.label.lowercase()}", style = MaterialTheme.typography.labelLarge)
                    found.kind.fields.filter { found[it].isNotEmpty() }.forEach { Text("${it.label}: ${found[it]}", style = MaterialTheme.typography.bodySmall) }
                    Text("Check the details afterwards.", style = MaterialTheme.typography.bodySmall)
                } else if (raw.isNotBlank()) Text("The parts could not be told apart. Fill in author, year and title by hand.", style = MaterialTheme.typography.bodySmall)
                Row(Modifier.clickable(role = Role.Switch) { exact = !exact }, verticalAlignment = Alignment.CenterVertically) {
                    Text("Keep the citation word for word", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(exact, { exact = it })
                }
            }
        },
        confirmButton = { TextButton(enabled = found != null || (exact && raw.isNotBlank()), onClick = { onUse(found ?: SourceInfo(), if (exact) raw.trim() else ""); onClose() }) { Text("Use") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

@Composable
private fun PageNumbers(s: SourceInfo, change: (SourceInfo) -> Unit, pageCount: Int, startPage: Int, style: CiteStyle, thumb: (suspend (Int) -> ImageBitmap?)?) {
    val theme = LocalAppTheme.current
    val starts = s.starts.ifEmpty { listOf(PageStart(1, 1)) }
    fun set(i: Int, v: PageStart) = change(s.copy(starts = starts.toMutableList().also { it[i] = v }))
    Text("Page numbers", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
    starts.forEachIndexed { i, p ->
        Surface(shape = RoundedCornerShape(16.dp), color = theme.field, contentColor = theme.text, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (i == 0) "Page of the PDF" else "From page of the PDF", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Stepper(p.pdf, 1, pageCount, "page of the PDF") { set(i, p.copy(pdf = it)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("is printed page", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Stepper(p.print, 1, 99999, "printed page") { set(i, p.copy(print = it)) }
                }
                if (i > 0) TextButton(onClick = { change(s.copy(starts = starts.filterIndexed { k, _ -> k != i })) }) { Text("Remove") }
            }
        }
    }
    if (thumb != null) LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), state = rememberLazyListState((startPage - 1).coerceIn(0, pageCount - 1))) {
        items(pageCount) { i ->
            val pic by produceState<ImageBitmap?>(null, i) { value = thumb(i) }
            Column(Modifier.width(76.dp).clip(RoundedCornerShape(10.dp)).clickable { set(0, starts[0].copy(pdf = i + 1)) }.semantics { contentDescription = "Count from page ${i + 1} of the PDF" }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val on = starts.any { it.pdf == i + 1 }
                Box(Modifier.width(68.dp).height(92.dp).clip(RoundedCornerShape(6.dp)).background(Color.White).border(if (on) 2.dp else 1.dp, if (on) theme.accent else theme.line, RoundedCornerShape(6.dp))) {
                    pic?.let { Image(it, null, Modifier.fillMaxSize()) }
                }
                Text(s.printed(i + 1, false, s.twoUp).replace("-", "–").ifEmpty { "none" }, style = MaterialTheme.typography.labelLarge, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = if (on) theme.accent else theme.text)
            }
        }
    }
    Row(Modifier.clickable(role = Role.Switch) { change(s.copy(twoUp = !s.twoUp)) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text("Two book pages side by side", style = MaterialTheme.typography.bodyLarge)
            Text("For scans of an open book. Left and right half get their own number.", style = MaterialTheme.typography.bodySmall, color = theme.muted)
        }
        Switch(s.twoUp, { change(s.copy(twoUp = it)) })
    }
    TextButton(onClick = {
        val last = starts.maxBy { it.pdf }
        val next = (last.pdf + 1).coerceAtMost(pageCount)
        change(s.copy(starts = starts + PageStart(next, (s.copy(starts = starts).printed(next) ?: 1) + 1)))
    }) { Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Numbers jump later on") }
    if (s.named) Text(buildAnnotatedString {
        append("A quote from page $startPage of the PDF is cited as ")
        append(Citations.inText(s, s.printed(startPage, false, false), style).annotated())
    }, style = MaterialTheme.typography.bodyMedium, color = theme.muted)
}

@Composable
private fun Stepper(value: Int, min: Int, max: Int, what: String, change: (Int) -> Unit) {
    var text by remember { mutableStateOf("$value") }
    LaunchedEffect(value) { if (text.toIntOrNull() != value) text = "$value" }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { change((value - 1).coerceAtLeast(min)) }, enabled = value > min) { Icon(Icons.Filled.Remove, "Lower $what") }
        OutlinedTextField(text, { t -> text = t.filter { it.isDigit() }.take(5); text.toIntOrNull()?.takeIf { it in min..max }?.let(change) },
            singleLine = true, modifier = Modifier.width(92.dp).semantics { contentDescription = what }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            isError = text.toIntOrNull()?.let { it in min..max } != true)
        IconButton(onClick = { change((value + 1).coerceAtMost(max)) }, enabled = value < max) { Icon(Icons.Filled.Add, "Raise $what") }
    }
}

// ====================================================================== export

private class ExportBook(val entry: BookEntry, val source: SourceInfo, val marks: List<TextHighlight>)

/** On scans of double pages, finds the half of older passages in a file that is not open, so their page number is right. */
private suspend fun measured(b: BookEntry, s: SourceInfo, marks: List<TextHighlight>): List<TextHighlight> {
    if (!s.twoUp || b.format == BookFormat.EPUB || marks.none { it.startsRight == null }) return marks
    return try {
        val d = MuDoc.open(Library.bookFile(b).absolutePath, null)
        try {
            d.measureAllPages {}
            marks.map { h -> val box = d.boxes.getOrNull(h.page); if (h.startsRight != null || box == null) h else h.withSides(box.x0, box.w) }
        } finally { withContext(NonCancellable) { d.close() } }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { marks }
}

enum class QuoteFormat(val label: String, val ending: String, val mime: String) {
    CLEANOFFICE("For CleanOffice", "quotes", QuotesFile.MIME), TEXT("Plain text", "txt", "text/plain"), MARKDOWN("Markdown", "md", QuotesFile.MIME)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuoteExportSheet(ctrl: ReaderController, onClose: (String?) -> Unit) {
    val theme = LocalAppTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val books = remember { mutableStateListOf<ExportBook>() }
    var loaded by remember { mutableStateOf(false) }
    val off = remember { mutableStateListOf<String>() }
    var format by remember { mutableStateOf(QuoteFormat.CLEANOFFICE) }
    var notes by remember { mutableStateOf(true) }
    var cats by remember { mutableStateOf(true) }
    var sourceFor by remember { mutableStateOf<ExportBook?>(null) }
    LaunchedEffect(Unit) {
        val open = ExportBook(ctrl.entry, ctrl.source, ctrl.sortedHighlights())
        val rest = Library.allHighlights().filter { it.first.id != open.entry.id }.groupBy({ it.first }, { it.second })
            .map { (b, l) ->
                val s = Library.loadMeta(b.id).source ?: SourceInfo()
                ExportBook(b, s, measured(b, s, l.sortedWith(compareBy({ it.page }, { it.top }))))
            }
        // The open file is chosen; the others are one tap away
        off += rest.map { it.entry.id }
        books += (listOf(open) + rest).filter { it.marks.isNotEmpty() }
        loaded = true
    }
    val chosen = books.filter { it.entry.id !in off }
    val n = chosen.sumOf { it.marks.size }
    fun content(): String {
        val list = chosen.map { b ->
            QuotesFile.Book(b.entry.id, b.entry.title, b.source, b.marks.map { h -> QuoteItem(h.id, h.quoted, h.printedPage(b.source), h.page + 1, ctrl.tagFor(h), h.note, h.createdAt) })
        }
        return if (format == QuoteFormat.CLEANOFFICE) QuotesFile.json(list, ctrl.citeStyle, notes, cats)
        else QuotesFile.text(list, ctrl.citeStyle, notes, cats, format == QuoteFormat.MARKDOWN)
    }
    fun name() = "Quotes ${LocalDate.now()}.${format.ending}"
    fun file(): File = File(File(context.cacheDir, "exports").apply { mkdirs() }, name()).apply { writeText(content()) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(format.mime)) { uri ->
        if (uri != null) scope.launch {
            try { Export.copyTo(context, file(), uri); onClose(if (n == 1) "1 quote saved" else "$n quotes saved") }
            catch (e: Throwable) { onClose(e.message ?: "Export failed") }
        }
    }
    ModalBottomSheet(onDismissRequest = { onClose(null) }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = theme.sheet.copy(alpha = 1f), contentColor = theme.text) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Export quotes", style = MaterialTheme.typography.titleLarge)
            Row(Modifier.horizontalScroll(rememberScrollState())) { Segmented(QuoteFormat.entries.map { it.label }, format.ordinal) { format = QuoteFormat.entries[it] } }
            if (loaded && books.isEmpty()) Text("No quotes yet. Every passage you save on a page counts as one.", color = theme.muted)
            LazyColumn(Modifier.heightIn(max = 300.dp)) {
                items(books, key = { it.entry.id }) { b ->
                    val on = b.entry.id !in off
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { if (on) off += b.entry.id else off -= b.entry.id }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(on, { if (on) off += b.entry.id else off -= b.entry.id })
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text(if (b.source.named) Citations.entry(b.source, ctrl.citeStyle).annotated() else AnnotatedString(b.entry.title), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text((if (b.marks.size == 1) "1 quote" else "${b.marks.size} quotes") + if (b.source.named) "" else ", no source yet", style = MaterialTheme.typography.bodySmall, color = theme.muted)
                        }
                        if (!b.source.named) TextButton(onClick = { sourceFor = b }) { Text("Add source") }
                    }
                }
            }
            ToggleRow("Send my notes along", notes) { notes = it }
            ToggleRow("Send categories along", cats) { cats = it }
            if (format == QuoteFormat.CLEANOFFICE) Text("In CleanOffice: Paper panel, Quotes, Import. Importing again adds only new quotes.", style = MaterialTheme.typography.bodySmall, color = theme.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(enabled = n > 0, onClick = { save.launch(name()) }, modifier = Modifier.weight(1f)) { Text("Save to a folder") }
                Button(enabled = n > 0, onClick = {
                    try { Export.share(context, file(), format.mime); onClose(null) } catch (e: Throwable) { onClose(e.message ?: "Export failed") }
                }, modifier = Modifier.weight(1f)) { Text("Share") }
            }
        }
    }
    sourceFor?.let { b ->
        val open = b.entry.id == ctrl.entry.id
        SourceSheet(b.entry.title, b.source, if (b.entry.format == BookFormat.EPUB) 0 else b.entry.pageCount, b.marks.first().page + 1, ctrl.citeStyle, ctrl::chooseCiteStyle, if (open) { i -> ctrl.thumb(i) } else null) { s ->
            sourceFor = null
            val i = books.indexOf(b)
            if (i >= 0) books[i] = ExportBook(b.entry, s, b.marks)
            if (open) ctrl.setSource(s) else scope.launch {
                Library.saveMeta(b.entry.id, Library.loadMeta(b.entry.id).copy(source = s))
                val marks = measured(b.entry, s, b.marks)
                val k = books.indexOfFirst { it.entry.id == b.entry.id }
                if (k >= 0) books[k] = ExportBook(b.entry, s, marks)
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Switch) { change(!on) }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(on, change)
    }
}
