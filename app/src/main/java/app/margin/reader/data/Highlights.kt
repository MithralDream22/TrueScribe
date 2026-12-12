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
) {
    val hasNote: Boolean get() = note.isNotBlank()

    /** Top of the first quad, for sorting in reading order. */
    val top: Float get() = quads.firstOrNull()?.let { minOf(it[1], it[3]) } ?: 0f

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("page", page); put("text", text); put("color", color); put("note", note)
        put("createdAt", createdAt); put("updatedAt", updatedAt); put("mark", mark); put("em", em.toDouble())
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
