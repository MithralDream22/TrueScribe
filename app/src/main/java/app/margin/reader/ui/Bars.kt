package app.margin.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val TopBarHeight = 56.dp
internal val NavBarHeight = 60.dp

/** Heights of Android's own bars, also while they are hidden, so nothing jumps when they come and go. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun statusStrip(): Dp = with(LocalDensity.current) { WindowInsets.statusBarsIgnoringVisibility.getTop(this).toDp() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun androidStrip(): Dp = with(LocalDensity.current) { WindowInsets.navigationBarsIgnoringVisibility.getBottom(this).toDp() }

/** Keeps a screen clear of a camera cutout, and of Android's bar when it stands at the side. */
@Composable
internal fun Modifier.clearOfSides(): Modifier =
    windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal))

/** Android's bar gets a strip of its own, in the background colour, that none of our bars reach into. */
@Composable
internal fun AndroidStrip() {
    Spacer(Modifier.fillMaxWidth().height(androidStrip()).background(LocalAppTheme.current.ground))
}

@Composable
internal fun HairLine() {
    Spacer(Modifier.fillMaxWidth().height(1.dp).background(LocalAppTheme.current.line))
}

internal class NavItem(val label: String, val icon: ImageVector, val filled: ImageVector)

/** Our own bottom bar. It always ends above [AndroidStrip]. */
@Composable
internal fun NavBar(items: List<NavItem>, current: Int, onHide: (() -> Unit)? = null, onSelect: (Int) -> Unit) {
    val theme = LocalAppTheme.current
    Column(Modifier.fillMaxWidth().background(theme.sheet)) {
        HairLine()
        Row(Modifier.fillMaxWidth().height(NavBarHeight - 1.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            items.forEachIndexed { i, item ->
                val on = i == current
                val color = if (on) theme.accent else theme.text
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp))
                        .semantics(mergeDescendants = true) { selected = on }
                        .clickable(role = Role.Tab) { onSelect(i) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(if (on) item.filled else item.icon, null, Modifier.size(24.dp), tint = color)
                    Text(item.label, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = color, maxLines = 1)
                }
            }
            if (onHide != null) IconButton(onClick = onHide) { Icon(Ph.CaretDown, "Hide this bar", Modifier.size(22.dp), tint = theme.text) }
        }
    }
}

/** Title row of a full view, with room for Android's status bar above it. */
@Composable
internal fun ViewHeader(title: String, subtitle: String?, backLabel: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit) {
    val theme = LocalAppTheme.current
    Row(
        Modifier.fillMaxWidth().background(theme.sheet).padding(top = statusStrip()).height(60.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(Ph.ArrowLeft, backLabel, tint = theme.text) }
        Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
            Text(title, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = theme.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, fontSize = 14.sp, lineHeight = 18.sp, color = theme.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }
}

/** A rounded filter: with a colour dot, an icon or neither. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Chip(label: String, on: Boolean, dot: Color? = null, icon: ImageVector? = null, onLongClick: (() -> Unit)? = null, longLabel: String? = null, onClick: () -> Unit) {
    val theme = LocalAppTheme.current
    val shape = RoundedCornerShape(22.dp)
    val color = if (on) theme.onSoft else theme.text
    Row(
        Modifier.height(44.dp).clip(shape).background(if (on) theme.soft else theme.sheet)
            .border(1.dp, if (on) theme.soft else theme.line, shape)
            .semantics { selected = on }
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick, onLongClickLabel = longLabel)
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) { Box(Modifier.size(14.dp).background(dot, CircleShape)); Spacer(Modifier.width(8.dp)) }
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = color); Spacer(Modifier.width(7.dp)) }
        Text(label, style = MaterialTheme.typography.labelLarge, fontSize = 15.sp, color = color, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
    }
}

internal enum class Edge { TOP, BOTTOM, LEFT, RIGHT }

/** What stays of a folded bar: a small grey grip at its edge. Tap it or pull it inwards to bring the bar back. */
@Composable
internal fun Handle(edge: Edge, label: String, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val side = edge == Edge.LEFT || edge == Edge.RIGHT
    Box(
        modifier.size(width = if (side) 32.dp else 96.dp, height = if (side) 96.dp else 32.dp)
            .systemGestureExclusion()
            .semantics { contentDescription = label }
            .pointerInput(edge) {
                var pulled = 0f
                detectDragGestures(onDragStart = { pulled = 0f }, onDragEnd = { if (pulled > 12.dp.toPx()) onOpen() }) { change, d ->
                    change.consume()
                    pulled += when (edge) { Edge.TOP -> d.y; Edge.BOTTOM -> -d.y; Edge.LEFT -> d.x; Edge.RIGHT -> -d.x }
                }
            }
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onOpen)
            .padding(4.dp),
        contentAlignment = when (edge) {
            Edge.TOP -> Alignment.TopCenter
            Edge.BOTTOM -> Alignment.BottomCenter
            Edge.LEFT -> Alignment.CenterStart
            Edge.RIGHT -> Alignment.CenterEnd
        },
    ) {
        // The white rim keeps the grip visible on dark pages and pictures.
        Box(Modifier.background(Color.White, CircleShape).padding(2.dp).size(width = if (side) 5.dp else 48.dp, height = if (side) 48.dp else 5.dp).background(Color(0xFF7A808B), CircleShape))
    }
}
