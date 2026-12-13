package app.margin.reader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.margin.reader.reader.ReaderController
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class CropSrc { OWN, COPIED }

/** A page's pending crop as margins (fractions of the page) plus where it came from. */
private data class CropDraft(val l: Float, val t: Float, val r: Float, val b: Float, val src: CropSrc) {
    val isZero: Boolean get() = l + t + r + b < 0.0005f
    fun clamped(): CropDraft {
        var nl = l.coerceIn(0f, MAX); var nr = r.coerceIn(0f, MAX)
        var nt = t.coerceIn(0f, MAX); var nb = b.coerceIn(0f, MAX)
        if (nl + nr > 0.9f) { val k = 0.9f / (nl + nr); nl *= k; nr *= k }
        if (nt + nb > 0.9f) { val k = 0.9f / (nt + nb); nt *= k; nb *= k }
        return copy(l = nl, t = nt, r = nr, b = nb)
    }
    companion object { const val MAX = 0.45f }
}

private val NoCrop = CropDraft(0f, 0f, 0f, 0f, CropSrc.OWN)

/**
 * Crop pages like a scanner app: set a crop on one page, copy it to all, odd or even pages, fine-tune
 * any page on its own, then apply everything at once. Crops live in TrueScribe's own data; the PDF
 * itself is only changed in exported copies.
 *
 * [onClose] gets the previous crops (for Undo) and the number of cropped pages when applied, or null when cancelled.
 */
@Composable
fun CropEditor(ctrl: ReaderController, onClose: (previous: Map<Int, FloatArray>?, cropped: Int) -> Unit) {
    val theme = LocalAppTheme.current
    val scope = rememberCoroutineScope()
    val count = ctrl.pageCount
    val drafts = remember {
        mutableStateMapOf<Int, CropDraft>().apply {
            ctrl.meta.crops.forEach { (p, m) -> put(p, CropDraft(m[0], m[1], m[2], m[3], CropSrc.OWN)) }
        }
    }
    var sel by remember { mutableIntStateOf(ctrl.page.coerceIn(0, max(0, count - 1))) }
    var message by remember { mutableStateOf("") }
    val cur = drafts[sel] ?: NoCrop
    val croppedCount = drafts.values.count { !it.isZero }

    fun set(p: Int, d: CropDraft?) {
        if (d == null || d.isZero) drafts.remove(p) else drafts[p] = d.clamped()
    }

    fun copyTo(filter: (Int) -> Boolean, label: String) {
        val src = drafts[sel]
        var n = 0
        for (p in 0 until count) {
            if (p == sel || !filter(p + 1)) continue
            set(p, src?.copy(src = CropSrc.COPIED))
            n++
        }
        message = "Copied to $n $label"
    }

    Box(Modifier.fillMaxSize()) {
        ThemedBackground(theme)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // ---------------- header
            Row(
                Modifier.fillMaxWidth().background(theme.bar).padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { onClose(null, 0) }) { Text("Cancel", color = theme.muted) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Crop pages", style = MaterialTheme.typography.titleMedium, color = theme.text)
                    Text("${ctrl.entry.title} · $count pages", style = MaterialTheme.typography.bodySmall, color = theme.muted, maxLines = 1)
                }
                TextButton(onClick = { drafts.clear(); message = "" }) { Text("Reset all", color = theme.muted) }
                Button(
                    onClick = {
                        val result = drafts.filterValues { !it.isZero }.mapValues { (_, d) -> floatArrayOf(d.l, d.t, d.r, d.b) }
                        val previous = ctrl.applyCrops(result)
                        onClose(previous, result.size)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent, contentColor = theme.onAccent),
                ) { Text(if (croppedCount == 0) "Apply" else "Apply to $croppedCount") }
            }

            // ---------------- page being edited
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text("Page ${sel + 1}", style = MaterialTheme.typography.titleSmall, color = theme.text)
                Spacer(Modifier.width(10.dp))
                Text(
                    "${if ((sel + 1) % 2 == 1) "Odd" else "Even"} page · " + when {
                        drafts[sel] == null -> "not cropped"
                        drafts[sel]?.src == CropSrc.COPIED -> "copied crop"
                        else -> "own crop"
                    },
                    style = MaterialTheme.typography.labelMedium, color = theme.muted,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(theme.field).padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
            CropCanvas(ctrl, sel, cur, Modifier.weight(1f).fillMaxWidth().padding(16.dp)) { set(sel, it.copy(src = CropSrc.OWN)) }

            // ---------------- fine adjustment
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                val wide = maxWidth >= 560.dp
                val items = listOf("Top" to 1, "Bottom" to 3, "Left" to 0, "Right" to 2)
                val stepper: @Composable (Pair<String, Int>, Modifier) -> Unit = { (name, idx), mod ->
                    val v = floatArrayOf(cur.l, cur.t, cur.r, cur.b)[idx]
                    fun change(d: Float) {
                        val a = floatArrayOf(cur.l, cur.t, cur.r, cur.b)
                        a[idx] = (a[idx] + d).coerceIn(0f, CropDraft.MAX)
                        set(sel, CropDraft(a[0], a[1], a[2], a[3], CropSrc.OWN))
                    }
                    Row(mod.clip(RoundedCornerShape(22.dp)).background(theme.bar).padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, style = MaterialTheme.typography.labelLarge, color = theme.text)
                        Text(" ${(v * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = theme.muted, modifier = Modifier.weight(1f))
                        SmallRound("−", "Crop less from the ${name.lowercase()}") { change(-0.01f) }
                        Spacer(Modifier.width(2.dp))
                        SmallRound("+", "Crop more from the ${name.lowercase()}") { change(0.01f) }
                    }
                }
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items.forEach { stepper(it, Modifier.weight(1f)) } }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items.take(2).forEach { stepper(it, Modifier.weight(1f)) } }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items.drop(2).forEach { stepper(it, Modifier.weight(1f)) } }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val p = sel
                    scope.launch { ctrl.contentMargins(p)?.let { m -> set(p, CropDraft(m[0], m[1], m[2], m[3], CropSrc.OWN)) } }
                }) { Text("Fit to content", color = theme.text) }
                OutlinedButton(onClick = { set(sel, null) }) { Text("No crop on this page", color = theme.text) }
            }

            // ---------------- copy to other pages
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(20.dp)).background(theme.sheet).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Copy this page's crop to…", style = MaterialTheme.typography.titleSmall, color = theme.text, modifier = Modifier.weight(1f))
                    Text(message, style = MaterialTheme.typography.labelMedium, color = theme.muted)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CopyButton("All pages", Modifier.weight(1f)) { copyTo({ true }, "pages") }
                    CopyButton("Odd pages", Modifier.weight(1f)) { copyTo({ it % 2 == 1 }, "odd pages") }
                    CopyButton("Even pages", Modifier.weight(1f)) { copyTo({ it % 2 == 0 }, "even pages") }
                }
                Text(
                    "Copying overwrites those pages' crops. Pages you fine-tune afterwards keep their own crop until you copy again.",
                    style = MaterialTheme.typography.bodySmall, color = theme.muted,
                )
            }

            // ---------------- filmstrip
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Tap a page to fine-tune it", style = MaterialTheme.typography.labelLarge, color = theme.text, modifier = Modifier.weight(1f))
                Legend(Color(0xFFE07A1F), "Own crop")
                Spacer(Modifier.width(12.dp))
                Legend(Color(0xFF4B6FD8), "Copied")
            }
            val listState = rememberLazyListState()
            LaunchedEffect(Unit) { if (sel > 2) listState.scrollToItem(sel - 2) }
            LazyRow(state = listState, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(count) { p ->
                    CropThumb(ctrl, p, drafts[p], p == sel) { sel = p }
                }
            }
            Text(
                "Nothing changes until you tap Apply. Crops can be undone any time; the original PDF stays untouched, and exporting writes the crop into the copy.",
                style = MaterialTheme.typography.bodySmall, color = theme.muted, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 10.dp),
            )
        }
    }
}

/** The page with a draggable crop frame: drag a handle to resize, drag inside to move. */
@Composable
private fun CropCanvas(ctrl: ReaderController, page: Int, crop: CropDraft, modifier: Modifier, onChange: (CropDraft) -> Unit) {
    val theme = LocalAppTheme.current
    val image by produceState<ImageBitmap?>(null, page) { value = ctrl.renderPage(page, 1100) }
    val aspect = ctrl.pageAspect(page).coerceIn(0.3f, 3f)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val w = min(maxWidth.value, maxHeight.value * aspect)
        val h = w / aspect
        Box(Modifier.size(w.dp, h.dp).background(Color.White)) {
            image?.let { Image(it, "Page ${page + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
            // Latest crop for the gesture callbacks (not state: only read while dragging).
            val latest = remember { arrayOf(crop) }
            latest[0] = crop
            Canvas(
                Modifier.fillMaxSize().pointerInput(page) {
                    var handle = -1
                    detectDragGestures(
                        onDragStart = { pos ->
                            val c = latest[0]
                            val x0 = c.l * size.width; val x1 = size.width - c.r * size.width
                            val y0 = c.t * size.height; val y1 = size.height - c.b * size.height
                            val mx = (x0 + x1) / 2f; val my = (y0 + y1) / 2f
                            val pts = listOf(Offset(x0, y0), Offset(mx, y0), Offset(x1, y0), Offset(x0, my), Offset(x1, my), Offset(x0, y1), Offset(mx, y1), Offset(x1, y1))
                            val near = pts.withIndex().minByOrNull { (_, p) -> hypot(p.x - pos.x, p.y - pos.y) }
                            handle = if (near != null && hypot(near.value.x - pos.x, near.value.y - pos.y) < 36.dp.toPx()) near.index
                            else if (pos.x in x0..x1 && pos.y in y0..y1) 8 else -1
                        },
                        onDrag = { change, drag ->
                            if (handle < 0) return@detectDragGestures
                            change.consume()
                            val c = latest[0]
                            val fx = drag.x / size.width; val fy = drag.y / size.height
                            val n = when (handle) {
                                0 -> c.copy(l = c.l + fx, t = c.t + fy)
                                1 -> c.copy(t = c.t + fy)
                                2 -> c.copy(r = c.r - fx, t = c.t + fy)
                                3 -> c.copy(l = c.l + fx)
                                4 -> c.copy(r = c.r - fx)
                                5 -> c.copy(l = c.l + fx, b = c.b - fy)
                                6 -> c.copy(b = c.b - fy)
                                7 -> c.copy(r = c.r - fx, b = c.b - fy)
                                else -> {
                                    val dx = fx.coerceIn(-c.l, c.r); val dy = fy.coerceIn(-c.t, c.b)
                                    c.copy(l = c.l + dx, r = c.r - dx, t = c.t + dy, b = c.b - dy)
                                }
                            }
                            latest[0] = n.clamped()
                            onChange(n)
                        },
                    )
                },
            ) {
                val x0 = crop.l * size.width; val x1 = size.width - crop.r * size.width
                val y0 = crop.t * size.height; val y1 = size.height - crop.b * size.height
                val dim = Color(0x732B2230)
                drawRect(dim, Offset(0f, 0f), Size(size.width, y0))
                drawRect(dim, Offset(0f, y1), Size(size.width, size.height - y1))
                drawRect(dim, Offset(0f, y0), Size(x0, y1 - y0))
                drawRect(dim, Offset(x1, y0), Size(size.width - x1, y1 - y0))
                drawRect(theme.accent, Offset(x0, y0), Size(x1 - x0, y1 - y0), style = Stroke(2.dp.toPx()))
                val mx = (x0 + x1) / 2f; val my = (y0 + y1) / 2f
                val r = 9.dp.toPx()
                for (p in listOf(Offset(x0, y0), Offset(mx, y0), Offset(x1, y0), Offset(x0, my), Offset(x1, my), Offset(x0, y1), Offset(mx, y1), Offset(x1, y1))) {
                    drawCircle(Color.White, r, p)
                    drawCircle(theme.accent, r, p, style = Stroke(3.dp.toPx()))
                }
            }
        }
    }
}

@Composable
private fun CropThumb(ctrl: ReaderController, page: Int, crop: CropDraft?, selected: Boolean, onClick: () -> Unit) {
    val theme = LocalAppTheme.current
    val img by produceState(ctrl.cachedThumb(page), page) { if (value == null) value = ctrl.thumb(page) }
    val aspect = ctrl.pageAspect(page).coerceIn(0.3f, 3f)
    Column(
        Modifier.width(58.dp)
            .semantics(mergeDescendants = true) { contentDescription = "Page ${page + 1}"; this.selected = selected }
            .clickable(role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(aspect)) {
            Box(
                Modifier.fillMaxSize().background(Color.White)
                    .border(if (selected) 3.dp else 0.dp, if (selected) theme.accent else Color.Transparent, RoundedCornerShape(2.dp)),
            ) {
                img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                if (crop != null && !crop.isZero) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(
                            theme.accent,
                            Offset(crop.l * size.width, crop.t * size.height),
                            Size(size.width * (1f - crop.l - crop.r), size.height * (1f - crop.t - crop.b)),
                            style = Stroke(1.5.dp.toPx()),
                        )
                    }
                }
            }
            if (crop != null && !crop.isZero) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(1.dp).size(10.dp)
                        .background(if (crop.src == CropSrc.COPIED) Color(0xFF4B6FD8) else Color(0xFFE07A1F), CircleShape)
                        .border(2.dp, Color.White, CircleShape),
                )
            }
        }
        Text("${page + 1}", style = MaterialTheme.typography.labelMedium, color = theme.text,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun SmallRound(text: String, label: String, onClick: () -> Unit) {
    val theme = LocalAppTheme.current
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(theme.soft)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.titleMedium, color = theme.onSoft) }
}

@Composable
private fun CopyButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    val theme = LocalAppTheme.current
    Box(
        modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(theme.soft).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = theme.onSoft) }
}

@Composable
private fun Legend(color: Color, label: String) {
    val theme = LocalAppTheme.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).background(color, CircleShape))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = theme.muted)
    }
}
