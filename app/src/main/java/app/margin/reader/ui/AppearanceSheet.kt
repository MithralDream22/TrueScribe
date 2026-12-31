package app.margin.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Text size of an EPUB: the current size and what to do with a new one. */
class TextSize(val value: Float, val onChange: (Float) -> Unit)

/** Display: the page colour, the text size of an EPUB, and light or dark for the app around the page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisplaySheet(textSize: TextSize? = null, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LocalAppTheme.current.sheet,
        contentColor = LocalAppTheme.current.text,
        dragHandle = null,
    ) { DisplayOptions(textSize, onDismiss) }
}

@Composable
internal fun DisplayOptions(textSize: TextSize?, onDismiss: () -> Unit) {
    val theme = LocalAppTheme.current
    val context = LocalContext.current
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Display", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = onDismiss) { Icon(Ph.Close, "Close") }
        }
        Heading("Page")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PageMode.entries.forEach { m ->
                val on = m == Appearance.page
                val shape = RoundedCornerShape(14.dp)
                Column(
                    Modifier.weight(1f).semantics(mergeDescendants = true) { selected = on }
                        .clickable(role = Role.RadioButton) { Appearance.setPage(context, m) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(72.dp).clip(shape).background(m.paper)
                            .border(if (on) 3.dp else 1.dp, if (on) theme.accent else theme.line, shape),
                        contentAlignment = Alignment.Center,
                    ) { Text("Aa", fontFamily = FontFamily.Serif, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = m.ink) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (on) { Icon(Ph.Check, null, Modifier.size(18.dp), tint = theme.accent); Spacer(Modifier.width(4.dp)) }
                        Text(m.label, style = MaterialTheme.typography.bodyLarge, fontWeight = if (on) FontWeight.SemiBold else null)
                    }
                }
            }
        }
        if (textSize != null) {
            Heading("Text size")
            // The document is laid out again for each size, so dragging only does it once you let go.
            var draft by remember(textSize.value) { mutableFloatStateOf(textSize.value) }
            fun set(v: Float) = textSize.onChange(v.coerceIn(6f, 24f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RoundIcon(Ph.Minus, "Smaller text") { set(textSize.value - 1f) }
                Slider(
                    value = draft, onValueChange = { draft = it.roundToInt().toFloat() }, onValueChangeFinished = { set(draft) },
                    valueRange = 6f..24f, modifier = Modifier.weight(1f).semantics { contentDescription = "Text size ${draft.roundToInt()}" },
                )
                RoundIcon(Ph.Plus, "Larger text") { set(textSize.value + 1f) }
            }
        }
        Heading("App")
        Segmented(AppMode.entries.map { it.label }, Appearance.mode.ordinal, Modifier.fillMaxWidth()) { Appearance.setMode(context, AppMode.entries[it]) }
        Text("The page keeps the colour you picked above, also in dark mode.", style = MaterialTheme.typography.bodyMedium, color = theme.muted)
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
}

/** A round button with an icon, for steps up and down. */
@Composable
internal fun RoundIcon(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val theme = LocalAppTheme.current
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(theme.field).semantics { contentDescription = label }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(20.dp), tint = if (enabled) theme.text else theme.muted.copy(alpha = 0.4f)) }
}

/** Small segmented control in the app's colours. With a [modifier] that sets a width, the parts share it evenly. */
@Composable
fun Segmented(labels: List<String>, selected: Int, modifier: Modifier? = null, onSelect: (Int) -> Unit) {
    val theme = LocalAppTheme.current
    Row((modifier ?: Modifier).clip(RoundedCornerShape(14.dp)).background(theme.field).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                (if (modifier != null) Modifier.weight(1f) else Modifier).clip(RoundedCornerShape(11.dp))
                    .background(if (on) theme.soft else Color.Transparent)
                    .semantics { this.selected = on }
                    .clickable(role = Role.RadioButton) { onSelect(i) }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = if (on) FontWeight.SemiBold else null, color = if (on) theme.onSoft else theme.text, maxLines = 1)
            }
        }
    }
}
