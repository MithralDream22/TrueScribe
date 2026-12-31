package app.margin.reader.ui

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import app.margin.reader.reader.PageTint

enum class AppMode(val label: String) { AUTO("Automatic"), LIGHT("Light"), DARK("Dark") }

/** The page is a choice of its own: it stays white in dark mode unless the reader picks another colour. */
enum class PageMode(val label: String, val paper: Color, val ink: Color) {
    WHITE("White", Color.White, Color(0xFF16181C)),
    CREAM("Cream", Color(0xFFF7EFDC), Color(0xFF2B2518)),
    BLACK("Black", Color.Black, Color(0xFFE6E6E6)),
}

/** Where the writing tools sit. */
enum class ToolSide(val label: String) { TOP("Top"), LEFT("Left"), RIGHT("Right") }

/**
 * The app's plain colours. [ground] lies behind everything (and under Android's own bar), [sheet] is
 * the colour of bars, cards and sheets, [field] fills controls on a sheet, [soft]/[onSoft] mark a selection.
 */
@Immutable
data class AppTheme(
    val isDark: Boolean,
    val ground: Color,
    val sheet: Color,
    val field: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val soft: Color,
    val onSoft: Color,
    val bookmark: Color,
)

object Themes {
    val Light = AppTheme(
        isDark = false,
        ground = Color(0xFFF1F2F4), sheet = Color.White, field = Color(0xFFF1F2F4), line = Color(0xFFDADDE3),
        text = Color(0xFF16181C), muted = Color(0xFF555A63),
        accent = Color(0xFF1D5BB8), onAccent = Color.White, soft = Color(0xFFE1EBFA), onSoft = Color(0xFF123F85),
        bookmark = Color(0xFFD13B1E),
    )
    val Dark = AppTheme(
        isDark = true,
        ground = Color(0xFF111215), sheet = Color(0xFF1E2024), field = Color(0xFF2B2E34), line = Color(0xFF383B42),
        text = Color(0xFFF2F3F5), muted = Color(0xFFB7BBC3),
        accent = Color(0xFFA3C6FF), onAccent = Color(0xFF111215), soft = Color(0xFF2A3A54), onSoft = Color(0xFFD5E5FF),
        bookmark = Color(0xFFFF9B80),
    )
}

/** The reader's display choices; observable by Compose, kept in SharedPreferences. */
object Appearance {
    var mode by mutableStateOf(AppMode.AUTO)
        private set
    var page by mutableStateOf(PageMode.WHITE)
        private set
    var toolSide by mutableStateOf(ToolSide.TOP)
        private set
    var toolsFolded by mutableStateOf(false)
        private set
    var barFolded by mutableStateOf(false)
        private set

    private fun sp(c: Context) = c.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    private inline fun <reified T : Enum<T>> read(v: String?, d: T): T = enumValues<T>().firstOrNull { it.name == v } ?: d

    fun init(c: Context) {
        val p = sp(c)
        mode = read(p.getString("mode", null), AppMode.AUTO)
        // "page" held the choice of the themed versions, whose automatic setting darkened pages; everyone starts white again.
        page = read(p.getString("paper", null), PageMode.WHITE)
        toolSide = read(p.getString("toolSide", null), ToolSide.TOP)
        toolsFolded = p.getBoolean("toolsFolded", false)
        barFolded = p.getBoolean("barFolded", false)
    }

    private fun save(c: Context) {
        sp(c).edit().putString("mode", mode.name).putString("paper", page.name).putString("toolSide", toolSide.name)
            .putBoolean("toolsFolded", toolsFolded).putBoolean("barFolded", barFolded).apply()
    }

    fun active(systemDark: Boolean): AppTheme = when (mode) {
        AppMode.AUTO -> if (systemDark) Themes.Dark else Themes.Light
        AppMode.LIGHT -> Themes.Light
        AppMode.DARK -> Themes.Dark
    }

    fun setMode(c: Context, m: AppMode) { mode = m; save(c) }
    fun setPage(c: Context, m: PageMode) { page = m; save(c) }
    /** Moving the tools also unfolds them, so the choice is visible at once. */
    fun moveTools(c: Context, s: ToolSide) { toolSide = s; toolsFolded = false; save(c) }
    fun foldTools(c: Context, folded: Boolean) { toolsFolded = folded; save(c) }
    fun foldBar(c: Context, folded: Boolean) { barFolded = folded; save(c) }
}

/** How pages are tinted; null = the document's own colours on white. */
fun pageTintFor(mode: PageMode): PageTint? =
    if (mode == PageMode.WHITE) null else PageTint(mode.paper.toArgb(), mode.ink.toArgb())

val LocalAppTheme = staticCompositionLocalOf { Themes.Light }

private fun AppTheme.colorScheme(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = soft,
        onPrimaryContainer = onSoft,
        secondary = accent,
        onSecondary = onAccent,
        secondaryContainer = soft,
        onSecondaryContainer = onSoft,
        background = ground,
        onBackground = text,
        surface = sheet,
        onSurface = text,
        surfaceVariant = field,
        onSurfaceVariant = muted,
        surfaceTint = sheet,
        surfaceContainerLowest = sheet,
        surfaceContainerLow = sheet,
        surfaceContainer = sheet,
        surfaceContainerHigh = sheet,
        surfaceContainerHighest = field,
        inverseSurface = text,
        inverseOnSurface = sheet,
        inversePrimary = if (isDark) Themes.Light.accent else Themes.Dark.accent,
        outline = muted,
        outlineVariant = line,
    )
}

@Composable
fun MarginTheme(content: @Composable () -> Unit) {
    val theme = Appearance.active(isSystemInDarkTheme())
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val ctl = WindowCompat.getInsetsController(window, view)
            ctl.isAppearanceLightStatusBars = !theme.isDark
            ctl.isAppearanceLightNavigationBars = !theme.isDark
        }
    }
    CompositionLocalProvider(LocalAppTheme provides theme) {
        MaterialTheme(colorScheme = theme.colorScheme()) {
            // Screens paint their own ground, so text and icons need the theme's colour from here.
            CompositionLocalProvider(LocalContentColor provides theme.text, content = content)
        }
    }
}
