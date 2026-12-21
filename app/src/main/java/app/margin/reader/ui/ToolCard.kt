package app.margin.reader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.margin.reader.data.Categories
import app.margin.reader.data.Category
import app.margin.reader.data.Palette
import app.margin.reader.data.ToolKind
import app.margin.reader.reader.Preset
import app.margin.reader.reader.ReaderController
import kotlin.math.roundToInt

private fun withAlpha(c: Int, alpha: Int) = (c and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)
private fun rgbOf(c: Int) = c and 0x00FFFFFF

/**
 * Tool settings as one card: the preset slots, the instruments, thickness and opacity sliders
 * with − / +, the line switch, and strong colours on two pages plus a custom colour.
 */
@Composable
fun ToolSettingsContent(ctrl: ReaderController, panel: ToolPanel, twoColumns: Boolean, onDone: () -> Unit) {
    val theme = LocalAppTheme.current
    val t = ctrl.tools
    val k = panel.kind
    val presets = t.presets(k)
    Column(Modifier.widthIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // ---------------- preset slots + close
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (presets != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    presets.forEachIndexed { i, p ->
                        val on = i == t.presetIndex(k)
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(theme.field)
                                .border(if (on) 2.5.dp else 1.dp, if (on) theme.accent else theme.line, CircleShape)
                                .semantics {
                                    contentDescription = "Preset ${i + 1}" + Categories.nameFor(p.color).let { if (k == ToolKind.TEXT_MARKER && it.isNotBlank()) ", $it" else "" }
                                    selected = on
                                }
                                .clickable(role = Role.Tab) { ctrl.updateTools(t.selectPreset(k, i)) },
                            contentAlignment = Alignment.Center,
                        ) {
                            val d = when (k) { ToolKind.PEN -> (6f + p.width * 3f).coerceIn(6f, 22f); else -> 20f }
                            Box(Modifier.size(d.dp).background(Color(p.color).copy(alpha = if (k == ToolKind.PEN) Color(p.color).alpha else 0.85f), CircleShape))
                        }
                    }
                }
            } else {
                Text(nameOf(k), style = MaterialTheme.typography.titleMedium, color = theme.text)
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(theme.field)
                    .semantics { contentDescription = "Close" }.clickable(role = Role.Button, onClick = onDone),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Close, null, tint = theme.text, modifier = Modifier.size(20.dp)) }
        }

        when (k) {
            ToolKind.PEN, ToolKind.HIGHLIGHTER, ToolKind.TEXT_MARKER -> {
                val i = t.presetIndex(k).coerceIn(0, presets!!.lastIndex)
                InstrumentCard(ctrl, k, presets[i], i)
            }
            ToolKind.ERASER -> {
                Text(
                    "Removes whole pen and highlighter strokes. Text marks are removed from their own menu. You can also erase without switching tools with the eraser end of the stylus.",
                    style = MaterialTheme.typography.bodyMedium, color = theme.muted,
                )
                TextButton(onClick = { ctrl.clearPage(); onDone() }, enabled = ctrl.hasInkOnPage()) { Text("Clear this page") }
            }
            ToolKind.SELECT -> Text(
                "Drag the pen across text to select it. The bar above the selection marks it with one of your note categories, adds a note, or copies, searches and links it. With your finger, long-press a word and drag. Pull the blue handles to adjust.",
                style = MaterialTheme.typography.bodyMedium, color = theme.muted,
            )
        }
    }
}

@Composable
private fun InstrumentCard(ctrl: ReaderController, k: ToolKind, preset: Preset, index: Int) {
    val theme = LocalAppTheme.current
    val context = LocalContext.current
    val t = ctrl.tools
    fun edit(p: Preset) = ctrl.updateTools(ctrl.tools.editPreset(k, index, p))
    var categoriesOpen by remember { mutableStateOf(false) }

    // ---------------- the instruments: tap one to switch between pen and highlighter
    Box(Modifier.fillMaxWidth().height(104.dp).clip(RoundedCornerShape(16.dp))) {
        Row(Modifier.fillMaxWidth().height(104.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
            listOf(ToolKind.PEN, ToolKind.HIGHLIGHTER).forEach { kind ->
                val on = kind == k
                val ps = t.presets(kind)!!
                val c = Color(ps[t.presetIndex(kind).coerceIn(0, ps.lastIndex)].color)
                Instrument(
                    kind, c, on,
                    Modifier.width(56.dp).height(104.dp)
                        .semantics { contentDescription = nameOf(kind); selected = on }
                        .clickable(role = Role.Tab) { ctrl.updateTools(t.copy(tool = kind)) },
                )
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(1.dp).background(theme.line))
    }

    when (k) {
        ToolKind.PEN, ToolKind.HIGHLIGHTER -> {
            val pen = k == ToolKind.PEN
            val min = if (pen) 0.5f else 4f; val max = if (pen) 6f else 24f; val step = if (pen) 0.5f else 1f
            StepSlider(
                value = preset.width, min = min, max = max, step = step,
                label = if (pen) "Thickness" else "Height",
                display = { if (pen) "%.1f".format(it) else it.roundToInt().toString() },
                thumb = theme.field, thumbText = theme.text,
                track = { s -> dottedTrack(s, ((max - min) / step).roundToInt() + 1, theme.field, theme.muted) },
            ) { edit(preset.copy(width = it)) }
            val pct = (Color(preset.color).alpha * 100f / 5f).roundToInt() * 5f
            val col = Color(preset.color)
            StepSlider(
                value = pct.coerceIn(10f, 100f), min = 10f, max = 100f, step = 5f,
                label = "Opacity",
                display = { it.roundToInt().toString() },
                thumb = col.copy(alpha = 1f), thumbText = if (col.luminance() > 0.55f) Color(0xFF1B1B1F) else Color.White,
                track = { s -> opacityTrack(s, col.copy(alpha = 1f)) },
            ) { edit(preset.copy(color = withAlpha(preset.color, (it * 2.55f).roundToInt()))) }
            SwitchRow(if (pen) "Straighten lines" else "Straight lines across", if (pen) t.penStraight else t.hlStraight) {
                ctrl.updateTools(if (pen) t.copy(penStraight = it) else t.copy(hlStraight = it))
            }
            ColourPages(preset.color) { edit(preset.copy(color = withAlpha(it, Color(preset.color).alpha.times(255).roundToInt()))) }
        }
        else -> {
            // Text marker: a colour, and the category that colour stands for in your notes.
            ColourPages(preset.color, categories = true) { edit(preset.copy(color = withAlpha(it, 255))) }
            val existing = Categories.forColour(preset.color)
            var name by remember(rgbOf(preset.color)) { mutableStateOf(existing?.name ?: "") }
            Text("Category for this colour", style = MaterialTheme.typography.titleSmall, color = theme.text)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { v ->
                        name = v.take(28)
                        val rest = Categories.list.filterNot { Palette.sameColour(it.color, preset.color) }
                        Categories.save(context, if (name.isBlank()) rest else Categories.list.map {
                            if (Palette.sameColour(it.color, preset.color)) it.copy(name = name) else it
                        }.let { l -> if (l.any { Palette.sameColour(it.color, preset.color) }) l else l + Category(preset.color or 0xFF000000.toInt(), name) })
                    },
                    singleLine = true,
                    placeholder = { Text("e.g. Exam, Look up later, Quote") },
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { categoriesOpen = true }) { Text("All…") }
            }
            Text("Marks in this colour are tagged with this name in Notes, where you can filter and export by it.",
                style = MaterialTheme.typography.bodySmall, color = theme.muted)
        }
    }
    if (categoriesOpen) CategoryEditor { categoriesOpen = false }
}

/** A pen, highlighter or marker drawn in its current colour; the active one stands taller. */
@Composable
private fun Instrument(k: ToolKind, color: Color, on: Boolean, modifier: Modifier) {
    val theme = LocalAppTheme.current
    val body = if (theme.isDark) Color(0xFF6E6A70) else Color(0xFF8E8790)
    val bodyDark = if (theme.isDark) Color(0xFF555157) else Color(0xFF6E6770)
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val lift = if (on) 0f else 26.dp.toPx()
        translate(top = lift) {
            val bw = w * 0.56f; val x0 = (w - bw) / 2
            when (k) {
                ToolKind.PEN -> {
                    // fine tip
                    val tipTop = 8.dp.toPx(); val coneTop = 26.dp.toPx(); val bodyTop = 44.dp.toPx()
                    drawPath(Path().apply { moveTo(w / 2, tipTop); lineTo(w / 2 + 3.dp.toPx(), coneTop - 6.dp.toPx()); lineTo(w / 2 - 3.dp.toPx(), coneTop - 6.dp.toPx()); close() }, color)
                    drawPath(Path().apply { moveTo(w / 2 - 3.dp.toPx(), coneTop - 6.dp.toPx()); lineTo(w / 2 + 3.dp.toPx(), coneTop - 6.dp.toPx()); lineTo(x0 + bw, bodyTop); lineTo(x0, bodyTop); close() }, bodyDark)
                    drawRect(body, Offset(x0, bodyTop), Size(bw, h))
                    drawRect(color, Offset(x0, bodyTop + 10.dp.toPx()), Size(bw, 8.dp.toPx()))
                }
                ToolKind.HIGHLIGHTER -> {
                    // chisel tip with a colour flag, like a highlighter
                    val tipTop = 14.dp.toPx(); val neck = 36.dp.toPx(); val bodyTop = 50.dp.toPx()
                    drawRect(color, Offset(x0 + bw * 0.15f, tipTop - 6.dp.toPx()), Size(bw * 0.95f, 12.dp.toPx()))
                    drawPath(Path().apply { moveTo(x0 + bw * 0.2f, tipTop); lineTo(x0 + bw * 0.8f, tipTop + 6.dp.toPx()); lineTo(x0 + bw * 0.85f, neck); lineTo(x0 + bw * 0.15f, neck); close() }, bodyDark)
                    drawRect(bodyDark, Offset(x0 + bw * 0.08f, neck), Size(bw * 0.84f, bodyTop - neck))
                    drawRect(color, Offset(x0, bodyTop), Size(bw, h))
                    for (i in 0 until 5) drawRect(Color.White.copy(alpha = 0.6f), Offset(x0 + 4.dp.toPx(), bodyTop + 14.dp.toPx() + i * 7.dp.toPx()), Size(7.dp.toPx(), 1.5.dp.toPx()))
                }
                else -> {
                    // round marker tip
                    val tipTop = 12.dp.toPx(); val bodyTop = 46.dp.toPx()
                    drawRoundRect(color, Offset(w / 2 - 6.dp.toPx(), tipTop), Size(12.dp.toPx(), 18.dp.toPx()), CornerRadius(6.dp.toPx()))
                    drawPath(Path().apply { moveTo(w / 2 - 7.dp.toPx(), tipTop + 14.dp.toPx()); lineTo(w / 2 + 7.dp.toPx(), tipTop + 14.dp.toPx()); lineTo(x0 + bw, bodyTop); lineTo(x0, bodyTop); close() }, bodyDark)
                    drawRect(body, Offset(x0, bodyTop), Size(bw, h))
                    drawRect(color, Offset(x0, bodyTop + 12.dp.toPx()), Size(bw, 6.dp.toPx()))
                }
            }
        }
        if (!on) drawRect(theme.sheet.copy(alpha = 0.35f), size = size)
    }
}

private fun DrawScope.dottedTrack(s: Size, dots: Int, bg: Color, dot: Color) {
    drawRoundRect(bg, size = s, cornerRadius = CornerRadius(s.height / 2))
    val n = dots.coerceIn(2, 24)
    val pad = s.height / 2
    for (i in 0 until n) {
        val x = pad + (s.width - 2 * pad) * i / (n - 1)
        drawCircle(dot.copy(alpha = 0.6f), radius = 1.6.dp.toPx(), center = Offset(x, s.height / 2))
    }
}

private fun DrawScope.opacityTrack(s: Size, c: Color) {
    val r = CornerRadius(s.height / 2)
    val clip = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, s.width, s.height, r)) }
    clipPath(clip) {
        val q = s.height / 2
        var x = 0f; var col = 0
        while (x < s.width) {
            drawRect(if (col % 2 == 0) Color(0xFF3A3A3C) else Color(0xFFBDBDBD), Offset(x, 0f), Size(q, q))
            drawRect(if (col % 2 == 0) Color(0xFFBDBDBD) else Color(0xFF3A3A3C), Offset(x, q), Size(q, q))
            x += q; col++
        }
        drawRect(Brush.horizontalGradient(listOf(c.copy(alpha = 0f), c)), size = s)
    }
}

/** − [track with the value in its thumb] + , moving in fixed steps. */
@Composable
private fun StepSlider(
    value: Float, min: Float, max: Float, step: Float, label: String,
    display: (Float) -> String, thumb: Color, thumbText: Color,
    track: DrawScope.(Size) -> Unit, onChange: (Float) -> Unit,
) {
    val theme = LocalAppTheme.current
    val change by rememberUpdatedState(onChange)
    fun snap(v: Float) = (((v - min) / step).roundToInt() * step + min).coerceIn(min, max)
    val v = snap(value)
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { change(snap(v - step)) }, enabled = v > min) {
            Text("—", fontSize = 20.sp, color = if (v > min) theme.text else theme.muted, modifier = Modifier.semantics { contentDescription = "Less $label" })
        }
        BoxWithConstraints(Modifier.weight(1f).height(48.dp)) {
            val density = LocalDensity.current
            val wPx = with(density) { maxWidth.toPx() }
            val r = with(density) { 22.dp.toPx() }
            fun at(x: Float) = snap(min + ((x - r) / (wPx - 2 * r)).coerceIn(0f, 1f) * (max - min))
            val frac = (v - min) / (max - min)
            Canvas(
                Modifier.fillMaxWidth().height(48.dp)
                    .semantics { contentDescription = "$label ${display(v)}" }
                    .pointerInput(wPx) { detectTapGestures { change(at(it.x)) } }
                    .pointerInput(wPx) { detectHorizontalDragGestures { c, _ -> c.consume(); change(at(c.position.x)) } },
            ) {
                val th = 14.dp.toPx()
                translate(left = r - th / 2, top = (size.height - th) / 2) {
                    track(Size(size.width - 2 * r + th, th))
                }
            }
            Box(
                Modifier.offset { IntOffset((frac * (wPx - 2 * r)).roundToInt(), with(density) { 2.dp.roundToPx() }) }
                    .size(44.dp).shadow(4.dp, CircleShape).clip(CircleShape).background(thumb),
                contentAlignment = Alignment.Center,
            ) { Text(display(v), color = thumbText, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
        }
        IconButton(onClick = { change(snap(v + step)) }, enabled = v < max) {
            Text("+", fontSize = 24.sp, color = if (v < max) theme.text else theme.muted, modifier = Modifier.semantics { contentDescription = "More $label" })
        }
    }
}

@Composable
private fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val theme = LocalAppTheme.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Switch) { onChange(!on) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = theme.text, modifier = Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = theme.accent, checkedThumbColor = theme.onAccent))
    }
}

/** Two pages of strong colours, plus a custom colour. With [categories], named colours show their name below. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ColourPages(selected: Int, categories: Boolean = false, onPick: (Int) -> Unit) {
    val theme = LocalAppTheme.current
    val pages = listOf(Palette.page1, Palette.page2)
    val startPage = if (Palette.page2.any { rgbOf(it) == rgbOf(Palette.vivid(selected)) }) 1 else 0
    val pager = rememberPagerState(initialPage = startPage) { pages.size }
    var custom by remember { mutableStateOf(false) }
    val inPalette = Palette.all.any { rgbOf(it) == rgbOf(Palette.vivid(selected)) }
    Column {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth()) { pi ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                pages[pi].forEach { c ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Swatch(c, rgbOf(c) == rgbOf(Palette.vivid(selected))) { onPick(c) }
                        if (categories) {
                            val n = Categories.nameFor(c)
                            Text(n, style = MaterialTheme.typography.labelSmall, color = theme.muted, maxLines = 1, fontSize = 9.sp)
                        }
                    }
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().widthIn(max = 36.dp).aspectRatio(1f).clip(CircleShape)
                            .background(Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
                            .border(if (!inPalette) 3.dp else 0.dp, if (!inPalette) theme.text else Color.Transparent, CircleShape)
                            .semantics { contentDescription = "Custom colour" }
                            .clickable(role = Role.Button) { custom = true },
                        contentAlignment = Alignment.Center,
                    ) { if (!inPalette) Box(Modifier.size(16.dp).background(Color(selected).copy(alpha = 1f), CircleShape).border(2.dp, Color.White, CircleShape)) }
                }
            }
        }
        Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(pages.size) { i ->
                Box(Modifier.size(8.dp).background(if (pager.currentPage == i) theme.text else theme.line, CircleShape))
            }
        }
    }
    if (custom) CustomColourDialog(selected, onDismiss = { custom = false }) { onPick(it); custom = false }
}

@Composable
private fun Swatch(c: Int, on: Boolean, onClick: () -> Unit) {
    val col = Color(c)
    Box(
        Modifier.fillMaxWidth().widthIn(max = 36.dp).aspectRatio(1f).clip(CircleShape).background(col)
            .border(1.dp, Color(0x33000000), CircleShape)
            .semantics { contentDescription = "Colour"; selected = on }
            .clickable(role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(Icons.Filled.Check, null, tint = if (col.luminance() > 0.6f) Color(0xFF1B1B1F) else Color.White, modifier = Modifier.size(20.dp)) }
}

/** Hue bar plus a saturation / brightness square. */
@Composable
private fun CustomColourDialog(start: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start or 0xFF000000.toInt(), it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1].coerceAtLeast(0.05f)) }
    var bri by remember { mutableFloatStateOf(hsv[2].coerceAtLeast(0.05f)) }
    val colour = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, bri)))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom colour") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Canvas(
                    Modifier.fillMaxWidth().aspectRatio(1.4f).clip(RoundedCornerShape(12.dp))
                        .pointerInput(Unit) {
                            fun set(o: Offset) { sat = (o.x / size.width).coerceIn(0f, 1f); bri = 1f - (o.y / size.height).coerceIn(0f, 1f) }
                            detectTapGestures { set(it) }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { c, _ -> c.consume(); sat = (c.position.x / size.width).coerceIn(0f, 1f); bri = 1f - (c.position.y / size.height).coerceIn(0f, 1f) }
                        },
                ) {
                    val pure = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                    drawRect(Brush.horizontalGradient(listOf(Color.White, pure)))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val p = Offset(sat * size.width, (1f - bri) * size.height)
                    drawCircle(Color.White, 11.dp.toPx(), p, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                }
                Canvas(
                    Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(14.dp))
                        .pointerInput(Unit) { detectTapGestures { hue = (it.x / size.width).coerceIn(0f, 1f) * 360f } }
                        .pointerInput(Unit) { detectHorizontalDragGestures { c, _ -> c.consume(); hue = (c.position.x / size.width).coerceIn(0f, 1f) * 360f } },
                ) {
                    drawRect(Brush.horizontalGradient((0..6).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) }))
                    drawCircle(Color.White, 12.dp.toPx(), Offset(hue / 360f * size.width, size.height / 2), style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                }
                Box(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(10.dp)).background(colour))
            }
        },
        confirmButton = { TextButton(onClick = { onPick(colour.toArgb()) }) { Text("Use colour") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ====================================================================== note categories

/** Name, add, recolour and delete note categories. Each category is a highlight colour with your name for it. */
@Composable
fun CategoryEditor(onClose: () -> Unit) {
    val theme = LocalAppTheme.current
    val context = LocalContext.current
    var draft by remember { mutableStateOf(Categories.list) }
    var picking by remember { mutableStateOf<Int?>(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Note categories") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Each category is a highlight colour with a name you choose. Marks in that colour are tagged with it in Notes, and you can filter and export by it.",
                    style = MaterialTheme.typography.bodySmall, color = theme.muted)
                draft.forEachIndexed { i, c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(Color(c.color))
                                .border(if (picking == i) 3.dp else 1.dp, if (picking == i) theme.text else Color(0x33000000), CircleShape)
                                .semantics { contentDescription = "Change colour" }
                                .clickable(role = Role.Button) { picking = if (picking == i) null else i },
                        )
                        Spacer(Modifier.width(10.dp))
                        OutlinedTextField(
                            value = c.name, onValueChange = { v -> draft = draft.toMutableList().also { it[i] = c.copy(name = v.take(28)) } },
                            singleLine = true, placeholder = { Text("Name") }, modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { draft = draft.filterIndexed { j, _ -> j != i }; picking = null }) { Icon(Icons.Filled.Delete, "Delete category") }
                    }
                    if (picking == i) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Palette.all.filter { it != 0xFFFFFFFF.toInt() }.take(14).forEach { pc ->
                                val taken = draft.any { o -> o !== c && rgbOf(o.color) == rgbOf(pc) }
                                Box(
                                    Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(Color(pc).copy(alpha = if (taken) 0.25f else 1f))
                                        .clickable(enabled = !taken) { draft = draft.toMutableList().also { it[i] = c.copy(color = pc) }; picking = null },
                                )
                            }
                        }
                        Text("Marks keep their colour: after a colour change, marks in the old colour lose this tag.",
                            style = MaterialTheme.typography.bodySmall, color = theme.muted)
                    }
                }
                TextButton(onClick = { draft = draft + Category(Categories.freeColour().let { f -> Palette.all.firstOrNull { p -> draft.none { rgbOf(it.color) == rgbOf(p) } && p != 0xFFFFFFFF.toInt() } ?: f }, "") }) {
                    Text("+ Add category")
                }
            }
        },
        confirmButton = { TextButton(onClick = { Categories.save(context, draft); onClose() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
