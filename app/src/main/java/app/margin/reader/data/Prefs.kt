package app.margin.reader.data

import android.content.Context
import app.margin.reader.reader.ToolConfig

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("margin", Context.MODE_PRIVATE)

    fun loadTools(c: Context): ToolConfig {
        val p = sp(c)
        val d = ToolConfig()
        return ToolConfig(
            tool = ToolKind.of(p.getInt("tool", d.tool.code)),
            penColor = p.getInt("penColor", d.penColor),
            penWidth = p.getFloat("penWidth", d.penWidth),
            hlColor = p.getInt("hlColor", d.hlColor),
            hlWidth = p.getFloat("hlWidth", d.hlWidth),
            penStraight = p.getBoolean("penStraight", d.penStraight),
            hlStraight = p.getBoolean("hlStraight", d.hlStraight),
            snap90 = p.getBoolean("snap90", d.snap90),
            fingerDraws = p.getBoolean("fingerDraws", d.fingerDraws),
        )
    }

    fun saveTools(c: Context, t: ToolConfig) {
        sp(c).edit()
            .putInt("tool", t.tool.code)
            .putInt("penColor", t.penColor).putFloat("penWidth", t.penWidth)
            .putInt("hlColor", t.hlColor).putFloat("hlWidth", t.hlWidth)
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
