package app.margin.reader.data

import org.json.JSONArray
import org.json.JSONObject

/** Formatted text: pieces with a flag for italics. */
typealias Rich = List<Pair<String, Boolean>>

val Rich.plain: String get() = joinToString("") { it.first }

enum class CiteStyle(val label: String) { MLA("MLA 9"), APA("APA 7"), CHICAGO("Chicago") }

/** What the document is; decides which details are asked for. The keys are those of CleanOffice's source list. */
enum class SourceKind(val key: String, val label: String, val fields: List<SourceField>) {
    ARTICLE("article", "Journal article", listOf(SourceField.AUTHORS, SourceField.YEAR, SourceField.TITLE, SourceField.CONTAINER, SourceField.VOLUME, SourceField.ISSUE, SourceField.PAGES, SourceField.URL, SourceField.ACCESSED)),
    CHAPTER("chapter", "Text in a collection", listOf(SourceField.AUTHORS, SourceField.YEAR, SourceField.TITLE, SourceField.CONTAINER, SourceField.EDITORS, SourceField.PUBLISHER, SourceField.PAGES)),
    BOOK("book", "Book", listOf(SourceField.AUTHORS, SourceField.YEAR, SourceField.TITLE, SourceField.EDITORS, SourceField.EDITION, SourceField.PUBLISHER)),
    WEB("web", "Website", listOf(SourceField.AUTHORS, SourceField.DATE, SourceField.TITLE, SourceField.CONTAINER, SourceField.URL, SourceField.ACCESSED));

    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } ?: ARTICLE }
}

enum class SourceField(val key: String, val label: String, val hint: String = "") {
    AUTHORS("authors", "Author", "Surname, First name; Surname, First name"),
    EDITORS("editors", "Editors", "Surname, First name; Surname, First name"),
    TITLE("title", "Title"),
    CONTAINER("container", "Published in"),
    PUBLISHER("publisher", "Publisher"),
    YEAR("year", "Year"),
    DATE("date", "Date", "2024-07-29"),
    EDITION("edition", "Edition"),
    VOLUME("volume", "Volume"),
    ISSUE("issue", "Number"),
    PAGES("pages", "Pages in print", "657-674"),
    URL("url", "Web address"),
    ACCESSED("accessed", "Accessed on", "2024-07-29"),
}

/** From this page of the file on, the printed page numbers count up from [print]. Both start at 1. */
data class PageStart(val pdf: Int, val print: Int)

/** The source a document stands for: the details of its citation and how its pages are numbered in print. */
data class SourceInfo(
    val kind: SourceKind = SourceKind.ARTICLE,
    val values: Map<String, String> = emptyMap(),
    /** A citation taken over word for word; replaces the generated one when set. */
    val custom: String = "",
    val starts: List<PageStart> = emptyList(),
    /** Every page of the file shows two printed pages side by side. */
    val twoUp: Boolean = false,
) {
    operator fun get(f: SourceField): String = values[f.key].orEmpty().trim()
    fun with(f: SourceField, v: String) = copy(values = if (v.isEmpty()) values - f.key else values + (f.key to v))

    /** Enough to name the source in the text. */
    val named: Boolean get() = this[SourceField.TITLE].isNotEmpty() || this[SourceField.AUTHORS].isNotEmpty()

    /**
     * Printed page of [pdfPage] (counted from 1). [right] picks the right half when two pages share one.
     * Without a starting point the file's own count is used; pages before the first one have no number.
     */
    fun printed(pdfPage: Int, right: Boolean = false): Int? {
        val side = if (twoUp && right) 1 else 0
        val per = if (twoUp) 2 else 1
        if (starts.isEmpty()) return (pdfPage - 1) * per + 1 + side
        val s = starts.filter { it.pdf <= pdfPage }.maxByOrNull { it.pdf } ?: return null
        return s.print + (pdfPage - s.pdf) * per + side
    }

    /** "657", or "657-658" when a passage runs across both halves of a double page. Empty when there is no number. */
    fun printed(pdfPage: Int, firstRight: Boolean, lastRight: Boolean): String {
        val a = printed(pdfPage, firstRight) ?: return ""
        val b = printed(pdfPage, lastRight) ?: return "$a"
        return if (b > a) "$a-$b" else "$a"
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("kind", kind.key); put("custom", custom); put("twoUp", twoUp)
        put("values", JSONObject().apply { values.forEach { (k, v) -> put(k, v) } })
        put("starts", JSONArray().apply { starts.forEach { put(JSONObject().put("pdf", it.pdf).put("print", it.print)) } })
    }

    companion object {
        fun fromJson(o: JSONObject): SourceInfo {
            val v = o.optJSONObject("values") ?: JSONObject()
            val s = o.optJSONArray("starts") ?: JSONArray()
            return SourceInfo(
                kind = SourceKind.of(o.optString("kind")),
                values = v.keys().asSequence().associateWith { v.optString(it) },
                custom = o.optString("custom"),
                starts = (0 until s.length()).map { i -> s.getJSONObject(i).let { PageStart(it.optInt("pdf", 1), it.optInt("print", 1)) } },
                twoUp = o.optBoolean("twoUp"),
            )
        }
    }
}

/** Writes the base citation and the reference behind each quotation. */
object Citations {
    private data class Name(val family: String, val given: String)

    private fun names(v: String): List<Name> = v.split(';').map { it.trim() }.filter { it.isNotEmpty() }.map { n ->
        val i = n.indexOf(',')
        if (i >= 0) Name(n.take(i).trim(), n.substring(i + 1).trim())
        else n.lastIndexOf(' ').let { k -> if (k > 0) Name(n.substring(k + 1), n.take(k).trim()) else Name(n, "") }
    }
    private fun inverted(n: Name) = if (n.given.isEmpty()) n.family else "${n.family}, ${n.given}"
    private fun natural(n: Name) = if (n.given.isEmpty()) n.family else "${n.given} ${n.family}"
    private fun initials(n: Name) = n.given.split(' ').filter { it.isNotEmpty() }
        .joinToString(" ") { w -> if (w.contains('.')) w else w.split('-').filter { it.isNotEmpty() }.joinToString("-") { "${it.first().uppercase()}." } }
    private fun apaName(n: Name) = if (n.given.isEmpty()) n.family else "${n.family}, ${initials(n)}"
    private fun apaNatural(n: Name) = if (n.given.isEmpty()) n.family else "${initials(n)} ${n.family}"

    fun pages(s: String) = s.trim().replace(Regex("(?<=\\d)\\s*(?:--?|–|—)\\s*(?=\\d)"), "–")
    /** MLA shortens the second number: 657–74. */
    private fun mlaPages(s: String) = pages(s).replace(Regex("(?<!\\d)(\\d{3,})–(\\d{3,})(?!\\d)")) { m ->
        val (a, b) = m.destructured
        if (a.length == b.length && a.dropLast(2) == b.dropLast(2) && b.toInt() > a.toInt()) "$a–${b.takeLast(2)}" else m.value
    }
    private fun ordinal(e: String) = e.trim()
    private fun link(u: String) = u.trim().replace(Regex("^https?://(www\\.)?"), "")
    private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    private fun date(s: String): String {
        val m = Regex("(\\d{4})-(\\d{1,2})-(\\d{1,2})").matchEntire(s.trim()) ?: return s.trim()
        val month = MONTHS.getOrNull(m.groupValues[2].toInt() - 1) ?: return s.trim()
        return "${m.groupValues[3].toInt()} $month ${m.groupValues[1]}"
    }
    private fun year(s: SourceInfo) = s[SourceField.YEAR].ifEmpty { Regex("\\d{4}").find(s[SourceField.DATE])?.value.orEmpty() }

    private class Out {
        val parts = ArrayList<Pair<String, Boolean>>()
        fun add(t: String, italic: Boolean = false) { if (t.isNotEmpty()) parts += t to italic }
        /** A full stop, unless the text already ends with a closing mark. */
        fun stop() { if (parts.isNotEmpty() && !Regex("[.!?][”’]*$").containsMatchIn(parts.plain)) add(".") }
        fun sentence(t: String, italic: Boolean = false) { if (t.isEmpty()) return; if (parts.isNotEmpty()) add(" "); add(t, italic); stop() }
    }
    private fun closed(t: String) = if (Regex("[.!?]$").containsMatchIn(t)) t else "$t."

    /** The whole entry as it stands in a list of works. */
    fun entry(s: SourceInfo, style: CiteStyle): Rich {
        if (s.custom.isNotBlank()) return s.custom.trim().split('*').mapIndexed { i, t -> t to (i % 2 == 1) }.filter { it.first.isNotEmpty() }
        if (!s.named) return emptyList()
        return when (style) { CiteStyle.MLA -> mla(s); CiteStyle.APA -> apa(s); CiteStyle.CHICAGO -> chicago(s) }
    }

    private fun lead(list: List<Name>): String = when (list.size) {
        0 -> ""
        1 -> inverted(list[0])
        2 -> "${inverted(list[0])}, and ${natural(list[1])}"
        else -> "${inverted(list[0])}, et al."
    }
    private fun run(list: List<Name>): String = when (list.size) {
        0 -> ""
        1 -> natural(list[0])
        2 -> "${natural(list[0])} and ${natural(list[1])}"
        else -> "${natural(list[0])} et al."
    }

    private fun mla(s: SourceInfo): Rich = Out().apply {
        val a = names(s[SourceField.AUTHORS]); val e = names(s[SourceField.EDITORS])
        val title = s[SourceField.TITLE]
        if (a.isNotEmpty()) sentence(lead(a))
        else if (s.kind == SourceKind.BOOK && e.isNotEmpty()) sentence(lead(e) + if (e.size > 1) ", editors" else ", editor")
        val pp = mlaPages(s[SourceField.PAGES]).let { if (it.isEmpty()) "" else if (it.contains('–') || it.contains(',')) "pp. $it" else "p. $it" }
        if (s.kind == SourceKind.BOOK) {
            sentence(title, true)
            sentence(listOf(s[SourceField.EDITION], s[SourceField.PUBLISHER], year(s)).filter { it.isNotEmpty() }.joinToString(", "))
            return@apply
        }
        if (title.isNotEmpty()) sentence("“${closed(title)}”")
        val rest = when (s.kind) {
            SourceKind.ARTICLE -> listOf(s[SourceField.VOLUME].pre("vol. "), s[SourceField.ISSUE].pre("no. "), year(s), pp, link(s[SourceField.URL]))
            SourceKind.CHAPTER -> listOf(run(e).pre("edited by "), s[SourceField.PUBLISHER], year(s), pp)
            else -> listOf(date(s[SourceField.DATE]), link(s[SourceField.URL]))
        }.filter { it.isNotEmpty() }.joinToString(", ")
        val c = s[SourceField.CONTAINER]
        if (c.isNotEmpty()) { if (parts.isNotEmpty()) add(" "); add(c, true); if (rest.isNotEmpty()) add(", $rest"); stop() } else sentence(rest)
        if (s[SourceField.ACCESSED].isNotEmpty() && s[SourceField.URL].isNotEmpty()) sentence("Accessed ${date(s[SourceField.ACCESSED])}")
    }.parts.tidy()

    private fun apa(s: SourceInfo): Rich = Out().apply {
        val a = names(s[SourceField.AUTHORS]); val e = names(s[SourceField.EDITORS])
        fun list(l: List<Name>) = when (l.size) { 0 -> ""; 1 -> apaName(l[0]); else -> l.dropLast(1).joinToString(", ") { apaName(it) } + ", & " + apaName(l.last()) }
        val title = s[SourceField.TITLE]
        val y = "(${(if (s.kind == SourceKind.WEB) date(s[SourceField.DATE]) else "").ifEmpty { year(s) }.ifEmpty { "n.d." }})"
        val whole = s.kind == SourceKind.BOOK || s.kind == SourceKind.WEB
        val who = if (a.isNotEmpty()) list(a) else if (s.kind == SourceKind.BOOK && e.isNotEmpty()) list(e) + if (e.size > 1) " (Eds.)" else " (Ed.)" else ""
        if (who.isNotEmpty()) sentence("${closed(who)} $y")
        val ed = if (s.kind == SourceKind.BOOK) s[SourceField.EDITION] else ""
        if (title.isNotEmpty()) {
            if (parts.isNotEmpty()) add(" ")
            add(title, whole); if (ed.isNotEmpty()) add(" (${ordinal(ed)})"); stop()
        }
        if (who.isEmpty()) sentence(y)
        val c = s[SourceField.CONTAINER]; val pp = pages(s[SourceField.PAGES])
        when (s.kind) {
            SourceKind.ARTICLE -> if (c.isNotEmpty()) {
                add(" "); add(c, true)
                if (s[SourceField.VOLUME].isNotEmpty()) { add(", "); add(s[SourceField.VOLUME], true) }
                if (s[SourceField.ISSUE].isNotEmpty()) add(if (s[SourceField.VOLUME].isEmpty()) ", (${s[SourceField.ISSUE]})" else "(${s[SourceField.ISSUE]})")
                if (pp.isNotEmpty()) add(", $pp"); stop()
            }
            SourceKind.CHAPTER -> {
                val eds = when (e.size) { 0 -> ""; 1 -> apaNatural(e[0]) + " (Ed.), "; else -> e.dropLast(1).joinToString(", ") { apaNatural(it) } + " & " + apaNatural(e.last()) + " (Eds.), " }
                if (c.isNotEmpty()) { add(" In $eds"); add(c, true); if (pp.isNotEmpty()) add(" (pp. $pp)"); stop() }
                sentence(s[SourceField.PUBLISHER])
            }
            SourceKind.BOOK -> sentence(s[SourceField.PUBLISHER])
            SourceKind.WEB -> sentence(c)
        }
        if (s[SourceField.URL].isNotEmpty()) add(" ${s[SourceField.URL]}")
    }.parts.tidy()

    private fun chicago(s: SourceInfo): Rich = Out().apply {
        val a = names(s[SourceField.AUTHORS]); val e = names(s[SourceField.EDITORS])
        fun list(l: List<Name>) = when (l.size) { 0 -> ""; 1 -> inverted(l[0]); else -> inverted(l[0]) + ", " + l.drop(1).dropLast(1).joinToString("") { natural(it) + ", " } + "and " + natural(l.last()) }
        val title = s[SourceField.TITLE]
        val who = if (a.isNotEmpty()) list(a) else if (s.kind == SourceKind.BOOK && e.isNotEmpty()) list(e) + if (e.size > 1) ", eds" else ", ed" else ""
        val y = year(s).ifEmpty { "n.d." }
        if (who.isNotEmpty()) sentence(who)
        if (who.isNotEmpty()) sentence(y)
        if (s.kind == SourceKind.BOOK) sentence(title, true) else if (title.isNotEmpty()) sentence("“${closed(title)}”")
        if (who.isEmpty()) sentence(y)
        val c = s[SourceField.CONTAINER]; val pp = pages(s[SourceField.PAGES])
        when (s.kind) {
            SourceKind.ARTICLE -> if (c.isNotEmpty()) {
                add(" "); add(c, true)
                add(s[SourceField.VOLUME].pre(" ")); if (s[SourceField.ISSUE].isNotEmpty()) add(" (${s[SourceField.ISSUE]})")
                if (pp.isNotEmpty()) add(": $pp"); stop()
            }
            SourceKind.CHAPTER -> {
                if (c.isNotEmpty()) { add(" In "); add(c, true); if (e.isNotEmpty()) add(", edited by ${run(e)}"); if (pp.isNotEmpty()) add(", $pp"); stop() }
                sentence(s[SourceField.PUBLISHER])
            }
            SourceKind.BOOK -> { sentence(s[SourceField.EDITION]); sentence(s[SourceField.PUBLISHER]) }
            SourceKind.WEB -> { sentence(c, true); if (s[SourceField.DATE].isNotEmpty()) sentence(date(s[SourceField.DATE])) }
        }
        sentence(link(s[SourceField.URL]))
    }.parts.tidy()

    private fun String.pre(p: String) = if (isEmpty()) "" else p + this
    private fun List<Pair<String, Boolean>>.tidy(): Rich {
        val out = ArrayList<Pair<String, Boolean>>()
        for (p in this) { val l = out.lastOrNull(); if (l != null && l.second == p.second) out[out.size - 1] = (l.first + p.first) to p.second else if (p.first.isNotEmpty()) out += p }
        return out
    }

    private fun shortTitle(t: String): String {
        var s = t.replace("*", "").replace(Regex("^(The|An?)\\s+"), "")
        val c = s.indexOfFirst { it in ":.?!" }
        if (c > 2) s = s.take(c)
        val w = s.split(' ')
        return if (w.size <= 5) s else w.take(4).dropLastWhile { it.lowercase() in setOf("the", "a", "an", "of", "in", "on", "to", "and", "or", "for", "by", "with", "from", "as", "at") }.joinToString(" ")
    }

    /** The reference that follows a quotation: (Thoreau 657), (Thoreau, 1862, p. 657) or (Thoreau 1862, 657). */
    fun inText(s: SourceInfo, page: String, style: CiteStyle): Rich {
        val a = names(s[SourceField.AUTHORS]).ifEmpty { if (s.kind == SourceKind.BOOK) names(s[SourceField.EDITORS]) else emptyList() }
        val pp = if (style == CiteStyle.MLA) mlaPages(page) else pages(page)
        val out = Out(); out.add("(")
        if (a.isEmpty()) {
            val t = shortTitle(s[SourceField.TITLE]).ifEmpty { "source missing" }
            if (s[SourceField.TITLE].isEmpty()) out.add(t) else if (s.kind == SourceKind.BOOK) out.add(t, true) else out.add(if (style == CiteStyle.APA) "“$t,”" else "“$t”")
        } else out.add(when {
            a.size == 1 -> a[0].family
            a.size == 2 -> a[0].family + (if (style == CiteStyle.APA) " & " else " and ") + a[1].family
            style == CiteStyle.CHICAGO && a.size == 3 -> "${a[0].family}, ${a[1].family}, and ${a[2].family}"
            else -> a[0].family + " et al."
        })
        val y = year(s).ifEmpty { "n.d." }
        when (style) {
            CiteStyle.MLA -> if (pp.isNotEmpty()) out.add(" $pp")
            CiteStyle.APA -> { out.add(if (a.isEmpty() && s.kind != SourceKind.BOOK && s[SourceField.TITLE].isNotEmpty()) " $y" else ", $y"); if (pp.isNotEmpty()) out.add(if (pp.contains('–')) ", pp. $pp" else ", p. $pp") }
            CiteStyle.CHICAGO -> { out.add(" $y"); if (pp.isNotEmpty()) out.add(", $pp") }
        }
        out.add(")")
        return out.parts.tidy()
    }

    // ------------------------------------------------------------------ a citation from elsewhere

    /** Reads a pasted citation (MLA, APA, Chicago, BibTeX or RIS) into the fields as well as it can. Null when nothing was recognised. */
    fun parse(raw: String): SourceInfo? {
        val t = raw.trim().replace(Regex("[ \\t\\u00A0]+"), " ")
        if (t.isEmpty()) return null
        if (Regex("^@\\w+\\s*\\{").containsMatchIn(t)) return bib(t)
        if (Regex("(?m)^TY {1,2}-").containsMatchIn(t)) return ris(t)
        return prose(t.replace(Regex("\\s+"), " "))
    }

    private fun build(kind: SourceKind, vararg v: Pair<SourceField, String?>) =
        SourceInfo(kind, v.mapNotNull { (f, x) -> x?.trim()?.trimEnd(',', ';')?.takeIf { it.isNotEmpty() }?.let { f.key to it } }.toMap())

    private fun bib(t: String): SourceInfo? {
        val kind = Regex("^@(\\w+)").find(t)!!.groupValues[1].lowercase()
        val f = HashMap<String, String>()
        Regex("(\\w+)\\s*=\\s*(?:\\{((?:[^{}]|\\{[^{}]*\\})*)\\}|\"([^\"]*)\"|(\\w+))").findAll(t).forEach { m ->
            f[m.groupValues[1].lowercase()] = (m.groupValues[2] + m.groupValues[3] + m.groupValues[4]).replace(Regex("[{}]"), "").replace(Regex("\\s+"), " ").replace("--", "-").trim()
        }
        if (f["title"] == null) return null
        fun people(k: String) = f[k]?.split(Regex("\\s+and\\s+"))?.joinToString("; ")
        val k = when (kind) { "article" -> SourceKind.ARTICLE; "incollection", "inbook", "inproceedings" -> SourceKind.CHAPTER; "online", "misc" -> SourceKind.WEB; else -> SourceKind.BOOK }
        return build(k, SourceField.AUTHORS to people("author"), SourceField.EDITORS to people("editor"), SourceField.TITLE to f["title"],
            SourceField.CONTAINER to (f["booktitle"] ?: f["journal"] ?: f["journaltitle"]), SourceField.PUBLISHER to f["publisher"],
            SourceField.YEAR to (f["year"] ?: f["date"]?.take(4)), SourceField.VOLUME to f["volume"], SourceField.ISSUE to (f["number"] ?: f["issue"]),
            SourceField.PAGES to f["pages"], SourceField.EDITION to f["edition"], SourceField.URL to (f["url"] ?: f["doi"]?.let { "doi.org/$it" }), SourceField.ACCESSED to f["urldate"])
    }

    private fun ris(t: String): SourceInfo? {
        val f = HashMap<String, MutableList<String>>()
        t.lines().forEach { l -> Regex("^([A-Z][A-Z0-9]) {1,2}- ?(.*)$").find(l.trim())?.let { m -> if (m.groupValues[2].isNotBlank()) f.getOrPut(m.groupValues[1]) { ArrayList() } += m.groupValues[2].trim() } }
        fun g(vararg k: String) = k.firstNotNullOfOrNull { f[it]?.firstOrNull() }
        val title = g("TI", "T1") ?: return null
        val k = when (g("TY")) { "CHAP", "CPAPER", "CONF" -> SourceKind.CHAPTER; "JOUR", "MGZN", "NEWS", "EJOUR" -> SourceKind.ARTICLE; "ELEC", "BLOG", "WEB" -> SourceKind.WEB; else -> SourceKind.BOOK }
        return build(k, SourceField.AUTHORS to (f["AU"] ?: f["A1"])?.joinToString("; "), SourceField.EDITORS to f["ED"]?.joinToString("; "), SourceField.TITLE to title,
            SourceField.CONTAINER to g("T2", "JO", "JF", "BT"), SourceField.PUBLISHER to g("PB"), SourceField.YEAR to g("PY", "Y1", "DA")?.take(4),
            SourceField.VOLUME to g("VL"), SourceField.ISSUE to g("IS"), SourceField.PAGES to listOfNotNull(g("SP"), g("EP")).distinct().joinToString("-"),
            SourceField.URL to (g("UR") ?: g("DO")?.let { "doi.org/$it" }))
    }

    /** "Thoreau, Henry David, and Ann Lee" or "Smith, J., & Lee, A." -> "Thoreau, Henry David; Lee, Ann" */
    private fun people(s: String): String {
        val v = s.trim().trimEnd('.', ',').replace(Regex(",? et al$"), "").replace(Regex(",? \\(?[Ee]ds?\\.?\\)?$|, editors?$"), "")
        if (v.contains('&') || Regex(",\\s(?:\\p{Lu}\\.[\\s-]?)+(?:,|$)").containsMatchIn(v)) {
            // APA: every name inverted, with initials
            val bits = v.replace("&", ",").split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val out = ArrayList<String>()
            for (b in bits) if (out.isNotEmpty() && !out.last().contains(',') && Regex("^(?:\\p{Lu}\\.?[\\s-]?)+$").matches(b)) out[out.size - 1] = out.last() + ", " + b else out += b
            return out.joinToString("; ") { if (it.endsWith(".") || !it.contains(',')) it else "$it." }
        }
        val m = Regex("^(.*?),? and (.+)$").find(v) ?: return v
        val first = m.groupValues[1].split(", ")
        val list = ArrayList<String>()
        list += first.take(2).joinToString(", ")
        list += first.drop(2)
        list += m.groupValues[2]
        return list.joinToString("; ") { n -> if (n.contains(',')) n.trim() else natural2inverted(n.trim()) }
    }
    private fun natural2inverted(n: String): String { val k = n.lastIndexOf(' '); return if (k < 0) n else "${n.substring(k + 1)}, ${n.take(k)}" }

    private fun prose(t: String): SourceInfo? {
        val url = Regex("(?:https?://|doi\\.org/|www\\.)\\S+").find(t)?.value?.trimEnd('.', ',')
        val accessed = Regex("[Aa]ccessed (?:on )?([^.]+)").find(t)?.groupValues?.get(1)
        var body = t; if (url != null) body = body.replace(url, ""); body = body.replace(Regex("[Aa]ccessed [^.]+\\.?"), "").replace(Regex("(?:doi|DOI):?\\s*$"), "").trim()
        val pagesAt = Regex("(?:\\bpp?\\.\\s*|:\\s*|\\),\\s*|,\\s*)(\\d+\\s*[-–—]\\s*\\d+)").findAll(body).lastOrNull()
        val pages = (pagesAt?.groupValues?.get(1) ?: Regex("\\bp\\.\\s*(\\d+)").find(body)?.groupValues?.get(1))?.replace(Regex("\\s*[-–—]\\s*"), "-")
            ?.let { p -> val (a, b) = (p.split('-') + p).take(2); if (p.contains('-') && b.length < a.length) "$a-${a.dropLast(b.length)}$b" else p }

        // APA: Author, A. (1862). Title. Container, 9(56), 657-674.
        Regex("^(.+?)\\s*\\((\\d{4})[^)]*\\)\\.\\s*(.+)$").find(body)?.let { m ->
            val (who, y, rest) = m.destructured
            val eds = Regex("\\(?[Ee]ds?\\.\\)?\\.?$").containsMatchIn(who.trim())
            val i = Regex("[.?!](?=\\s|$)").find(rest)
            val title = rest.take(i?.range?.first?.let { if (rest[it] == '.') it else it + 1 } ?: rest.length)
            val after = if (i == null) "" else rest.substring(i.range.last + 1).trim()
            Regex("^In (.+?)(?: \\(Eds?\\.\\),)\\s*(.+?)\\s*(?:\\(pp?\\. [^)]*\\))?\\.\\s*(.*)$").find(after)?.let { c ->
                val e = c.groupValues[1].split(Regex(",? & |, ")).joinToString("; ") { natural2inverted(it.trim()) }
                return build(SourceKind.CHAPTER, SourceField.AUTHORS to people(who), SourceField.YEAR to y, SourceField.TITLE to title, SourceField.EDITORS to e,
                    SourceField.CONTAINER to c.groupValues[2], SourceField.PUBLISHER to c.groupValues[3].trimEnd('.'), SourceField.PAGES to pages)
            }
            Regex("^(.+?),\\s*(\\d+)\\s*(?:\\(([^)]+)\\))?").find(after)?.let { c ->
                return build(SourceKind.ARTICLE, SourceField.AUTHORS to people(who), SourceField.YEAR to y, SourceField.TITLE to title, SourceField.CONTAINER to c.groupValues[1],
                    SourceField.VOLUME to c.groupValues[2], SourceField.ISSUE to c.groupValues[3], SourceField.PAGES to pages, SourceField.URL to url)
            }
            return if (url != null && !eds) build(SourceKind.WEB, SourceField.AUTHORS to people(who), SourceField.DATE to y, SourceField.TITLE to title, SourceField.CONTAINER to after.trimEnd('.'), SourceField.URL to url)
            else build(SourceKind.BOOK, (if (eds) SourceField.EDITORS else SourceField.AUTHORS) to people(who), SourceField.YEAR to y,
                SourceField.TITLE to title.replace(Regex("\\s*\\(([^)]*ed\\.)\\)$"), ""), SourceField.EDITION to Regex("\\(([^)]*ed\\.)\\)$").find(title)?.groupValues?.get(1), SourceField.PUBLISHER to after.trimEnd('.'))
        }

        // MLA and Chicago with a title in quotation marks
        Regex("^(.*?)\\s*[“\"](.+?)[”\"](?=[\\s.,]|$)\\.?\\s*(.*)$").find(body)?.let { m ->
            val (lead, titleRaw, rest0) = m.destructured
            var who = lead.trim()
            var y: String? = null
            Regex("\\b(\\d{4})\\.?$").find(who)?.let { y = it.groupValues[1]; who = who.take(it.range.first).trim() }
            val title = titleRaw.trim().trimEnd('.', ',')
            val rest = rest0.trim()
            val year = y ?: Regex("\\b(1[4-9]\\d\\d|20\\d\\d)\\b").findAll(rest.let { r -> if (pagesAt != null) r.replace(pagesAt.value, " ") else r }).lastOrNull()?.value
            val eds = Regex("(?:edited by|[Ee]d\\. by|[Ee]ds?\\.) (.+?)(?=,\\s|\\.\\s|\\.$|$)").find(rest)
            val vol = Regex("\\bvol\\. ?([\\w/]+)").find(rest)?.groupValues?.get(1)
            val no = Regex("\\bno\\. ?([^,.:]+)").find(rest)?.groupValues?.get(1)
            val chi = Regex("^(.+?) (\\d+)(?:,? ?(?:no\\. ?(\\w+)|\\(([^)]+)\\)))").find(rest)
            if (eds != null || rest.startsWith("In ")) {
                val inRest = rest.removePrefix("In ")
                val container = inRest.take(Regex(",\\s*(?:edited by|[Ee]d)|,\\s|\\.\\s").find(inRest)?.range?.first ?: inRest.length)
                val names = eds?.groupValues?.get(1)?.split(Regex(",? and |; "))?.joinToString("; ") { natural2inverted(it.trim()) }
                var tail = if (eds != null) rest.substring(eds.range.last + 1) else inRest.drop(container.length)
                if (pagesAt != null) tail = tail.replace(pagesAt.value, "")
                val pub = tail.replace(Regex("\\bpp?\\.\\s*\\S+"), "").split(Regex("[,.]\\s*")).map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.matches(Regex("[\\d\\s–-]+")) }
                return build(SourceKind.CHAPTER, SourceField.AUTHORS to people(who), SourceField.YEAR to year, SourceField.TITLE to title, SourceField.CONTAINER to container,
                    SourceField.EDITORS to names, SourceField.PUBLISHER to pub, SourceField.PAGES to pages)
            }
            if (vol != null || no != null || chi != null || (pages != null && url == null)) {
                val container = if (chi != null && vol == null) chi.groupValues[1] else rest.take(rest.indexOf(',').let { if (it < 0) rest.length else it })
                return build(SourceKind.ARTICLE, SourceField.AUTHORS to people(who), SourceField.YEAR to year, SourceField.TITLE to title, SourceField.CONTAINER to container,
                    SourceField.VOLUME to (vol ?: chi?.groupValues?.get(2)), SourceField.ISSUE to (if (vol == null && chi != null) chi.groupValues[3] + chi.groupValues[4] else no),
                    SourceField.PAGES to pages, SourceField.URL to url, SourceField.ACCESSED to accessed)
            }
            return build(SourceKind.WEB, SourceField.AUTHORS to people(who), SourceField.DATE to (Regex(",\\s*([^,]*\\d{4})").find(rest)?.groupValues?.get(1) ?: year), SourceField.TITLE to title,
                SourceField.CONTAINER to rest.take(rest.indexOf(',').let { if (it < 0) rest.length else it }).trimEnd('.'), SourceField.URL to url, SourceField.ACCESSED to accessed)
        }

        // Books: "Author. Title. Publisher, Year." and Chicago's "Author. Year. Title. Publisher."
        val bits = body.trimEnd('.').split(Regex("(?<!\\b\\p{Lu})(?<!\\bet al)(?<=[.?!])\\s+")).map { it.trim().trimEnd('.') }.filter { it.isNotEmpty() }
        val year = Regex("\\b(1[4-9]\\d\\d|20\\d\\d)\\b").findAll(body).lastOrNull()?.value
        if (bits.size >= 3 && year != null) {
            val chicago = bits[1].matches(Regex("\\d{4}"))
            val title = if (chicago) bits.getOrElse(2) { "" } else bits[1]
            val pub = bits.last().replace(Regex(",?\\s*\\b$year\\b"), "").substringAfterLast(": ").trim()
            val ed = Regex(", editors?$|, eds?$").containsMatchIn(bits[0])
            return build(SourceKind.BOOK, (if (ed) SourceField.EDITORS else SourceField.AUTHORS) to people(bits[0]), SourceField.YEAR to year, SourceField.TITLE to title,
                SourceField.PUBLISHER to pub.split(", ").last(), SourceField.EDITION to pub.split(", ").dropLast(1).joinToString(", "))
        }
        return null
    }
}

/** One quotation of a document, ready to be listed or exported. */
data class QuoteItem(val id: String, val text: String, val page: String, val pdfPage: Int, val category: String, val note: String, val createdAt: Long, val color: Int = 0)

/** The file CleanOffice reads. Ids stay the same, so a second import adds only what is new. */
object QuotesFile {
    const val FORMAT = "truescribe-quotes"
    const val MIME = "application/octet-stream"   // keeps Android from adding a second file ending

    class Book(val id: String, val title: String, val source: SourceInfo, val quotes: List<QuoteItem>)

    fun json(books: List<Book>, style: CiteStyle, notes: Boolean, categories: Boolean): String {
        val sources = JSONArray(); val quotes = JSONArray()
        for (b in books) {
            sources.put(JSONObject().apply {
                put("id", b.id); put("type", b.source.kind.key); put("file", b.title)
                b.source.kind.fields.forEach { f -> if (b.source[f].isNotEmpty()) put(f.key, b.source[f]) }
                if (!b.source.named) put("title", b.title)
                if (b.source.custom.isNotBlank()) put("custom", b.source.custom.trim())
                put("citation", Citations.entry(b.source, style).plain)
            })
            for (q in b.quotes) quotes.put(JSONObject().apply {
                put("id", q.id); put("source", b.id); put("text", q.text); put("page", q.page); put("pdfPage", q.pdfPage); put("created", q.createdAt)
                if (notes && q.note.isNotBlank()) put("note", q.note)
                if (categories && q.category.isNotBlank()) put("category", q.category)
            })
        }
        return JSONObject().put("format", FORMAT).put("version", 1).put("style", style.name.lowercase()).put("sources", sources).put("quotes", quotes).toString(1)
    }

    fun text(books: List<Book>, style: CiteStyle, notes: Boolean, categories: Boolean, markdown: Boolean): String = buildString {
        for (b in books) {
            val e = Citations.entry(b.source, style).ifEmpty { listOf(b.title to false) }
            append(if (markdown) "## " + e.joinToString("") { if (it.second) "*${it.first}*" else it.first } else e.plain).append("\n\n")
            for (q in b.quotes) {
                val c = Citations.inText(b.source, q.page, style)
                if (markdown) append("> “").append(q.text).append("” ").append(c.joinToString("") { if (it.second) "*${it.first}*" else it.first })
                else append("“").append(q.text).append("” ").append(c.plain)
                append("\n\n")
                val extra = listOfNotNull(q.category.takeIf { categories && it.isNotBlank() }, q.note.takeIf { notes && it.isNotBlank() }).joinToString(": ")
                if (extra.isNotEmpty()) append(extra).append("\n\n")
            }
        }
    }.trimEnd() + "\n"

    private val AND = setOf("and", "or", "to", "nor", "und", "oder", "bis")
    /** Words divided at the end of a line are joined again: "transfor- mation". "pre- and post-war" stays. */
    fun joinDivided(t: String) = t.replace(Regex("(\\p{L}{2,})[-\\u00AD\\u2010] (\\p{Ll}+)")) { m -> if (m.groupValues[2] in AND) m.value else m.groupValues[1] + m.groupValues[2] }
}
