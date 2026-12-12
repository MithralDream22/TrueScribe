package app.margin.reader.ui

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.margin.reader.data.TextHighlight
import app.margin.reader.reader.Preset
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.margin.reader.KeyBus
import app.margin.reader.data.BookEntry
import app.margin.reader.data.BookFormat
import app.margin.reader.data.Export
import app.margin.reader.data.Prefs
import app.margin.reader.data.ToolKind
import app.margin.reader.reader.ReaderController
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val PenColors = listOf(0xFF1B1B1F, 0xFF1F4FA8, 0xFFC62828, 0xFF2E7D32, 0xFF6A1B9A, 0xFFE65100, 0xFF00838F, 0xFF757575).map { it.toInt() }
private val MarkerColors = listOf(0xFFFFD54F, 0xFF9CE37D, 0xFFFF8FB1, 0xFF7FC8F8, 0xFFFFB74D, 0xFFC5A3FF, 0xFF80CBC4, 0xFFB0BEC5).map { it.toInt() }

@Composable
fun ReaderScreen(entry: BookEntry, focusHighlightId: String? = null, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val ctrl = remember(entry.id) { ReaderController(context, entry).also { it.pendingFocusId = focusHighlightId } }
    // A deep link into an already open document.
    LaunchedEffect(focusHighlightId) {
        if (focusHighlightId != null && !ctrl.loading) ctrl.focusHighlight(focusHighlightId)
    }

    LaunchedEffect(ctrl) { ctrl.open() }
    DisposableEffect(ctrl) {
        KeyBus.reader = ctrl
        val lifecycle = (context as? ComponentActivity)?.lifecycle
        val obs = LifecycleEventObserver { _, ev -> if (ev == Lifecycle.Event.ON_STOP) ctrl.flush() }
        lifecycle?.addObserver(obs)
        onDispose {
            lifecycle?.removeObserver(obs)
            if (KeyBus.reader === ctrl) KeyBus.reader = null
            ctrl.close()
        }
    }

    // Immersive reading: system bars follow the reader chrome.
    val window = (context as? Activity)?.window
    LaunchedEffect(ctrl.chromeVisible) {
        val w = window ?: return@LaunchedEffect
        val c = WindowCompat.getInsetsController(w, w.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (ctrl.chromeVisible) c.show(WindowInsetsCompat.Type.systemBars()) else c.hide(WindowInsetsCompat.Type.systemBars())
    }
    DisposableEffect(Unit) {
        onDispose { window?.let { WindowCompat.getInsetsController(it, it.decorView).show(WindowInsetsCompat.Type.systemBars()) } }
    }

    BackHandler {
        when {
            ctrl.panelOpen -> ctrl.panelOpen = false
            ctrl.selection != null -> ctrl.clearSelection()
            ctrl.activeHighlightId != null -> ctrl.dismissPopup()
            ctrl.searchResults.isNotEmpty() -> ctrl.clearSearch()
            else -> onClose()
        }
    }

    val saveAs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) scope.launch {
            try {
                val f = ctrl.exportAnnotated()
                Export.copyTo(context, f, uri)
                snackbar.showSnackbar("Saved PDF with annotations")
            } catch (e: Throwable) {
                snackbar.showSnackbar(e.message ?: "Export failed")
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFFE9E6E1))) {
        val wide = maxWidth >= 720.dp
        AndroidView(factory = { ctrl.view }, modifier = Modifier.fillMaxSize())

        // ---------------- top: chrome + tool palette
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth()) {
            AnimatedVisibility(
                visible = ctrl.chromeVisible,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
            ) {
                TopChrome(
                    ctrl = ctrl,
                    onClose = onClose,
                    onSaveAs = { saveAs.launch(Export.suggestedName(ctrl.entry)) },
                    onShareAnnotated = {
                        scope.launch {
                            try { Export.share(context, ctrl.exportAnnotated(), "application/pdf") }
                            catch (e: Throwable) { snackbar.showSnackbar(e.message ?: "Export failed") }
                        }
                    },
                    onShareOriginal = { scope.launch { Export.shareOriginal(context, ctrl.entry) } },
                )
            }
            if (!ctrl.loading && ctrl.error == null) {
                ToolPalette(
                    ctrl,
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .then(if (ctrl.chromeVisible) Modifier else Modifier.statusBarsPadding())
                        .padding(top = 8.dp),
                )
            }
        }

        // ---------------- bottom: search navigator + page scrubber
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (ctrl.searchResults.isNotEmpty() && !ctrl.panelOpen) {
                SearchNavigator(ctrl, Modifier.padding(bottom = 10.dp).then(if (ctrl.chromeVisible) Modifier else Modifier.navigationBarsPadding()))
            }
            AnimatedVisibility(
                visible = ctrl.chromeVisible && !ctrl.loading && ctrl.error == null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) { PageScrubber(ctrl) }
        }

        // ---------------- navigation panel (left, reachable with the non-writing hand)
        if (!wide) {
            AnimatedVisibility(ctrl.panelOpen, enter = fadeIn(), exit = fadeOut()) {
                Box(
                    Modifier.fillMaxSize().background(Color(0x66000000))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { ctrl.panelOpen = false },
                )
            }
        }
        AnimatedVisibility(
            visible = ctrl.panelOpen,
            enter = slideInHorizontally { -it },
            exit = slideOutHorizontally { -it },
            modifier = Modifier.align(Alignment.CenterStart),
        ) {
            SidePanel(ctrl, compact = !wide, modifier = Modifier.width(if (wide) 380.dp else minOf(maxWidth * 0.9f, 420.dp)))
        }

        // ---------------- text selection toolbar / highlight popup
        val anchor = ctrl.overlayAnchor
        if (anchor != null && !ctrl.panelOpen && ctrl.noteEditorFor == null) {
            if (ctrl.selection != null && ctrl.selectionFinal) {
                SelectionToolbar(ctrl, anchor)
            } else if (ctrl.selection == null && ctrl.activeHighlightId != null) {
                HighlightPopup(ctrl, anchor) { removed ->
                    scope.launch {
                        val r = snackbar.showSnackbar("Highlight deleted", actionLabel = "Undo", duration = SnackbarDuration.Short)
                        if (r == SnackbarResult.ActionPerformed) ctrl.restoreHighlight(removed)
                    }
                }
            }
        }
        ctrl.noteEditorFor?.let { NoteEditor(ctrl, it) }

        if (ctrl.loading) CircularProgressIndicator(Modifier.align(Alignment.Center))
        ctrl.error?.let { msg ->
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(msg, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = onClose) { Text("Back to files") }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp))
    }
}

// ====================================================================== top bar

@Composable
private fun TopChrome(
    ctrl: ReaderController,
    onClose: () -> Unit,
    onSaveAs: () -> Unit,
    onShareAnnotated: () -> Unit,
    onShareOriginal: () -> Unit,
) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val chapter = ctrl.chapterFor(ctrl.page)
    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f), shadowElevation = 3.dp) {
        Row(
            Modifier.statusBarsPadding().fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.ArrowBack, "Back to files") }
            Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Text(ctrl.entry.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    chapter?.title ?: if (ctrl.pageCount > 0) "Page ${ctrl.page + 1} of ${ctrl.pageCount}" else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { ctrl.panelTab = app.margin.reader.reader.PanelTab.SEARCH; ctrl.panelOpen = true }) {
                Icon(Icons.Filled.Search, "Search text")
            }
            IconButton(onClick = { ctrl.panelTab = app.margin.reader.reader.PanelTab.CONTENTS; ctrl.panelOpen = !ctrl.panelOpen }) {
                Icon(Icons.Filled.List, "Contents, bookmarks and pages")
            }
            IconButton(onClick = { ctrl.toggleBookmark() }) {
                Icon(
                    if (ctrl.isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                    if (ctrl.isBookmarked) "Remove bookmark" else "Bookmark this page",
                    tint = if (ctrl.isBookmarked) MaterialTheme.colorScheme.secondary else LocalIconTint(),
                )
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More options") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    CheckItem("Swipe page by page", !ctrl.meta.continuous) { ctrl.setContinuous(false); menu = false }
                    CheckItem("Scroll continuously", ctrl.meta.continuous) { ctrl.setContinuous(true); menu = false }
                    HorizontalDivider()
                    CheckItem("Dark pages", ctrl.darkPages) { ctrl.toggleDarkPages() }
                    CheckItem("Draw with finger", ctrl.tools.fingerDraws) { ctrl.updateTools(ctrl.tools.copy(fingerDraws = !ctrl.tools.fingerDraws)) }
                    var vol by remember { mutableStateOf(Prefs.volumeKeys(context)) }
                    CheckItem("Volume keys turn pages", vol) { vol = !vol; Prefs.setVolumeKeys(context, vol) }
                    if (ctrl.entry.format == BookFormat.EPUB) {
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Text size  ${ctrl.meta.em.roundToInt()}") },
                            onClick = {},
                            trailingIcon = {
                                Row {
                                    IconButton(onClick = { ctrl.setFontSize((ctrl.meta.em - 1f).coerceAtLeast(6f)) }) { Icon(Icons.Filled.KeyboardArrowDown, "Smaller text") }
                                    IconButton(onClick = { ctrl.setFontSize((ctrl.meta.em + 1f).coerceAtMost(24f)) }) { Icon(Icons.Filled.KeyboardArrowUp, "Larger text") }
                                }
                            },
                        )
                    }
                    HorizontalDivider()
                    if (ctrl.entry.format == BookFormat.PDF) {
                        DropdownMenuItem(text = { Text("Save PDF with annotations…") }, onClick = { menu = false; onSaveAs() })
                        DropdownMenuItem(text = { Text("Share PDF with annotations") }, onClick = { menu = false; onShareAnnotated() })
                    }
                    DropdownMenuItem(text = { Text("Share original file") }, onClick = { menu = false; onShareOriginal() })
                }
            }
        }
    }
}

@Composable
private fun LocalIconTint(): Color = MaterialTheme.colorScheme.onSurface

@Composable
private fun CheckItem(label: String, checked: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onClick,
        leadingIcon = { if (checked) Icon(Icons.Filled.Check, null) else Spacer(Modifier.size(24.dp)) },
    )
}

// ====================================================================== tool palette

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ToolPalette(ctrl: ReaderController, modifier: Modifier) {
    val t = ctrl.tools
    /** Which popover is open: a preset editor (kind + index) or a tool info card. */
    var editing by remember { mutableStateOf<Pair<ToolKind, Int>?>(null) }
    var info by remember { mutableStateOf<ToolKind?>(null) }

    fun tapTool(k: ToolKind) {
        if (t.tool != k) { ctrl.updateTools(t.copy(tool = k)); return }
        // Tapping the active tool again opens its settings.
        if (t.presets(k) != null) editing = Pair(k, t.presetIndex(k)) else info = k
    }

    Surface(
        modifier.padding(horizontal = 8.dp),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToolButton(ToolIcons.Pen, "Pen", t.tool == ToolKind.PEN, Color(t.penColor)) { tapTool(ToolKind.PEN) }
            ToolButton(ToolIcons.Highlighter, "Highlighter", t.tool == ToolKind.HIGHLIGHTER, Color(t.hlColor)) { tapTool(ToolKind.HIGHLIGHTER) }
            ToolButton(ToolIcons.TextMarker, "Text marker", t.tool == ToolKind.TEXT_MARKER, Color(t.textColor)) { tapTool(ToolKind.TEXT_MARKER) }
            Box {
                ToolButton(ToolIcons.Select, "Select text", t.tool == ToolKind.SELECT, null) { tapTool(ToolKind.SELECT) }
                DropdownMenu(info == ToolKind.SELECT, onDismissRequest = { info = null }) {
                    InfoCard(
                        "Select text",
                        "Drag the pen across text to select it, then copy, search, highlight or add a note. " +
                            "With your finger, long-press a word and drag. Pull the blue handles to adjust.",
                    )
                }
            }
            Box {
                ToolButton(ToolIcons.Eraser, "Eraser", t.tool == ToolKind.ERASER, null) { tapTool(ToolKind.ERASER) }
                DropdownMenu(info == ToolKind.ERASER, onDismissRequest = { info = null }) {
                    EraserSettings(ctrl) { info = null }
                }
            }

            val kind = t.tool
            val presets = t.presets(kind)
            if (presets != null) {
                VerticalDivider(Modifier.height(24.dp).padding(horizontal = 4.dp))
                Box {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        presets.forEachIndexed { i, p ->
                            PresetDot(
                                preset = p, kind = kind, selected = i == t.presetIndex(kind),
                                onClick = {
                                    if (i == t.presetIndex(kind)) editing = Pair(kind, i)
                                    else ctrl.updateTools(t.selectPreset(kind, i))
                                },
                                onLongClick = { ctrl.updateTools(t.selectPreset(kind, i)); editing = Pair(kind, i) },
                            )
                        }
                    }
                    DropdownMenu(editing != null, onDismissRequest = { editing = null }) {
                        editing?.let { (k, i) -> PresetEditor(ctrl, k, i) }
                    }
                }
            }
            if (kind == ToolKind.PEN || kind == ToolKind.HIGHLIGHTER) {
                val straightOn = if (kind == ToolKind.PEN) t.penStraight else t.hlStraight
                ToolButton(
                    ToolIcons.StraightLine,
                    if (straightOn) "Straight lines on" else "Straight lines off",
                    selected = straightOn, accent = null,
                ) {
                    ctrl.updateTools(if (kind == ToolKind.PEN) t.copy(penStraight = !t.penStraight) else t.copy(hlStraight = !t.hlStraight))
                }
            }
            VerticalDivider(Modifier.height(24.dp).padding(horizontal = 4.dp))
            IconButton(onClick = { ctrl.undo() }, enabled = ctrl.canUndo) { Icon(Icons.Filled.Undo, "Undo") }
            IconButton(onClick = { ctrl.redo() }, enabled = ctrl.canRedo) { Icon(Icons.Filled.Redo, "Redo") }
        }
    }
}

/** One of a tool's three presets: a colour dot sized by thickness. Tap to use, tap again (or hold) to edit. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PresetDot(preset: Preset, kind: ToolKind, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val inner = when (kind) {
        ToolKind.PEN -> (8f + preset.width * 3f).coerceIn(8f, 24f)
        ToolKind.HIGHLIGHTER -> (8f + preset.width * 0.7f).coerceIn(10f, 24f)
        else -> 20f
    }
    Box(
        Modifier.padding(horizontal = 2.dp).size(40.dp)
            .border(if (selected) 2.dp else 0.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(inner.dp)
                .background(Color(preset.color), if (kind == ToolKind.PEN) CircleShape else RoundedCornerShape(3.dp))
                .border(1.dp, Color(0x33000000), if (kind == ToolKind.PEN) CircleShape else RoundedCornerShape(3.dp)),
        )
    }
}

@Composable
private fun ToolButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    accent: Color?,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    Box(
        Modifier.padding(2.dp).size(44.dp).background(bg, CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = when {
            !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
            selected -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        })
        if (accent != null) {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(width = 16.dp, height = 3.dp).background(accent, RoundedCornerShape(2.dp)))
        }
    }
}

@Composable
private fun PresetEditor(ctrl: ReaderController, kind: ToolKind, index: Int) {
    val t = ctrl.tools
    val preset = t.presets(kind)?.getOrNull(index) ?: return
    val name = when (kind) {
        ToolKind.PEN -> "Pen"
        ToolKind.HIGHLIGHTER -> "Highlighter"
        else -> "Text marker"
    }
    val palette = if (kind == ToolKind.PEN) PenColors else MarkerColors
    fun edit(p: Preset) = ctrl.updateTools(t.editPreset(kind, index, p))
    Column(Modifier.width(312.dp).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("$name · preset ${index + 1}", style = MaterialTheme.typography.titleSmall)
        Text("Presets are shared by all your documents.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        ColorRow(palette, preset.color) { edit(preset.copy(color = it)) }
        if (kind != ToolKind.TEXT_MARKER) {
            Spacer(Modifier.height(12.dp))
            Text("Thickness  ${"%.1f".format(preset.width)} pt", style = MaterialTheme.typography.bodySmall)
            Slider(
                value = preset.width,
                onValueChange = { edit(preset.copy(width = it)) },
                valueRange = if (kind == ToolKind.PEN) 0.5f..6f else 4f..24f,
            )
            val straight = if (kind == ToolKind.PEN) t.penStraight else t.hlStraight
            SwitchRow(
                "Straight lines",
                if (kind == ToolKind.PEN) "Every pen stroke becomes a ruler-straight line" else "Every highlight becomes a straight bar",
                straight,
            ) { ctrl.updateTools(if (kind == ToolKind.PEN) t.copy(penStraight = it) else t.copy(hlStraight = it)) }
            SwitchRow("Snap to 90°", "Straight lines lock to exactly horizontal or vertical", t.snap90) {
                ctrl.updateTools(t.copy(snap90 = it))
            }
            Spacer(Modifier.height(6.dp))
            Text("Tip: pause for a moment at the end of any stroke to straighten it.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Spacer(Modifier.height(10.dp))
            Text(
                "Drag the pen across text to mark it. Tap a mark to change its colour or attach a note — notes collect in the Notes tab. " +
                    "Works on text PDFs, OCR-processed scans and ebooks.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ColorRow(colors: List<Int>, selected: Int, size: Int = 30, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        colors.forEach { c ->
            val isSel = (c and 0xFFFFFF) == (selected and 0xFFFFFF)
            Box(
                Modifier.size(size.dp)
                    .background(Color(c), CircleShape)
                    .border(if (isSel) 3.dp else 1.dp, if (isSel) MaterialTheme.colorScheme.primary else Color(0x33000000), CircleShape)
                    .clickable { onPick(c) },
            )
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    Column(Modifier.width(300.dp).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EraserSettings(ctrl: ReaderController, dismiss: () -> Unit) {
    Column(Modifier.width(300.dp).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Stroke eraser", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            "Removes whole pen and highlighter strokes (text marks are removed from their own menu). You can also erase without switching tools: hold the pen's side button, or use the eraser end of the stylus.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { ctrl.clearPage(); dismiss() }, enabled = ctrl.hasInkOnPage()) { Text("Clear this page") }
    }
}

// ====================================================================== text selection & highlight popups

/** Places a popup above (or, if there is no room, below) the selected text. */
private class AnchorPosition(private val anchor: IntRect, private val gap: Int, private val topInset: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val margin = gap
        val x = (anchor.center.x - popupContentSize.width / 2)
            .coerceIn(margin, maxOf(margin, windowSize.width - popupContentSize.width - margin))
        val above = anchor.top - gap - popupContentSize.height
        val below = anchor.bottom + gap * 3  // leave room for the selection handles
        val y = if (above >= topInset) above else minOf(below, windowSize.height - popupContentSize.height - margin)
        return IntOffset(x, y)
    }
}

@Composable
private fun AnchoredPopup(anchor: IntRect, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val gap = with(density) { 10.dp.roundToPx() }
    val top = with(density) { 96.dp.roundToPx() }
    Popup(
        popupPositionProvider = remember(anchor) { AnchorPosition(anchor, gap, top) },
        properties = PopupProperties(focusable = false, dismissOnClickOutside = false, clippingEnabled = true),
    ) {
        Surface(shape = RoundedCornerShape(16.dp), shadowElevation = 8.dp, tonalElevation = 2.dp,
            color = MaterialTheme.colorScheme.surfaceContainerHigh) { content() }
    }
}

@Composable
private fun SelectionToolbar(ctrl: ReaderController, anchor: IntRect) {
    val sel = ctrl.selection ?: return
    AnchoredPopup(anchor) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            ctrl.tools.textPresets.forEach { p ->
                Box(
                    Modifier.padding(4.dp).size(28.dp).background(Color(p.color), CircleShape)
                        .border(1.dp, Color(0x33000000), CircleShape)
                        .clickable { ctrl.createHighlight(sel, p.color, openNote = false) },
                )
            }
            VerticalDivider(Modifier.height(24.dp).padding(horizontal = 4.dp))
            IconButton(onClick = { ctrl.createHighlight(sel, ctrl.tools.textColor, openNote = true) }) { Icon(Icons.Filled.Comment, "Highlight and add note") }
            IconButton(onClick = { ctrl.copyText(sel.text); ctrl.clearSelection() }) { Icon(Icons.Filled.ContentCopy, "Copy") }
            IconButton(onClick = { ctrl.searchFor(sel.text) }) { Icon(Icons.Filled.Search, "Search for this text") }
            IconButton(onClick = { ctrl.clearSelection() }) { Icon(Icons.Filled.Close, "Cancel selection") }
        }
    }
}

@Composable
private fun HighlightPopup(ctrl: ReaderController, anchor: IntRect, onDeleted: (TextHighlight) -> Unit) {
    val h = ctrl.activeHighlight ?: return
    AnchoredPopup(anchor) {
        Column(Modifier.widthIn(max = 340.dp).padding(horizontal = 10.dp, vertical = 8.dp)) {
            val colors = (ctrl.tools.textPresets.map { it.color } + MarkerColors).distinctBy { it and 0xFFFFFF }.take(8)
            ColorRow(colors, h.color, size = 28) { ctrl.setHighlightColor(h.id, it) }
            if (h.hasNote) {
                Text(
                    h.note, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp).fillMaxWidth().clickable { ctrl.noteEditorFor = h.id }.padding(vertical = 4.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { ctrl.noteEditorFor = h.id }) {
                    Icon(Icons.Filled.Comment, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (h.hasNote) "Edit note" else "Add note")
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { ctrl.copyText(h.text) }) { Icon(Icons.Filled.ContentCopy, "Copy text") }
                IconButton(onClick = { ctrl.deleteHighlight(h.id)?.let(onDeleted) }) { Icon(Icons.Filled.Delete, "Delete highlight") }
            }
        }
    }
}

@Composable
private fun NoteEditor(ctrl: ReaderController, id: String) {
    val h = ctrl.highlights.firstOrNull { it.id == id }
    if (h == null) { ctrl.noteEditorFor = null; return }
    var text by remember(id) { mutableStateOf(h.note) }
    AlertDialog(
        onDismissRequest = { ctrl.noteEditorFor = null },
        title = { Text(if (h.hasNote) "Edit note" else "Add note") },
        text = {
            Column {
                Row(Modifier.height(IntrinsicSize.Min)) {
                    Box(Modifier.width(4.dp).fillMaxHeight().background(Color(h.color), RoundedCornerShape(2.dp)))
                    Text(
                        h.text, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic,
                        maxLines = 5, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    placeholder = { Text("Write a note…") }, minLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { ctrl.setHighlightNote(id, text); ctrl.noteEditorFor = null }) { Text("Save") } },
        dismissButton = { TextButton(onClick = { ctrl.noteEditorFor = null }) { Text("Cancel") } },
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

// ====================================================================== bottom

@Composable
private fun PageScrubber(ctrl: ReaderController) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shownPage = dragging?.roundToInt() ?: ctrl.page
    val chapter = ctrl.chapterFor(shownPage)
    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f), shadowElevation = 3.dp) {
        Column(Modifier.navigationBarsPadding().fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { ctrl.view.prevPage() }) { Icon(Icons.Filled.ChevronLeft, "Previous page") }
                Slider(
                    value = dragging ?: ctrl.page.toFloat(),
                    onValueChange = { dragging = it },
                    onValueChangeFinished = { dragging?.let { ctrl.goTo(it.roundToInt()) }; dragging = null },
                    valueRange = 0f..maxOf(1, ctrl.pageCount - 1).toFloat(),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { ctrl.view.nextPage() }) { Icon(Icons.Filled.ChevronRight, "Next page") }
            }
            Text(
                buildString {
                    append("${shownPage + 1} / ${ctrl.pageCount}")
                    if (chapter != null) append("  ·  ").append(chapter.title)
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SearchNavigator(ctrl: ReaderController, modifier: Modifier) {
    Surface(modifier.widthIn(max = 420.dp), shape = RoundedCornerShape(50), shadowElevation = 6.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            IconButton(onClick = { ctrl.prevHit() }) { Icon(Icons.Filled.KeyboardArrowUp, "Previous match") }
            Text(
                "“${ctrl.searchQuery.trim()}”  ${ctrl.activeHit + 1} of ${ctrl.searchResults.size}${if (ctrl.searching) "…" else ""}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
                    .clickable { ctrl.panelTab = app.margin.reader.reader.PanelTab.SEARCH; ctrl.panelOpen = true }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            )
            IconButton(onClick = { ctrl.nextHit() }) { Icon(Icons.Filled.KeyboardArrowDown, "Next match") }
            IconButton(onClick = { ctrl.clearSearch() }) { Icon(Icons.Filled.Close, "Close search") }
        }
    }
}
