package app.margin.reader.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import app.margin.reader.data.TextHighlight
import app.margin.reader.data.ToolKind
import app.margin.reader.data.Categories
import app.margin.reader.reader.FullView
import app.margin.reader.reader.ReaderController
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ====================================================================== top bar

/** Back, the title with the page number (which opens the page slider), search, bookmark and the menu. */
@Composable
fun ReaderTopBar(ctrl: ReaderController, onClose: () -> Unit, menu: @Composable () -> Unit) {
    val theme = LocalAppTheme.current
    Column(Modifier.fillMaxWidth().background(theme.sheet)) {
        Row(Modifier.padding(top = statusStrip()).fillMaxWidth().height(TopBarHeight - 1.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Ph.ArrowLeft, "Back to library", tint = theme.text) }
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = ctrl.pageCount > 0, onClickLabel = "Go to a page") { ctrl.sliderOpen = !ctrl.sliderOpen }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                Text(ctrl.entry.title, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = theme.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (ctrl.pageCount > 0) Text("Page ${ctrl.page + 1} of ${ctrl.pageCount}", fontSize = 14.sp, lineHeight = 18.sp, color = theme.muted, maxLines = 1)
            }
            IconButton(onClick = { ctrl.fullView = FullView.SEARCH }) { Icon(Ph.Search, "Search text", tint = theme.text) }
            IconButton(onClick = { ctrl.toggleBookmark() }) {
                Icon(
                    if (ctrl.isBookmarked) Ph.BookmarkFill else Ph.Bookmark,
                    if (ctrl.isBookmarked) "Remove bookmark" else "Bookmark this page",
                    tint = if (ctrl.isBookmarked) theme.bookmark else theme.text,
                )
            }
            menu()
        }
        HairLine()
    }
}

// ====================================================================== smart scrubber

private class Marker(val page: Int, val kind: Int, val color: Color)  // kind: 0 bookmark, 1 note, 2 search hit

/**
 * The page slider shows the whole file: chapters split the track, bookmarks, notes and search hits
 * sit on one lane above it, and dragging previews the page before you let go.
 */
@Composable
fun SmartScrubber(ctrl: ReaderController, modifier: Modifier = Modifier) {
    val theme = LocalAppTheme.current
    val n = maxOf(1, ctrl.pageCount)
    var dragging by remember { mutableStateOf<Int?>(null) }
    val shown = dragging ?: ctrl.page
    val chapter = ctrl.chapterFor(shown)
    val chapters = remember(ctrl.outline) { ctrl.outline.filter { it.page >= 0 }.sortedBy { it.page } }
    val markers = run {
        val list = ArrayList<Marker>()
        ctrl.searchResults.map { it.page }.distinct().forEach { list += Marker(it, 2, Color(0xFFE0A100)) }
        ctrl.highlights.filter { it.hasNote }.forEach { list += Marker(it.page, 1, Color(it.color)) }
        ctrl.bookmarkedPages.forEach { list += Marker(it, 0, theme.bookmark) }
        list
    }
    Surface(modifier.widthIn(max = 640.dp).fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = theme.sheet, contentColor = theme.text, shadowElevation = 8.dp, border = BorderStroke(1.dp, theme.line)) {
        Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { ctrl.view.prevPage() }) { Icon(Ph.CaretLeft, "Previous page") }
                Text(
                    buildString {
                        append("Page ${shown + 1} of ${ctrl.pageCount}")
                        if (chapter != null) append(" · ").append(chapter.title)
                    },
                    style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { ctrl.view.nextPage() }) { Icon(Ph.CaretRight, "Next page") }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp)) {
                val density = LocalDensity.current
                val wPx = with(density) { maxWidth.toPx() }
                fun xOf(p: Int) = (p + 0.5f) / n * wPx
                fun pageAt(x: Float) = ((x / wPx) * n).toInt().coerceIn(0, n - 1)
                val slop = with(density) { 14.dp.toPx() }
                val curChapterStart = chapters.lastOrNull { it.page <= shown }?.page
                Canvas(
                    Modifier.fillMaxSize()
                        .semantics { contentDescription = "Page ${shown + 1} of ${ctrl.pageCount}. Drag to move through the file." }
                        .pointerInput(n, markers.size, wPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                var x = down.position.x
                                var moved = false
                                dragging = pageAt(x)
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!c.pressed) break
                                    if (abs(c.position.x - down.position.x) > viewConfiguration.touchSlop) moved = true
                                    x = c.position.x
                                    dragging = pageAt(x)
                                    c.consume()
                                }
                                val target = if (!moved) markers.minByOrNull { abs(xOf(it.page) - x) }?.takeIf { abs(xOf(it.page) - x) < slop }?.page ?: pageAt(x)
                                else pageAt(x)
                                dragging = null
                                if (target != ctrl.page) ctrl.goTo(target)
                            }
                        },
                ) {
                    val laneY = 10.dp.toPx()
                    val trackTop = 26.dp.toPx(); val trackH = 14.dp.toPx()
                    // Chapter segments.
                    val starts = (listOf(0) + chapters.map { it.page }.filter { it > 0 }).distinct().sorted()
                    val gap = 2.dp.toPx()
                    starts.forEachIndexed { i, s ->
                        val e = if (i + 1 < starts.size) starts[i + 1] else n
                        val x0 = s.toFloat() / n * size.width + if (i > 0) gap / 2 else 0f
                        val x1 = e.toFloat() / n * size.width - if (i + 1 < starts.size) gap / 2 else 0f
                        val current = (curChapterStart ?: 0) == s
                        drawRoundRect(
                            if (current) theme.accent.copy(alpha = 0.45f) else theme.line,
                            topLeft = Offset(x0, trackTop), size = Size(maxOf(1f, x1 - x0), trackH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()),
                        )
                    }
                    // Markers.
                    for (m in markers) {
                        val x = xOf(m.page)
                        when (m.kind) {
                            2 -> drawRect(m.color, topLeft = Offset(x - 1.5.dp.toPx(), laneY - 8.dp.toPx()), size = Size(3.dp.toPx(), 16.dp.toPx()))
                            1 -> drawCircle(m.color.copy(alpha = 1f), radius = 5.dp.toPx(), center = Offset(x, laneY))
                            else -> {
                                val w = 9.dp.toPx(); val h = 14.dp.toPx(); val top = laneY - h / 2
                                val path = Path().apply {
                                    moveTo(x - w / 2, top); lineTo(x + w / 2, top); lineTo(x + w / 2, top + h)
                                    lineTo(x, top + h * 0.72f); lineTo(x - w / 2, top + h); close()
                                }
                                drawPath(path, m.color)
                            }
                        }
                    }
                    // Thumb.
                    val tx = xOf(shown)
                    drawCircle(theme.sheet, radius = 15.dp.toPx(), center = Offset(tx, trackTop + trackH / 2))
                    drawCircle(theme.accent, radius = 12.dp.toPx(), center = Offset(tx, trackTop + trackH / 2))
                }
                val d = dragging
                if (d != null) {
                    val bubbleW = with(density) { 170.dp.roundToPx() }
                    val x = (xOf(d) - bubbleW / 2f).roundToInt().coerceIn(0, maxOf(0, wPx.roundToInt() - bubbleW))
                    Popup(alignment = Alignment.TopStart, offset = IntOffset(x, -with(density) { 236.dp.roundToPx() }), properties = PopupProperties(focusable = false)) {
                        PagePreview(ctrl, d, Modifier.width(170.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PagePreview(ctrl: ReaderController, page: Int, modifier: Modifier) {
    val theme = LocalAppTheme.current
    val img by produceState<ImageBitmap?>(ctrl.cachedThumb(page), page) { if (value == null) value = ctrl.thumb(page) }
    val note = ctrl.highlights.firstOrNull { it.page == page && it.hasNote }
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = theme.sheet, contentColor = theme.text, shadowElevation = 10.dp) {
        Column(Modifier.padding(10.dp)) {
            Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(4.dp)).background(Color.White)) {
                img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            }
            Text("p. ${page + 1}" + (ctrl.chapterFor(page)?.title?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            if (note != null) Text("“${note.note}”", style = MaterialTheme.typography.bodySmall, color = theme.muted,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** After a jump, one tap returns to where you were (and again to hop forward). */
@Composable
fun BackChip(ctrl: ReaderController, modifier: Modifier = Modifier) {
    val b = ctrl.backPage ?: return
    val theme = LocalAppTheme.current
    Surface(modifier, shape = RoundedCornerShape(22.dp), color = theme.sheet, contentColor = theme.text, shadowElevation = 6.dp, border = BorderStroke(1.dp, theme.line)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clickable { ctrl.goBack() }.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Ph.Back, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Back to page ${b + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
            IconButton(onClick = { ctrl.dismissBack() }, modifier = Modifier.size(40.dp)) {
                Icon(Ph.Close, "Dismiss", tint = theme.muted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

// ====================================================================== tool wheel at the pen tip

@Composable
fun ToolWheel(ctrl: ReaderController, at: Offset, onDismiss: () -> Unit) {
    val theme = LocalAppTheme.current
    val t = ctrl.tools
    val density = LocalDensity.current
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color(0x1F2B2230))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
    ) {
        val sizeDp = 300.dp
        val sizePx = with(density) { sizeDp.toPx() }
        val maxW = with(density) { maxWidth.toPx() }; val maxH = with(density) { maxHeight.toPx() }
        val left = (at.x - sizePx / 2).coerceIn(0f, maxOf(0f, maxW - sizePx))
        val top = (at.y - sizePx / 2).coerceIn(0f, maxOf(0f, maxH - sizePx))
        Box(
            Modifier.offset { IntOffset(left.roundToInt(), top.roundToInt()) }.size(sizeDp)
                .shadow(14.dp, CircleShape).clip(CircleShape).background(theme.sheet)
                .pointerInput(Unit) { detectTapGestures { } },  // taps inside the ring don't close it
        ) {
            val c = 150f; val r = 112f
            ToolOrder.forEachIndexed { i, k ->
                val a = Math.toRadians((-90.0 + i * 360.0 / ToolOrder.size))
                val cx = c + r * cos(a).toFloat(); val cy = c + r * sin(a).toFloat()
                val active = t.tool == k
                Column(
                    Modifier.offset((cx - 34).dp, (cy - 34).dp).size(68.dp).clip(CircleShape)
                        .background(if (active) theme.accent else theme.soft)
                        .semantics { contentDescription = nameOf(k); selected = active }
                        .clickable(role = Role.Button) {
                            ctrl.updateTools(t.copy(tool = k))
                            if (t.presets(k) == null) onDismiss()
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(iconFor(k, filled = active), null, tint = if (active) theme.onAccent else theme.onSoft, modifier = Modifier.size(22.dp))
                    Text(nameOf(k).substringBefore(' '), style = MaterialTheme.typography.labelSmall, color = if (active) theme.onAccent else theme.onSoft)
                }
            }
            // Inner ring: the active tool's presets. Tap one to pick it and close.
            val ps = t.presets(t.tool)
            Box(Modifier.offset(80.dp, 80.dp).size(140.dp).clip(CircleShape).background(theme.field)) {
                ps?.forEachIndexed { i, p ->
                    val a = Math.toRadians(-90.0 + i * 120.0)
                    val px = 70f + 42f * cos(a).toFloat(); val py = 70f + 42f * sin(a).toFloat()
                    val on = i == t.presetIndex(t.tool)
                    Box(
                        Modifier.offset((px - 22).dp, (py - 22).dp).size(44.dp).clip(CircleShape).background(Color.White)
                            .border(if (on) 3.dp else 1.dp, if (on) theme.accent else Color(0x22000000), CircleShape)
                            .semantics { contentDescription = "${nameOf(t.tool)} preset ${i + 1}" }
                            .clickable(role = Role.Button) { ctrl.updateTools(t.selectPreset(t.tool, i)); onDismiss() },
                        contentAlignment = Alignment.Center,
                    ) {
                        val d = if (t.tool == ToolKind.PEN) (6f + p.width * 3f).coerceIn(6f, 22f) else 20f
                        Box(Modifier.size(d.dp).background(Color(p.color).copy(alpha = if (t.tool == ToolKind.PEN) 1f else 0.8f), CircleShape))
                    }
                }
            }
        }
    }
}

// ====================================================================== selection capsule

/** What to do with the selected text: save it under a category, or act on it. */
@Composable
fun SelectionCard(ctrl: ReaderController, anchor: IntRect, onLinkCopied: () -> Unit) {
    val sel = ctrl.selection ?: return
    val theme = LocalAppTheme.current
    var more by remember { mutableStateOf(false) }
    AnchoredPopup(anchor) {
        Column(Modifier.width(IntrinsicSize.Max).widthIn(max = 380.dp).padding(6.dp)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.SpaceBetween) {
                Categories.list.forEach { c ->
                    Row(
                        Modifier.height(44.dp).clip(RoundedCornerShape(12.dp))
                            .semantics(mergeDescendants = true) { contentDescription = "Save as ${c.name}" }
                            .clickable(role = Role.Button) { ctrl.markSelection(sel, c.color, openNote = false) }
                            .padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(16.dp).background(Color(c.color), CircleShape))
                        Spacer(Modifier.width(7.dp))
                        Text(c.name, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = theme.text, maxLines = 1)
                    }
                }
            }
            Box(Modifier.padding(vertical = 4.dp)) { HairLine() }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (!more) {
                    CardAction(Ph.WriteNote, "Note") { ctrl.markSelection(sel, ctrl.noteColor, openNote = true) }
                    CardAction(Ph.Copy, "Copy") { ctrl.copyText(sel.text); ctrl.clearSelection() }
                    CardAction(Ph.Define, "Define") { ctrl.define(sel.text) }
                    CardAction(Ph.Dots, "More") { more = true }
                } else {
                    CardAction(Ph.Search, "Search") { ctrl.searchFor(sel.text) }
                    CardAction(Ph.Link, "Copy link") { ctrl.copyLinkTo(sel); onLinkCopied() }
                    CardAction(Ph.ArrowLeft, "Back") { more = false }
                }
            }
        }
    }
}

@Composable
private fun CardAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    val theme = LocalAppTheme.current
    Column(
        Modifier.width(76.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = theme.text)
        Text(label, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = theme.text, maxLines = 1)
    }
}

// ====================================================================== note composer under the passage

/**
 * The note editor opens right under its passage (or above it, if the keyboard needs the room),
 * instead of a dialog in the middle of the screen. Tapping outside saves.
 */
@Composable
fun NoteComposer(ctrl: ReaderController, id: String, anchor: IntRect?) {
    val theme = LocalAppTheme.current
    val h = ctrl.highlights.firstOrNull { it.id == id }
    if (h == null) { LaunchedEffect(id) { ctrl.noteEditorFor = null }; return }
    var text by remember(id) { mutableStateOf(h.note) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(id) { focus.requestFocus() }
    fun save() { if (text.trim() != h.note) ctrl.setHighlightNote(id, text); ctrl.noteEditorFor = null }
    var cardH by remember { mutableIntStateOf(0) }
    BoxWithConstraints(
        Modifier.fillMaxSize().imePadding()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { save() },
    ) {
        val density = LocalDensity.current
        val wPx = with(density) { minOf(maxWidth - 24.dp, 540.dp).toPx() }
        val maxW = with(density) { maxWidth.toPx() }; val maxH = with(density) { maxHeight.toPx() }
        val gap = with(density) { 12.dp.toPx() }
        val estH = if (cardH > 0) cardH.toFloat() else with(density) { 240.dp.toPx() }
        val x = ((anchor?.center?.x?.toFloat() ?: (maxW / 2)) - wPx / 2).coerceIn(gap, maxOf(gap, maxW - wPx - gap))
        val y = when {
            anchor == null -> (maxH - estH) / 2
            anchor.bottom + gap + estH <= maxH - gap -> anchor.bottom + gap
            anchor.top - gap - estH >= gap -> anchor.top - gap - estH
            else -> maxH - estH - gap
        }.coerceAtLeast(gap)
        Surface(
            Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.width(with(density) { wPx.toDp() })
                .onSizeChanged { cardH = it.height }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
            shape = RoundedCornerShape(20.dp), color = theme.sheet, contentColor = theme.text, shadowElevation = 14.dp,
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.height(IntrinsicSize.Min)) {
                    Box(Modifier.width(3.dp).fillMaxHeight().background(Color(h.color), RoundedCornerShape(2.dp)))
                    Text("“${h.text}”", style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, color = theme.muted,
                        maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp))
                }
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    placeholder = { Text("Write a note…") }, minLines = 3, maxLines = 8,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val tag = ctrl.tagFor(h)
                    Text(if (tag.isNotBlank()) "Tagged “$tag” · saved with a link back here" else "Saved in Notes with a link back here",
                        style = MaterialTheme.typography.bodySmall, color = theme.muted, modifier = Modifier.weight(1f))
                    TextButton(onClick = { ctrl.noteEditorFor = null }) { Text("Cancel") }
                    TextButton(onClick = { save() }) { Text("Save", fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

// ====================================================================== notes workspace

/**
 * The notes dock: a sheet over the bottom of the page, so the page itself never shrinks.
 * Half shows this page's notes as a row of cards; Tall shows every note with category
 * filters and export. Close hides it completely. Drag or tap the grip to change its height.
 */
@Composable
fun NotesDock(ctrl: ReaderController, maxHeight: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val theme = LocalAppTheme.current
    var filter by remember { mutableStateOf<String?>(null) }   // null = all, "" = untagged, else tag
    var onlyNotes by remember { mutableStateOf(false) }
    var exportMenu by remember { mutableStateOf(false) }
    var editCats by remember { mutableStateOf(false) }
    val all = ctrl.sortedHighlights()
    val onPage = all.filter { it.page == ctrl.page }
    val tags = Categories.list.map { it.name to it.color }.distinctBy { it.first }
    val list = all.filter { h ->
        (!onlyNotes || h.hasNote) && when (filter) { null -> true; else -> ctrl.tagFor(h) == filter }
    }
    val tall = ctrl.notesTall
    val target = if (tall) (maxHeight * 0.62f).coerceAtLeast(320.dp) else 272.dp
    val height by androidx.compose.animation.core.animateDpAsState(target.coerceAtMost(maxHeight), label = "dock")
    var dragSum by remember { mutableStateOf(0f) }
    val narrow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 480
    Surface(modifier.fillMaxWidth().height(height), shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = theme.sheet, contentColor = theme.text, shadowElevation = 12.dp) {
        Column {
            // ---------------- grip: drag up for Tall, down for Half, down again to close; tap to switch
            Box(
                Modifier.fillMaxWidth().height(28.dp)
                    .semantics { contentDescription = if (tall) "Lower notes dock" else "Raise notes dock" }
                    .clickable(role = Role.Button) { ctrl.notesTall = !tall }
                    .pointerInput(tall) {
                        detectVerticalDragGestures(
                            onDragStart = { dragSum = 0f },
                            onDragEnd = {
                                val t = 40.dp.toPx()
                                when {
                                    dragSum < -t -> ctrl.notesTall = true
                                    dragSum > t && tall -> ctrl.notesTall = false
                                    dragSum > t -> ctrl.notesWorkspace = false
                                }
                            },
                        ) { _, dy: Float -> dragSum += dy }
                    },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.width(52.dp).height(5.dp).background(theme.muted.copy(alpha = 0.45f), RoundedCornerShape(3.dp))) }

            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Notes ${all.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                if (narrow) IconButton(onClick = { ctrl.notesTall = !tall }) {
                    Icon(if (tall) Ph.CaretDown else Ph.CaretUp, if (tall) "Lower notes dock" else "Raise notes dock")
                } else Row(Modifier.clip(RoundedCornerShape(18.dp)).background(theme.field).padding(3.dp)) {
                    listOf(false to "Half", true to "Tall").forEach { (v, label) ->
                        val on = tall == v
                        Box(
                            Modifier.height(34.dp).clip(RoundedCornerShape(15.dp)).background(if (on) theme.accent else Color.Transparent)
                                .semantics { selected = on }.clickable(role = Role.Tab) { ctrl.notesTall = v }.padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = if (on) theme.onAccent else theme.text) }
                    }
                }
                if (tall) Box {
                    IconButton(onClick = { exportMenu = true }, enabled = list.isNotEmpty()) { Icon(Ph.Export, "Export notes") }
                    DropdownMenu(expanded = exportMenu, onDismissRequest = { exportMenu = false }) {
                        ReaderController.NotesFormat.entries.forEach { f ->
                            DropdownMenuItem(text = { Text(f.label) }, onClick = { exportMenu = false; ctrl.exportNotes(list, f) })
                        }
                    }
                }
                IconButton(onClick = { ctrl.notesWorkspace = false }) { Icon(Ph.Close, "Close notes") }
            }

            if (!tall) {
                if (onPage.isEmpty()) {
                    Text(
                        if (all.isEmpty()) "Select text and pick a category or Note. Your marks and notes collect here."
                        else "No notes on this page. Tall shows all ${all.size}.",
                        style = MaterialTheme.typography.bodyMedium, color = theme.muted, modifier = Modifier.padding(20.dp),
                    )
                } else {
                    val rowState = androidx.compose.foundation.lazy.rememberLazyListState()
                    LaunchedEffect(ctrl.activeHighlightId) {
                        onPage.indexOfFirst { it.id == ctrl.activeHighlightId }.takeIf { it >= 0 }?.let { rowState.animateScrollToItem(it) }
                    }
                    androidx.compose.foundation.lazy.LazyRow(
                        state = rowState,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(onPage, key = { it.id }) { h ->
                            DockCard(ctrl, h, h.id == ctrl.activeHighlightId, Modifier.width(280.dp).height(176.dp))
                        }
                    }
                }
            } else {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Chip("All", filter == null) { filter = null }
                    tags.forEach { (name, color) -> Chip(name, filter == name, dot = Color(color)) { filter = if (filter == name) null else name } }
                    if (all.any { ctrl.tagFor(it).isBlank() }) Chip("Untagged", filter == "") { filter = if (filter == "") null else "" }
                    Chip("With notes", onlyNotes) { onlyNotes = !onlyNotes }
                    Chip("Edit categories…", false) { editCats = true }
                }
                if (list.isEmpty()) {
                    Text(
                        if (all.isEmpty()) "Select text and pick a category or Note. Your marks and notes collect here."
                        else "Nothing matches this filter.",
                        style = MaterialTheme.typography.bodyMedium, color = theme.muted, modifier = Modifier.padding(20.dp),
                    )
                } else {
                    val colState = androidx.compose.foundation.lazy.rememberLazyListState()
                    LaunchedEffect(ctrl.activeHighlightId) {
                        list.indexOfFirst { it.id == ctrl.activeHighlightId }.takeIf { it >= 0 }?.let { colState.animateScrollToItem(it) }
                    }
                    LazyColumn(state = colState, contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(list, key = { it.id }) { h -> WorkspaceCard(ctrl, h, h.id == ctrl.activeHighlightId) }
                    }
                }
            }
            if (editCats) CategoryEditor { editCats = false }
        }
    }
}

/** A compact card for the Half dock: category, the passage and the note. */
@Composable
private fun DockCard(ctrl: ReaderController, h: TextHighlight, selected: Boolean, modifier: Modifier) {
    val theme = LocalAppTheme.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) theme.sheet else theme.field,
        border = if (selected) BorderStroke(2.dp, Color(h.color)) else null,
        modifier = modifier.clickable { ctrl.focusHighlight(h.id) },
    ) {
        Column(Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(Color(h.color), CircleShape))
                Spacer(Modifier.width(6.dp))
                Text(ctrl.tagFor(h).ifBlank { "Untagged" }, style = MaterialTheme.typography.labelMedium, color = theme.muted,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f))
                IconButton(onClick = { ctrl.focusHighlight(h.id); ctrl.noteEditorFor = h.id }, modifier = Modifier.size(36.dp)) {
                    Icon(Ph.Edit, if (h.hasNote) "Edit note" else "Add note", tint = theme.muted, modifier = Modifier.size(18.dp))
                }
            }
            Text("“${h.text}”", style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = theme.muted,
                maxLines = if (h.hasNote) 2 else 5, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 10.dp))
            if (h.hasNote) Text(h.note, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 10.dp))
        }
    }
}

@Composable
private fun WorkspaceCard(ctrl: ReaderController, h: TextHighlight, selected: Boolean) {
    val theme = LocalAppTheme.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) theme.sheet else theme.field,
        border = if (selected) BorderStroke(2.dp, theme.accent) else null,
        modifier = Modifier.fillMaxWidth().clickable { ctrl.focusHighlight(h.id) },
    ) {
        Row(Modifier.height(IntrinsicSize.Min).padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(Color(h.color), RoundedCornerShape(2.dp)))
            Column(Modifier.weight(1f).padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row {
                    Text("p. ${h.page + 1}" + (ctrl.chapterFor(h.page)?.title?.let { " · $it" } ?: ""),
                        style = MaterialTheme.typography.labelMedium, color = theme.accent, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    val tag = ctrl.tagFor(h)
                    if (tag.isNotBlank()) Text(tag, style = MaterialTheme.typography.labelSmall, color = theme.muted)
                }
                Text("“${h.text}”", style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, color = theme.muted,
                    maxLines = 4, overflow = TextOverflow.Ellipsis)
                if (h.hasNote) Text(h.note, style = MaterialTheme.typography.bodyMedium)
            }
            IconButton(onClick = { ctrl.focusHighlight(h.id); ctrl.noteEditorFor = h.id }) {
                Icon(Ph.Edit, if (h.hasNote) "Edit note" else "Add note", tint = theme.muted)
            }
        }
    }
}
