package app.pi.ui.genui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GenUiParserTest {

    private inline fun <reified T : GenBlock> ok(body: String): T {
        val parse = parseGenBlock(body, closed = true)
        assertTrue("expected Ok, got $parse", parse is GenParse.Ok)
        val block = (parse as GenParse.Ok).block
        assertTrue("expected ${T::class.simpleName}, got $block", block is T)
        return block as T
    }

    private fun failed(body: String): String {
        val parse = parseGenBlock(body, closed = true)
        assertTrue("expected Failed, got $parse", parse is GenParse.Failed)
        return (parse as GenParse.Failed).reason
    }

    // ------------------------------------------------------------ happy paths

    @Test fun comparison() {
        val b = ok<GenBlock.Comparison>(
            """{"type":"comparison","title":"3 options","columns":["FTS5","Tantivy","In-memory"],
               "rows":[{"label":"Setup","cells":["Low","High","Low"]},{"label":"Ranking","cells":["2/3","3/3","1/3"]},
                       {"label":"Past 10k","cells":["yes","yes","no"]}],
               "recommended":0,"note":"On the device already.","sources":[1,2]}""",
        )
        assertEquals("3 options", b.title)
        assertEquals(listOf("FTS5", "Tantivy", "In-memory"), b.columns)
        assertEquals(3, b.rows.size)
        assertEquals(listOf("2/3", "3/3", "1/3"), b.rows[1].cells)
        assertEquals(0, b.recommended)
        assertEquals("On the device already.", b.note)
        assertEquals(listOf(1, 2), b.sources)
    }

    @Test fun comparisonPadsShortRowsAndClipsLongOnes() {
        val b = ok<GenBlock.Comparison>(
            """{"type":"comparison","columns":["A","B"],"rows":[{"label":"x","cells":["1"]},{"label":"y","cells":["1","2","3"]}]}""",
        )
        assertEquals(listOf("1", ""), b.rows[0].cells)
        assertEquals(listOf("1", "2"), b.rows[1].cells)
        assertNull(b.recommended)
        assertNull(b.title)
    }

    @Test fun comparisonWritesNumbersAndBooleansAsText() {
        val b = ok<GenBlock.Comparison>(
            """{"type":"comparison","columns":["A","B","C"],"rows":[{"label":"x","cells":[3,2.5,true]}]}""",
        )
        assertEquals(listOf("3", "2.5", "yes"), b.rows[0].cells)
    }

    @Test fun comparisonDropsOutOfRangeRecommendation() {
        val b = ok<GenBlock.Comparison>(
            """{"type":"comparison","columns":["A"],"rows":[{"label":"x","cells":["1"]}],"recommended":4}""",
        )
        assertNull(b.recommended)
    }

    @Test fun steps() {
        val b = ok<GenBlock.Steps>(
            """{"type":"steps","title":"Plan","items":[{"label":"Pick an index","state":"done"},
               {"label":"Sketch the search screen","state":"active","detail":"optional"},{"label":"Write the brief","state":"todo"},
               {"label":"No state"}]}""",
        )
        assertEquals("Plan", b.title)
        assertEquals(
            listOf(GenBlock.Steps.State.Done, GenBlock.Steps.State.Active, GenBlock.Steps.State.Todo, GenBlock.Steps.State.Todo),
            b.items.map { it.state },
        )
        assertEquals("optional", b.items[1].detail)
    }

    @Test fun choice() {
        val b = ok<GenBlock.Choice>(
            """{"type":"choice","title":"What matters most?","multi":false,
               "options":[{"label":"Ship this week","detail":"Fewest moving parts"},{"label":"Best ranking"}]}""",
        )
        assertFalse(b.multi)
        assertEquals(2, b.options.size)
        assertEquals("Fewest moving parts", b.options[0].detail)
        assertNull(b.options[1].detail)
    }

    @Test fun choiceAcceptsPlainStringOptionsAndDefaultsToSingle() {
        val b = ok<GenBlock.Choice>("""{"type":"choice","options":["One","Two"]}""")
        assertFalse(b.multi)
        assertEquals(listOf("One", "Two"), b.options.map { it.label })
    }

    @Test fun barChart() {
        val b = ok<GenBlock.Chart>(
            """{"type":"chart","title":"Index size","kind":"bar","unit":"MB",
               "points":[{"label":"FTS5","value":3,"highlight":true},{"label":"Tantivy","value":9}],"note":"estimate"}""",
        )
        assertEquals(GenBlock.Chart.Kind.Bar, b.kind)
        assertEquals("MB", b.unit)
        assertEquals(3.0, b.points[0].value, 0.0)
        assertTrue(b.points[0].highlight)
        assertFalse(b.points[1].highlight)
        assertEquals("estimate", b.note)
    }

    @Test fun chartKindDefaultsToBar() {
        assertEquals(GenBlock.Chart.Kind.Bar, ok<GenBlock.Chart>("""{"type":"chart","points":[{"label":"a","value":1}]}""").kind)
        assertEquals(GenBlock.Chart.Kind.Line, ok<GenBlock.Chart>("""{"type":"chart","kind":"line","points":[{"label":"a","value":1}]}""").kind)
    }

    @Test fun scatterChart() {
        val b = ok<GenBlock.Chart>(
            """{"type":"chart","kind":"scatter","xLabel":"setup effort","yLabel":"ranking quality",
               "points":[{"label":"FTS5","x":1,"value":2}]}""",
        )
        assertEquals(GenBlock.Chart.Kind.Scatter, b.kind)
        assertEquals(1.0, b.points[0].x!!, 0.0)
        assertEquals("setup effort", b.xLabel)
        assertEquals("ranking quality", b.yLabel)
    }

    @Test fun flow() {
        val b = ok<GenBlock.Flow>(
            """{"type":"flow","title":"Indexing","nodes":[{"id":"a","label":"Save article"},
               {"id":"b","label":"Write to index","highlight":true},{"id":"c","label":"Search offline"}],
               "edges":[{"from":"a","to":"b"},{"from":"b","to":"c","label":"on device"},{"from":"c","to":"zzz"}]}""",
        )
        assertEquals(listOf("a", "b", "c"), b.nodes.map { it.id })
        assertTrue(b.nodes[1].highlight)
        // The edge to an unknown node is dropped.
        assertEquals(2, b.edges.size)
        assertEquals("on device", b.edges[1].label)
        assertNull(b.edges[0].label)
    }

    @Test fun flowKeepsTheFirstOfTwoNodesWithOneId() {
        val b = ok<GenBlock.Flow>("""{"type":"flow","nodes":[{"id":"a","label":"One"},{"id":"a","label":"Two"}]}""")
        assertEquals(listOf("One"), b.nodes.map { it.label })
    }

    @Test fun sketch() {
        val b = ok<GenBlock.Sketch>(
            """{"type":"sketch","title":"search screen","elements":[{"el":"search","text":"kindle"},
               {"el":"row","lines":2,"thumb":true},{"el":"chips","items":["All","Unread"]},
               {"el":"button","text":"Search","primary":true},{"el":"divider"},{"el":"text","text":"No results"},
               {"el":"hologram"}],"note":"Low-fidelity on purpose."}""",
        )
        assertEquals(listOf("search", "row", "chips", "button", "divider", "text"), b.elements.map { it.el })
        assertEquals(2, b.elements[1].lines)
        assertTrue(b.elements[1].thumb)
        assertEquals(listOf("All", "Unread"), b.elements[2].items)
        assertTrue(b.elements[3].primary)
        assertEquals("Low-fidelity on purpose.", b.note)
    }

    @Test fun brief() {
        val b = ok<GenBlock.Brief>(
            """{"type":"brief","title":"Offline search","repo":"reader","change":"add-offline-search","summary":"Search saved articles.",
               "decisions":["Use SQLite FTS5"],"tasks":["Add ArticleFts table"],"sources":[1,2]}""",
        )
        assertEquals("Offline search", b.title)
        assertEquals("reader", b.repo)
        assertEquals("add-offline-search", b.change)
        assertEquals(listOf("Use SQLite FTS5"), b.decisions)
        assertEquals(listOf("Add ArticleFts table"), b.tasks)
        assertEquals(listOf(1, 2), b.sources)
    }

    @Test fun sources() {
        val b = ok<GenBlock.Sources>(
            """{"type":"sources","items":[{"n":1,"title":"Search ideas.md","kind":"notes","ref":"Reading list/Search ideas.md","excerpt":"…"},
               {"n":2,"title":"sqlite.org","kind":"web","ref":"https://sqlite.org/fts5.html"},
               {"n":3,"title":"Odd","kind":"telepathy"}]}""",
        )
        assertEquals(listOf(1, 2, 3), b.items.map { it.n })
        assertEquals("notes", b.items[0].kind)
        assertEquals("other", b.items[2].kind)
        assertEquals("", b.items[2].ref)
        assertNull(b.items[1].excerpt)
    }

    @Test fun typeIsCaseInsensitive() {
        ok<GenBlock.Steps>("""{"type":"Steps","items":[{"label":"a"}]}""")
    }

    // ------------------------------------------------------------ pending

    @Test fun pendingSniffsTheTypeOnceWritten() {
        assertEquals(GenParse.Pending("comparison"), parseGenBlock("""{"type":"comparison","colu""", closed = false))
        assertEquals(GenParse.Pending("chart"), parseGenBlock("""{ "type" : "chart" """, closed = false))
        assertEquals(GenParse.Pending(null), parseGenBlock("""{"ty""", closed = false))
        assertEquals(GenParse.Pending(null), parseGenBlock("", closed = false))
        assertEquals(GenParse.Pending(null), parseGenBlock("""{"type":"hologram"""", closed = false))
    }

    @Test fun pendingEvenWhenTheBodyIsAlreadyComplete() {
        val body = """{"type":"steps","items":[{"label":"a"}]}"""
        assertEquals(GenParse.Pending("steps"), parseGenBlock(body, closed = false))
    }

    // ------------------------------------------------------------ failures

    @Test fun invalidJsonFails() {
        failed("""{"type":"steps","items":[""")
        failed("not json")
        failed("")
        failed("""{"type":"steps","items":[{"label":"a"},]}""")
    }

    @Test fun nonObjectFails() {
        failed("""[{"type":"steps"}]""")
        failed("42")
    }

    @Test fun unknownOrMissingTypeFails() {
        assertTrue(failed("""{"type":"hologram"}""").contains("hologram"))
        failed("""{"items":[]}""")
        failed("""{"type":7}""")
    }

    @Test fun missingRequiredFieldsFail() {
        failed("""{"type":"comparison","columns":["A"]}""")
        failed("""{"type":"comparison","rows":[{"label":"x","cells":[]}]}""")
        failed("""{"type":"comparison","columns":[],"rows":[{"label":"x","cells":[]}]}""")
        failed("""{"type":"steps","items":[{"state":"done"}]}""")
        failed("""{"type":"steps","items":[]}""")
        failed("""{"type":"choice","options":[]}""")
        failed("""{"type":"chart","points":[{"label":"a"}]}""")
        failed("""{"type":"chart","kind":"scatter","points":[{"label":"a","value":1}]}""")
        failed("""{"type":"flow","nodes":[{"label":"no id"}]}""")
        failed("""{"type":"sketch","elements":[{"text":"no el"}]}""")
        failed("""{"type":"sketch","elements":[{"el":"hologram"}]}""")
        failed("""{"type":"brief","summary":"no title"}""")
        failed("""{"type":"sources","items":[{"title":"no n"}]}""")
    }

    @Test fun wrongTypesForRequiredFieldsFail() {
        failed("""{"type":"steps","items":"a, b"}""")
        failed("""{"type":"steps","items":[{"label":5}]}""")
        failed("""{"type":"chart","points":[{"label":"a","value":"3"}]}""")
        failed("""{"type":"chart","kind":"pie","points":[{"label":"a","value":3}]}""")
        failed("""{"type":"comparison","columns":["A"],"rows":[{"label":"x","cells":"1"}]}""")
    }

    @Test fun wrongTypesForOptionalFieldsAreIgnored() {
        val b = ok<GenBlock.Comparison>(
            """{"type":"comparison","title":5,"columns":["A"],"rows":[{"label":"x","cells":["1"]}],
               "recommended":"0","note":{"x":1},"sources":"1,2"}""",
        )
        assertNull(b.title)
        assertNull(b.recommended)
        assertNull(b.note)
        assertTrue(b.sources.isEmpty())
        val c = ok<GenBlock.Choice>("""{"type":"choice","multi":"yes","options":["a"]}""")
        assertFalse(c.multi)
    }

    // ------------------------------------------------------------ limits

    @Test fun limitsClipSilently() {
        val columns = (1..20).joinToString(",") { "\"c$it\"" }
        val cells = (1..20).joinToString(",") { "\"v$it\"" }
        val rows = (1..60).joinToString(",") { """{"label":"r$it","cells":[$cells]}""" }
        val cmp = ok<GenBlock.Comparison>("""{"type":"comparison","columns":[$columns],"rows":[$rows],"recommended":15}""")
        assertEquals(GenLimits.COLUMNS, cmp.columns.size)
        assertEquals(GenLimits.ROWS, cmp.rows.size)
        assertTrue(cmp.rows.all { it.cells.size == GenLimits.COLUMNS })
        assertNull(cmp.recommended)

        val options = (1..40).joinToString(",") { "\"o$it\"" }
        assertEquals(GenLimits.OPTIONS, ok<GenBlock.Choice>("""{"type":"choice","options":[$options]}""").options.size)

        val points = (1..300).joinToString(",") { """{"label":"p","value":$it}""" }
        assertEquals(GenLimits.POINTS, ok<GenBlock.Chart>("""{"type":"chart","points":[$points]}""").points.size)

        val nodes = (1..50).joinToString(",") { """{"id":"n$it","label":"n"}""" }
        assertEquals(GenLimits.NODES, ok<GenBlock.Flow>("""{"type":"flow","nodes":[$nodes]}""").nodes.size)

        val elements = (1..80).joinToString(",") { """{"el":"divider"}""" }
        assertEquals(GenLimits.ELEMENTS, ok<GenBlock.Sketch>("""{"type":"sketch","elements":[$elements]}""").elements.size)
    }

    @Test fun sketchLinesAreBounded() {
        val b = ok<GenBlock.Sketch>("""{"type":"sketch","elements":[{"el":"row","lines":999},{"el":"row","lines":-3}]}""")
        assertEquals(GenLimits.SKETCH_LINES, b.elements[0].lines)
        assertEquals(1, b.elements[1].lines)
    }

    @Test fun overSizedBodyFails() {
        val big = "x".repeat(GenLimits.MAX_BYTES)
        assertTrue(failed("""{"type":"steps","items":[{"label":"$big"}]}""").contains("64 KiB"))
    }

    @Test fun longStringsAreClipped() {
        val long = "a".repeat(5_000)
        val b = ok<GenBlock.Steps>("""{"type":"steps","title":"$long","items":[{"label":"$long"}]}""")
        assertTrue(b.title!!.length <= GenLimits.TITLE_CHARS)
        assertTrue(b.items[0].label.length <= GenLimits.TEXT_CHARS)
        assertTrue(b.items[0].label.endsWith("…"))
    }

    // ------------------------------------------------------------ hostile input

    @Test fun deepNestingFailsWithoutThrowing() {
        val deep = "[".repeat(100_000) + "]".repeat(100_000)
        failed("""{"type":"steps","items":$deep}""".take(GenLimits.MAX_BYTES - 10))
        failed("[".repeat(50_000))
    }

    @Test fun nonFiniteNumbersAreRefused() {
        failed("""{"type":"chart","points":[{"label":"a","value":NaN}]}""")
        failed("""{"type":"chart","points":[{"label":"a","value":Infinity}]}""")
        failed("""{"type":"chart","points":[{"label":"a","value":1e999}]}""")
    }

    @Test fun controlCharactersAreRemoved() {
        val b = ok<GenBlock.Steps>("""{"type":"steps","items":[{"label":"a\u0000b\u001bc\nd"}]}""")
        assertEquals("abc\nd", b.items[0].label)
    }

    @Test fun bracesInsideStringsDoNotCountAsNesting() {
        val label = "{".repeat(200)
        val b = ok<GenBlock.Steps>("""{"type":"steps","items":[{"label":"$label"}]}""")
        assertEquals(label, b.items[0].label)
    }

    @Test fun garbageNeverThrows() {
        val inputs = listOf(
            "\u0000\u0001\u0002", "{", "}", "{\"type\":", "{\"type\":\"chart\",\"points\":[{\"value\":-0}]}",
            "\uD800", "{\"type\":\"flow\",\"nodes\":[{\"id\":1.5,\"label\":\"x\"}]}",
            "{\"type\":\"sources\",\"items\":[{\"n\":1e30,\"title\":\"x\"}]}",
        )
        for (input in inputs) {
            parseGenBlock(input, closed = true)
            parseGenBlock(input, closed = false)
        }
    }

    // ------------------------------------------------------------ numbers

    @Test fun numbersReadCleanly() {
        assertEquals("3", formatGenNumber(3.0))
        assertEquals("2.5", formatGenNumber(2.5))
        assertEquals("0.33", formatGenNumber(1.0 / 3.0))
        assertEquals("-1.05", formatGenNumber(-1.05))
        assertEquals("40", formatGenNumber(40.0))
    }

    // ------------------------------------------------------------ move (unify-chat-into-idea-mode 7.4)

    @Test fun moveOffer() {
        val b = ok<GenBlock.Move>("""{"type":"move","project":"  reader ","reason":"We are planning its search screen."}""")
        assertEquals("reader", b.project)
        assertEquals("We are planning its search screen.", b.reason)
        assertNull(b.title)
        assertNull(ok<GenBlock.Move>("""{"type":"move","project":"reader","reason":"  "}""").reason)
        assertEquals("move", sniffGenType("""{"type":"move","pro"""))
    }

    @Test fun moveNeedsAProject() {
        assertTrue(failed("""{"type":"move"}""").contains("project"))
        assertTrue(failed("""{"type":"move","project":"   "}""").contains("empty"))
        assertTrue(failed("""{"type":"move","project":3}""").contains("project"))
    }

    @Test
    fun `a board names a folder under design boards and nothing else`() {
        val b = ok<GenBlock.Board>("""{"type":"board","path":"design/boards/tide-app/"}""")
        assertEquals("design/boards/tide-app", b.path)
        for (path in listOf("../secrets", "design/boards/../../x", "design/boards", "/etc/passwd"))
            assertTrue(path, parseGenBlock("""{"type":"board","path":"$path"}""", true) is GenParse.Failed)
    }
}
