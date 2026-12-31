package app.margin.reader

import app.margin.reader.data.*
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuotesTest {
    private fun Rich.show() = joinToString("") { if (it.second) "_${it.first}_" else it.first }
    private fun src(kind: SourceKind, vararg v: Pair<SourceField, String>) = SourceInfo(kind, v.associate { it.first.key to it.second })
    private val thoreau = src(SourceKind.ARTICLE, SourceField.AUTHORS to "Thoreau, Henry David", SourceField.YEAR to "1862", SourceField.TITLE to "Walking",
        SourceField.CONTAINER to "The Atlantic Monthly", SourceField.VOLUME to "9", SourceField.ISSUE to "56", SourceField.PAGES to "657-674").copy(starts = listOf(PageStart(1, 657)))
    private val larsen = src(SourceKind.CHAPTER, SourceField.AUTHORS to "Larsen, Kristine", SourceField.YEAR to "2017", SourceField.TITLE to "Medieval Organicism or Modern Feminist Science?",
        SourceField.CONTAINER to "Tolkien and Alterity", SourceField.EDITORS to "Vacarro, Christopher; Kisor, Yvette", SourceField.PUBLISHER to "Palgrave Macmillan", SourceField.PAGES to "95-108")
    private val book = src(SourceKind.BOOK, SourceField.AUTHORS to "Porter, Lynnette", SourceField.YEAR to "2005", SourceField.TITLE to "Unsung Heroes", SourceField.PUBLISHER to "Bloomsbury")

    @Test fun pages() {
        assertEquals("657", thoreau.printed(1, false, false))
        assertEquals("660", thoreau.printed(4, false, false))
        val cover = thoreau.copy(starts = listOf(PageStart(3, 145), PageStart(10, 201)))
        assertNull(cover.printed(2)); assertEquals("", cover.printed(2, false, false))
        assertEquals(145, cover.printed(3)); assertEquals(151, cover.printed(9)); assertEquals(203, cover.printed(12))
        val two = thoreau.copy(starts = listOf(PageStart(1, 20)), twoUp = true)
        assertEquals("20", two.printed(1, false, false)); assertEquals("21", two.printed(1, true, true))
        assertEquals("20-21", two.printed(1, false, true)); assertEquals("24", two.printed(3, false, false))
        assertEquals("5", SourceInfo().printed(5, false, false))
    }

    @Test fun entries() {
        assertEquals("Thoreau, Henry David. “Walking.” _The Atlantic Monthly_, vol. 9, no. 56, 1862, pp. 657–74.", Citations.entry(thoreau, CiteStyle.MLA).show())
        assertEquals("Thoreau, H. D. (1862). Walking. _The Atlantic Monthly_, _9_(56), 657–674.", Citations.entry(thoreau, CiteStyle.APA).show())
        assertEquals("Thoreau, Henry David. 1862. “Walking.” _The Atlantic Monthly_ 9 (56): 657–674.", Citations.entry(thoreau, CiteStyle.CHICAGO).show())
        assertEquals("Larsen, Kristine. “Medieval Organicism or Modern Feminist Science?” _Tolkien and Alterity_, edited by Christopher Vacarro and Yvette Kisor, Palgrave Macmillan, 2017, pp. 95–108.", Citations.entry(larsen, CiteStyle.MLA).show())
        assertEquals("Larsen, K. (2017). Medieval Organicism or Modern Feminist Science? In C. Vacarro & Y. Kisor (Eds.), _Tolkien and Alterity_ (pp. 95–108). Palgrave Macmillan.", Citations.entry(larsen, CiteStyle.APA).show())
        assertEquals("Larsen, Kristine. 2017. “Medieval Organicism or Modern Feminist Science?” In _Tolkien and Alterity_, edited by Christopher Vacarro and Yvette Kisor, 95–108. Palgrave Macmillan.", Citations.entry(larsen, CiteStyle.CHICAGO).show())
        assertEquals("Porter, Lynnette. _Unsung Heroes_. Bloomsbury, 2005.", Citations.entry(book, CiteStyle.MLA).show())
        assertEquals("Porter, L. (2005). _Unsung Heroes_. Bloomsbury.", Citations.entry(book, CiteStyle.APA).show())
        assertEquals("Porter, Lynnette. 2005. _Unsung Heroes_. Bloomsbury.", Citations.entry(book, CiteStyle.CHICAGO).show())
        assertEquals("My _own_ one", Citations.entry(book.copy(custom = "My *own* one"), CiteStyle.MLA).show())
        assertTrue(Citations.entry(SourceInfo(), CiteStyle.MLA).isEmpty())
        // Half-filled forms must not leave stray marks
        for (k in SourceKind.entries) for (st in CiteStyle.entries) for (f in k.fields) {
            val t = Citations.entry(src(k, SourceField.TITLE to "T", f to "2001"), st).plain
            assertFalse("$k $st $f: $t", t.contains("  ") || t.contains("..") || t.contains(", ,") || t.startsWith(" "))
        }
    }

    @Test fun inText() {
        fun c(s: SourceInfo, p: String, st: CiteStyle) = Citations.inText(s, p, st).show()
        assertEquals("(Thoreau 657)", c(thoreau, "657", CiteStyle.MLA))
        assertEquals("(Thoreau, 1862, p. 657)", c(thoreau, "657", CiteStyle.APA))
        assertEquals("(Thoreau 1862, 657)", c(thoreau, "657", CiteStyle.CHICAGO))
        assertEquals("(Thoreau 657–58)", c(thoreau, "657-658", CiteStyle.MLA))
        assertEquals("(Thoreau, 1862, pp. 657–658)", c(thoreau, "657-658", CiteStyle.APA))
        assertEquals("(Thoreau)", c(thoreau, "", CiteStyle.MLA))
        assertEquals("(_Unsung Heroes_ 4)", c(src(SourceKind.BOOK, SourceField.TITLE to "Unsung Heroes"), "4", CiteStyle.MLA))
        assertEquals("(“Walking” 4)", c(src(SourceKind.ARTICLE, SourceField.TITLE to "Walking"), "4", CiteStyle.MLA))
        assertEquals("(Vacarro & Kisor, 2017)", c(src(SourceKind.BOOK, SourceField.EDITORS to "Vacarro, C; Kisor, Y", SourceField.TITLE to "T", SourceField.YEAR to "2017"), "", CiteStyle.APA))
    }

    /** What the app writes it can also read back. */
    @Test fun parseRoundTrip() {
        for (s in listOf(thoreau, larsen, book)) for (st in CiteStyle.entries) {
            val text = Citations.entry(s, st).plain
            val p = Citations.parse(text) ?: error("not read: $text")
            assertEquals(text, s.kind, p.kind)
            for (f in s.kind.fields) {
                if (st == CiteStyle.APA && (f == SourceField.AUTHORS || f == SourceField.EDITORS)) assertEquals(text, s[f].substringBefore(','), p[f].substringBefore(','))
                else assertEquals("$text / $f", s[f].trimEnd('?'), p[f].trimEnd('?'))
            }
        }
    }

    @Test fun parseOthers() {
        val b = Citations.parse("@article{x, author={Thoreau, Henry David and Lee, Ann}, title={{W}alking}, journal={Atlantic}, year=1862, volume={9}, pages={657--674}}")!!
        assertEquals("Thoreau, Henry David; Lee, Ann", b[SourceField.AUTHORS]); assertEquals("Walking", b[SourceField.TITLE]); assertEquals("657-674", b[SourceField.PAGES])
        val r = Citations.parse("TY  - JOUR\nAU  - Thoreau, Henry David\nTI  - Walking\nJO  - Atlantic\nPY  - 1862\nSP  - 657\nEP  - 674\nER  - ")!!
        assertEquals("657-674", r[SourceField.PAGES]); assertEquals("1862", r[SourceField.YEAR])
        val m = Citations.parse("Vacarro, Christopher, and Yvette Kisor, editors. Tolkien and Alterity. Palgrave Macmillan, 2017.")!!
        assertEquals("Vacarro, Christopher; Kisor, Yvette", m[SourceField.EDITORS]); assertEquals("Tolkien and Alterity", m[SourceField.TITLE])
        val a = Citations.parse("Smith, J. A., & Lee, B. (2019). On walking. Journal of Paths, 12(3), 45–67. https://doi.org/10.1/x")!!
        assertEquals("Smith, J. A.; Lee, B.", a[SourceField.AUTHORS]); assertEquals("https://doi.org/10.1/x", a[SourceField.URL]); assertEquals("3", a[SourceField.ISSUE])
        assertNull(Citations.parse("hello"))
    }

    /** Passages saved with only a category or a note, also by older versions, carry a citation too. */
    @Test fun everyPassageIsAQuote() {
        val old = TextHighlight.fromJson(JSONObject("""{"id":"o","page":1,"text":"every walk is a sort of crusade","color":1,"quads":[60,0,90,0,60,9,90,9]}"""))
        assertNull(old.startsRight)
        assertEquals("(Thoreau 658)", Citations.inText(thoreau, old.printedPage(thoreau), CiteStyle.MLA).show())
        // On a double page the right half counts once it is measured, and the result is kept
        val two = thoreau.copy(twoUp = true)
        assertEquals("659", old.printedPage(two))
        val kept = TextHighlight.fromJson(JSONObject(old.withSides(0f, 100f).copy(quotePage = "").toJson().toString()))
        assertEquals("660", kept.printedPage(two))
        assertEquals("12", TextHighlight.fromJson(JSONObject(old.copy(quotePage = "12").toJson().toString())).printedPage(two))
    }

    @Test fun dividedWords() {
        assertEquals("the transformation of pre- and post-war", QuotesFile.joinDivided("the transfor- mation of pre- and post-war"))
    }

    @Test fun storedAndExported() {
        val back = SourceInfo.fromJson(JSONObject(thoreau.copy(twoUp = true).toJson().toString()))
        assertEquals(thoreau.copy(twoUp = true), back)
        val h = TextHighlight("q1", 3, listOf(FloatArray(8)), "a transfor- mation", 1).withSides(0f, 100f)
        val h2 = TextHighlight.fromJson(JSONObject(h.toJson().toString()))
        assertEquals(false, h2.startsRight); assertEquals("660", h2.printedPage(thoreau)); assertEquals("a transformation", h2.quoted)
        assertEquals("12", h2.copy(quotePage = "12").printedPage(thoreau))
        val o = JSONObject(QuotesFile.json(listOf(QuotesFile.Book("b", "File", thoreau, listOf(QuoteItem("q1", "x", "660", 4, "Exam", "n", 5L)))), CiteStyle.MLA, notes = false, categories = true))
        assertEquals("truescribe-quotes", o.getString("format"))
        assertEquals("Walking", o.getJSONArray("sources").getJSONObject(0).getString("title"))
        val q = o.getJSONArray("quotes").getJSONObject(0)
        assertEquals("660", q.getString("page")); assertEquals("Exam", q.getString("category")); assertFalse(q.has("note"))
    }
}
