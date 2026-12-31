package app.margin.reader.reader

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.util.LruCache
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.OverScroller
import app.margin.reader.data.InkStore
import app.margin.reader.data.Stroke
import app.margin.reader.data.TextHighlight
import app.margin.reader.data.ToolKind
import app.margin.reader.pdf.MuDoc
import app.margin.reader.pdf.MuThread
import app.margin.reader.pdf.PageBox
import app.margin.reader.pdf.TextSelection
import com.artifex.mupdf.fitz.Cookie
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * A tool preset: colour plus thickness in page points (thickness unused by the text marker).
 * Text-marker presets carry a name ("Exam", "Question"…) that tags their highlights in Notes.
 */
data class Preset(val color: Int, val width: Float, val name: String = "")

/** Everything the toolbar controls. Each colour tool has three global, editable presets. */
data class ToolConfig(
    val tool: ToolKind = ToolKind.PEN,
    val penPresets: List<Preset> = DEFAULT_PEN,
    val penIndex: Int = 0,
    val hlPresets: List<Preset> = DEFAULT_HL,
    val hlIndex: Int = 0,
    val textPresets: List<Preset> = DEFAULT_TEXT,
    val textIndex: Int = 0,
    /** Every pen stroke becomes a straight line. */
    val penStraight: Boolean = false,
    /** Every highlighter stroke becomes a straight, horizontal bar. */
    val hlStraight: Boolean = true,
    /** Off = fingers only navigate (stylus-first). On = one finger draws, two fingers navigate. */
    val fingerDraws: Boolean = false,
) {
    private fun List<Preset>.at(i: Int) = this[i.coerceIn(0, lastIndex)]
    val penColor: Int get() = penPresets.at(penIndex).color
    val penWidth: Float get() = penPresets.at(penIndex).width
    val hlColor: Int get() = hlPresets.at(hlIndex).color
    val hlWidth: Float get() = hlPresets.at(hlIndex).width
    val textColor: Int get() = textPresets.at(textIndex).color

    fun presets(kind: ToolKind): List<Preset>? = when (kind) {
        ToolKind.PEN -> penPresets
        ToolKind.HIGHLIGHTER -> hlPresets
        ToolKind.TEXT_MARKER -> textPresets
        else -> null
    }

    fun presetIndex(kind: ToolKind): Int = when (kind) {
        ToolKind.PEN -> penIndex
        ToolKind.HIGHLIGHTER -> hlIndex
        ToolKind.TEXT_MARKER -> textIndex
        else -> 0
    }

    fun selectPreset(kind: ToolKind, i: Int): ToolConfig = when (kind) {
        ToolKind.PEN -> copy(penIndex = i)
        ToolKind.HIGHLIGHTER -> copy(hlIndex = i)
        ToolKind.TEXT_MARKER -> copy(textIndex = i)
        else -> this
    }

    fun editPreset(kind: ToolKind, i: Int, p: Preset): ToolConfig {
        fun List<Preset>.with(): List<Preset> = mapIndexed { k, old -> if (k == i) p else old }
        return when (kind) {
            ToolKind.PEN -> copy(penPresets = penPresets.with())
            ToolKind.HIGHLIGHTER -> copy(hlPresets = hlPresets.with())
            ToolKind.TEXT_MARKER -> copy(textPresets = textPresets.with())
            else -> this
        }
    }

    companion object {
        val DEFAULT_PEN = listOf(Preset(0xFF1B1B1F.toInt(), 1.5f), Preset(0xFF1F4FA8.toInt(), 1.5f), Preset(0xFFC62828.toInt(), 2.5f))
        val DEFAULT_HL = listOf(Preset(0xFFFFCC00.toInt(), 11f), Preset(0xFF34C759.toInt(), 11f), Preset(0xFFFF2D55.toInt(), 11f))
        val DEFAULT_TEXT = listOf(Preset(0xFFFFCC00.toInt(), 0f), Preset(0xFF34C759.toInt(), 0f), Preset(0xFF0A84FF.toInt(), 0f))
    }
}

enum class TapZone { LEFT, CENTER, RIGHT }

/**
 * Page colour override: white maps to [bg], black to [fg] (a colour-preserving inversion for
 * dark and black pages). Null on the view means pages render as they are.
 */
data class PageTint(val bg: Int, val fg: Int) {
    val dark: Boolean get() = (Color.red(bg) * 299 + Color.green(bg) * 587 + Color.blue(bg) * 114) / 1000 < 128

    fun filter(): ColorMatrixColorFilter {
        fun row(b: Int, f: Int, i: Int): FloatArray {
            val r = FloatArray(5)
            r[i] = (b - f) / 255f
            r[4] = f.toFloat()
            return r
        }
        val m = row(Color.red(bg), Color.red(fg), 0) + row(Color.green(bg), Color.green(fg), 1) +
            row(Color.blue(bg), Color.blue(fg), 2) + floatArrayOf(0f, 0f, 0f, 1f, 0f)
        return ColorMatrixColorFilter(ColorMatrix(m))
    }

    /**
     * An ink or category colour for this page. On a dark page the lightness flips when the colour would sink
     * into it, but the hue stays: yellow remains yellow and black ink turns white.
     */
    fun map(c: Int): Int {
        if (!dark) return Color.argb(Color.alpha(c), Color.red(c) * Color.red(bg) / 255, Color.green(c) * Color.green(bg) / 255, Color.blue(c) * Color.blue(bg) / 255)
        val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
        val hi = maxOf(r, g, b); val lo = minOf(r, g, b)
        val lift = if (hi + lo < 255) 255 - hi - lo else 0   // mirrors the lightness, which keeps the hue
        return Color.argb(Color.alpha(c), r + lift, g + lift, b + lift)
    }
}

/**
 * The page surface. Fingers navigate (swipe, scroll, pinch, double-tap zoom); the stylus always
 * draws with the selected tool, the S Pen button or the eraser end erases. No tool switching.
 */
@SuppressLint("ViewConstructor")
class ReaderView(context: Context) : View(context) {

    interface Listener {
        fun onPageChanged(page: Int)
        fun onCenterTap()
        fun onInkChanged()
        fun onExternalLink(uri: String)
        /** Selection created/changed; [final] = the finger or pen has let go. */
        fun onSelectionChanged(selection: TextSelection?, final: Boolean)
        /** The text marker tool finished marking some text. */
        fun onTextMarked(selection: TextSelection)
        /** A text highlight was tapped (null = tapped elsewhere, dismiss). */
        fun onHighlightTapped(id: String?)
        /** Screen rect to anchor the selection toolbar or highlight popup to; null hides it. */
        fun onOverlayAnchor(rect: RectF?)
        /** The stylus side button was pressed (with "pen button opens the tool wheel" on), at view coordinates. */
        fun onToolWheel(x: Float, y: Float)
        /** An internal link is about to move to [page]. */
        fun onLinkJump(page: Int)
    }

    var listener: Listener? = null

    // ------------------------------------------------------------------ document + layout state
    private var doc: MuDoc? = null
    private var ink: InkStore? = null
    private var boxes: Array<PageBox> = emptyArray()
    private var pageRects: Array<RectF> = emptyArray()   // content space at zoom 1
    private var scales = FloatArray(0)                    // px per point at zoom 1
    private var contentW = 0f
    private var contentH = 0f
    private var layoutGen = 0

    var continuous = false
        private set

    private var zoom = 1f
    private var offX = 0f
    private var offY = 0f
    private var cur = 0                 // current page
    private var pendingStartPage = 0

    var tools = ToolConfig()
        set(value) { field = value; invalidate() }

    var pageTint: PageTint? = null
        set(value) { field = value; tintFilter = value?.filter(); invalidate() }
    private var tintFilter: ColorMatrixColorFilter? = null
    private val darkPages: Boolean get() = pageTint?.dark == true

    var bookmarkedPages: Set<Int> = emptySet()
        set(value) { field = value; invalidate() }

    /** Text-marker highlights by page (only the ones that belong to the current layout). */
    var textHighlights: Map<Int, List<TextHighlight>> = emptyMap()
        set(value) { field = value; invalidate(); reportAnchor() }

    var activeHighlightId: String? = null
        set(value) { field = value; invalidate(); reportAnchor() }

    /** Show a small badge in the page margin next to every highlight that has a note. */
    var marginBadges = true
        set(value) { field = value; invalidate() }

    /** The stylus side button opens the tool wheel instead of erasing. */
    var penButtonWheel = false

    private val badgeHits = ArrayList<Pair<RectF, String>>()
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val badgeShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33000000 }
    private val badgeIcon = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2B2230.toInt(); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    private var searchHits: Map<Int, List<FloatArray>> = emptyMap()
    private var activeHit: Pair<Int, List<FloatArray>>? = null

    val currentPage: Int get() = cur
    val pageCount: Int get() = boxes.size

    // ------------------------------------------------------------------ rendering caches
    private var scope: CoroutineScope? = null
    private val maxCacheKb = (Runtime.getRuntime().maxMemory() / 1024 / 4).toInt().coerceAtMost(260_000)
    private val baseCache = object : LruCache<Int, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: Int, value: Bitmap) = value.byteCount / 1024
    }
    /** Pages whose picture has the wrong size since the bars changed; shown stretched until the new one is ready. */
    private val staleBase = HashSet<Int>()
    private val pendingBase = HashSet<Int>()
    @Volatile private var wanted: Set<Int> = emptySet()

    private class Tile(val page: Int, val content: RectF, val bitmap: Bitmap, val zoom: Float)
    private val tiles = HashMap<Int, Tile>()
    private var tileCookie: Cookie? = null

    // ------------------------------------------------------------------ paints
    private val density = resources.displayMetrics.density
    private val pageGap = 10f * density
    private val pageMargin = 6f * density

    /** What the bars around the page cover, in px: pages are laid out in the space between them. */
    private var padL = 0f; private var padT = 0f; private var padR = 0f; private var padB = 0f
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val pageOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x29FFFFFF }
    private val placeholderPaint = Paint().apply { color = Color.WHITE }
    private val shadowPaint = Paint().apply { color = 0x22000000 }
    private val penPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val hlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.BUTT; strokeJoin = Paint.Join.ROUND
    }
    private val hitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x553D8BFF }
    private val activeHitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x88FF8A00.toInt() }
    private val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE4572E.toInt() }
    private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.5f * density; color = 0x99888888.toInt()
    }
    private val tmpRect = RectF()
    private val tmpMatrix = Matrix()
    private val tmpPath = Path()

    // ------------------------------------------------------------------ gesture state
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val scroller = OverScroller(context)
    private var animator: ValueAnimator? = null

    private val fingers = LinkedHashMap<Int, FloatArray>()     // pointer id -> (x, y)
    private val ignored = HashSet<Int>()                       // palms
    private var baselineValid = false
    private var lastCx = 0f; private var lastCy = 0f; private var lastSpan = 0f
    private var dragging = false
    private var tapCandidate = false
    private var downX = 0f; private var downY = 0f; private var downTime = 0L
    private val velSamples = ArrayDeque<FloatArray>()           // (t, cx, cy)
    private var lastTapTime = 0L; private var lastTapX = 0f; private var lastTapY = 0f
    private var pendingTap: Runnable? = null
    private var lastStylusTime = 0L

    // ------------------------------------------------------------------ ink input state
    private var inkPointer = -1
    private var inkIsFinger = false
    private var live: LiveStroke? = null
    private var erasing = false
    private var eraserX = -1f; private var eraserY = -1f
    private var holdAnchorX = 0f; private var holdAnchorY = 0f
    private val eraserRadiusPx = 12f * density
    private val holdToStraighten = Runnable { straightenLiveStroke() }

    // ------------------------------------------------------------------ text selection state
    private enum class SelMode { NONE, LONG_PRESS, STYLUS, HANDLE_START, HANDLE_END }
    private class SelRequest(val page: Int, val ax: Float, val ay: Float, val bx: Float, val by: Float, val words: Boolean, val gen: Int)

    var selection: TextSelection? = null
        private set
    private var selMode = SelMode.NONE
    private var selPointer = -1
    private var selByStylus = false
    private var selPage = -1
    private var selAx = 0f; private var selAy = 0f        // fixed end while dragging (page space)
    private var selDownX = 0f; private var selDownY = 0f  // screen
    private var selMoved = false
    private var selMarks = false                          // text-marker drag: highlight on release
    private var selGen = 0
    private var selBusy = false
    private var selPending: SelRequest? = null
    private var selFinalPending = false
    private var anchorWasShown = false
    private val longPress = Runnable { onLongPress() }
    private val handleDrawRadius = 9f * density
    private val handleTouchRadius = 28f * density
    private val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x553D8BFF }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3D8BFF.toInt() }
    private val textHlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val activeOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val noteBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE4572E.toInt() }

    // ================================================================== public API

    fun setDocument(d: MuDoc, store: InkStore, startPage: Int, continuousMode: Boolean, pageBoxes: Array<PageBox> = d.boxes) {
        doc = d
        ink = store
        continuous = continuousMode
        boxes = pageBoxes
        pendingStartPage = startPage.coerceIn(0, max(0, boxes.size - 1))
        cur = pendingStartPage
        zoom = 1f
        clearCaches()
        relayout(keepAnchor = false)
        goToPage(pendingStartPage)
    }

    /**
     * The space taken by the bars at each edge. While zoomed in, what you look at stays exactly where it is;
     * otherwise the page fits itself into the new space.
     */
    fun setBars(left: Float, top: Float, right: Float, bottom: Float) {
        if (left == padL && top == padT && right == padR && bottom == padB) return
        val p = cur
        val zoomed = zoom > 1.05f && p in pageRects.indices && width > 0
        val cx = width / 2f; val cy = height / 2f
        val px = if (zoomed) toPageX(p, cx) else 0f
        val py = if (zoomed) toPageY(p, cy) else 0f
        val shownScale = if (zoomed) scales[p] * zoom else 0f
        padL = left; padT = top; padR = right; padB = bottom
        if (!zoomed) { stopMotion(); relayout(keepAnchor = true); return }
        stopMotion()
        relayout(keepAnchor = false)
        zoom = (shownScale / scales[p]).coerceIn(1f, 8f)
        offX = (pageRects[p].left + (px - boxes[p].x0) * scales[p]) * zoom - cx
        offY = (pageRects[p].top + (py - boxes[p].y0) * scales[p]) * zoom - cy
        clampAll(false)
        viewChanged()
    }

    /** Called after background page measuring or an EPUB re-flow. */
    fun updateBoxes(newBoxes: Array<PageBox>, goTo: Int? = null, contentChanged: Boolean = false) {
        val anchor = captureAnchor()
        boxes = newBoxes
        if (contentChanged) clearCaches() else clearTiles()
        relayout(keepAnchor = false)
        if (goTo != null) goToPage(goTo) else restoreAnchor(anchor)
    }

    fun setInkStore(store: InkStore) { ink = store; invalidate() }

    fun setContinuous(value: Boolean) {
        if (value == continuous) return
        val page = cur
        continuous = value
        zoom = 1f
        clearTiles()
        relayout(keepAnchor = false)
        goToPage(page)
    }

    fun goToPage(page: Int, animate: Boolean = false) {
        if (boxes.isEmpty()) return
        val p = page.coerceIn(0, boxes.size - 1)
        stopMotion()
        if (width == 0 || pageRects.isEmpty()) { pendingStartPage = p; cur = p; return }
        val tx: Float; val ty: Float
        if (continuous) {
            tx = offX
            ty = pageRects[p].top * zoom - pageGap - padT
        } else {
            tx = boundsXMin(p); ty = 0f
            setCurrent(p)
        }
        if (animate && !continuous) animateTo(tx, ty) else { offX = tx; offY = ty; clampAll(false); viewChanged() }
    }

    fun nextPage() = if (continuous) scrollByScreen(1) else goToPage(cur + 1, animate = true)
    fun prevPage() = if (continuous) scrollByScreen(-1) else goToPage(cur - 1, animate = true)

    private fun scrollByScreen(dir: Int) {
        stopMotion()
        animateTo(offX, (offY + dir * (height - padT - padB) * 0.9f).coerceIn(0f, max(0f, contentH * zoom - height)))
    }

    fun setSearchHits(hits: Map<Int, List<FloatArray>>, active: Pair<Int, List<FloatArray>>?) {
        searchHits = hits
        activeHit = active
        invalidate()
    }

    /** Brings a search hit into view. */
    fun focusHit(page: Int, quads: List<FloatArray>) {
        if (page !in pageRects.indices) return
        activeHit = Pair(page, quads)
        scrollToQuads(page, quads)
    }

    /** Scrolls a highlight into view and opens its popup. */
    fun focusHighlight(h: TextHighlight) {
        if (h.page !in pageRects.indices) return
        if (h.quads.isEmpty()) goToPage(h.page) else scrollToQuads(h.page, h.quads)
        activeHighlightId = h.id
    }

    /** Height in px covered at the bottom (the notes dock), so jumps land above it. */
    var bottomObstruction = 0f

    private fun scrollToQuads(page: Int, quads: List<FloatArray>) {
        val b = boxes[page]; val r = pageRects[page]; val s = scales[page]
        var minY = Float.MAX_VALUE; var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
        for (q in quads) { minY = min(minY, min(q[1], q[3])); minX = min(minX, min(q[0], q[4])); maxX = max(maxX, max(q[2], q[6])) }
        if (minY == Float.MAX_VALUE) { goToPage(page); return }
        val cy = r.top + (minY - b.y0) * s
        val cx = r.left + ((minX + maxX) / 2 - b.x0) * s
        stopMotion()
        val free = height - padT - max(padB, bottomObstruction)
        val anchorY = padT + free * (if (bottomObstruction > 0f) 0.35f else 0.3f)
        if (continuous) {
            offY = cy * zoom - anchorY
            if (zoom > 1f) offX = cx * zoom - width / 2f
        } else {
            setCurrent(page)
            offX = if (zoom > 1f) cx * zoom - width / 2f else boundsXMin(page)
            offY = if (zoom > 1f) cy * zoom - anchorY else 0f
        }
        clampAll(false)
        viewChanged()
    }

    fun undo() { ink?.undo()?.let { invalidate(); listener?.onInkChanged() } }
    fun redo() { ink?.redo()?.let { invalidate(); listener?.onInkChanged() } }

    // ================================================================== layout

    private fun relayout(keepAnchor: Boolean) {
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f || boxes.isEmpty()) return
        val anchor = if (keepAnchor) captureAnchor() else null
        val n = boxes.size
        val rects = Array(n) { RectF() }
        val sc = FloatArray(n)
        if (continuous) {
            // Fit width, but keep a comfortable maximum width on very wide screens.
            val room = w - padL - padR - 2 * pageMargin
            val avail = min(room, max(h * 0.95f, w * 0.62f))
            var y = pageGap + padT
            for (i in 0 until n) {
                val b = boxes[i]
                val s = avail / b.w
                val pw = b.w * s; val ph = b.h * s
                val left = padL + (w - padL - padR - pw) / 2f
                rects[i].set(left, y, left + pw, y + ph)
                sc[i] = s
                y += ph + pageGap
            }
            contentW = w; contentH = y + padB
        } else {
            for (i in 0 until n) {
                val b = boxes[i]
                val s = min((w - padL - padR - 2 * pageMargin) / b.w, (h - padT - padB - 2 * pageMargin) / b.h).coerceAtLeast(0.01f)
                val pw = b.w * s; val ph = b.h * s
                val left = i * w + padL + (w - padL - padR - pw) / 2f
                val top = padT + (h - padT - padB - ph) / 2f
                rects[i].set(left, top, left + pw, top + ph)
                sc[i] = s
            }
            contentW = w * n; contentH = h
        }
        // Keep rendered pages whose size did not change (e.g. after background page measuring).
        val old = pageRects
        for (k in baseCache.snapshot().keys) {
            val o = old.getOrNull(k); val r = rects.getOrNull(k)
            when {
                o == null || r == null || abs(o.width() * r.height() - r.width() * o.height()) > 0.01f * o.width() * r.height() -> { baseCache.remove(k); staleBase -= k }
                abs(o.width() - r.width()) > 0.5f || abs(o.height() - r.height()) > 0.5f -> staleBase += k
            }
        }
        pageRects = rects
        scales = sc
        layoutGen++
        pendingBase.clear(); clearTiles()
        if (anchor != null) restoreAnchor(anchor) else clampAll(false)
        invalidate()
    }

    private data class Anchor(val page: Int, val frac: Float)

    private fun captureAnchor(): Anchor {
        if (pageRects.isEmpty()) return Anchor(cur, 0f)
        val r = pageRects[cur.coerceIn(0, pageRects.size - 1)]
        val frac = if (continuous) ((offY / zoom) - r.top) / r.height() else 0f
        return Anchor(cur, frac)
    }

    private fun restoreAnchor(a: Anchor) {
        if (pageRects.isEmpty()) return
        val p = a.page.coerceIn(0, pageRects.size - 1)
        if (continuous) {
            val r = pageRects[p]
            offY = (r.top + a.frac * r.height()) * zoom
        } else {
            setCurrent(p)
            offX = boundsXMin(p); offY = 0f
        }
        clampAll(false)
        viewChanged()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val first = pageRects.isEmpty()
        relayout(keepAnchor = !first)
        if (first) goToPage(pendingStartPage)
    }

    private fun boundsXMin(page: Int) = if (continuous) 0f else page * width * zoom
    private fun boundsXMax(page: Int) = if (continuous) 0f else page * width * zoom + width * zoom - width

    private fun clampAll(allowPageOverscroll: Boolean) {
        val w = width.toFloat(); val h = height.toFloat()
        if (continuous) {
            val cw = contentW * zoom; val ch = contentH * zoom
            offX = if (cw <= w) (cw - w) / 2f else offX.coerceIn(0f, cw - w)
            offY = if (ch <= h) (ch - h) / 2f else offY.coerceIn(0f, ch - h)
        } else {
            var lo = boundsXMin(cur); var hi = boundsXMax(cur)
            if (allowPageOverscroll) {
                if (cur > 0) lo -= w
                if (cur < boxes.size - 1) hi += w
            }
            offX = offX.coerceIn(lo, hi)
            offY = offY.coerceIn(0f, max(0f, h * zoom - h))
        }
    }

    private fun setCurrent(p: Int) {
        if (p != cur) { cur = p; listener?.onPageChanged(p) }
    }

    private fun updateCurrentContinuous() {
        if (!continuous || pageRects.isEmpty()) return
        val maxY = contentH * zoom - height
        val p = if (offY >= maxY - 2f) lastVisiblePage() else pageAtContentY((offY + height * 0.4f) / zoom)
        setCurrent(p)
    }

    private fun pageAtContentY(y: Float): Int {
        var lo = 0; var hi = pageRects.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (pageRects[mid].top - pageGap / 2 <= y) lo = mid else hi = mid - 1
        }
        return lo
    }

    private fun lastVisiblePage(): Int = pageAtContentY((offY + height) / zoom - 1f)

    private fun visiblePages(): IntRange {
        if (pageRects.isEmpty()) return IntRange.EMPTY
        return if (continuous) {
            pageAtContentY(offY / zoom)..pageAtContentY((offY + height) / zoom)
        } else {
            max(0, cur - 1)..min(pageRects.size - 1, cur + 1)
        }
    }

    private fun screenRect(i: Int, out: RectF): RectF {
        val r = pageRects[i]
        out.set(r.left * zoom - offX, r.top * zoom - offY, r.right * zoom - offX, r.bottom * zoom - offY)
        return out
    }

    private fun pageMatrix(i: Int, out: Matrix): Matrix {
        val b = boxes[i]; val r = pageRects[i]
        out.setTranslate(-b.x0, -b.y0)
        out.postScale(scales[i] * zoom, scales[i] * zoom)
        out.postTranslate(r.left * zoom - offX, r.top * zoom - offY)
        return out
    }

    private fun toPageX(i: Int, sx: Float) = ((sx + offX) / zoom - pageRects[i].left) / scales[i] + boxes[i].x0
    private fun toPageY(i: Int, sy: Float) = ((sy + offY) / zoom - pageRects[i].top) / scales[i] + boxes[i].y0

    /** Page under a screen point, or the nearest one within a small margin. */
    private fun pageAt(sx: Float, sy: Float, slack: Float = 0f): Int {
        for (i in visiblePages()) {
            screenRect(i, tmpRect)
            if (sx >= tmpRect.left - slack && sx <= tmpRect.right + slack && sy >= tmpRect.top - slack && sy <= tmpRect.bottom + slack) return i
        }
        return -1
    }

    private fun viewChanged() {
        updateCurrentContinuous()
        invalidate()
        scheduleDetail()
        reportAnchor()
    }

    // ================================================================== drawing

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = MainScope()
        pendingBase.clear()
    }

    override fun onDetachedFromWindow() {
        scope?.cancel(); scope = null
        tileCookie?.abort()
        removeCallbacks(detailRunnable)
        super.onDetachedFromWindow()
    }

    private fun clearCaches() {
        baseCache.evictAll()
        staleBase.clear()
        pendingBase.clear()
        clearTiles()
        layoutGen++
    }

    private fun clearTiles() {
        tileCookie?.abort()
        tiles.clear()
    }

    override fun onDraw(canvas: Canvas) {
        // The background is drawn by the UI behind this (transparent) view.
        if (pageRects.isEmpty()) return
        val vis = visiblePages()
        val want = HashSet<Int>()
        for (i in vis) { want += i }
        // Prefetch neighbours so page turns are instant.
        if (vis.first > 0) want += vis.first - 1
        if (vis.last < pageRects.size - 1) want += vis.last + 1
        wanted = want

        bitmapPaint.colorFilter = tintFilter
        badgeHits.clear()
        placeholderPaint.color = pageTint?.bg ?: Color.WHITE
        pageOutlinePaint.strokeWidth = density

        for (i in vis) {
            val sr = screenRect(i, RectF())
            if (sr.right < 0 || sr.left > width || sr.bottom < 0 || sr.top > height) continue
            canvas.drawRect(sr.left + density, sr.top + 2 * density, sr.right + density, sr.bottom + 2 * density, shadowPaint)
            if (darkPages) canvas.drawRect(sr, pageOutlinePaint)
            val bmp = baseCache.get(i)
            if (bmp != null && !bmp.isRecycled) { canvas.drawBitmap(bmp, null, sr, bitmapPaint); if (i in staleBase) requestBase(i) }
            else { canvas.drawRect(sr, placeholderPaint); requestBase(i) }

            tiles[i]?.let { t ->
                tmpRect.set(t.content.left * zoom - offX, t.content.top * zoom - offY, t.content.right * zoom - offX, t.content.bottom * zoom - offY)
                canvas.drawBitmap(t.bitmap, null, tmpRect, bitmapPaint)
            }

            canvas.save()
            canvas.clipRect(sr)
            canvas.concat(pageMatrix(i, tmpMatrix))
            drawTextHighlights(canvas, i)
            drawSearchHits(canvas, i)
            drawInk(canvas, i)
            selection?.takeIf { it.page == i }?.quads?.forEach { q -> canvas.drawPath(quadPath(q), selPaint) }
            canvas.restore()

            if (i in bookmarkedPages) drawRibbon(canvas, sr)
            if (marginBadges) drawMarginBadges(canvas, i, sr)
            selection?.takeIf { it.page == i }?.let { drawHandles(canvas, it) }
        }
        for (i in want) if (i !in vis) requestBase(i)

        if (erasing && eraserX >= 0) canvas.drawCircle(eraserX, eraserY, eraserRadiusPx, eraserPaint)
    }

    /** Note badges sit in the margin beside their passage: outside the page if there is room, else on its right edge. */
    private fun drawMarginBadges(canvas: Canvas, page: Int, sr: RectF) {
        val list = textHighlights[page]?.filter { it.hasNote } ?: return
        if (list.isEmpty()) return
        val r = 13 * density
        val cx = if (width - sr.right >= 2 * r + 10 * density) sr.right + r + 6 * density else sr.right - r - 6 * density
        val m = pageMatrix(page, tmpMatrix)
        val pts = FloatArray(2)
        var lastY = -Float.MAX_VALUE
        for (h in list.sortedBy { it.top }) {
            val q = h.quads.firstOrNull() ?: continue
            pts[0] = q[0]; pts[1] = (q[1] + q[5]) / 2f
            m.mapPoints(pts)
            val cy = max(pts[1], lastY + 2 * r + 4 * density)
            lastY = cy
            if (cy < -r || cy > height + r) continue
            badgePaint.color = displayColor(h.color) or 0xFF000000.toInt()
            canvas.drawCircle(cx, cy + 1.5f * density, r, badgeShadow)
            canvas.drawCircle(cx, cy, r, badgePaint)
            canvas.drawRect(cx - r, cy, cx, cy + r, badgePaint)   // teardrop corner points at the text
            badgeIcon.strokeWidth = 1.8f * density
            val k = 5 * density
            canvas.drawLine(cx - k, cy + k * 0.6f, cx + k * 0.6f, cy - k, badgeIcon)
            canvas.drawLine(cx - k, cy + k * 0.6f, cx - k * 0.7f, cy + k, badgeIcon)
            badgeHits += RectF(cx - r - 4 * density, cy - r - 4 * density, cx + r + 4 * density, cy + r + 4 * density) to h.id
        }
    }

    private fun badgeAt(x: Float, y: Float): String? = badgeHits.lastOrNull { it.first.contains(x, y) }?.second

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (penButtonWheel && event.actionMasked == MotionEvent.ACTION_BUTTON_PRESS && isStylus(event.getToolType(0)) &&
            (event.actionButton and (MotionEvent.BUTTON_STYLUS_PRIMARY or MotionEvent.BUTTON_SECONDARY)) != 0
        ) {
            listener?.onToolWheel(event.x, event.y)
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun drawRibbon(canvas: Canvas, sr: RectF) {
        val w = 14 * density; val h = 26 * density
        val x = sr.right - 22 * density; val y = max(sr.top, 0f)
        tmpPath.reset()
        tmpPath.moveTo(x, y); tmpPath.lineTo(x + w, y); tmpPath.lineTo(x + w, y + h)
        tmpPath.lineTo(x + w / 2, y + h - 6 * density); tmpPath.lineTo(x, y + h); tmpPath.close()
        canvas.drawPath(tmpPath, ribbonPaint)
    }

    private fun drawSearchHits(canvas: Canvas, page: Int) {
        val hits = searchHits[page]
        val active = activeHit?.takeIf { it.first == page }?.second
        if (hits.isNullOrEmpty() && active == null) return
        hits?.forEach { q -> canvas.drawPath(quadPath(q), hitPaint) }
        active?.forEach { q -> canvas.drawPath(quadPath(q), activeHitPaint) }
    }

    private fun quadPath(q: FloatArray): Path {
        tmpPath.reset()
        tmpPath.moveTo(q[0], q[1]); tmpPath.lineTo(q[2], q[3]); tmpPath.lineTo(q[6], q[7]); tmpPath.lineTo(q[4], q[5]); tmpPath.close()
        return tmpPath
    }

    private fun displayColor(c: Int): Int = pageTint?.map(c) ?: c

    private fun drawInk(canvas: Canvas, page: Int) {
        val strokes = ink?.strokes(page) ?: emptyList()
        val l = live?.takeIf { it.page == page }
        if (strokes.isEmpty() && l == null) return
        // Highlighter underneath, pen on top — like real paper.
        hlPaint.blendMode = if (darkPages) BlendMode.SCREEN else BlendMode.MULTIPLY
        for (s in strokes) if (s.kind == ToolKind.HIGHLIGHTER) drawHighlighter(canvas, s)
        if (l != null && l.kind == ToolKind.HIGHLIGHTER) drawHighlighter(canvas, l.toStroke())
        for (s in strokes) if (s.kind == ToolKind.PEN) drawPen(canvas, s)
        if (l != null && l.kind == ToolKind.PEN) drawPen(canvas, l.toStroke())
    }

    private fun drawHighlighter(canvas: Canvas, s: Stroke) {
        val path = s.path ?: InkGeometry.highlighterPath(s).also { s.path = it }
        hlPaint.color = displayColor(s.color)
        hlPaint.alpha = Color.alpha(s.color) * 150 / 255   // the preset's opacity; 100 % looks like a real highlighter
        hlPaint.strokeWidth = s.width
        canvas.drawPath(path, hlPaint)
    }

    private fun drawPen(canvas: Canvas, s: Stroke) {
        if (s.path == null) {
            val (body, joints) = InkGeometry.penPaths(s)
            s.path = body; s.path2 = joints
        }
        penPaint.color = displayColor(s.color)
        canvas.drawPath(s.path!!, penPaint)
        s.path2?.let { canvas.drawPath(it, penPaint) }
    }

    // ------------------------------------------------------------------ page rendering

    private fun requestBase(i: Int) {
        val d = doc ?: return
        val sc = scope ?: return
        if (i !in pageRects.indices || (baseCache.get(i) != null && i !in staleBase) || !pendingBase.add(i)) return
        val r = pageRects[i]
        // Render at screen resolution for zoom 1, capped to keep memory sane.
        var s = scales[i]
        var w = r.width(); var h = r.height()
        val maxPx = 6_000_000f
        if (w * h > maxPx) { val f = sqrt(maxPx / (w * h)); s *= f; w *= f; h *= f }
        val gen = layoutGen
        val origin = boxes[i]
        sc.launch {
            val bmp = withContext(MuThread.dispatcher) {
                if (i !in wanted || gen != layoutGen) null
                else d.renderBlocking(i, s, 0, 0, w.roundToInt(), h.roundToInt(), null, origin.x0, origin.y0)
            }
            pendingBase.remove(i)
            if (bmp != null && gen == layoutGen) {
                baseCache.put(i, bmp)
                staleBase -= i
                invalidate()
            }
        }
    }

    private val detailRunnable = Runnable { renderDetail() }

    private fun scheduleDetail() {
        removeCallbacks(detailRunnable)
        if (zoom > 1.08f) postDelayed(detailRunnable, 140) else if (tiles.isNotEmpty()) clearTiles()
    }

    /** Sharp re-render of just the visible part of each page once zooming/panning settles. */
    private fun renderDetail() {
        val d = doc ?: return
        val sc = scope ?: return
        if (zoom <= 1.08f) return
        if (fingers.isNotEmpty() || animator?.isRunning == true || !scroller.isFinished) { scheduleDetail(); return }
        tileCookie?.abort()
        val cookie = Cookie()
        tileCookie = cookie
        val gen = layoutGen
        val z = zoom
        for (i in visiblePages()) {
            val sr = screenRect(i, RectF())
            val vx0 = max(sr.left, 0f); val vy0 = max(sr.top, 0f)
            val vx1 = min(sr.right, width.toFloat()); val vy1 = min(sr.bottom, height.toFloat())
            if (vx1 - vx0 < 2 || vy1 - vy0 < 2) continue
            val px = (vx0 - sr.left).toInt(); val py = (vy0 - sr.top).toInt()
            val w = (vx1 - vx0).toInt(); val h = (vy1 - vy0).toInt()
            val r = pageRects[i]
            val content = RectF(r.left + px / z, r.top + py / z, r.left + (px + w) / z, r.top + (py + h) / z)
            val s = scales[i] * z
            val origin = boxes[i]
            sc.launch {
                val bmp = withContext(MuThread.dispatcher) {
                    if (tileCookie !== cookie || gen != layoutGen) null
                    else d.renderBlocking(i, s, px, py, w, h, cookie, origin.x0, origin.y0)
                }
                if (bmp != null && tileCookie === cookie && gen == layoutGen && abs(zoom - z) < 0.001f) {
                    tiles[i] = Tile(i, content, bmp, z)
                    invalidate()
                }
            }
        }
    }

    // ================================================================== touch handling

    override fun onHoverEvent(event: MotionEvent): Boolean {
        val t = event.getToolType(0)
        if (t == MotionEvent.TOOL_TYPE_STYLUS || t == MotionEvent.TOOL_TYPE_ERASER) lastStylusTime = SystemClock.uptimeMillis()
        return super.onHoverEvent(event)
    }

    private fun isStylus(type: Int) = type == MotionEvent.TOOL_TYPE_STYLUS || type == MotionEvent.TOOL_TYPE_ERASER

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (pageRects.isEmpty()) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val idx = e.actionIndex
                val id = e.getPointerId(idx)
                val type = e.getToolType(idx)
                when {
                    isStylus(type) -> {
                        lastStylusTime = SystemClock.uptimeMillis()
                        if ((inkPointer == -1 || inkIsFinger) && !(selMode != SelMode.NONE && selByStylus)) {
                            if (inkIsFinger) cancelInk()
                            if (selMode != SelMode.NONE) endSelectionGesture(cancel = true)
                            // The hand resting on the screen must not scroll the page.
                            removeCallbacks(longPress)
                            fingers.keys.forEach { ignored += it }
                            fingers.clear(); dragging = false; tapCandidate = false
                            stopMotion()
                            val x = e.getX(idx); val y = e.getY(idx)
                            val handle = handleAt(x, y)
                            val buttonHeld = (e.buttonState and (MotionEvent.BUTTON_STYLUS_PRIMARY or MotionEvent.BUTTON_SECONDARY)) != 0
                            val eraserLike = type == MotionEvent.TOOL_TYPE_ERASER || (buttonHeld && !penButtonWheel)
                            val badge = if (handle == 0) badgeAt(x, y) else null
                            when {
                                badge != null -> { if (selection != null) clearSelection(); activateHighlight(badge) }
                                buttonHeld && penButtonWheel && type != MotionEvent.TOOL_TYPE_ERASER -> listener?.onToolWheel(x, y)
                                handle != 0 -> beginHandleDrag(id, handle, stylus = true)
                                !eraserLike && (tools.tool == ToolKind.TEXT_MARKER || tools.tool == ToolKind.SELECT) ->
                                    beginStylusSelect(id, x, y)
                                else -> {
                                    if (selection != null) clearSelection()
                                    beginInk(e, idx, finger = false)
                                }
                            }
                        }
                    }
                    (inkPointer != -1 && !inkIsFinger) || (selMode != SelMode.NONE && selByStylus) -> { ignored += id } // palm while writing
                    SystemClock.uptimeMillis() - lastStylusTime < 400 && type == MotionEvent.TOOL_TYPE_FINGER -> { ignored += id }
                    inkPointer != -1 && inkIsFinger -> {
                        // Second finger: this was a navigation gesture after all.
                        val firstIdx = e.findPointerIndex(inkPointer)
                        cancelInk()
                        if (firstIdx >= 0) fingerDown(e, firstIdx)
                        fingerDown(e, idx)
                    }
                    selMode != SelMode.NONE -> { ignored += id } // second finger while adjusting a selection
                    fingers.isEmpty() && selection != null && handleAt(e.getX(idx), e.getY(idx)) != 0 ->
                        beginHandleDrag(id, handleAt(e.getX(idx), e.getY(idx)), stylus = false)
                    tools.fingerDraws && (tools.tool.isInk || tools.tool == ToolKind.ERASER) && fingers.isEmpty() && e.actionMasked == MotionEvent.ACTION_DOWN -> beginInk(e, idx, finger = true)
                    else -> fingerDown(e, idx)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (inkPointer != -1) inkMove(e)
                if (selMode != SelMode.NONE) selectionMove(e)
                if (fingers.isNotEmpty() && selMode != SelMode.LONG_PRESS) fingerMove(e)
            }
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> {
                val idx = e.actionIndex
                val id = e.getPointerId(idx)
                if (id == selPointer) endSelectionGesture(cancel = false)
                when {
                    id == inkPointer -> inkUp(e, idx)
                    fingers.containsKey(id) -> fingerUp(id)
                }
                ignored.remove(id)
                if (e.actionMasked == MotionEvent.ACTION_UP) {
                    ignored.clear()
                    if (inkPointer != -1) cancelInk()
                    if (fingers.isNotEmpty()) { fingers.clear(); endFingerGesture() }
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPress)
                if (selMode != SelMode.NONE) endSelectionGesture(cancel = true)
                cancelInk()
                fingers.clear(); ignored.clear()
                dragging = false; tapCandidate = false
                settle()
            }
        }
        return true
    }

    // ------------------------------------------------------------------ fingers: navigation

    private fun fingerDown(e: MotionEvent, idx: Int) {
        val id = e.getPointerId(idx)
        fingers[id] = floatArrayOf(e.getX(idx), e.getY(idx))
        stopMotion()
        baselineValid = false
        velSamples.clear()
        removeCallbacks(longPress)
        if (fingers.size == 1) {
            tapCandidate = true; dragging = false
            downX = e.getX(idx); downY = e.getY(idx); downTime = SystemClock.uptimeMillis()
            postDelayed(longPress, LONG_PRESS_MS)
        } else {
            tapCandidate = false
        }
    }

    private fun fingerMove(e: MotionEvent) {
        for ((id, pos) in fingers) {
            val k = e.findPointerIndex(id)
            if (k >= 0) { pos[0] = e.getX(k); pos[1] = e.getY(k) }
        }
        var cx = 0f; var cy = 0f
        for (p in fingers.values) { cx += p[0]; cy += p[1] }
        cx /= fingers.size; cy /= fingers.size
        var span = 0f
        if (fingers.size >= 2) {
            for (p in fingers.values) span += hypot(p[0] - cx, p[1] - cy)
            span /= fingers.size
        }
        if (!baselineValid) {
            lastCx = cx; lastCy = cy; lastSpan = span; baselineValid = true
            return
        }
        if (!dragging) {
            if (fingers.size >= 2 || hypot(cx - downX, cy - downY) > touchSlop) {
                removeCallbacks(longPress)
                dragging = true; tapCandidate = false
                lastCx = cx; lastCy = cy; lastSpan = span
            } else return
        }
        val dx = cx - lastCx; val dy = cy - lastCy
        offX -= dx
        offY -= dy
        if (fingers.size >= 2 && lastSpan > 0f && span > 0f) zoomAbout(span / lastSpan, cx, cy)
        clampAll(allowPageOverscroll = !continuous && fingers.size == 1)
        lastCx = cx; lastCy = cy; lastSpan = span

        val now = SystemClock.uptimeMillis().toFloat()
        velSamples.addLast(floatArrayOf(now, cx, cy))
        while (velSamples.size > 2 && now - velSamples.first()[0] > 100f) velSamples.removeFirst()
        viewChanged()
    }

    private fun fingerUp(id: Int) {
        removeCallbacks(longPress)
        fingers.remove(id)
        baselineValid = false
        if (fingers.isEmpty()) endFingerGesture()
        else velSamples.clear()
    }

    private fun endFingerGesture() {
        if (tapCandidate && SystemClock.uptimeMillis() - downTime < 350) {
            tapCandidate = false
            settle() // a tap may have interrupted a page-turn animation
            onTap(downX, downY)
            return
        }
        val wasDragging = dragging
        dragging = false
        var vx = 0f; var vy = 0f
        if (velSamples.size >= 2) {
            val a = velSamples.first(); val b = velSamples.last()
            val dt = (b[0] - a[0]) / 1000f
            if (dt > 0.005f) { vx = (b[1] - a[1]) / dt; vy = (b[2] - a[2]) / dt }
        }
        velSamples.clear()
        if (wasDragging) release(vx, vy) else settle()
    }

    private fun release(vx: Float, vy: Float) {
        if (continuous) {
            val maxX = max(0f, contentW * zoom - width); val maxY = max(0f, contentH * zoom - height)
            scroller.fling(offX.toInt(), offY.toInt(), (-vx).toInt(), (-vy).toInt(), 0, maxX.toInt(), 0, maxY.toInt())
            postInvalidateOnAnimation()
            return
        }
        val lo = boundsXMin(cur); val hi = boundsXMax(cur)
        val turnDistance = width * 0.18f
        when {
            offX > hi && cur < boxes.size - 1 && (offX - hi > turnDistance || vx < -700f) -> turnTo(cur + 1)
            offX < lo && cur > 0 && (lo - offX > turnDistance || vx > 700f) -> turnTo(cur - 1)
            offX > hi || offX < lo -> animateTo(offX.coerceIn(lo, hi), offY)
            zoom > 1f -> {
                scroller.fling(offX.toInt(), offY.toInt(), (-vx).toInt(), (-vy).toInt(),
                    lo.toInt(), hi.toInt(), 0, max(0f, height * zoom - height).toInt())
                postInvalidateOnAnimation()
            }
            else -> settle()
        }
    }

    private fun turnTo(p: Int) {
        val forward = p > cur
        setCurrent(p)
        val tx = if (forward) boundsXMin(p) else boundsXMax(p)
        val ty = if (forward) 0f else max(0f, height * zoom - height)
        animateTo(tx, ty)
    }

    private fun settle() {
        val x = offX; val y = offY
        clampAll(false)
        if (x != offX || y != offY) {
            val tx = offX; val ty = offY
            offX = x; offY = y
            animateTo(tx, ty)
        } else viewChanged()
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            offX = scroller.currX.toFloat()
            offY = scroller.currY.toFloat()
            clampAll(false)
            viewChanged()
            postInvalidateOnAnimation()
        }
    }

    private fun stopMotion() {
        animator?.cancel(); animator = null
        if (!scroller.isFinished) scroller.forceFinished(true)
    }

    private fun animateTo(tx: Float, ty: Float) {
        animator?.cancel()
        val sx = offX; val sy = offY
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 240
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener {
                val f = it.animatedValue as Float
                offX = sx + (tx - sx) * f
                offY = sy + (ty - sy) * f
                viewChanged()
            }
            start()
        }
    }

    private fun zoomAbout(factor: Float, fx: Float, fy: Float) {
        val nz = (zoom * factor).coerceIn(1f, 8f)
        if (nz == zoom) return
        val cx = (fx + offX) / zoom; val cy = (fy + offY) / zoom
        zoom = nz
        offX = cx * nz - fx; offY = cy * nz - fy
    }

    private fun animateZoom(target: Float, fx: Float, fy: Float) {
        animator?.cancel()
        val z0 = zoom
        val cx = (fx + offX) / z0; val cy = (fy + offY) / z0
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 220
            interpolator = DecelerateInterpolator(1.5f)
            addUpdateListener {
                val f = it.animatedValue as Float
                zoom = z0 + (target - z0) * f
                offX = cx * zoom - fx; offY = cy * zoom - fy
                clampAll(false)
                viewChanged()
            }
            start()
        }
    }

    private fun onTap(x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        val pt = pendingTap
        if (pt != null && now - lastTapTime < 280 && hypot(x - lastTapX, y - lastTapY) < 48 * density) {
            removeCallbacks(pt); pendingTap = null
            if (zoom > 1.05f) animateZoom(1f, x, y) else animateZoom(2.5f, x, y)
            return
        }
        lastTapTime = now; lastTapX = x; lastTapY = y
        val r = Runnable { pendingTap = null; singleTap(x, y) }
        pendingTap = r
        postDelayed(r, 280)
    }

    private fun singleTap(x: Float, y: Float) {
        // A tap dismisses a selection or popup first; tapping a highlight opens its popup.
        if (selection != null) { clearSelection(); return }
        badgeAt(x, y)?.let { activateHighlight(it); return }
        val hit = highlightAt(x, y)
        if (hit != null) { activateHighlight(hit.id); return }
        if (activeHighlightId != null) { activateHighlight(null); return }
        val page = pageAt(x, y)
        val d = doc
        if (page >= 0 && d != null) {
            val px = toPageX(page, x); val py = toPageY(page, y)
            scope?.launch {
                val link = d.linkAt(page, px, py)
                when {
                    link?.first != null -> { listener?.onLinkJump(link.first!!); goToPage(link.first!!, animate = !continuous) }
                    link?.second != null -> listener?.onExternalLink(link.second!!)
                    else -> zoneTap(x)
                }
            }
        } else zoneTap(x)
    }

    private fun zoneTap(x: Float) {
        val zone = when {
            x < width * 0.18f -> TapZone.LEFT
            x > width * 0.82f -> TapZone.RIGHT
            else -> TapZone.CENTER
        }
        when {
            !continuous && zoom <= 1.05f && zone == TapZone.LEFT -> prevPage()
            !continuous && zoom <= 1.05f && zone == TapZone.RIGHT -> nextPage()
            else -> listener?.onCenterTap()
        }
    }

    // ------------------------------------------------------------------ stylus: ink

    private fun beginInk(e: MotionEvent, idx: Int, finger: Boolean) {
        val x = e.getX(idx); val y = e.getY(idx)
        val page = pageAt(x, y, slack = 16 * density)
        if (page < 0) return
        inkPointer = e.getPointerId(idx)
        inkIsFinger = finger
        if (!finger && Build.VERSION.SDK_INT >= 30) requestUnbufferedDispatch(e)

        val eraserEnd = e.getToolType(idx) == MotionEvent.TOOL_TYPE_ERASER
        val button = !penButtonWheel && (e.buttonState and (MotionEvent.BUTTON_STYLUS_PRIMARY or MotionEvent.BUTTON_SECONDARY)) != 0
        erasing = eraserEnd || button || tools.tool == ToolKind.ERASER
        if (erasing) {
            ink?.beginGroup()
            eraseAt(x, y)
            return
        }
        val t = tools
        val kind = t.tool
        val straight = if (kind == ToolKind.HIGHLIGHTER) t.hlStraight else t.penStraight
        live = LiveStroke(
            page = page,
            kind = kind,
            color = if (kind == ToolKind.HIGHLIGHTER) t.hlColor else t.penColor,
            width = if (kind == ToolKind.HIGHLIGHTER) t.hlWidth else t.penWidth,
            straight = straight,
        ).also { it.add(toPageX(page, x), toPageY(page, y), pressureOf(e, idx, finger)) }
        holdAnchorX = x; holdAnchorY = y
        removeCallbacks(holdToStraighten)
        if (!straight) postDelayed(holdToStraighten, HOLD_MS)
        invalidate()
    }

    private fun pressureOf(e: MotionEvent, idx: Int, finger: Boolean) = if (finger) 0.6f else e.getPressure(idx).coerceIn(0f, 1f)

    private fun inkMove(e: MotionEvent) {
        val idx = e.findPointerIndex(inkPointer)
        if (idx < 0) return
        if (!inkIsFinger) lastStylusTime = SystemClock.uptimeMillis()
        if (erasing) {
            for (h in 0 until e.historySize) eraseAt(e.getHistoricalX(idx, h), e.getHistoricalY(idx, h))
            eraseAt(e.getX(idx), e.getY(idx))
            return
        }
        val l = live ?: return
        val minStep = 1.2f / (scales[l.page] * zoom)  // ~1px on screen
        for (h in 0 until e.historySize) {
            l.add(toPageX(l.page, e.getHistoricalX(idx, h)), toPageY(l.page, e.getHistoricalY(idx, h)),
                if (inkIsFinger) 0.6f else e.getHistoricalPressure(idx, h), minStep)
        }
        val x = e.getX(idx); val y = e.getY(idx)
        l.add(toPageX(l.page, x), toPageY(l.page, y), pressureOf(e, idx, inkIsFinger), minStep)
        if (!l.straight && hypot(x - holdAnchorX, y - holdAnchorY) > 7 * density) {
            holdAnchorX = x; holdAnchorY = y
            removeCallbacks(holdToStraighten)
            postDelayed(holdToStraighten, HOLD_MS)
        }
        invalidate()
    }

    /** Pause at the end of a stroke to turn it into a straight line (then keep moving to adjust). */
    private fun straightenLiveStroke() {
        val l = live ?: return
        if (l.straight) return
        val lenOnScreen = l.chordLength() * scales[l.page] * zoom
        if (lenOnScreen < 24 * density) return
        l.makeStraight()
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        invalidate()
    }

    private fun inkUp(e: MotionEvent, idx: Int) {
        removeCallbacks(holdToStraighten)
        if (erasing) {
            erasing = false; eraserX = -1f
            ink?.endGroup()
            inkPointer = -1
            listener?.onInkChanged()
            invalidate()
            return
        }
        val l = live
        if (l != null) {
            if (!l.straight) l.add(toPageX(l.page, e.getX(idx)), toPageY(l.page, e.getY(idx)), pressureOf(e, idx, inkIsFinger), 0f)
            val s = l.toStroke()
            val tooShort = l.kind == ToolKind.HIGHLIGHTER && l.chordLength() * scales[l.page] * zoom < 3 * density && (l.straight || s.pointCount < 3)
            if (!tooShort) {
                ink?.add(l.page, s)
                listener?.onInkChanged()
            }
        }
        live = null
        inkPointer = -1
        invalidate()
    }

    private fun cancelInk() {
        removeCallbacks(holdToStraighten)
        if (erasing) ink?.endGroup()
        live = null; erasing = false; eraserX = -1f
        inkPointer = -1; inkIsFinger = false
        invalidate()
    }

    private fun eraseAt(x: Float, y: Float) {
        eraserX = x; eraserY = y
        val store = ink
        val page = pageAt(x, y)
        if (store != null && page >= 0) {
            val px = toPageX(page, x); val py = toPageY(page, y)
            val r = eraserRadiusPx / (scales[page] * zoom)
            val hit = store.strokes(page).filter { it.hits(px, py, r) }
            if (hit.isNotEmpty()) store.remove(page, hit)
        }
        invalidate()
    }

    // ================================================================== text selection

    private fun highlightAt(x: Float, y: Float): TextHighlight? {
        val page = pageAt(x, y)
        if (page < 0) return null
        val px = toPageX(page, x); val py = toPageY(page, y)
        val pad = 2f
        return textHighlights[page]?.lastOrNull { h ->
            h.quads.any { q ->
                px >= min(q[0], q[4]) - pad && px <= max(q[2], q[6]) + pad &&
                    py >= min(q[1], q[3]) - pad && py <= max(q[5], q[7]) + pad
            }
        }
    }

    private fun activateHighlight(id: String?) {
        activeHighlightId = id
        listener?.onHighlightTapped(id)
    }

    fun clearSelection() {
        selGen++
        selPending = null
        selFinalPending = false
        if (selMode != SelMode.NONE) { selMode = SelMode.NONE; selPointer = -1 }
        if (selection != null) {
            selection = null
            invalidate()
            listener?.onSelectionChanged(null, true)
        }
        reportAnchor()
    }

    private fun onLongPress() {
        if (fingers.size != 1 || dragging || selMode != SelMode.NONE) return
        val d = doc ?: return
        val sc = scope ?: return
        val x = downX; val y = downY
        val page = pageAt(x, y)
        if (page < 0) return
        val fingerId = fingers.keys.first()
        val px = toPageX(page, x); val py = toPageY(page, y)
        tapCandidate = false
        activateHighlight(null)
        val gen = ++selGen
        sc.launch {
            val w = d.wordAt(page, px, py) ?: return@launch
            if (gen != selGen) return@launch
            selection = w
            selPage = page
            selAx = w.ax; selAy = w.ay
            selMarks = false
            selByStylus = false
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            if (fingers.containsKey(fingerId) && !dragging) {
                // Keep holding and drag to extend the selection word by word.
                selMode = SelMode.LONG_PRESS
                selPointer = fingerId
                listener?.onSelectionChanged(w, false)
            } else {
                listener?.onSelectionChanged(w, true)
            }
            invalidate()
            reportAnchor()
        }
    }

    private fun beginStylusSelect(pointerId: Int, x: Float, y: Float) {
        val page = pageAt(x, y, slack = 16 * density)
        if (page < 0) return
        if (selection != null) clearSelection()
        selMode = SelMode.STYLUS
        selPointer = pointerId
        selByStylus = true
        selPage = page
        selAx = toPageX(page, x); selAy = toPageY(page, y)
        selDownX = x; selDownY = y
        selMoved = false
        selMarks = false
        selGen++
    }

    private fun beginHandleDrag(pointerId: Int, handle: Int, stylus: Boolean) {
        val s = selection ?: return
        selMode = if (handle == 1) SelMode.HANDLE_START else SelMode.HANDLE_END
        selPointer = pointerId
        selByStylus = stylus
        selPage = s.page
        selMoved = true
        selMarks = false
        // The other end stays put.
        if (handle == 1) { selAx = s.bx; selAy = s.by } else { selAx = s.ax; selAy = s.ay }
        listener?.onSelectionChanged(s, false)
        reportAnchor()
    }

    private fun selectionMove(e: MotionEvent) {
        val idx = e.findPointerIndex(selPointer)
        if (idx < 0 || selPage !in pageRects.indices) return
        val x = e.getX(idx); val y = e.getY(idx)
        if (selByStylus) lastStylusTime = SystemClock.uptimeMillis()
        when (selMode) {
            SelMode.STYLUS -> {
                if (!selMoved && hypot(x - selDownX, y - selDownY) < 6 * density) return
                selMoved = true
                requestSelection(selPage, selAx, selAy, toPageX(selPage, x), toPageY(selPage, y), words = false)
            }
            SelMode.LONG_PRESS ->
                requestSelection(selPage, selAx, selAy, toPageX(selPage, x), toPageY(selPage, y), words = true)
            SelMode.HANDLE_START, SelMode.HANDLE_END -> {
                // Aim just above the finger so the text being selected stays visible.
                val ty = y - handleDrawRadius * 2.2f
                val px = toPageX(selPage, x); val py = toPageY(selPage, ty)
                if (selMode == SelMode.HANDLE_START) requestSelection(selPage, px, py, selAx, selAy, words = false)
                else requestSelection(selPage, selAx, selAy, px, py, words = false)
            }
            SelMode.NONE -> {}
        }
    }

    private fun endSelectionGesture(cancel: Boolean) {
        val mode = selMode
        selMode = SelMode.NONE
        selPointer = -1
        if (cancel) { clearSelection(); return }
        if (mode == SelMode.STYLUS && !selMoved) {
            // A pen tap with a text tool: open a highlight, or dismiss.
            val hit = highlightAt(selDownX, selDownY)
            activateHighlight(hit?.id)
            return
        }
        selFinalPending = true
        if (!selBusy && selPending == null) finalizeSelection()
    }

    private fun requestSelection(page: Int, ax: Float, ay: Float, bx: Float, by: Float, words: Boolean) {
        selPending = SelRequest(page, ax, ay, bx, by, words, selGen)
        pumpSelection()
    }

    /** Runs at most one selection query at a time; the latest pending request wins. */
    private fun pumpSelection() {
        if (selBusy) return
        val req = selPending ?: return
        val d = doc ?: return
        val sc = scope ?: return
        selPending = null
        selBusy = true
        sc.launch {
            val s = d.selectRange(req.page, req.ax, req.ay, req.bx, req.by, req.words)
            selBusy = false
            if (req.gen == selGen) {
                if (s != null) selection = s
                invalidate()
                listener?.onSelectionChanged(selection, false)
                reportAnchor()
            }
            if (selPending != null) pumpSelection()
            else if (selFinalPending) finalizeSelection()
        }
    }

    private fun finalizeSelection() {
        selFinalPending = false
        val s = selection
        if (s == null || s.text.isBlank()) {
            selection = null
            invalidate()
            listener?.onSelectionChanged(null, true)
            reportAnchor()
            return
        }
        if (selMarks) {
            selection = null
            invalidate()
            listener?.onTextMarked(s)
            listener?.onSelectionChanged(null, true)
        } else {
            listener?.onSelectionChanged(s, true)
        }
        reportAnchor()
    }

    /** 1 = start handle, 2 = end handle, 0 = none. */
    private fun handleAt(x: Float, y: Float): Int {
        val s = selection ?: return 0
        val (sx, sy, ex, ey) = handlePoints(s) ?: return 0
        val ds = hypot(x - sx, y - (sy + handleDrawRadius))
        val de = hypot(x - ex, y - (ey + handleDrawRadius))
        return when {
            ds <= handleTouchRadius && ds <= de -> 1
            de <= handleTouchRadius -> 2
            else -> 0
        }
    }

    /** Screen positions of the selection's start (bottom-left) and end (bottom-right) corners. */
    private fun handlePoints(s: TextSelection): FloatArray? {
        if (s.page !in pageRects.indices || s.quads.isEmpty()) return null
        val f = s.quads.first(); val l = s.quads.last()
        val pts = floatArrayOf(f[4], f[5], l[6], l[7])
        pageMatrix(s.page, tmpMatrix).mapPoints(pts)
        return pts
    }

    private fun drawHandles(canvas: Canvas, s: TextSelection) {
        val p = handlePoints(s) ?: return
        val r = handleDrawRadius
        canvas.drawRect(p[0] - 1.5f * density, p[1] - 2 * r, p[0] + 0.5f * density, p[1], handlePaint)
        canvas.drawCircle(p[0], p[1] + r, r, handlePaint)
        canvas.drawRect(p[2] - 0.5f * density, p[3] - 2 * r, p[2] + 1.5f * density, p[3], handlePaint)
        canvas.drawCircle(p[2], p[3] + r, r, handlePaint)
    }

    private fun drawTextHighlights(canvas: Canvas, page: Int) {
        val list = textHighlights[page] ?: return
        if (list.isEmpty()) return
        val unit = 1f / (scales[page] * zoom)  // one screen pixel in page units
        textHlPaint.blendMode = if (darkPages) BlendMode.SCREEN else BlendMode.MULTIPLY
        for (h in list) {
            textHlPaint.color = displayColor(h.color)
            textHlPaint.alpha = if (darkPages) 100 else 140
            for (q in h.quads) canvas.drawPath(quadPath(q), textHlPaint)
            if (h.hasNote) {
                val q = h.quads.lastOrNull() ?: continue
                val r = 4.5f * density * unit
                canvas.drawCircle(q[2] + r * 0.6f, q[3], r, noteBadgePaint)
            }
            if (h.id == activeHighlightId) {
                activeOutlinePaint.strokeWidth = 1.5f * density * unit
                activeOutlinePaint.color = if (darkPages) 0xFFA9C7EE.toInt() else 0xFF1F3A5F.toInt()
                for (q in h.quads) canvas.drawPath(quadPath(q), activeOutlinePaint)
            }
        }
    }

    /** Keeps the selection toolbar / highlight popup glued to its text while the page moves. */
    private fun reportAnchor() {
        val l = listener ?: return
        val quadsAndPage: Pair<Int, List<FloatArray>>? = when {
            selection != null -> selection?.let { Pair(it.page, it.quads) }
            activeHighlightId != null -> textHighlights.values.asSequence().flatten()
                .firstOrNull { it.id == activeHighlightId }?.let { Pair(it.page, it.quads) }
            else -> null
        }
        val rect = quadsAndPage?.takeIf { it.first in pageRects.indices && it.second.isNotEmpty() }?.let { (page, quads) ->
            val m = pageMatrix(page, Matrix())
            val r = RectF(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
            val pts = FloatArray(8)
            for (q in quads) {
                System.arraycopy(q, 0, pts, 0, 8)
                m.mapPoints(pts)
                for (k in 0 until 4) {
                    r.left = min(r.left, pts[k * 2]); r.right = max(r.right, pts[k * 2])
                    r.top = min(r.top, pts[k * 2 + 1]); r.bottom = max(r.bottom, pts[k * 2 + 1])
                }
            }
            r.takeIf { it.bottom > 0 && it.top < height && it.right > 0 && it.left < width }
        }
        if (rect == null && !anchorWasShown) return
        anchorWasShown = rect != null
        l.onOverlayAnchor(rect)
    }

    companion object {
        private const val HOLD_MS = 550L
        private const val LONG_PRESS_MS = 420L
    }
}

/** A stroke being drawn. Supports straight-line mode with 90° snapping. */
class LiveStroke(
    val page: Int,
    val kind: ToolKind,
    val color: Int,
    val width: Float,
    straight: Boolean,
) {
    var straight = straight
        private set
    private var pts = FloatArray(96)
    private var n = 0           // floats used
    private var sx = 0f; private var sy = 0f; private var sp = 0.5f
    private var ex = 0f; private var ey = 0f; private var ep = 0.5f
    private var maxP = 0f

    fun add(x: Float, y: Float, p: Float, minStep: Float = 0f) {
        maxP = max(maxP, p)
        if (n == 0) { sx = x; sy = y; sp = p; ex = x; ey = y; ep = p; push(x, y, p); return }
        if (straight) { setEnd(x, y, p); return }
        val lx = pts[n - 3]; val ly = pts[n - 2]
        if (minStep > 0f && hypot(x - lx, y - ly) < minStep) return
        push(x, y, p)
        ex = x; ey = y; ep = p
    }

    private fun push(x: Float, y: Float, p: Float) {
        if (n + 3 > pts.size) pts = pts.copyOf(pts.size * 2)
        pts[n] = x; pts[n + 1] = y; pts[n + 2] = p
        n += 3
    }

    private fun setEnd(x: Float, y: Float, p: Float) {
        var tx = x; var ty = y
        val dx = x - sx; val dy = y - sy
        if (kind == ToolKind.HIGHLIGHTER) {
            // Straight highlights always run horizontally along the text line.
            ty = sy
        } else {
            // Gentle magnet to the axes even when free-angle lines are allowed.
            val deg = Math.toDegrees(atan2(abs(dy), abs(dx)).toDouble())
            if (deg < 4) ty = sy else if (deg > 86) tx = sx
        }
        ex = tx; ey = ty; ep = p
    }

    fun makeStraight() {
        if (straight) return
        straight = true
        setEnd(ex, ey, ep)
    }

    fun chordLength() = hypot(ex - sx, ey - sy)

    fun toStroke(): Stroke {
        val arr = if (straight) {
            val p = if (kind == ToolKind.PEN) max(maxP, 0.5f) else 0.5f
            floatArrayOf(sx, sy, p, ex, ey, p)
        } else pts.copyOf(n)
        return Stroke(kind, color, width, arr)
    }
}

/** Builds render paths in page space. */
object InkGeometry {
    fun highlighterPath(s: Stroke): Path {
        val p = Path()
        val pts = s.points
        val n = s.pointCount
        if (n == 0) return p
        p.moveTo(pts[0], pts[1])
        if (n == 1) { p.lineTo(pts[0] + 0.01f, pts[1]); return p }
        if (n == 2) { p.lineTo(pts[3], pts[4]); return p }
        for (i in 1 until n - 1) {
            val x = pts[i * 3]; val y = pts[i * 3 + 1]
            val nx = pts[i * 3 + 3]; val ny = pts[i * 3 + 4]
            p.quadTo(x, y, (x + nx) / 2f, (y + ny) / 2f)
        }
        p.lineTo(pts[(n - 1) * 3], pts[(n - 1) * 3 + 1])
        return p
    }

    /**
     * Pressure-sensitive pen as two filled paths: segment quads (all wound the same way, so they
     * union cleanly) and round joints. Drawn opaque, so the overlap between them is invisible.
     */
    fun penPaths(s: Stroke): Pair<Path, Path> {
        val body = Path().apply { fillType = Path.FillType.WINDING }
        val joints = Path().apply { fillType = Path.FillType.WINDING }
        val pts = s.points
        val n = s.pointCount
        if (n == 0) return body to joints
        val base = s.width / 2f
        fun r(i: Int) = base * Stroke.pressureFactor(pts[i * 3 + 2])
        joints.addCircle(pts[0], pts[1], r(0), Path.Direction.CW)
        for (i in 0 until n - 1) {
            val ax = pts[i * 3]; val ay = pts[i * 3 + 1]
            val bx = pts[i * 3 + 3]; val by = pts[i * 3 + 4]
            val dx = bx - ax; val dy = by - ay
            val len = hypot(dx, dy)
            if (len < 1e-4f) continue
            val nx = -dy / len; val ny = dx / len
            val ra = r(i); val rb = r(i + 1)
            body.moveTo(ax + nx * ra, ay + ny * ra)
            body.lineTo(bx + nx * rb, by + ny * rb)
            body.lineTo(bx - nx * rb, by - ny * rb)
            body.lineTo(ax - nx * ra, ay - ny * ra)
            body.close()
            joints.addCircle(bx, by, rb, Path.Direction.CW)
        }
        return body to joints
    }
}
