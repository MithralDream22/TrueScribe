package app.margin.reader.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import app.margin.reader.data.Palette
import app.margin.reader.data.Categories
import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.margin.reader.data.TextHighlight
import app.margin.reader.reader.FullView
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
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
        if (focusHighlightId != null && !ctrl.loading) { ctrl.fullView = FullView.PAGE; ctrl.focusHighlight(focusHighlightId) }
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
    val barsShown = ctrl.chromeVisible || ctrl.fullView != FullView.PAGE
    LaunchedEffect(barsShown) {
        val w = window ?: return@LaunchedEffect
        val c = WindowCompat.getInsetsController(w, w.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (barsShown) c.show(WindowInsetsCompat.Type.systemBars()) else c.hide(WindowInsetsCompat.Type.systemBars())
    }
    DisposableEffect(Unit) {
        onDispose { window?.let { WindowCompat.getInsetsController(it, it.decorView).show(WindowInsetsCompat.Type.systemBars()) } }
    }

    BackHandler {
        when {
            ctrl.wheelAt != null -> ctrl.wheelAt = null
            ctrl.noteEditorFor != null -> ctrl.noteEditorFor = null
            ctrl.cropOpen -> ctrl.cropOpen = false
            ctrl.fullView != FullView.PAGE -> ctrl.fullView = FullView.PAGE
            ctrl.sliderOpen -> ctrl.sliderOpen = false
            ctrl.notesWorkspace -> ctrl.notesWorkspace = false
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
    var displayOpen by remember { mutableStateOf(false) }
    // The page has a colour of its own, whatever the app around it looks like.
    LaunchedEffect(Appearance.page) { ctrl.setPageTint(pageTintFor(Appearance.page)) }

    BoxWithConstraints(Modifier.fillMaxSize().background(theme.ground).clearOfSides()) {
        val density = LocalDensity.current
        val ready = !ctrl.loading && ctrl.error == null
        val side = Appearance.toolSide
        val onPage = ctrl.fullView == FullView.PAGE
        val bars = ctrl.chromeVisible
        val tools = bars && ready && !Appearance.toolsFolded
        val nav = bars && ready && !Appearance.barFolded
        val topH = statusStrip() + TopBarHeight + if (tools && side == ToolSide.TOP) RibbonHeight else 0.dp
        val bottomH = androidStrip() + if (nav) NavBarHeight else 0.dp
        val middle = maxHeight - topH - bottomH
        val compact = if (side == ToolSide.TOP) maxWidth < 500.dp else middle < 512.dp
        LaunchedEffect(tools) { if (!tools) toolPanel = null }
        LaunchedEffect(bars, ready) { if (!bars) ctrl.sliderOpen = false }

        val menu: @Composable () -> Unit = {
            ReaderMenu(
                ctrl = ctrl,
                redoHere = compact,
                onDisplay = { displayOpen = true },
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

        // ---------------- the page, fitted between the bars that are showing
        var viewOrigin by remember { mutableStateOf(Offset.Zero) }
        val pad = with(density) {
            floatArrayOf(
                if (tools && side == ToolSide.LEFT) RibbonWidth.toPx() else 0f, if (bars) topH.toPx() else 0f,
                if (tools && side == ToolSide.RIGHT) RibbonWidth.toPx() else 0f, if (bars) bottomH.toPx() else 0f,
            )
        }
        LaunchedEffect(pad[0], pad[1], pad[2], pad[3]) { ctrl.view.setBars(pad[0], pad[1], pad[2], pad[3]) }
        AndroidView(
            factory = { ctrl.view },
            modifier = Modifier.fillMaxSize().onGloballyPositioned { viewOrigin = it.positionInRoot() },
        )

        // ---------------- top: title bar, then the tools or their handle
        if (onPage) Column(Modifier.align(Alignment.TopCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedVisibility(bars, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
                ReaderTopBar(ctrl, onClose, menu)
            }
            AnimatedVisibility(tools && side == ToolSide.TOP, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Ribbon(ctrl, ToolSide.TOP, compact, open = { toolPanel = it }, onFold = { Appearance.foldTools(context, true) })
            }
            if (bars && ready && side == ToolSide.TOP && Appearance.toolsFolded) Handle(Edge.TOP, "Show the writing tools") { Appearance.foldTools(context, false) }
        }

        // ---------------- tools at the side
        if (onPage) Box(Modifier.fillMaxSize().padding(top = topH, bottom = bottomH)) {
            for (s in listOf(ToolSide.LEFT, ToolSide.RIGHT)) {
                val left = s == ToolSide.LEFT
                val at = Modifier.align(if (left) Alignment.CenterStart else Alignment.CenterEnd)
                // androidx.compose.animation's plain version, because the scopes of a box and a column meet here
                androidx.compose.animation.AnimatedVisibility(
                    tools && side == s, modifier = at.padding(vertical = 6.dp),
                    enter = slideInHorizontally { if (left) -it else it } + fadeIn(), exit = slideOutHorizontally { if (left) -it else it } + fadeOut(),
                ) { Ribbon(ctrl, s, compact, open = { toolPanel = it }, onFold = { Appearance.foldTools(context, true) }) }
                if (bars && ready && side == s && Appearance.toolsFolded)
                    Handle(if (left) Edge.LEFT else Edge.RIGHT, "Show the writing tools", at) { Appearance.foldTools(context, false) }
            }
            toolPanel?.let { p ->
                val at = when (side) { ToolSide.TOP -> Alignment.TopCenter; ToolSide.LEFT -> Alignment.CenterStart; ToolSide.RIGHT -> Alignment.CenterEnd }
                val beside = RibbonWidth + 8.dp
                ToolSettingsCard(ctrl, p, onClose = { toolPanel = null }, Modifier.align(at).padding(
                    start = if (side == ToolSide.LEFT) beside else 8.dp, end = if (side == ToolSide.RIGHT) beside else 8.dp, top = 8.dp, bottom = 8.dp))
            }
        }

        // ---------------- over the lower end of the page: back, search matches, the page slider
        Column(
            Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = (if (bars) bottomH else 0.dp) + 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (ready && onPage && !ctrl.notesWorkspace) {
                BackChip(ctrl)
                if (ctrl.searchResults.isNotEmpty()) SearchNavigator(ctrl, Modifier)
                if (ctrl.sliderOpen && bars) SmartScrubber(ctrl)
            }
        }

        // ---------------- notes dock: over the bottom of the page, which keeps its size
        val dock = ctrl.notesWorkspace && ready && onPage
        val strip = if (bars) androidStrip() else 0.dp
        BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = strip)) {
            val dockMax = maxHeight - 40.dp
            androidx.compose.animation.AnimatedVisibility(
                visible = dock,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                NotesDock(ctrl, dockMax, Modifier.onSizeChanged { ctrl.view.bottomObstruction = if (ctrl.notesWorkspace) it.height + with(density) { strip.toPx() } else 0f })
            }
            LaunchedEffect(ctrl.notesWorkspace) { if (!ctrl.notesWorkspace) ctrl.view.bottomObstruction = 0f }
        }

        // ---------------- selection capsule / highlight popup / note composer
        val anchor = ctrl.overlayAnchor?.translate(viewOrigin.x.roundToInt(), viewOrigin.y.roundToInt())
        val deleted: (TextHighlight) -> Unit = { removed ->
            scope.launch {
                val r = snackbar.showSnackbar("Passage deleted", actionLabel = "Undo", duration = SnackbarDuration.Short)
                if (r == SnackbarResult.ActionPerformed) ctrl.restoreHighlight(removed)
            }
        }
        if (anchor != null && onPage && ctrl.noteEditorFor == null && !ctrl.cropOpen && ctrl.wheelAt == null) {
            if (ctrl.selection != null && ctrl.selectionFinal) {
                SelectionCard(ctrl, anchor) { scope.launch { snackbar.showSnackbar("Link to this passage copied") } }
            } else if (ctrl.selection == null && ctrl.activeHighlightId != null && ctrl.activeHighlightId != ctrl.popupHiddenFor) {
                HighlightPopup(ctrl, anchor, deleted)
            }
        }

        // ---------------- full views in the page's place
        val barShown = if (onPage) nav && !dock else ready
        if (ready && !onPage) {
            val keyboard = with(density) { WindowInsets.ime.getBottom(this).toDp() }
            // Touches that no control takes must not reach the page underneath.
            Box(Modifier.fillMaxSize().background(theme.ground).pointerInput(Unit) { detectTapGestures { } }.padding(bottom = maxOf(keyboard, androidStrip() + NavBarHeight))) {
                when (ctrl.fullView) {
                    FullView.CONTENTS -> ContentsView(ctrl)
                    FullView.NOTES -> NotesView(ctrl, onDeleted = deleted)
                    else -> SearchView(ctrl)
                }
            }
        }

        // ---------------- bottom: our bar or its handle, then Android's own strip
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (bars && ready && onPage && Appearance.barFolded && !dock) Handle(Edge.BOTTOM, "Show the bar with contents and notes") { Appearance.foldBar(context, false) }
            AnimatedVisibility(barShown, enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(), exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()) {
                ReaderNavBar(ctrl, onHide = if (onPage) ({ Appearance.foldBar(context, true) }) else null)
            }
            if (bars || !onPage) AndroidStrip()
        }
        ctrl.noteEditorFor?.let { NoteComposer(ctrl, it, if (onPage) anchor else null) }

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


        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomH + 72.dp))
    }

    if (ctrl.sourceOpen) SourceSheet(
        fileTitle = ctrl.entry.title, initial = ctrl.source, pageCount = if (ctrl.isEpub) 0 else ctrl.pageCount, startPage = ctrl.page + 1,
        style = ctrl.citeStyle, onStyle = ctrl::chooseCiteStyle, thumb = { ctrl.thumb(it) },
    ) { s -> ctrl.sourceOpen = false; if (s != ctrl.source) ctrl.setSource(s) }
    if (ctrl.notesExportOpen) NotesExportSheet(ctrl) { message -> ctrl.notesExportOpen = false; if (message != null) scope.launch { snackbar.showSnackbar(message) } }
    if (displayOpen) DisplaySheet(if (ctrl.isEpub) TextSize(ctrl.meta.em) { ctrl.setFontSize(it) } else null) { displayOpen = false }
}

// ====================================================================== bottom bar and menu

private val ReaderNav = listOf(
    NavItem("Page", Ph.Page, Ph.PageFill), NavItem("Contents", Ph.Contents, Ph.ContentsFill), NavItem("Notes", Ph.Notes, Ph.NotesFill),
)

@Composable
private fun ReaderNavBar(ctrl: ReaderController, onHide: (() -> Unit)?) {
    val views = listOf(FullView.PAGE, FullView.CONTENTS, FullView.NOTES)
    NavBar(ReaderNav, views.indexOf(ctrl.fullView), onHide) { i ->
        ctrl.sliderOpen = false
        ctrl.clearSelection()
        ctrl.fullView = views[i]
    }
}

private enum class MenuPart { MAIN, READING, SHARE }

/** The menu: where the tools sit, how things look, and the less frequent jobs. Reading options and sharing open in place. */
@Composable
private fun ReaderMenu(
    ctrl: ReaderController,
    redoHere: Boolean,
    onDisplay: () -> Unit,
    onSaveAs: () -> Unit,
    onShareAnnotated: () -> Unit,
    onShareOriginal: () -> Unit,
) {
    val theme = LocalAppTheme.current
    var open by remember { mutableStateOf(false) }
    var part by remember { mutableStateOf(MenuPart.MAIN) }
    Box {
        IconButton(onClick = { part = MenuPart.MAIN; open = true }) { Icon(Ph.More, "More options", tint = theme.text) }
        DropdownMenu(
            expanded = open, onDismissRequest = { open = false },
            modifier = Modifier.width(292.dp), shape = RoundedCornerShape(20.dp), containerColor = theme.sheet, border = BorderStroke(1.dp, theme.line),
        ) { ReaderMenuItems(ctrl, part, { part = it }, redoHere, { open = false }, onDisplay, onSaveAs, onShareAnnotated, onShareOriginal) }
    }
}

@Composable
private fun ReaderMenuItems(
    ctrl: ReaderController, part: MenuPart, show: (MenuPart) -> Unit, redoHere: Boolean, close: () -> Unit,
    onDisplay: () -> Unit, onSaveAs: () -> Unit, onShareAnnotated: () -> Unit, onShareOriginal: () -> Unit,
) {
    val context = LocalContext.current
    @Composable
    fun item(label: String, icon: ImageVector?, onClick: () -> Unit) = DropdownMenuItem(
        text = { Text(label, fontSize = 16.sp) }, onClick = { close(); onClick() }, leadingIcon = icon?.let { { Icon(it, null, Modifier.size(22.dp)) } },
    )
    @Composable
    fun group(label: String, icon: ImageVector, to: MenuPart) = DropdownMenuItem(
        text = { Text(label, fontSize = 16.sp) }, onClick = { show(to) },
        leadingIcon = { Icon(icon, null, Modifier.size(22.dp)) }, trailingIcon = { Icon(Ph.CaretRight, null, Modifier.size(18.dp)) },
    )
    @Composable
    fun back(label: String) = DropdownMenuItem(
        text = { Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }, onClick = { show(MenuPart.MAIN) }, leadingIcon = { Icon(Ph.CaretLeft, "Back", Modifier.size(20.dp)) },
    )
    when (part) {
        MenuPart.MAIN -> {
            Text("Writing tools", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 14.dp, top = 6.dp, bottom = 8.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolSide.entries.forEach { s -> SideButton(s, s == Appearance.toolSide, Modifier.weight(1f)) { close(); Appearance.moveTools(context, s) } }
            }
            Spacer(Modifier.height(6.dp))
            if (redoHere && ctrl.canRedo) item("Redo", Ph.Redo) { ctrl.redo() }
            item("Display", Ph.Display, onDisplay)
            if (ctrl.canCrop) item("Crop pages", Ph.Crop) { ctrl.cropOpen = true }
            item("Notes dock", Ph.Notes) { ctrl.notesWorkspace = true }
            item("Source and page numbers", Ph.Quote) { ctrl.sourceOpen = true }
            item("Export notes", Ph.Export) { ctrl.notesExportOpen = true }
            group("Share file", Ph.Share, MenuPart.SHARE)
            group("Reading and pen", Ph.Page, MenuPart.READING)
        }
        MenuPart.SHARE -> {
            back("Share file")
            if (ctrl.entry.format == BookFormat.PDF) {
                item("Save PDF with annotations", Ph.Save, onSaveAs)
                item("Share PDF with annotations", Ph.Share, onShareAnnotated)
            }
            item("Share original file", Ph.File, onShareOriginal)
        }
        MenuPart.READING -> {
            back("Reading and pen")
            CheckItem("Swipe page by page", !ctrl.meta.continuous) { ctrl.setContinuous(false) }
            CheckItem("Scroll continuously", ctrl.meta.continuous) { ctrl.setContinuous(true) }
            HorizontalDivider()
            CheckItem("Note badges in the margin", ctrl.marginBadges) { ctrl.showMarginBadges(!ctrl.marginBadges) }
            var wheel by remember { mutableStateOf(Prefs.penButtonWheel(context)) }
            CheckItem("Pen button opens tool wheel", wheel) { wheel = !wheel; ctrl.setPenButtonWheel(wheel) }
            CheckItem("Draw with finger", ctrl.tools.fingerDraws) { ctrl.updateTools(ctrl.tools.copy(fingerDraws = !ctrl.tools.fingerDraws)) }
            var vol by remember { mutableStateOf(Prefs.volumeKeys(context)) }
            CheckItem("Volume keys turn pages", vol) { vol = !vol; Prefs.setVolumeKeys(context, vol) }
        }
    }
}

/** A small picture of the screen with the tools at the top, left or right. */
@Composable
private fun SideButton(side: ToolSide, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val theme = LocalAppTheme.current
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.height(66.dp).clip(shape).background(if (on) theme.soft else theme.sheet).border(1.dp, if (on) theme.accent else theme.line, shape)
            .semantics(mergeDescendants = true) { selected = on }
            .clickable(role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(width = 34.dp, height = 24.dp).border(1.5.dp, theme.text, RoundedCornerShape(5.dp)).padding(4.dp)) {
            Box(
                (if (side == ToolSide.TOP) Modifier.fillMaxWidth().height(4.dp) else Modifier.fillMaxHeight().width(4.dp))
                    .align(if (side == ToolSide.RIGHT) Alignment.TopEnd else Alignment.TopStart).background(theme.accent, RoundedCornerShape(1.dp)),
            )
        }
        Text(side.label, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) theme.onSoft else theme.text)
    }
}

@Composable
private fun CheckItem(label: String, checked: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, fontSize = 16.sp) },
        onClick = onClick,
        leadingIcon = { if (checked) Icon(Ph.Check, "On", Modifier.size(22.dp), tint = LocalAppTheme.current.accent) else Spacer(Modifier.size(22.dp)) },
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
internal fun AnchoredPopup(anchor: IntRect, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val gap = with(density) { 10.dp.roundToPx() }
    val top = with(density) { 130.dp.roundToPx() }
    Popup(
        popupPositionProvider = remember(anchor) { AnchorPosition(anchor, gap, top) },
        properties = PopupProperties(focusable = false, dismissOnClickOutside = false, clippingEnabled = true),
    ) {
        val theme = LocalAppTheme.current
        Surface(shape = RoundedCornerShape(20.dp), shadowElevation = 8.dp, color = theme.sheet, contentColor = theme.text, border = BorderStroke(1.dp, theme.line)) { content() }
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
            if (ctrl.source.named) Row(Modifier.padding(start = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Ph.Quote, null, Modifier.size(18.dp), tint = theme.accent)
                Spacer(Modifier.width(6.dp))
                Text(ctrl.citationFor(h).annotated(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { ctrl.noteEditorFor = h.id }) {
                    Icon(Ph.WriteNote, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (h.hasNote) "Edit note" else "Add note")
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { ctrl.openNotesFor(h.id) }) { Icon(Ph.Notes, "Show in notes dock") }
                IconButton(onClick = { ctrl.copyText(h.text) }) { Icon(Ph.Copy, "Copy text") }
                IconButton(onClick = { ctrl.deleteHighlight(h.id)?.let(onDeleted) }) { Icon(Ph.Trash, "Delete highlight") }
            }
        }
    }
}

// ====================================================================== bottom

@Composable
private fun SearchNavigator(ctrl: ReaderController, modifier: Modifier) {
    Surface(modifier.widthIn(max = 420.dp), shape = RoundedCornerShape(50), shadowElevation = 6.dp,
        color = LocalAppTheme.current.sheet, border = BorderStroke(1.dp, LocalAppTheme.current.line)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            IconButton(onClick = { ctrl.prevHit() }) { Icon(Ph.CaretUp, "Previous match") }
            Text(
                "“${ctrl.searchQuery.trim()}”  ${ctrl.activeHit + 1} of ${ctrl.searchResults.size}${if (ctrl.searching) "…" else ""}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
                    .clickable { ctrl.fullView = FullView.SEARCH }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            )
            IconButton(onClick = { ctrl.nextHit() }) { Icon(Ph.CaretDown, "Next match") }
            IconButton(onClick = { ctrl.clearSearch() }) { Icon(Ph.Close, "Close search") }
        }
    }
}
