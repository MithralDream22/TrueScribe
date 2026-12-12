package app.margin.reader.data

import android.graphics.Path
import android.graphics.RectF
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class ToolKind(val code: Int) {
    /** Freehand ink tools. */
    PEN(0), HIGHLIGHTER(1), ERASER(2),
    /** Text tools: mark real document text (needs a text layer) or just select it. */
    TEXT_MARKER(3), SELECT(4);

    val isInk: Boolean get() = this == PEN || this == HIGHLIGHTER

    companion object {
        fun of(code: Int) = entries.firstOrNull { it.code == code } ?: PEN
    }
}

/**
 * One ink stroke in page space (points). [points] holds x, y, pressure triples.
 * [width] is in points too, so strokes look the same at any zoom level.
 */
class Stroke(
    val kind: ToolKind,
    val color: Int,
    val width: Float,
    val points: FloatArray,
) {
    val pointCount: Int get() = points.size / 3

    /** Cached render path in page space; built lazily by the renderer. */
    @Transient var path: Path? = null
    /** Second render path (round joints of the pressure pen). */
    @Transient var path2: Path? = null

    val bounds: RectF by lazy {
        var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE
        var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
        var i = 0
        while (i < points.size) {
            x0 = min(x0, points[i]); x1 = max(x1, points[i])
            y0 = min(y0, points[i + 1]); y1 = max(y1, points[i + 1])
            i += 3
        }
        val pad = width
        RectF(x0 - pad, y0 - pad, x1 + pad, y1 + pad)
    }

    fun averagePressureFactor(): Float {
        if (pointCount == 0) return 1f
        var s = 0f
        var i = 2
        while (i < points.size) { s += pressureFactor(points[i]); i += 3 }
        return s / pointCount
    }

    /** Distance test used by the stroke eraser. */
    fun hits(x: Float, y: Float, radius: Float): Boolean {
        val r = radius + width / 2f
        if (x < bounds.left - r || x > bounds.right + r || y < bounds.top - r || y > bounds.bottom + r) return false
        val n = pointCount
        if (n == 1) return hypot(points[0] - x, points[1] - y) <= r
        for (k in 0 until n - 1) {
            val ax = points[k * 3]; val ay = points[k * 3 + 1]
            val bx = points[k * 3 + 3]; val by = points[k * 3 + 4]
            if (segmentDistance(x, y, ax, ay, bx, by) <= r) return true
        }
        return false
    }

    companion object {
        fun pressureFactor(p: Float): Float = 0.35f + 0.65f * p.coerceIn(0f, 1f)

        fun segmentDistance(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
            val dx = bx - ax; val dy = by - ay
            val len2 = dx * dx + dy * dy
            if (len2 <= 1e-6f) return hypot(px - ax, py - ay)
            val t = (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0f, 1f)
            return hypot(px - (ax + t * dx), py - (ay + t * dy))
        }
    }
}

/**
 * All ink for one document (and, for EPUBs, one layout). Kept in the app's own compact binary
 * format (".mink") so opening a book never has to parse or rewrite the PDF.
 *
 * Format (big endian):
 *   int magic 'MINK', int version, int pageCount,
 *   per page: int pageIndex, int strokeCount,
 *     per stroke: byte kind, int argb, float width, int pointCount, pointCount * (float x, float y, float pressure)
 */
class InkStore(private val file: File) {
    private val pages = HashMap<Int, MutableList<Stroke>>()
    private val undoStack = ArrayDeque<Action>()
    private val redoStack = ArrayDeque<Action>()

    @Volatile var dirty = false
        private set

    /** Bumped on every change; lets observers cheaply detect updates. */
    var revision = 0
        private set

    private sealed class Action {
        class Add(val page: Int, val stroke: Stroke) : Action()
        class Remove(val page: Int, val strokes: List<Stroke>) : Action()
        class Group(val actions: List<Action>) : Action()
    }

    private var group: MutableList<Action>? = null

    /** Everything between begin/end becomes one undo step (used by the eraser). */
    fun beginGroup() { group = ArrayList() }

    fun endGroup() {
        val g = group ?: return
        group = null
        if (g.isNotEmpty()) {
            undoStack.addLast(if (g.size == 1) g[0] else Action.Group(g))
            if (undoStack.size > 200) undoStack.removeFirst()
            redoStack.clear()
        }
    }

    fun strokes(page: Int): List<Stroke> = pages[page] ?: emptyList()

    fun annotatedPages(): Set<Int> = pages.filterValues { it.isNotEmpty() }.keys

    fun totalStrokes(): Int = pages.values.sumOf { it.size }

    fun snapshot(): Map<Int, List<Stroke>> = pages.mapValues { it.value.toList() }

    val canUndo get() = undoStack.isNotEmpty()
    val canRedo get() = redoStack.isNotEmpty()

    fun add(page: Int, stroke: Stroke) {
        pages.getOrPut(page) { ArrayList() }.add(stroke)
        push(Action.Add(page, stroke))
    }

    fun remove(page: Int, strokes: List<Stroke>) {
        if (strokes.isEmpty()) return
        val list = pages[page] ?: return
        list.removeAll(strokes.toSet())
        push(Action.Remove(page, strokes))
    }

    /** Returns the page that changed, or null. */
    fun undo(): Int? {
        val a = undoStack.removeLastOrNull() ?: return null
        val page = revert(a)
        redoStack.addLast(a)
        changed()
        return page
    }

    fun redo(): Int? {
        val a = redoStack.removeLastOrNull() ?: return null
        val page = apply(a)
        undoStack.addLast(a)
        changed()
        return page
    }

    private fun push(a: Action) {
        group?.let { it.add(a); changed(); return }
        undoStack.addLast(a)
        if (undoStack.size > 200) undoStack.removeFirst()
        redoStack.clear()
        changed()
    }

    private fun changed() { dirty = true; revision++ }

    private fun apply(a: Action): Int = when (a) {
        is Action.Add -> { pages.getOrPut(a.page) { ArrayList() }.add(a.stroke); a.page }
        is Action.Remove -> { pages[a.page]?.removeAll(a.strokes.toSet()); a.page }
        is Action.Group -> { var p = -1; a.actions.forEach { p = apply(it) }; p }
    }

    private fun revert(a: Action): Int = when (a) {
        is Action.Add -> { pages[a.page]?.remove(a.stroke); a.page }
        is Action.Remove -> { pages.getOrPut(a.page) { ArrayList() }.addAll(a.strokes); a.page }
        is Action.Group -> { var p = -1; a.actions.asReversed().forEach { p = revert(it) }; p }
    }

    fun load() {
        pages.clear()
        if (!file.exists()) return
        try {
            DataInputStream(BufferedInputStream(FileInputStream(file), 1 shl 16)).use { inp ->
                if (inp.readInt() != MAGIC) return
                val version = inp.readInt()
                if (version > VERSION) return
                val pageCount = inp.readInt()
                repeat(pageCount) {
                    val pageIndex = inp.readInt()
                    val count = inp.readInt()
                    val list = ArrayList<Stroke>(count)
                    repeat(count) {
                        val kind = ToolKind.of(inp.readByte().toInt())
                        val color = inp.readInt()
                        val width = inp.readFloat()
                        val n = inp.readInt()
                        val pts = FloatArray(n * 3)
                        for (i in pts.indices) pts[i] = inp.readFloat()
                        list += Stroke(kind, color, width, pts)
                    }
                    if (list.isNotEmpty()) pages[pageIndex] = list
                }
            }
        } catch (e: Exception) {
            // A damaged file should never block reading; keep whatever loaded.
        }
    }

    /** Writes atomically (temp file + rename). Safe to call from a background thread with a snapshot. */
    fun save(snapshot: Map<Int, List<Stroke>> = snapshot()) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        file.parentFile?.mkdirs()
        DataOutputStream(BufferedOutputStream(FileOutputStream(tmp), 1 shl 16)).use { out ->
            out.writeInt(MAGIC)
            out.writeInt(VERSION)
            val nonEmpty = snapshot.filterValues { it.isNotEmpty() }
            out.writeInt(nonEmpty.size)
            for ((page, list) in nonEmpty) {
                out.writeInt(page)
                out.writeInt(list.size)
                for (s in list) {
                    out.writeByte(s.kind.code)
                    out.writeInt(s.color)
                    out.writeFloat(s.width)
                    out.writeInt(s.pointCount)
                    for (f in s.points) out.writeFloat(f)
                }
            }
        }
        if (!tmp.renameTo(file)) {
            file.delete(); tmp.renameTo(file)
        }
        dirty = false
    }

    companion object {
        private const val MAGIC = 0x4D494E4B // "MINK"
        private const val VERSION = 1
    }
}
