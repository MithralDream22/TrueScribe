package app.margin.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Appearance: nine themes (light, dark, true black), the page colour (independent of the theme),
 * following the system's dark mode, and the toolbar style.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceSheet(onDismiss: () -> Unit) {
    val theme = LocalAppTheme.current
    val context = LocalContext.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = theme.sheet.copy(alpha = 1f),
        contentColor = theme.text,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column {
                Text("Appearance", style = MaterialTheme.typography.titleLarge, color = theme.text)
                Text("The page colour is set separately below.", style = MaterialTheme.typography.bodySmall, color = theme.muted)
            }
            ThemeGroup("Light", null, ThemeMode.LIGHT)
            ThemeGroup("Dark", null, ThemeMode.DARK)
            ThemeGroup("True black", "for OLED screens: black pixels stay off", ThemeMode.OLED)

            // Page colour
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Page colour", style = MaterialTheme.typography.titleSmall, color = theme.text)
                    Text(
                        if (Appearance.pageMode == PageMode.AUTO) "Follows the theme" else "Stays ${Appearance.pageMode.label.lowercase()} in every theme",
                        style = MaterialTheme.typography.bodySmall, color = theme.muted,
                    )
                }
                Segmented(PageMode.entries.map { it.label }, PageMode.entries.indexOf(Appearance.pageMode)) { i ->
                    Appearance.setPage(context, PageMode.entries[i])
                }
            }

            // Follow system
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(theme.field)
                    .clickable { Appearance.setFollow(context, !Appearance.followSystem) }.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Follow system dark mode", style = MaterialTheme.typography.titleSmall, color = theme.text)
                    Text(
                        if (Appearance.followSystem) "${Themes.byId(Appearance.lightId).name} by day, ${Themes.byId(Appearance.darkId).name} when your device is in dark mode"
                        else "Always use ${Themes.byId(Appearance.fixedId).name}",
                        style = MaterialTheme.typography.bodySmall, color = theme.muted,
                    )
                }
                Switch(checked = Appearance.followSystem, onCheckedChange = { Appearance.setFollow(context, it) })
            }

            // Toolbar style
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Toolbar", style = MaterialTheme.typography.titleSmall, color = theme.text)
                    Text("Docked under the top bar, or a rail you can move", style = MaterialTheme.typography.bodySmall, color = theme.muted)
                }
                Segmented(listOf("Docked", "Floating"), Appearance.toolbar.ordinal) { i ->
                    Appearance.setToolbar(context, ToolbarStyle.entries[i])
                }
            }
        }
    }
}

@Composable
private fun ThemeGroup(title: String, hint: String?, mode: ThemeMode) {
    val theme = LocalAppTheme.current
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = theme.text)
            if (hint != null) Text("  $hint", style = MaterialTheme.typography.bodySmall, color = theme.muted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Themes.all.filter { it.mode == mode }.forEach { t ->
                val selected = t.id == theme.id
                Column(
                    Modifier.weight(1f)
                        .semantics(mergeDescendants = true) { contentDescription = t.name; this.selected = selected }
                        .clickable(role = Role.RadioButton) { Appearance.pick(context, t) },
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    ThemePreview(t, selected)
                    Text(t.name, style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = theme.text)
                }
            }
        }
    }
}

/** A miniature of the reader in theme [t]: backdrop with stars, a bar, and a page in the chosen page colour. */
@Composable
fun ThemePreview(t: AppTheme, selected: Boolean) {
    val ring = LocalAppTheme.current.accent
    val (page, pageText) = pagePreviewColors(t, Appearance.pageMode)
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.fillMaxWidth().height(96.dp)
            .border(if (selected) 3.dp else 1.dp, if (selected) ring else t.line, shape)
            .clip(shape),
    ) {
        ThemedBackground(t, Modifier.fillMaxSize(), mini = true)
        Box(Modifier.fillMaxWidth().height(14.dp).background(t.bar))
        Box(Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 3.dp).size(8.dp).background(t.accent, CircleShape))
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.48f).height(70.dp)
                .background(page, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                .border(1.dp, if (page == Color.Black) Color(0x2EFFFFFF) else Color.Transparent, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                .padding(horizontal = 8.dp, vertical = 10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.fillMaxWidth(0.7f).height(4.dp).background(pageText.copy(alpha = 0.5f), RoundedCornerShape(2.dp)))
                Box(Modifier.fillMaxWidth().height(3.dp).background(pageText.copy(alpha = 0.28f), RoundedCornerShape(2.dp)))
                Box(Modifier.fillMaxWidth(0.85f).height(3.dp).background(pageText.copy(alpha = 0.28f), RoundedCornerShape(2.dp)))
            }
        }
    }
}

/** Small pill segmented control in the theme's colours. */
@Composable
fun Segmented(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val theme = LocalAppTheme.current
    Row(Modifier.clip(RoundedCornerShape(22.dp)).background(theme.field).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.clip(RoundedCornerShape(18.dp))
                    .background(if (on) theme.soft else Color.Transparent)
                    .semantics { this.selected = on }
                    .clickable(role = Role.RadioButton) { onSelect(i) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) theme.onSoft else theme.muted)
            }
        }
    }
}
