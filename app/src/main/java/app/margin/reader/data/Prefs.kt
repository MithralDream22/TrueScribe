package app.margin.reader.data

import android.content.Context
import app.margin.reader.reader.Preset
import app.margin.reader.reader.ToolConfig

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("margin", Context.MODE_PRIVATE)

    private fun encode(list: List<Preset>) =
        list.joinToString("|") { "${it.color},${it.width}," + java.net.URLEncoder.encode(it.name, "UTF-8") }

    private fun decode(str: String?, fallback: List<Preset>): List<Preset> {
        if (str.isNullOrBlank()) return fallback
        return try {
            val parsed = str.split("|").mapIndexed { i, part ->
                val bits = part.split(",")
                val name = bits.getOrNull(2)?.let { java.net.URLDecoder.decode(it, "UTF-8") } ?: fallback.getOrNull(i)?.name ?: ""
                Preset(bits[0].toInt(), bits[1].toFloat(), name)
            }
            if (parsed.size == fallback.size) parsed else fallback
        } catch (e: Exception) { fallback }
    }

    fun loadTools(c: Context): ToolConfig {
        val p = sp(c)
        val d = ToolConfig()
        return ToolConfig(
            // The text marker is gone: notes and categories now come from selecting text.
            tool = ToolKind.of(p.getInt("tool", d.tool.code)).let { if (it == ToolKind.TEXT_MARKER) ToolKind.SELECT else it },
            penPresets = decode(p.getString("penPresets", null), ToolConfig.DEFAULT_PEN)
                .map { it.copy(width = (Math.round(it.width * 2f) / 2f).coerceIn(0.5f, 6f)) },
            penIndex = p.getInt("penIndex", 0).coerceIn(0, 2),
            hlPresets = decode(p.getString("hlPresets", null), ToolConfig.DEFAULT_HL).map { it.copy(color = Palette.vivid(it.color)) },
            hlIndex = p.getInt("hlIndex", 0).coerceIn(0, 2),
            textPresets = decode(p.getString("textPresets", null), ToolConfig.DEFAULT_TEXT).map { it.copy(color = Palette.vivid(it.color)) },
            textIndex = p.getInt("textIndex", 0).coerceIn(0, 2),
            penStraight = p.getBoolean("penStraight", d.penStraight),
            hlStraight = p.getBoolean("hlStraight", d.hlStraight),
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
            .putBoolean("fingerDraws", t.fingerDraws)
            .apply()
    }


    fun penButtonWheel(c: Context) = sp(c).getBoolean("penButtonWheel", false)
    fun setPenButtonWheel(c: Context, v: Boolean) = sp(c).edit().putBoolean("penButtonWheel", v).apply()

    fun marginBadges(c: Context) = sp(c).getBoolean("marginBadges", true)
    fun setMarginBadges(c: Context, v: Boolean) = sp(c).edit().putBoolean("marginBadges", v).apply()

    fun toolStrip(c: Context) = sp(c).getBoolean("toolStrip", true)
    fun setToolStrip(c: Context, v: Boolean) = sp(c).edit().putBoolean("toolStrip", v).apply()

    fun citeStyle(c: Context) = CiteStyle.entries.firstOrNull { it.name == sp(c).getString("citeStyle", null) } ?: CiteStyle.MLA
    fun setCiteStyle(c: Context, v: CiteStyle) = sp(c).edit().putString("citeStyle", v.name).apply()

    fun volumeKeys(c: Context) = sp(c).getBoolean("volumeKeys", true)
    fun setVolumeKeys(c: Context, v: Boolean) = sp(c).edit().putBoolean("volumeKeys", v).apply()

    fun libraryGrid(c: Context) = sp(c).getBoolean("libraryGrid", true)
    fun setLibraryGrid(c: Context, v: Boolean) = sp(c).edit().putBoolean("libraryGrid", v).apply()

    fun librarySort(c: Context) = sp(c).getString("librarySort", "RECENT") ?: "RECENT"
    fun setLibrarySort(c: Context, v: String) = sp(c).edit().putString("librarySort", v).apply()
}
