package app.margin.reader.ui

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.toArgb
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
import app.margin.reader.reader.ToolConfig
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val PenColors = listOf(0xFF1B1B1F, 0xFF1F4FA8, 0xFFC62828, 0xFF2E7D32, 0xFF6A1B9A, 0xFFE65100).map { it.toInt() }
private val HighlighterColors = listOf(0xFFFFD54F, 0xFF9CE37D, 0xFFFF8FB1, 0xFF7FC8F8, 0xFFFFB74D, 0xFFC5A3FF).map { it.toInt() }

@Composable
fun ReaderScreen(entry: BookEntry, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val ctrl = remember(entry.id) { ReaderController(context, entry) }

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

@Composable
private fun ToolPalette(ctrl: ReaderController, modifier: Modifier) {
    val t = ctrl.tools
    var settingsFor by remember { mutableStateOf<ToolKind?>(null) }
    fun select(k: ToolKind) {
        if (t.tool == k) settingsFor = k else ctrl.updateTools(t.copy(tool = k))
    }
    Surface(
        modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
        shadowElevation = 6.dp,
    ) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                ToolButton(ToolIcons.Pen, "Pen", t.tool == ToolKind.PEN, Color(t.penColor)) { select(ToolKind.PEN) }
                DropdownMenu(settingsFor == ToolKind.PEN, onDismissRequest = { settingsFor = null }) {
                    ToolSettings(ctrl, ToolKind.PEN)
                }
            }
            Box {
                ToolButton(ToolIcons.Highlighter, "Highlighter", t.tool == ToolKind.HIGHLIGHTER, Color(t.hlColor)) { select(ToolKind.HIGHLIGHTER) }
                DropdownMenu(settingsFor == ToolKind.HIGHLIGHTER, onDismissRequest = { settingsFor = null }) {
                    ToolSettings(ctrl, ToolKind.HIGHLIGHTER)
                }
            }
            Box {
                ToolButton(ToolIcons.Eraser, "Eraser", t.tool == ToolKind.ERASER, null) { select(ToolKind.ERASER) }
                DropdownMenu(settingsFor == ToolKind.ERASER, onDismissRequest = { settingsFor = null }) {
                    EraserSettings(ctrl) { settingsFor = null }
                }
            }
            VerticalDivider(Modifier.height(24.dp).padding(horizontal = 4.dp))
            val straightOn = when (t.tool) {
                ToolKind.PEN -> t.penStraight
                ToolKind.HIGHLIGHTER -> t.hlStraight
                ToolKind.ERASER -> false
            }
            ToolButton(
                ToolIcons.StraightLine,
                if (straightOn) "Straight lines on" else "Straight lines off",
                selected = straightOn, accent = null, enabled = t.tool != ToolKind.ERASER,
            ) {
                when (t.tool) {
                    ToolKind.PEN -> ctrl.updateTools(t.copy(penStraight = !t.penStraight))
                    ToolKind.HIGHLIGHTER -> ctrl.updateTools(t.copy(hlStraight = !t.hlStraight))
                    ToolKind.ERASER -> {}
                }
            }
            IconButton(onClick = { ctrl.undo() }, enabled = ctrl.canUndo) { Icon(Icons.Filled.Undo, "Undo") }
            IconButton(onClick = { ctrl.redo() }, enabled = ctrl.canRedo) { Icon(Icons.Filled.Redo, "Redo") }
        }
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
            accent != null && selected -> accent.copy(alpha = 1f).let { if (it.luminanceIsLow()) MaterialTheme.colorScheme.onPrimaryContainer else it }
            selected -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        })
        if (accent != null) {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(width = 16.dp, height = 3.dp).background(accent, RoundedCornerShape(2.dp)))
        }
    }
}

private fun Color.luminanceIsLow(): Boolean = (0.299f * red + 0.587f * green + 0.114f * blue) < 0.25f

@Composable
private fun ToolSettings(ctrl: ReaderController, kind: ToolKind) {
    val t = ctrl.tools
    val isPen = kind == ToolKind.PEN
    Column(Modifier.width(300.dp).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(if (isPen) "Pen" else "Highlighter", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            (if (isPen) PenColors else HighlighterColors).forEach { c ->
                val selected = c == (if (isPen) t.penColor else t.hlColor)
                Box(
                    Modifier.size(32.dp)
                        .background(Color(c), CircleShape)
                        .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else Color(0x33000000), CircleShape)
                        .clickable { ctrl.updateTools(if (isPen) t.copy(penColor = c) else t.copy(hlColor = c)) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        val width = if (isPen) t.penWidth else t.hlWidth
        Text("Thickness  ${"%.1f".format(width)} pt", style = MaterialTheme.typography.bodySmall)
        Slider(
            value = width,
            onValueChange = { ctrl.updateTools(if (isPen) t.copy(penWidth = it) else t.copy(hlWidth = it)) },
            valueRange = if (isPen) 0.5f..6f else 4f..24f,
        )
        SwitchRow(
            "Straight lines",
            if (isPen) "Every pen stroke becomes a ruler-straight line" else "Every highlight becomes a straight bar",
            if (isPen) t.penStraight else t.hlStraight,
        ) { ctrl.updateTools(if (isPen) t.copy(penStraight = it) else t.copy(hlStraight = it)) }
        SwitchRow("Snap to 90°", "Straight lines lock to exactly horizontal or vertical", t.snap90) {
            ctrl.updateTools(t.copy(snap90 = it))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Tip: pause for a moment at the end of any stroke to straighten it.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EraserSettings(ctrl: ReaderController, dismiss: () -> Unit) {
    Column(Modifier.width(300.dp).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Stroke eraser", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            "Removes whole strokes. You can also erase without switching tools: hold the pen's side button, or use the eraser end of the stylus.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { ctrl.clearPage(); dismiss() }, enabled = ctrl.hasInkOnPage()) { Text("Clear this page") }
    }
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

@Suppress("unused")
private fun ToolConfig.colorFor(kind: ToolKind) = when (kind) {
    ToolKind.PEN -> penColor
    ToolKind.HIGHLIGHTER -> hlColor
    ToolKind.ERASER -> Color.Gray.toArgb()
}
