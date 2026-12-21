package app.margin.reader.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** Strong colours that stand out against the pastel themes. Two pages in the colour picker. */
object Palette {
    val page1 = listOf(0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF00C7BE, 0xFF0A84FF, 0xFF3D5AFE, 0xFFAF52DE, 0xFF1B1B1F)
        .map { it.toInt() }
    val page2 = listOf(0xFFFF2D55, 0xFFB3261E, 0xFFA2845E, 0xFF2E7D32, 0xFF006064, 0xFF0D2A6B, 0xFF6A1B9A, 0xFF8E8E93, 0xFFFFFFFF)
        .map { it.toInt() }
    val all = page1 + page2

    /** The old pastel colours and the strong colour that replaces each. */
    private val fromPastel = mapOf(
        0xFFD54F to 0xFFCC00, 0x9CE37D to 0x34C759, 0xFF8FB1 to 0xFF2D55, 0x7FC8F8 to 0x0A84FF,
        0xFFB74D to 0xFF9500, 0xC5A3FF to 0xAF52DE, 0x80CBC4 to 0x00C7BE, 0xB0BEC5 to 0x8E8E93,
    )

    /** A pastel from an older version becomes its strong twin; everything else stays as it is. */
    fun vivid(c: Int): Int = fromPastel[c and 0xFFFFFF]?.let { (c and 0xFF000000.toInt()) or it } ?: c

    fun sameColour(a: Int, b: Int) = (vivid(a) and 0xFFFFFF) == (vivid(b) and 0xFFFFFF)
}

/** A note category: a highlight colour with a name you choose, e.g. "Exam" or "Look up later". */
data class Category(val color: Int, val name: String)

object Categories {
    var list by mutableStateOf<List<Category>>(emptyList())
        private set

    private val defaults = listOf(
        Category(0xFFFFCC00.toInt(), "Important"),
        Category(0xFF34C759.toInt(), "Key idea"),
        Category(0xFF0A84FF.toInt(), "Question"),
    )

    fun init(c: Context) {
        val raw = c.getSharedPreferences("margin", Context.MODE_PRIVATE).getString("categories", null)
        list = raw?.let { parse(it) } ?: run {
            // First run with categories: keep any names given to text-marker presets before.
            val presets = Prefs.loadTools(c).textPresets
            val named = presets.filter { it.name.isNotBlank() }.map { Category(Palette.vivid(it.color), it.name) }
            (named.ifEmpty { defaults }).distinctBy { it.color and 0xFFFFFF }
        }
    }

    private fun parse(raw: String): List<Category>? = try {
        val a = JSONArray(raw)
        (0 until a.length()).map { i -> a.getJSONObject(i).let { Category(it.getInt("c"), it.getString("n")) } }
    } catch (e: Exception) { null }

    fun save(c: Context, newList: List<Category>) {
        list = newList.filter { it.name.isNotBlank() }.distinctBy { it.color and 0xFFFFFF }
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("c", it.color).put("n", it.name.trim())) }
        c.getSharedPreferences("margin", Context.MODE_PRIVATE).edit().putString("categories", a.toString()).apply()
    }

    fun forColour(color: Int): Category? = list.firstOrNull { Palette.sameColour(it.color, color) }
    fun nameFor(color: Int): String = forColour(color)?.name ?: ""

    /** A strong colour no category uses yet, for a new one. */
    fun freeColour(): Int = Palette.all.firstOrNull { c -> c != 0xFFFFFFFF.toInt() && c != 0xFF1B1B1F.toInt() && list.none { Palette.sameColour(it.color, c) } }
        ?: Palette.page1.first()
}
