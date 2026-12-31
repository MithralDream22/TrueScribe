package app.margin.reader.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.margin.reader.data.ToolKind
import app.margin.reader.reader.Preset
import app.margin.reader.reader.ReaderController
import kotlin.math.roundToInt

internal val PenColors = app.margin.reader.data.Palette.page1
internal val MarkerColors = app.margin.reader.data.Palette.page1.filter { it != 0xFF1B1B1F.toInt() }

/** Which settings panel is open: a preset of a colour tool, or the eraser/select info. */
data class ToolPanel(val kind: ToolKind, val index: Int)

internal val ToolOrder = listOf(ToolKind.PEN, ToolKind.HIGHLIGHTER, ToolKind.ERASER, ToolKind.SELECT)

internal fun iconFor(k: ToolKind, filled: Boolean = false): ImageVector = when (k) {
    ToolKind.PEN -> if (filled) Ph.PenFill else Ph.Pen
    ToolKind.HIGHLIGHTER -> if (filled) Ph.HighlighterFill else Ph.Highlighter
    ToolKind.TEXT_MARKER, ToolKind.SELECT -> if (filled) Ph.SelectTextFill else Ph.SelectText
    ToolKind.ERASER -> if (filled) Ph.EraserFill else Ph.Eraser
}

internal fun nameOf(k: ToolKind): String = when (k) {
    ToolKind.PEN -> "Pen"
    ToolKind.HIGHLIGHTER -> "Highlighter"
    ToolKind.TEXT_MARKER -> "Text marker"
    ToolKind.SELECT -> "Select text"
    ToolKind.ERASER -> "Eraser"
}

// ====================================================================== the ribbon

internal val RibbonHeight = 52.dp
internal val RibbonWidth = 54.dp

/**
 * The writing tools, across the top or down one side: four tools, the current tool's colours and thickness,
 * undo and redo, and a caret that folds them away. [compact] shows one colour and leaves out redo.
 */
@Composable
fun Ribbon(ctrl: ReaderController, side: ToolSide, compact: Boolean, open: (ToolPanel?) -> Unit, onFold: () -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalAppTheme.current
    if (side == ToolSide.TOP) Column(modifier.fillMaxWidth().background(theme.sheet)) {
        Row(
            Modifier.fillMaxWidth().height(RibbonHeight - 1.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (compact) Arrangement.SpaceBetween else Arrangement.Center,
        ) {
            RibbonItems(ctrl, vertical = false, compact, open)
            Divider(vertical = false)
            RibbonButton(Ph.CaretUp, "Fold the tools away", vertical = false, onClick = onFold)
        }
        HairLine()
    } else {
        val r = 18.dp
        val shape = if (side == ToolSide.LEFT) RoundedCornerShape(topEnd = r, bottomEnd = r) else RoundedCornerShape(topStart = r, bottomStart = r)
        Surface(modifier.width(RibbonWidth), shape = shape, color = theme.sheet, contentColor = theme.text, shadowElevation = 6.dp, border = BorderStroke(1.dp, theme.line)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                RibbonButton(if (side == ToolSide.LEFT) Ph.CaretLeft else Ph.CaretRight, "Fold the tools away", vertical = true, onClick = onFold)
                Divider(vertical = true)
                RibbonItems(ctrl, vertical = true, compact, open)
            }
        }
    }
}

@Composable
private fun RibbonItems(ctrl: ReaderController, vertical: Boolean, compact: Boolean, open: (ToolPanel?) -> Unit) {
    val theme = LocalAppTheme.current
    val t = ctrl.tools
    val k = t.tool
    val presets = t.presets(k)
    val index = t.presetIndex(k)
    ToolOrder.forEach { tool ->
        val on = tool == k
        // Tap a tool to use it; tap the active one again for its settings.
        RibbonButton(iconFor(tool, filled = on), nameOf(tool), vertical, on = on) {
            if (on) open(ToolPanel(tool, index)) else { ctrl.updateTools(t.copy(tool = tool)); open(null) }
        }
    }
    Divider(vertical)
    if (presets != null) {
        presets.forEachIndexed { i, p ->
            if (compact && i != index) return@forEachIndexed
            ColourDot(p, "${nameOf(k)} colour ${i + 1}", on = i == index && !compact, vertical) {
                if (i == index) open(ToolPanel(k, i)) else ctrl.updateTools(t.selectPreset(k, i))
            }
        }
        val w = presets[index.coerceIn(0, presets.lastIndex)].width
        val number = if (k == ToolKind.PEN) "%.1f".format(w) else w.roundToInt().toString()
        Box(
            (if (vertical) Modifier.size(44.dp) else Modifier.width(58.dp).height(44.dp)).clip(RoundedCornerShape(12.dp))
                .semantics { contentDescription = "Thickness $number points" }
                .clickable(role = Role.Button) { open(ToolPanel(k, index)) },
            contentAlignment = Alignment.Center,
        ) { Text(if (vertical) number else "$number pt", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = theme.text, maxLines = 1, softWrap = false) }
    } else {
        // Same room as the colours and the thickness, so the other tools stay where they are.
        val dots = if (compact) 1 else 3
        Box(if (vertical) Modifier.size(width = 44.dp, height = 40.dp * dots + 44.dp) else Modifier.size(width = 40.dp * dots + 58.dp, height = 44.dp), contentAlignment = Alignment.Center) {
            if (k == ToolKind.ERASER) {
                if (vertical) RibbonButton(Ph.Trash, "Clear this page", vertical = true, enabled = ctrl.hasInkOnPage()) { ctrl.clearPage() }
                else TextButton(onClick = { ctrl.clearPage() }, enabled = ctrl.hasInkOnPage(), contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Clear page", maxLines = 1, softWrap = false) }
            }
        }
    }
    Divider(vertical)
    RibbonButton(Ph.Undo, "Undo", vertical, enabled = ctrl.canUndo) { ctrl.undo() }
    if (!compact) RibbonButton(Ph.Redo, "Redo", vertical, enabled = ctrl.canRedo) { ctrl.redo() }
}

@Composable
private fun Divider(vertical: Boolean) {
    val line = LocalAppTheme.current.line
    if (vertical) Box(Modifier.padding(vertical = 3.dp).size(width = 28.dp, height = 1.dp).background(line))
    else Box(Modifier.padding(horizontal = 3.dp).size(width = 1.dp, height = 26.dp).background(line))
}

@Composable
private fun RibbonButton(icon: ImageVector, label: String, vertical: Boolean, on: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val theme = LocalAppTheme.current
    Box(
        Modifier.size(width = if (vertical) 44.dp else 42.dp, height = 44.dp).clip(RoundedCornerShape(12.dp))
            .background(if (on) theme.soft else Color.Transparent)
            .semantics { contentDescription = label; selected = on }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (on) theme.onSoft else if (enabled) theme.text else theme.muted.copy(alpha = 0.45f)
        Icon(icon, null, Modifier.padding(bottom = if (on) 4.dp else 0.dp).size(24.dp), tint = tint)
        if (on) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp).size(width = 16.dp, height = 3.dp).background(theme.onSoft, RoundedCornerShape(2.dp)))
    }
}

/** One of the tool's three colours; tapping the current one opens its settings. */
@Composable
private fun ColourDot(p: Preset, label: String, on: Boolean, vertical: Boolean, onClick: () -> Unit) {
    val theme = LocalAppTheme.current
    Box(
        Modifier.size(width = if (vertical) 44.dp else 40.dp, height = if (vertical) 40.dp else 44.dp).clip(CircleShape)
            .semantics { contentDescription = label; selected = on }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Box(Modifier.size(32.dp).border(2.dp, theme.accent, CircleShape))
        // The rim keeps black visible on the dark bar and white on the light one.
        Box(Modifier.size(22.dp).background(Color(p.color).copy(alpha = 1f), CircleShape).border(1.dp, theme.muted.copy(alpha = if (theme.isDark) 0.9f else 0.35f), CircleShape))
    }
}

/** The settings of a tool, as a card next to the ribbon. */
@Composable
fun ToolSettingsCard(ctrl: ReaderController, panel: ToolPanel, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalAppTheme.current
    Surface(modifier.widthIn(max = 480.dp).fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = theme.sheet, contentColor = theme.text, shadowElevation = 12.dp, border = BorderStroke(1.dp, theme.line)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp)) { ToolSettingsContent(ctrl, panel, onDone = onClose) }
    }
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
