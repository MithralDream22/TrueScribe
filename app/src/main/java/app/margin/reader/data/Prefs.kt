package app.margin.reader.data

import android.content.Context
import app.margin.reader.reader.Preset
import app.margin.reader.reader.ToolConfig

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("margin", Context.MODE_PRIVATE)

    private fun encode(list: List<Preset>) = list.joinToString("|") { "${it.color},${it.width}" }

    private fun decode(str: String?, fallback: List<Preset>): List<Preset> {
        if (str.isNullOrBlank()) return fallback
        return try {
            val parsed = str.split("|").map { part ->
                val (c, w) = part.split(",")
                Preset(c.toInt(), w.toFloat())
            }
            if (parsed.size == fallback.size) parsed else fallback
        } catch (e: Exception) { fallback }
    }

    fun loadTools(c: Context): ToolConfig {
        val p = sp(c)
        val d = ToolConfig()
        return ToolConfig(
            tool = ToolKind.of(p.getInt("tool", d.tool.code)),
            penPresets = decode(p.getString("penPresets", null), ToolConfig.DEFAULT_PEN),
            penIndex = p.getInt("penIndex", 0).coerceIn(0, 2),
            hlPresets = decode(p.getString("hlPresets", null), ToolConfig.DEFAULT_HL),
            hlIndex = p.getInt("hlIndex", 0).coerceIn(0, 2),
            textPresets = decode(p.getString("textPresets", null), ToolConfig.DEFAULT_TEXT),
            textIndex = p.getInt("textIndex", 0).coerceIn(0, 2),
            penStraight = p.getBoolean("penStraight", d.penStraight),
            hlStraight = p.getBoolean("hlStraight", d.hlStraight),
            snap90 = p.getBoolean("snap90", d.snap90),
            fingerDraws = p.getBoolean("fingerDraws", d.fingerDraws),
        )
    }

    fun saveTools(c: Context, t: ToolConfig) {
        sp(c).edit()
            .putInt("tool", t.tool.code)
            .putString("penPresets", encode(t.penPresets)).putInt("penIndex", t.penIndex)
            .putString("hlPresets", encode(t.hlPresets)).putInt("hlIndex", t.hlIndex)
            .putString("textPresets", encode(t.textPresets)).putInt("textIndex", t.textIndex)
            .putBoolean("penStraight", t.penStraight).putBoolean("hlStraight", t.hlStraight)
            .putBoolean("snap90", t.snap90).putBoolean("fingerDraws", t.fingerDraws)
            .apply()
    }

    fun darkPages(c: Context) = sp(c).getBoolean("darkPages", false)
    fun setDarkPages(c: Context, v: Boolean) = sp(c).edit().putBoolean("darkPages", v).apply()

    fun volumeKeys(c: Context) = sp(c).getBoolean("volumeKeys", true)
    fun setVolumeKeys(c: Context, v: Boolean) = sp(c).edit().putBoolean("volumeKeys", v).apply()

    fun libraryGrid(c: Context) = sp(c).getBoolean("libraryGrid", true)
    fun setLibraryGrid(c: Context, v: Boolean) = sp(c).edit().putBoolean("libraryGrid", v).apply()

    fun librarySort(c: Context) = sp(c).getString("librarySort", "RECENT") ?: "RECENT"
    fun setLibrarySort(c: Context, v: String) = sp(c).edit().putString("librarySort", v).apply()
}
