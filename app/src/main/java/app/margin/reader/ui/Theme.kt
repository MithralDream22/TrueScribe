package app.margin.reader.ui

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import app.margin.reader.reader.PageTint
import kotlin.random.Random

enum class ThemeMode { LIGHT, DARK, OLED }
enum class PageMode(val label: String) { AUTO("Auto"), WHITE("White"), BLACK("Black") }
enum class ToolbarStyle { DOCKED, FLOATING }

/**
 * One app theme. [bar] is the translucent colour of top bars, ribbons and the rail; [sheet] is
 * the near-opaque colour of panels and sheets; [soft]/[onSoft] is the selected-tool pill.
 */
@Immutable
data class AppTheme(
    val id: String,
    val name: String,
    val mode: ThemeMode,
    val gradient: List<Color>,
    val bar: Color,
    val sheet: Color,
    val field: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val soft: Color,
    val onSoft: Color,
    val page: Color,
    val pageText: Color,
    val stars: List<Color>,
    val starDim: Float = 1f,
) {
    val isDark: Boolean get() = mode != ThemeMode.LIGHT
    val onAccent: Color get() = if (accent.luminance() > 0.45f) Color(0xFF1B1B1F) else Color.White
    val bookmark: Color get() = if (isDark) Color(0xFFFFB59E) else Color(0xFFE4572E)
}

object Themes {
    private fun c(v: Long) = Color(v)

    val all: List<AppTheme> = listOf(
        // ---------------------------------------------------------------- light
        AppTheme("peach", "Peach Dawn", ThemeMode.LIGHT, listOf(c(0xFFFDE7DA), c(0xFFF9DCE8), c(0xFFE6E0F8)),
            bar = c(0xC7FFFAF7), sheet = c(0xF5FFFBF9), field = c(0x73F2D6DE), line = c(0x2450323C),
            text = c(0xFF2B2230), muted = c(0xFF6B5A63), accent = c(0xFFB8475E), soft = c(0xFFF6D0D9), onSoft = c(0xFF4F1626),
            page = Color.White, pageText = c(0xFF2A2A2A), stars = listOf(Color.White, c(0xFFF3BE96))),
        AppTheme("mint", "Mint Breeze", ThemeMode.LIGHT, listOf(c(0xFFDCF4EA), c(0xFFE0EEF9), c(0xFFECE6F8)),
            bar = c(0xC7F9FFFC), sheet = c(0xF5FAFFFD), field = c(0x66BEE4D6), line = c(0x241E463C),
            text = c(0xFF1F2E2B), muted = c(0xFF51645F), accent = c(0xFF2A7565), soft = c(0xFFC9EBDF), onSoft = c(0xFF0C362D),
            page = Color.White, pageText = c(0xFF2A2A2A), stars = listOf(Color.White, c(0xFFAEE0CF))),
        AppTheme("lilac", "Lilac Cloud", ThemeMode.LIGHT, listOf(c(0xFFECE3FB), c(0xFFF7E2F0), c(0xFFFFF0DA)),
            bar = c(0xC7FDFAFF), sheet = c(0xF5FDFBFF), field = c(0x6BD6CAF5), line = c(0x2432285A),
            text = c(0xFF2A2540), muted = c(0xFF5F5976), accent = c(0xFF6550B0), soft = c(0xFFDFD6F9), onSoft = c(0xFF271A60),
            page = Color.White, pageText = c(0xFF2A2A2A), stars = listOf(Color.White, c(0xFFF3D29B))),

        // ---------------------------------------------------------------- dark: clear multi-hue gradients, lighter bars
        AppTheme("midnight", "Midnight Lilac", ThemeMode.DARK, listOf(c(0xFF1B2A5E), c(0xFF43307F), c(0xFF7E3A80)),
            bar = c(0xCC685CB0), sheet = c(0xF53A3074), field = c(0x21FFFFFF), line = c(0x3DFFFFFF),
            text = c(0xFFF7F4FF), muted = c(0xFFDCD4F6), accent = c(0xFFFFB8E4), soft = c(0xFFA94E94), onSoft = Color.White,
            page = c(0xFF33304A), pageText = c(0xFFF0EDF9), stars = listOf(Color.White, c(0xFFFFC9EC))),
        AppTheme("deepsea", "Deep Sea", ThemeMode.DARK, listOf(c(0xFF0D2D5C), c(0xFF126E8C), c(0xFF1F9478)),
            bar = c(0xCC2880A0), sheet = c(0xF5104668), field = c(0x21FFFFFF), line = c(0x3DFFFFFF),
            text = c(0xFFF0FCFD), muted = c(0xFFC4EBEF), accent = c(0xFFA6F5DF), soft = c(0xFF4CC6B4), onSoft = c(0xFF04302B),
            page = c(0xFF233C4B), pageText = c(0xFFE6F2F5), stars = listOf(Color.White, c(0xFFBFFFF0))),
        AppTheme("plum", "Plum Dusk", ThemeMode.DARK, listOf(c(0xFF3C1E52), c(0xFF7D2C60), c(0xFFB35A4C)),
            bar = c(0xCC964270), sheet = c(0xF556244C), field = c(0x21FFFFFF), line = c(0x3DFFFFFF),
            text = c(0xFFFFF4F6), muted = c(0xFFF6D3DD), accent = c(0xFFFFD6A8), soft = c(0xFFF0A07E), onSoft = c(0xFF3D1408),
            page = c(0xFF3E2F3B), pageText = c(0xFFF5E9EE), stars = listOf(Color.White, c(0xFFFFDDBE))),

        // ---------------------------------------------------------------- true black (OLED)
        AppTheme("oled-lilac", "Black Lilac", ThemeMode.OLED, emptyList(),
            bar = Color.Black, sheet = Color.Black, field = c(0x14FFFFFF), line = c(0x24FFFFFF),
            text = c(0xFFEDEDED), muted = c(0xFFA3A0AD), accent = c(0xFFC3B1FF), soft = c(0xFF231C3D), onSoft = c(0xFFE6DEFF),
            page = Color.Black, pageText = c(0xFFDADADA), stars = listOf(c(0xFF9C88E8), Color.White), starDim = 0.55f),
        AppTheme("oled-lagoon", "Black Lagoon", ThemeMode.OLED, emptyList(),
            bar = Color.Black, sheet = Color.Black, field = c(0x14FFFFFF), line = c(0x24FFFFFF),
            text = c(0xFFEDEDED), muted = c(0xFF9FAAAB), accent = c(0xFF6FE3E6), soft = c(0xFF0F2D30), onSoft = c(0xFFD2F8F9),
            page = Color.Black, pageText = c(0xFFDADADA), stars = listOf(c(0xFF4FC3C7), Color.White), starDim = 0.55f),
        AppTheme("oled-ember", "Black Ember", ThemeMode.OLED, emptyList(),
            bar = Color.Black, sheet = Color.Black, field = c(0x14FFFFFF), line = c(0x24FFFFFF),
            text = c(0xFFEDEDED), muted = c(0xFFADA49F), accent = c(0xFFFFB08A), soft = c(0xFF331C12), onSoft = c(0xFFFFE4D6),
            page = Color.Black, pageText = c(0xFFDADADA), stars = listOf(c(0xFFE88E62), Color.White), starDim = 0.55f),
    )

    fun byId(id: String): AppTheme = all.firstOrNull { it.id == id } ?: all[0]
}

/** User's appearance choices; observable by Compose, persisted in SharedPreferences. */
object Appearance {
    var lightId by mutableStateOf("peach")
    var darkId by mutableStateOf("midnight")
    var fixedId by mutableStateOf("peach")
    var followSystem by mutableStateOf(true)
    var pageMode by mutableStateOf(PageMode.AUTO)
    var toolbar by mutableStateOf(ToolbarStyle.DOCKED)
    var railOnRight by mutableStateOf(false)

    private fun sp(c: Context) = c.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    fun init(c: Context) {
        val p = sp(c)
        lightId = p.getString("light", lightId) ?: lightId
        darkId = p.getString("dark", darkId) ?: darkId
        fixedId = p.getString("fixed", fixedId) ?: fixedId
        followSystem = p.getBoolean("follow", true)
        pageMode = runCatching { PageMode.valueOf(p.getString("page", "AUTO")!!) }.getOrDefault(PageMode.AUTO)
        toolbar = runCatching { ToolbarStyle.valueOf(p.getString("toolbar", "DOCKED")!!) }.getOrDefault(ToolbarStyle.DOCKED)
        railOnRight = p.getBoolean("railRight", false)
    }

    private fun save(c: Context) {
        sp(c).edit()
            .putString("light", lightId).putString("dark", darkId).putString("fixed", fixedId)
            .putBoolean("follow", followSystem).putString("page", pageMode.name)
            .putString("toolbar", toolbar.name).putBoolean("railRight", railOnRight)
            .apply()
    }

    fun active(systemDark: Boolean): AppTheme =
        Themes.byId(if (followSystem) (if (systemDark) darkId else lightId) else fixedId)

    /** Picking a theme also makes it the day (light) or night (dark/OLED) half of the system pairing. */
    fun pick(c: Context, t: AppTheme) {
        if (t.mode == ThemeMode.LIGHT) lightId = t.id else darkId = t.id
        fixedId = t.id
        save(c)
    }

    fun setFollow(c: Context, v: Boolean) { followSystem = v; save(c) }
    fun setPage(c: Context, m: PageMode) { pageMode = m; save(c) }
    fun setToolbar(c: Context, s: ToolbarStyle) { toolbar = s; save(c) }
    fun flipRail(c: Context) { railOnRight = !railOnRight; save(c) }
}

/** How pages are tinted for a theme + page colour setting; null = normal white rendering. */
fun pageTintFor(theme: AppTheme, mode: PageMode): PageTint? = when (mode) {
    PageMode.WHITE -> null
    PageMode.BLACK -> PageTint(0xFF000000.toInt(), 0xFFE2E2E2.toInt())
    PageMode.AUTO -> if (theme.mode == ThemeMode.LIGHT) null else PageTint(theme.page.toArgb(), theme.pageText.toArgb())
}

/** The page colour a mini preview should show. */
fun pagePreviewColors(theme: AppTheme, mode: PageMode): Pair<Color, Color> = when (mode) {
    PageMode.WHITE -> Color.White to Color(0xFF2A2A2A)
    PageMode.BLACK -> Color.Black to Color(0xFFE2E2E2)
    PageMode.AUTO -> theme.page to theme.pageText
}

val LocalAppTheme = staticCompositionLocalOf { Themes.all[0] }

private fun AppTheme.colorScheme(): ColorScheme {
    val solidSheet = sheet.copy(alpha = 1f)
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = soft,
        onPrimaryContainer = onSoft,
        secondary = bookmark,
        onSecondary = if (isDark) Color(0xFF3A0B00) else Color.White,
        secondaryContainer = soft,
        onSecondaryContainer = onSoft,
        background = solidSheet,
        onBackground = text,
        surface = solidSheet,
        onSurface = text,
        surfaceVariant = field.compositeOver(solidSheet),
        onSurfaceVariant = muted,
        surfaceContainerLowest = solidSheet,
        surfaceContainerLow = solidSheet,
        surfaceContainer = solidSheet,
        surfaceContainerHigh = field.compositeOver(solidSheet),
        surfaceContainerHighest = field.compositeOver(field.compositeOver(solidSheet)),
        inverseSurface = text,
        inverseOnSurface = solidSheet,
        outline = muted,
        outlineVariant = line.compositeOver(solidSheet),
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
        MaterialTheme(colorScheme = theme.colorScheme(), content = content)
    }
}

// ====================================================================== gradient + stars

private class Star(val x: Float, val y: Float, val size: Float, val alpha: Float, val color: Color, val sparkle: Boolean)

private fun makeStars(theme: AppTheme, count: Int, big: Boolean): List<Star> {
    val r = Random(theme.id.hashCode())
    return List(count) { i ->
        val sparkle = r.nextFloat() < 0.3f
        val size = if (sparkle) (if (big) 7f + r.nextFloat() * 9f else 5f + r.nextFloat() * 5f)
        else (if (big) 2f + r.nextFloat() * 3f else 1.5f + r.nextFloat() * 2f)
        Star(
            x = r.nextFloat() * 0.97f, y = r.nextFloat() * 0.97f, size = size,
            alpha = (0.28f + r.nextFloat() * 0.4f) * theme.starDim,
            color = theme.stars[i % theme.stars.size], sparkle = sparkle,
        )
    }
}

/**
 * The theme's backdrop: a soft diagonal gradient (or pure black for OLED) with a sparse scatter of
 * small dots and four-point sparkles. [mini] draws fewer, smaller stars for theme previews.
 */
@Composable
fun ThemedBackground(theme: AppTheme, modifier: Modifier = Modifier.fillMaxSize(), mini: Boolean = false) {
    val stars = remember(theme.id, mini) { makeStars(theme, if (mini) 9 else 40, !mini) }
    Canvas(modifier) {
        if (theme.gradient.isEmpty()) {
            drawRect(Color.Black)
        } else {
            drawRect(Brush.linearGradient(theme.gradient, start = Offset(0f, 0f), end = Offset(size.width * 0.45f, size.height)))
        }
        val path = Path()
        for (s in stars) {
            val cx = s.x * size.width
            val cy = s.y * size.height
            val rad = s.size.dp.toPx() / 2f
            if (s.sparkle) {
                val k = rad * 0.12f
                path.reset()
                path.moveTo(cx, cy - rad)
                path.cubicTo(cx + k, cy - k, cx + k, cy - k, cx + rad, cy)
                path.cubicTo(cx + k, cy + k, cx + k, cy + k, cx, cy + rad)
                path.cubicTo(cx - k, cy + k, cx - k, cy + k, cx - rad, cy)
                path.cubicTo(cx - k, cy - k, cx - k, cy - k, cx, cy - rad)
                path.close()
                drawPath(path, s.color.copy(alpha = s.alpha))
            } else {
                drawCircle(s.color.copy(alpha = s.alpha), rad, Offset(cx, cy))
            }
        }
    }
}

