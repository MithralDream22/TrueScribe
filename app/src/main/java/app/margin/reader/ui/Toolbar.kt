package app.margin.reader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import app.margin.reader.data.ToolKind
import app.margin.reader.reader.Preset
import app.margin.reader.reader.ReaderController
import kotlin.math.roundToInt

internal val PenColors = app.margin.reader.data.Palette.page1
internal val MarkerColors = app.margin.reader.data.Palette.page1.filter { it != 0xFF1B1B1F.toInt() }

/** Which settings panel is open: a preset of a colour tool, or the eraser/select info. */
data class ToolPanel(val kind: ToolKind, val index: Int)

internal val ToolOrder = listOf(ToolKind.PEN, ToolKind.HIGHLIGHTER, ToolKind.TEXT_MARKER, ToolKind.SELECT, ToolKind.ERASER)

internal fun iconFor(k: ToolKind): ImageVector = when (k) {
    ToolKind.PEN -> ToolIcons.Pen
    ToolKind.HIGHLIGHTER -> ToolIcons.Highlighter
    ToolKind.TEXT_MARKER -> ToolIcons.TextMarker
    ToolKind.SELECT -> ToolIcons.Select
    ToolKind.ERASER -> ToolIcons.Eraser
}

internal fun nameOf(k: ToolKind): String = when (k) {
    ToolKind.PEN -> "Pen"
    ToolKind.HIGHLIGHTER -> "Highlighter"
    ToolKind.TEXT_MARKER -> "Text marker"
    ToolKind.SELECT -> "Select text"
    ToolKind.ERASER -> "Eraser"
}

/** Tap a tool to use it; tap the active tool again to open its settings. */
private fun tapTool(ctrl: ReaderController, k: ToolKind, open: (ToolPanel?) -> Unit) {
    val t = ctrl.tools
    if (t.tool != k) { ctrl.updateTools(t.copy(tool = k)); open(null) } else open(ToolPanel(k, t.presetIndex(k)))
}

/** Tap a preset to use it; tap the active preset again (or hold any) to edit it. */
private fun tapPreset(ctrl: ReaderController, k: ToolKind, i: Int, open: (ToolPanel?) -> Unit, edit: Boolean) {
    val t = ctrl.tools
    if (edit || t.presetIndex(k) == i) { ctrl.updateTools(t.selectPreset(k, i)); open(ToolPanel(k, i)) }
    else ctrl.updateTools(t.selectPreset(k, i))
}

// ====================================================================== docked ribbon

@Composable
fun DockedRibbon(ctrl: ReaderController, open: (ToolPanel?) -> Unit, onFloat: () -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalAppTheme.current
    val t = ctrl.tools
    Surface(modifier.fillMaxWidth(), color = theme.bar, contentColor = theme.text) {
        Row(Modifier.height(62.dp).padding(start = 8.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ToolOrder.forEach { k ->
                    val presets = t.presets(k)
                    if (t.tool == k && presets != null) {
                        // Active tool: its three presets sit right next to it.
                        Row(
                            Modifier.height(50.dp).clip(RoundedCornerShape(25.dp)).background(theme.soft).padding(start = 2.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ToolIcon(k, selected = true, strip = null) { tapTool(ctrl, k, open) }
                            presets.forEachIndexed { i, p ->
                                PresetDot(p, k, i == t.presetIndex(k), onClick = { tapPreset(ctrl, k, i, open, false) },
                                    onLongClick = { tapPreset(ctrl, k, i, open, true) })
                            }
                        }
                    } else {
                        ToolIcon(k, selected = t.tool == k, strip = presets?.let { ps -> ps.map { Color(it.color) } to t.presetIndex(k) }) {
                            tapTool(ctrl, k, open)
                        }
                    }
                }
                if (t.tool == ToolKind.PEN || t.tool == ToolKind.HIGHLIGHTER) {
                    Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(28.dp).background(theme.line))
                    StraightToggle(ctrl)
                }
            }
            IconButton(onClick = { ctrl.undo() }, enabled = ctrl.canUndo) { Icon(Icons.Filled.Undo, "Undo") }
            IconButton(onClick = { ctrl.redo() }, enabled = ctrl.canRedo) { Icon(Icons.Filled.Redo, "Redo") }
            Box(
                Modifier.padding(start = 2.dp).clip(RoundedCornerShape(20.dp)).background(theme.soft)
                    .clickable(onClickLabel = "Switch to floating toolbar", role = Role.Button, onClick = onFloat)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(ToolIcons.FloatToolbar, null, Modifier.size(18.dp), tint = theme.onSoft)
                    Spacer(Modifier.width(6.dp))
                    Text("Float", style = MaterialTheme.typography.labelLarge, color = theme.onSoft)
                }
            }
        }
    }
}

/** Settings open as a card under the bar. */
@Composable
fun ToolSettingsDrawer(ctrl: ReaderController, panel: ToolPanel, wide: Boolean, onClose: () -> Unit) {
    val theme = LocalAppTheme.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.TopCenter) {
        Surface(
            Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            shape = RoundedCornerShape(28.dp), color = theme.sheet, contentColor = theme.text, shadowElevation = 12.dp,
        ) {
            Column(Modifier.heightIn(max = 620.dp).verticalScroll(rememberScrollState()).padding(20.dp)) {
                ToolSettingsContent(ctrl, panel, twoColumns = wide, onDone = onClose)
            }
        }
    }
}

// ====================================================================== floating rail

@Composable
fun FloatingRail(ctrl: ReaderController, open: (ToolPanel?) -> Unit, onDock: () -> Unit, onRight: Boolean, onFlipSide: () -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalAppTheme.current
    val t = ctrl.tools
    Surface(
        modifier.width(64.dp),
        shape = RoundedCornerShape(32.dp),
        color = theme.bar,
        contentColor = theme.text,
        shadowElevation = 8.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, theme.line),
    ) {
        Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // Grip: tap to move the rail to the other edge.
            Box(
                Modifier.size(width = 44.dp, height = 22.dp).clip(RoundedCornerShape(11.dp))
                    .clickable(onClickLabel = if (onRight) "Move toolbar to the left edge" else "Move toolbar to the right edge", role = Role.Button, onClick = onFlipSide),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(width = 18.dp, height = 10.dp)) {
                    val r = 2.dp.toPx()
                    for (row in 0..1) for (col in 0..2) drawCircle(theme.muted, r, Offset(r + col * (size.width - 2 * r) / 2f, r + row * (size.height - 2 * r)))
                }
            }
            ToolOrder.forEach { k ->
                val presets = t.presets(k)
                val active = t.tool == k
                Box {
                    ToolIcon(k, selected = active, strip = presets?.let { ps -> listOf(Color(ps[t.presetIndex(k)].color)) to 0 }) {
                        tapTool(ctrl, k, open)
                    }
                    if (active && presets != null) PresetFan(ctrl, k, presets, open, onRight)
                }
            }
            Box(Modifier.padding(vertical = 3.dp).width(30.dp).height(1.dp).background(theme.line))
            IconButton(onClick = { ctrl.undo() }, enabled = ctrl.canUndo) { Icon(Icons.Filled.Undo, "Undo") }
            IconButton(onClick = { ctrl.redo() }, enabled = ctrl.canRedo) { Icon(Icons.Filled.Redo, "Redo") }
            Box(Modifier.padding(vertical = 3.dp).width(30.dp).height(1.dp).background(theme.line))
            IconButton(onClick = onDock) { Icon(ToolIcons.DockToolbar, "Dock the toolbar under the top bar") }
        }
    }
}

/** The active tool's presets slide out sideways from the rail. */
@Composable
private fun PresetFan(ctrl: ReaderController, k: ToolKind, presets: List<Preset>, open: (ToolPanel?) -> Unit, onRight: Boolean) {
    val theme = LocalAppTheme.current
    val t = ctrl.tools
    val gap = with(LocalDensity.current) { 62.dp.roundToPx() }
    Popup(
        alignment = if (onRight) Alignment.CenterEnd else Alignment.CenterStart,
        offset = IntOffset(if (onRight) -gap else gap, 0),
        properties = PopupProperties(focusable = false),
    ) {
        Surface(shape = RoundedCornerShape(28.dp), color = theme.sheet, contentColor = theme.text, shadowElevation = 6.dp) {
            Row(Modifier.padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                presets.forEachIndexed { i, p ->
                    PresetChip(p, k, i == t.presetIndex(k), onClick = { tapPreset(ctrl, k, i, open, false) }, onLongClick = { tapPreset(ctrl, k, i, open, true) })
                }
                if (k == ToolKind.PEN || k == ToolKind.HIGHLIGHTER) StraightToggle(ctrl)
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(theme.accent)
                        .clickable(onClickLabel = "Edit this preset", role = Role.Button) { open(ToolPanel(k, t.presetIndex(k))) },
                    contentAlignment = Alignment.Center,
                ) { Icon(ToolIcons.EditPencil, null, Modifier.size(18.dp), tint = theme.onAccent) }
            }
        }
    }
}

/** In floating mode, settings open as a card at the bottom, so they never cover the page you're marking from the side. */
@Composable
fun ToolSettingsSheet(ctrl: ReaderController, panel: ToolPanel, wide: Boolean, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalAppTheme.current
    Box(modifier.fillMaxWidth().padding(10.dp), contentAlignment = Alignment.BottomCenter) {
        Surface(
            Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            shape = RoundedCornerShape(28.dp), color = theme.sheet, contentColor = theme.text, shadowElevation = 12.dp,
        ) {
            Column(Modifier.heightIn(max = 620.dp).verticalScroll(rememberScrollState()).padding(20.dp)) {
                ToolSettingsContent(ctrl, panel, twoColumns = wide, onDone = onClose)
            }
        }
    }
}

/** A slider that moves in fixed steps, with − / + buttons for exact adjustments. */
@Composable
private fun Stepper(label: String, value: Float, min: Float, max: Float, step: Float, unit: String, onChange: (Float) -> Unit) {
    val theme = LocalAppTheme.current
    fun snap(v: Float) = ((v - min) / step).roundToInt() * step + min
    Column {
        Row {
            Text(label, style = MaterialTheme.typography.titleSmall, color = theme.text, modifier = Modifier.weight(1f))
            Text("${"%.1f".format(snap(value))} $unit", style = MaterialTheme.typography.bodySmall, color = theme.muted)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton("−", "Thinner by ${"%.1f".format(step)} $unit", enabled = value > min + 0.001f) { onChange(snap(value - step).coerceIn(min, max)) }
            Slider(
                value = snap(value).coerceIn(min, max),
                onValueChange = { onChange(snap(it)) },
                valueRange = min..max,
                steps = ((max - min) / step).roundToInt() - 1,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            RoundButton("+", "Thicker by ${"%.1f".format(step)} $unit", enabled = value < max - 0.001f) { onChange(snap(value + step).coerceIn(min, max)) }
        }
    }
}

@Composable
private fun RoundButton(text: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val theme = LocalAppTheme.current
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(theme.field)
            .semantics { contentDescription = label }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.titleMedium, color = if (enabled) theme.text else theme.muted.copy(alpha = 0.5f)) }
}

/** A sample stroke drawn with the preset's colour and thickness. */
@Composable
private fun StrokeSample(p: Preset, k: ToolKind, modifier: Modifier, big: Boolean = false) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val path = Path().apply {
            moveTo(w * 0.04f, h * 0.65f)
            cubicTo(w * 0.25f, h * 0.05f, w * 0.45f, h * 0.95f, w * 0.62f, h * 0.45f)
            cubicTo(w * 0.75f, h * 0.15f, w * 0.88f, h * 0.55f, w * 0.96f, h * 0.4f)
        }
        val scale = if (big) 1.6f else 1f
        if (k == ToolKind.PEN) {
            drawPath(path, Color(p.color), style = Stroke(width = (p.width * scale).dp.toPx(), cap = StrokeCap.Round))
        } else {
            val hh = ((if (k == ToolKind.HIGHLIGHTER) p.width else 11f) * 0.6f * scale).dp.toPx().coerceAtMost(h)
            drawRect(Color(p.color).copy(alpha = 0.6f), topLeft = Offset(w * 0.04f, (h - hh) / 2f), size = androidx.compose.ui.geometry.Size(w * 0.92f, hh))
        }
    }
}

// ====================================================================== small building blocks

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ToolIcon(k: ToolKind, selected: Boolean, strip: Pair<List<Color>, Int>?, onClick: () -> Unit) {
    val theme = LocalAppTheme.current
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(if (selected) theme.soft else Color.Transparent)
            .semantics { contentDescription = nameOf(k); this.selected = selected }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(iconFor(k), null, tint = if (selected) theme.onSoft else theme.muted, modifier = Modifier.padding(bottom = if (strip != null) 4.dp else 0.dp))
        if (strip != null) {
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                strip.first.forEachIndexed { i, c ->
                    Box(Modifier.size(width = if (strip.first.size == 1) 14.dp else 7.dp, height = 3.dp)
                        .background(c.copy(alpha = if (i == strip.second) 1f else 0.5f), RoundedCornerShape(2.dp)))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PresetDot(p: Preset, k: ToolKind, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val theme = LocalAppTheme.current
    val inner = when (k) {
        ToolKind.PEN -> (8f + p.width * 3f).coerceIn(8f, 22f)
        ToolKind.HIGHLIGHTER -> (8f + p.width * 0.6f).coerceIn(10f, 22f)
        else -> 18f
    }
    val shape = if (k == ToolKind.PEN) CircleShape else RoundedCornerShape(3.dp)
    Box(
        Modifier.size(40.dp).clip(CircleShape)
            .border(if (selected) 2.dp else 0.dp, if (selected) theme.accent else Color.Transparent, CircleShape)
            .semantics { contentDescription = "${nameOf(k)} preset"; this.selected = selected }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Edit preset"),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(inner.dp).background(Color(p.color), shape).border(1.dp, Color(0x40000000), shape))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PresetChip(p: Preset, k: ToolKind, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val theme = LocalAppTheme.current
    Box(
        Modifier.size(width = 60.dp, height = 44.dp).clip(RoundedCornerShape(22.dp)).background(Color.White)
            .border(if (selected) 2.dp else 1.dp, if (selected) theme.accent else theme.line, RoundedCornerShape(22.dp))
            .semantics { contentDescription = "${nameOf(k)} preset"; this.selected = selected }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Edit preset"),
        contentAlignment = Alignment.Center,
    ) {
        if (k == ToolKind.PEN) {
            Box(Modifier.size((8f + p.width * 3f).coerceIn(8f, 22f).dp).background(Color(p.color), CircleShape))
        } else {
            Box(Modifier.size(width = 34.dp, height = ((if (k == ToolKind.HIGHLIGHTER) p.width else 11f) * 0.6f).coerceIn(4f, 16f).dp)
                .background(Color(p.color).copy(alpha = 0.8f)))
        }
    }
}

@Composable
internal fun StraightToggle(ctrl: ReaderController) {
    val theme = LocalAppTheme.current
    val t = ctrl.tools
    val isPen = t.tool == ToolKind.PEN
    val on = if (isPen) t.penStraight else t.hlStraight
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(if (on) theme.soft else Color.Transparent)
            .semantics { contentDescription = if (isPen) "Straight pen lines" else "Straight highlights across"; selected = on }
            .clickable(role = Role.Switch) {
                ctrl.updateTools(if (isPen) t.copy(penStraight = !t.penStraight) else t.copy(hlStraight = !t.hlStraight))
            },
        contentAlignment = Alignment.Center,
    ) { Icon(if (isPen) ToolIcons.StraightLine else ToolIcons.StraightAcross, null, tint = if (on) theme.onSoft else theme.muted) }
}

@Composable
internal fun ColorRow(colors: List<Int>, selected: Int, size: Int = 30, onPick: (Int) -> Unit) {
    val theme = LocalAppTheme.current
    Row(Modifier.widthIn(max = 420.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        colors.forEach { c ->
            val isSel = (c and 0xFFFFFF) == (selected and 0xFFFFFF)
            Box(
                Modifier.size(size.dp).clip(CircleShape).background(Color(c))
                    .border(if (isSel) 3.dp else 1.dp, if (isSel) theme.accent else Color(0x33000000), CircleShape)
                    .semantics { contentDescription = "Colour"; this.selected = isSel }
                    .clickable(role = Role.RadioButton) { onPick(c) },
            )
        }
    }
}
