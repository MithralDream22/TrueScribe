package app.margin.reader.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import app.margin.reader.data.Palette
import app.margin.reader.data.Categories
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.filled.ViewAgenda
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
import androidx.compose.material.icons.filled.FormatQuote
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
            ctrl.wheelAt != null -> ctrl.wheelAt = null
            ctrl.noteEditorFor != null -> ctrl.noteEditorFor = null
            ctrl.cropOpen -> ctrl.cropOpen = false
            ctrl.notesWorkspace -> ctrl.notesWorkspace = false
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

    val theme = LocalAppTheme.current
    var toolPanel by remember { mutableStateOf<ToolPanel?>(null) }
    var appearanceOpen by remember { mutableStateOf(false) }
    var stripShown by remember { mutableStateOf(Prefs.toolStrip(context)) }
    val toggleStrip = { stripShown = !stripShown; Prefs.setToolStrip(context, stripShown); toolPanel = null }
    // Page colour follows theme + the separate page-colour setting.
    LaunchedEffect(theme.id, Appearance.pageMode) { ctrl.setPageTint(pageTintFor(theme, Appearance.pageMode)) }

    LaunchedEffect(theme.id) { ctrl.view.quoteColor = theme.accent.toArgb() }

    val menu: @Composable () -> Unit = {
        ReaderMenu(
            ctrl = ctrl,
            onAppearance = { appearanceOpen = true },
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

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 720.dp
        val settingsWide = maxWidth >= 600.dp
        val ready = !ctrl.loading && ctrl.error == null
        val docked = Appearance.toolbar == ToolbarStyle.DOCKED
        val unified = docked && wide          // tablet: one bar with a tool strip
        val compact = docked && !wide         // phone: slim title bar with a tool row under it
        val density = LocalDensity.current
        var topH by remember { mutableIntStateOf(0) }
        var viewOrigin by remember { mutableStateOf(Offset.Zero) }
        val panelDocked = wide && ctrl.panelOpen && !ctrl.cropOpen
        val sheetOpen = ready && !docked && toolPanel != null
        val scrubberShown = ctrl.chromeVisible && ready && !sheetOpen && !ctrl.notesWorkspace
        ThemedBackground(theme)

        Row(Modifier.fillMaxSize()) {
            if (panelDocked) {
                SidePanel(ctrl, compact = false, docked = true,
                    modifier = Modifier.width(360.dp).padding(top = with(density) { topH.toDp() }))
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        factory = { ctrl.view },
                        modifier = Modifier.fillMaxSize().onGloballyPositioned { viewOrigin = it.positionInRoot() },
                    )
                    // ---------------- bottom of the page: back chip, search navigator, settings sheet, thumb bar, scrubber
                    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (ready) BackChip(ctrl, Modifier.padding(bottom = 10.dp))
                        if (ctrl.searchResults.isNotEmpty() && !(ctrl.panelOpen && !wide) && !sheetOpen) {
                            SearchNavigator(ctrl, Modifier.padding(bottom = 10.dp).then(if (scrubberShown) Modifier else Modifier.navigationBarsPadding()))
                        }
                        AnimatedVisibility(visible = sheetOpen, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                            toolPanel?.let { p ->
                                ToolSettingsSheet(ctrl, p, wide = settingsWide, onClose = { toolPanel = null }, modifier = Modifier.navigationBarsPadding())
                            }
                        }
                        AnimatedVisibility(
                            visible = scrubberShown,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut(),
                        ) { SmartScrubber(ctrl) }
                    }
                    // ---------------- notes dock: over the bottom of the page, which keeps its size
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val dockMax = maxHeight - 40.dp
                        androidx.compose.animation.AnimatedVisibility(
                            visible = ctrl.notesWorkspace && ready,
                            modifier = Modifier.align(Alignment.BottomCenter),
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut(),
                        ) {
                            NotesDock(ctrl, dockMax, Modifier.onSizeChanged { ctrl.view.bottomObstruction = if (ctrl.notesWorkspace) it.height.toFloat() else 0f })
                        }
                        LaunchedEffect(ctrl.notesWorkspace) { if (!ctrl.notesWorkspace) ctrl.view.bottomObstruction = 0f }
                    }
                }
            }
        }

        // ---------------- top: one bar (tablet), slim bar (phone) or the classic bar (floating rail)
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth()) {
            Column(Modifier.onSizeChanged { topH = it.height }) {
                when {
                    unified -> {
                        UnifiedBar(ctrl, onClose = onClose, onToggleStrip = toggleStrip, menu = menu)
                        if (ready && stripShown) ToolStrip(ctrl, openSettings = { toolPanel = if (toolPanel == it) null else it })
                    }
                    compact -> {
                        AnimatedVisibility(
                            visible = ctrl.chromeVisible,
                            enter = slideInVertically { -it } + fadeIn(),
                            exit = slideOutVertically { -it } + fadeOut(),
                        ) { PhoneTopBar(ctrl, onClose = onClose, menu = menu) }
                        if (ready) {
                            PhoneToolRow(ctrl, onToggleStrip = toggleStrip,
                                modifier = if (ctrl.chromeVisible) Modifier else Modifier.statusBarsPadding())
                            if (stripShown) ToolStrip(ctrl, openSettings = { toolPanel = if (toolPanel == it) null else it })
                        }
                    }
                    else -> AnimatedVisibility(
                        visible = ctrl.chromeVisible,
                        enter = slideInVertically { -it } + fadeIn(),
                        exit = slideOutVertically { -it } + fadeOut(),
                    ) { TopChrome(ctrl = ctrl, onClose = onClose, menu = menu) }
                }
            }
            if (docked && ready) {
                AnimatedVisibility(visible = toolPanel != null, enter = fadeIn() + slideInVertically { -it / 3 }, exit = fadeOut()) {
                    toolPanel?.let { p -> ToolSettingsDrawer(ctrl, p, wide = settingsWide) { toolPanel = null } }
                }
            }
        }

        // ---------------- floating rail (lower half of an edge, where the holding hand rests)
        if (ready && !docked) {
            FloatingRail(
                ctrl,
                open = { toolPanel = it },
                onDock = { toolPanel = null; Appearance.setToolbar(context, ToolbarStyle.DOCKED) },
                onRight = Appearance.railOnRight,
                onFlipSide = { Appearance.flipRail(context) },
                modifier = Modifier
                    .align(if (Appearance.railOnRight) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 12.dp)
                    .offset(y = maxHeight * 0.1f),
            )
        }

        // ---------------- navigation panel as an overlay (phones, and the floating-rail layout's narrow screens)
        if (!wide) {
            AnimatedVisibility(ctrl.panelOpen, enter = fadeIn(), exit = fadeOut()) {
                Box(
                    Modifier.fillMaxSize().background(Color(0x66000000))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { ctrl.panelOpen = false },
                )
            }
            AnimatedVisibility(
                visible = ctrl.panelOpen,
                enter = slideInHorizontally { -it },
                exit = slideOutHorizontally { -it },
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                SidePanel(ctrl, compact = true, modifier = Modifier.width(minOf(maxWidth * 0.9f, 420.dp)))
            }
        }

        // ---------------- selection capsule / highlight popup / note composer
        val anchor = ctrl.overlayAnchor?.translate(viewOrigin.x.roundToInt(), viewOrigin.y.roundToInt())
        if (anchor != null && !(ctrl.panelOpen && !wide) && ctrl.noteEditorFor == null && !ctrl.cropOpen && ctrl.wheelAt == null) {
            if (ctrl.selection != null && ctrl.selectionFinal) {
                SelectionCapsule(ctrl, anchor) { scope.launch { snackbar.showSnackbar("Link to this passage copied") } }
            } else if (ctrl.selection == null && ctrl.activeHighlightId != null && ctrl.activeHighlightId != ctrl.popupHiddenFor) {
                HighlightPopup(ctrl, anchor) { removed ->
                    scope.launch {
                        val r = snackbar.showSnackbar("Highlight deleted", actionLabel = "Undo", duration = SnackbarDuration.Short)
                        if (r == SnackbarResult.ActionPerformed) ctrl.restoreHighlight(removed)
                    }
                }
            }
        }
        ctrl.noteEditorFor?.let { NoteComposer(ctrl, it, anchor) }

        // ---------------- tool wheel at the pen tip
        ctrl.wheelAt?.let { at -> ToolWheel(ctrl, at + viewOrigin) { ctrl.wheelAt = null } }

        if (ctrl.loading) CircularProgressIndicator(Modifier.align(Alignment.Center))
        ctrl.error?.let { msg ->
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(msg, textAlign = TextAlign.Center, color = theme.text)
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = onClose) { Text("Back to files") }
            }
        }

        // ---------------- page cropping (full screen)
        if (ctrl.cropOpen) {
            CropEditor(ctrl) { previous, cropped ->
                ctrl.cropOpen = false
                if (previous != null) scope.launch {
                    val r = snackbar.showSnackbar(
                        if (cropped == 0) "Crops removed" else "Crop applied to $cropped page${if (cropped == 1) "" else "s"}",
                        actionLabel = "Undo", duration = SnackbarDuration.Long,
                    )
                    if (r == SnackbarResult.ActionPerformed) ctrl.applyCrops(previous)
                }
            }
        }

        ctrl.quoteSaved?.let { (id, _) -> QuoteSavedNote(ctrl, id, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (ctrl.notesWorkspace) 288.dp else 96.dp)) }

        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 140.dp))
    }

    if (ctrl.sourceOpen) SourceSheet(
        fileTitle = ctrl.entry.title, initial = ctrl.source, pageCount = if (ctrl.isEpub) 0 else ctrl.pageCount, startPage = ctrl.page + 1,
        style = ctrl.citeStyle, onStyle = ctrl::chooseCiteStyle, thumb = { ctrl.thumb(it) },
    ) { s -> ctrl.sourceOpen = false; if (s != ctrl.source) ctrl.setSource(s) }
    if (ctrl.quoteExportOpen) QuoteExportSheet(ctrl) { message -> ctrl.quoteExportOpen = false; if (message != null) scope.launch { snackbar.showSnackbar(message) } }
    if (appearanceOpen) AppearanceSheet { appearanceOpen = false }
}

// ====================================================================== top bar

@Composable
private fun TopChrome(ctrl: ReaderController, onClose: () -> Unit, menu: @Composable () -> Unit) {
    val chapter = ctrl.chapterFor(ctrl.page)
    val theme = LocalAppTheme.current
    Surface(color = theme.bar, contentColor = theme.text) {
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
            menu()
        }
    }
}

/** The ⋮ menu, shared by all bar layouts. */
@Composable
private fun ReaderMenu(
    ctrl: ReaderController,
    onAppearance: () -> Unit,
    onSaveAs: () -> Unit,
    onShareAnnotated: () -> Unit,
    onShareOriginal: () -> Unit,
) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More options") }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            CheckItem("Swipe page by page", !ctrl.meta.continuous) { ctrl.setContinuous(false); menu = false }
            CheckItem("Scroll continuously", ctrl.meta.continuous) { ctrl.setContinuous(true); menu = false }
            HorizontalDivider()
            DropdownMenuItem(text = { Text("Notes dock") }, onClick = { menu = false; ctrl.panelOpen = false; ctrl.notesWorkspace = true })
            DropdownMenuItem(text = { Text("Source and page numbers…") }, onClick = { menu = false; ctrl.sourceOpen = true })
            DropdownMenuItem(text = { Text("Export quotes…") }, onClick = { menu = false; ctrl.quoteExportOpen = true })
            DropdownMenuItem(text = { Text("Appearance…") }, onClick = { menu = false; onAppearance() })
            CheckItem("Floating toolbar", Appearance.toolbar == ToolbarStyle.FLOATING) {
                Appearance.setToolbar(context, if (Appearance.toolbar == ToolbarStyle.FLOATING) ToolbarStyle.DOCKED else ToolbarStyle.FLOATING)
                menu = false
            }
            if (ctrl.canCrop) {
                DropdownMenuItem(text = { Text("Crop pages…") }, onClick = { menu = false; ctrl.panelOpen = false; ctrl.cropOpen = true })
            }
            CheckItem("Note badges in the margin", ctrl.marginBadges) { ctrl.showMarginBadges(!ctrl.marginBadges) }
            var wheel by remember { mutableStateOf(Prefs.penButtonWheel(context)) }
            CheckItem("Pen button opens tool wheel", wheel) { wheel = !wheel; ctrl.setPenButtonWheel(wheel) }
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
private fun HighlightPopup(ctrl: ReaderController, anchor: IntRect, onDeleted: (TextHighlight) -> Unit) {
    val h = ctrl.activeHighlight ?: return
    AnchoredPopup(anchor) {
        Column(Modifier.widthIn(max = 340.dp).padding(horizontal = 10.dp, vertical = 8.dp)) {
            var editCats by remember { mutableStateOf(false) }
            val theme = LocalAppTheme.current
            Text("Category", style = MaterialTheme.typography.labelMedium, color = theme.muted, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Categories.list.forEach { c ->
                    val on = Palette.sameColour(c.color, h.color)
                    Row(
                        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(if (on) theme.soft else Color.Transparent)
                            .border(1.dp, if (on) Color.Transparent else theme.line, RoundedCornerShape(18.dp))
                            .clickable { ctrl.setHighlightColor(h.id, c.color) }.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(12.dp).background(Color(c.color), CircleShape))
                        Spacer(Modifier.width(6.dp))
                        Text(c.name, style = MaterialTheme.typography.labelLarge, color = if (on) theme.onSoft else theme.text, maxLines = 1)
                    }
                }
                TextButton(onClick = { editCats = true }) { Text("Edit…") }
            }
            if (editCats) CategoryEditor { editCats = false }
            if (h.hasNote) {
                Text(
                    h.note, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp).fillMaxWidth().clickable { ctrl.noteEditorFor = h.id }.padding(vertical = 4.dp),
                )
            }
            if (h.quote) Row(Modifier.padding(start = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.FormatQuote, null, Modifier.size(18.dp), tint = theme.accent)
                Spacer(Modifier.width(6.dp))
                Text(ctrl.citationFor(h).annotated(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { ctrl.noteEditorFor = h.id }) {
                    Icon(Icons.Filled.Comment, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (h.hasNote) "Edit note" else "Add note")
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { ctrl.setQuote(h.id, !h.quote) }) {
                    Icon(Icons.Filled.FormatQuote, if (h.quote) "Not a quotation" else "Save as a quotation", tint = if (h.quote) theme.accent else theme.text)
                }
                IconButton(onClick = { ctrl.quotesTab = ctrl.quotesTab && h.quote; ctrl.openNotesFor(h.id) }) { Icon(Icons.Filled.ViewAgenda, "Show in notes dock") }
                IconButton(onClick = { ctrl.copyText(h.text) }) { Icon(Icons.Filled.ContentCopy, "Copy text") }
                IconButton(onClick = { ctrl.deleteHighlight(h.id)?.let(onDeleted) }) { Icon(Icons.Filled.Delete, "Delete highlight") }
            }
        }
    }
}

// ====================================================================== bottom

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
