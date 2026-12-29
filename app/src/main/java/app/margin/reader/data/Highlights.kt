package app.margin.reader.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * A text-marker highlight on real document text, optionally with a note.
 *
 * [quads] are in page space (8 floats each). For EPUBs, [em] records the font size the quads were
 * measured at and [mark] a MuPDF location, so the highlight can be found again after re-flow.
 * PDFs use em = 0.
 */
data class TextHighlight(
    val id: String,
    val page: Int,
    val quads: List<FloatArray>,
    val text: String,
    val color: Int,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    val mark: Long = -1L,
    val em: Float = 0f,
    /** Marked as a quotation: listed under Quotes with a citation, and exported to CleanOffice. */
    val quote: Boolean = false,
    /** The quotation's wording and printed page, where you changed them by hand. */
    val quoteText: String = "",
    val quotePage: String = "",
    /** On a double page: does the passage begin / end on the right half? */
    val startsRight: Boolean = false,
    val endsRight: Boolean = false,
) {
    /** The wording of the quotation: yours, or the passage with divided words joined again. */
    val quoted: String get() = quoteText.ifBlank { QuotesFile.joinDivided(text) }

    /** The printed page for the citation: yours, or counted from the source's starting page. EPUBs have none of their own. */
    fun printedPage(s: SourceInfo?): String = quotePage.ifBlank { if (em > 0f) "" else (s ?: SourceInfo()).printed(page + 1, startsRight, endsRight) }

    val hasNote: Boolean get() = note.isNotBlank()

    /** Top of the first quad, for sorting in reading order. */
    val top: Float get() = quads.firstOrNull()?.let { minOf(it[1], it[3]) } ?: 0f

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("page", page); put("text", text); put("color", color); put("note", note)
        put("createdAt", createdAt); put("updatedAt", updatedAt); put("mark", mark); put("em", em.toDouble())
        if (quote) { put("quote", true); put("quoteText", quoteText); put("quotePage", quotePage); put("startsRight", startsRight); put("endsRight", endsRight) }
        put("quads", JSONArray().apply { quads.forEach { q -> q.forEach { put(it.toDouble()) } } })
    }

    companion object {
        fun fromJson(o: JSONObject): TextHighlight {
            val flat = o.optJSONArray("quads") ?: JSONArray()
            val quads = (0 until flat.length() / 8).map { k -> FloatArray(8) { i -> flat.getDouble(k * 8 + i).toFloat() } }
            return TextHighlight(
                id = o.getString("id"),
                page = o.optInt("page"),
                quads = quads,
                text = o.optString("text"),
                color = o.optInt("color"),
                note = o.optString("note"),
                createdAt = o.optLong("createdAt"),
                updatedAt = o.optLong("updatedAt"),
                mark = o.optLong("mark", -1L),
                em = o.optDouble("em", 0.0).toFloat(),
                quote = o.optBoolean("quote"),
                quoteText = o.optString("quoteText"),
                quotePage = o.optString("quotePage"),
                startsRight = o.optBoolean("startsRight"),
                endsRight = o.optBoolean("endsRight"),
            )
        }
    }
}

/** Highlights and notes for one document: meta/<id>.notes.json (small, human-readable). */
class HighlightStore(private val file: File) {
    fun load(): List<TextHighlight> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).mapNotNull { i -> try { TextHighlight.fromJson(arr.getJSONObject(i)) } catch (e: Exception) { null } }
        } catch (e: Exception) { emptyList() }
    }

    fun save(list: List<TextHighlight>) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(JSONArray().apply { list.forEach { put(it.toJson()) } }.toString())
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }
}
