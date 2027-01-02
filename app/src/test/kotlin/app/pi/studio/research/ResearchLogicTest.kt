package app.pi.studio.research

import app.pi.protocol.AssistantText
import app.pi.protocol.ToolCall
import app.pi.protocol.ToolStatus
import app.pi.session.SessionSummary
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec add-research-tab. */
class ResearchLogicTest {
    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject
    private val zone = ZoneId.of("Europe/Berlin")
    private fun at(day: Int, hour: Int) = ZonedDateTime.of(2026, 12, day, hour, 0, 0, 0, zone).toInstant().toEpochMilli()
    private fun id(n: Int) = "01a2a000-0000-7000-8000-%012d".format(n)
    private fun chat(n: Int, last: Long, messages: Int = 2, current: Boolean = false) = SessionSummary(File("/mac/sessions/2026-12-01T00-00-00-000Z_${id(n)}.jsonl"), id(n), "/mac/scratch", "~/scratch", "", last, last, "Question $n", "Question $n", messages, null, isCurrent = current)

    @Test fun `a Mac from before Research does not know it`() {
        assertTrue(knowsResearch(json("""{"capabilities":{"agent":1,"research":1}}""")))
        for (old in listOf("""{"capabilities":{"agent":1}}""", "{}", """{"capabilities":{"research":"x"}}""")) assertFalse(knowsResearch(json(old)))
    }

    @Test fun `the list by day, the pinned ones first and in their order`() {
        val now = at(30, 9)
        val chats = listOf(chat(1, at(30, 0)), chat(2, at(29, 23)), chat(3, at(24, 1)), chat(4, at(23, 23)), chat(5, at(1, 1)), chat(6, now + 60_000), chat(7, at(30, 8)))
        val groups = researchGroups(chats, pinned = listOf("/phone/x_${id(5)}.jsonl", id(2)), archived = setOf(id(7)), running = setOf(id(1)), conclusions = mapOf(id(1) to "Yes."), now, zone)
        assertEquals(listOf(ResearchDay.Pinned to listOf(5, 2), ResearchDay.Today to listOf(6, 1), ResearchDay.Week to listOf(3), ResearchDay.Older to listOf(4)),
            groups.map { g -> g.day to g.rows.map { it.key.takeLast(3).trimStart('0').toInt() } })
        val first = groups[1].rows[1]
        assertTrue(first.running); assertEquals("Yes.", first.conclusion)
    }

    @Test fun `an empty chat is no question, and the open one stays although it is archived`() {
        val now = at(30, 9)
        assertTrue(researchGroups(listOf(chat(1, now, messages = 0)), emptyList(), emptySet(), emptySet(), emptyMap(), now, zone).isEmpty())
        assertEquals(1, researchGroups(listOf(chat(1, now, current = true)), emptyList(), setOf(id(1)), emptySet(), emptyMap(), now, zone).size)
    }

    private val services = parseServices(json("""{"services":[
        {"id":"chatgpt","name":"ChatGPT","levels":[{"id":"quick","name":"Quick","about":"Straight answer","effort":"low","called":"Sol","model":{"provider":"openai-codex","id":"gpt-6.2-sol","name":"GPT-6.2 Sol"}},{"id":"deep","name":"Deep","about":"","effort":"medium","called":"Astra","model":null}]},
        {"id":"claude","name":"Claude","levels":[{"id":"deep","name":"Deep","about":"","effort":"medium","called":"Opus","model":{"provider":"anthropic","id":"claude-opus-5-6","name":"Claude Opus 5.6"}},{"id":"deepest","name":"Deepest","about":"","effort":"high","called":"Opus","model":{"provider":"anthropic","id":"claude-opus-5-6","name":"Claude Opus 5.6"}}]},
        {"id":"broken"}]}"""))

    @Test fun `the levels as the Mac gives them, with the one that has no model`() {
        assertEquals(listOf("chatgpt", "claude"), services.map { it.id })
        assertNull(services[0].levels[1].model); assertEquals("Astra", services[0].levels[1].called)
    }

    @Test fun `the pill says what answers, not what was once chosen`() {
        fun now(p: String?, m: String?, e: String?, c: ResearchChoice?) = levelNow(services, p, m, e, c)?.let { (s, l) -> s.id + " " + l.id }
        assertEquals("claude deepest", now("anthropic", "claude-opus-5-6", "high", ResearchChoice("chatgpt", "quick")))
        assertEquals("chatgpt quick", now(null, null, null, ResearchChoice("chatgpt", "quick")))
        assertNull("another model from the whole list", now("lmstudio", "qwen", "medium", ResearchChoice("claude", "deep")))
        assertNull(now(null, null, null, null))
    }

    @Test fun `deeper is the next level with a model`() {
        val (chatgpt, claude) = services
        assertEquals("deepest", deeper(claude, claude.levels[0])?.id)
        assertNull("the highest", deeper(claude, claude.levels[1]))
        assertNull("no model for more", deeper(chatgpt, chatgpt.levels[0]))
    }

    private fun tool(name: String, args: String, status: ToolStatus = ToolStatus.Success, details: String? = null) = ToolCall(name + args.hashCode() + details.hashCode(), 0, name + args.hashCode(), name, json(args), status, details = details?.let(::json))

    @Test fun `what was read is counted once, also inside a script`() {
        val read = researchReading(listOf(tool("web_search", """{"query":"x"}"""), tool("fetch_content", """{"url":"https://a.example/1"}"""), tool("fetch_content", """{"urls":["https://a.example/1","https://b.example/2"]}"""),
            tool("knowledge_open", """{"ref":"House/Garage.md"}"""), tool("codemode", "{}", details = """{"calls":[{"name":"fetch_content","args":{"url":"https://c.example"}},{"name":"bash","args":{"command":"1+1"}}]}""")))
        assertEquals(ResearchReading(pages = 3, notes = 1, searches = 1, calculated = true, doing = null), read)
    }

    @Test fun `what is being done right now`() {
        assertEquals(ResearchDoing.Page("energy.example"), researchReading(listOf(tool("fetch_content", """{"url":"https://www.energy.example/a/b"}""", ToolStatus.Pending))).doing)
        assertEquals(ResearchDoing.Search("mail"), researchReading(listOf(tool("knowledge_search", """{"source":"mail","query":"x"}""", ToolStatus.Pending))).doing)
        assertEquals(ResearchDoing.Thinking, researchReading(listOf(tool("space", "{}", ToolStatus.Pending))).doing)
        assertNull(researchReading(emptyList()).doing)
    }

    @Test fun `what was read is listed once each, by its title where one is known`() {
        assertEquals(listOf(ResearchRead("Heat pumps", "a.example"), ResearchRead(null, "b.example"), ResearchRead("Garage", "House/Garage.md", note = true)), researchReads(listOf(
            tool("web_search", """{"query":"x"}"""), tool("fetch_content", """{"urls":["https://www.a.example/1","https://b.example/2"]}""", details = """{"title":"Two pages"}"""),
            tool("fetch_content", """{"url":"https://www.a.example/1"}""", details = """{"title":"Heat pumps"}"""), tool("knowledge_open", """{"ref":"House/Garage.md"}"""))))
    }

    @Test fun `pages read by a script count, and names come from the step that looks into a page`() {
        val script = tool("codemode", "{}", details = """{"calls":[{"name":"fetch_content","args":"{\"urls\":[\"https://a.example/1\",\"https://b.example/2.pdf\"]}"}]}""")
        val looks = listOf(tool("get_search_content", "{}", details = """{"url":"https://a.example/1","title":"Eclipses"}"""), tool("get_search_content", """{"x":1}""", details = """{"url":"https://b.example/2.pdf","title":"Doc n%C2%BA 1"}"""))
        assertEquals(2, researchReading(listOf(script)).pages)
        assertEquals(listOf(ResearchRead("Eclipses", "a.example"), ResearchRead("Doc nº 1", "b.example")), researchReads(listOf(script) + looks))
    }

    @Test fun `a page that did not open was not read`() {
        val several = tool("fetch_content", """{"urls":["https://a.example/1","https://b.example/2"]}""").copy(output = "## Fetched URLs\n\n- Eclipses (200 chars)\n- https://b.example/2: Error - HTTP 403: Forbidden\n")
        val one = tool("fetch_content", """{"url":"https://c.example/3"}""", ToolStatus.Error)
        assertEquals(listOf("a.example"), researchReads(listOf(several, one)).map { it.place }); assertEquals(1, researchReading(listOf(several, one)).pages)
    }

    @Test fun `numbers of sources in a row are each their own`() {
        assertEquals(listOf(1, 2, 13), app.pi.ui.render.citationsIn("[1][2][13]")); assertEquals(listOf(4), app.pi.ui.render.citationsIn("[4]"))
        for (other in listOf("[a][1]", "[1](x)", "[2021]", "")) assertTrue(other, app.pi.ui.render.citationsIn(other).isEmpty())
    }

    @Test fun `a limit is told from other errors, with the time if it was said`() {
        val at = 1_000_000_000_000L
        assertEquals(ResearchLimit(at + 95 * 60_000), researchLimit("You have hit your ChatGPT usage limit (plus plan). Try again in ~95 min.", at))
        assertEquals(ResearchLimit(1_798_700_000_000), researchLimit("Claude AI usage limit reached|1798700000", at))
        assertEquals(ResearchLimit(null), researchLimit("429 This request would exceed your account's rate limit. Please try again later.", at))
        assertEquals("a time that has passed says nothing", ResearchLimit(null), researchLimit("usage limit reached|0999999000", at))
        for (other in listOf("Overloaded", "429 Too many requests", "Unexpected token", "Connection lost")) assertNull(other, researchLimit(other, at))
    }

    @Test fun `another service takes the question at the same level or the nearest below`() {
        fun who(service: String?, level: String?) = elsewhere(services, service, level).map { (s, l) -> s.id + " " + l.id }
        assertEquals("ChatGPT has no model for deep here", listOf("chatgpt quick"), who("claude", "deep"))
        assertEquals(listOf("claude deep"), who("chatgpt", "deep"))
        assertEquals("nothing chosen: the ordinary one", 2, who(null, null).size)
    }

    @Test fun `the picture that an answer waits for`() {
        val read = tool("fetch_content", """{"url":"https://a.example/x"}"""); val order = tool("paint", """{"name":"trout"}""", details = """{"plate":"trout","step":"painting","shape":"3:4"}""")
        assertNull("ordered is not waited for", researchPlate(listOf(order, read)))
        val begun = tool("plate", """{"name":"trout"}""", ToolStatus.Pending)
        researchPlate(listOf(order, begun))!!.let { assertTrue(it.waits); assertFalse("he sees what was read", it.alone); assertEquals("painting", it.step) }
        researchPlate(listOf(begun.copy(liveDetails = json("""{"step":"again","shape":"3:4"}"""))))!!.let { assertEquals("again", it.step); assertEquals(.75f, it.shape, .001f); assertTrue(it.alone) }
        val early = tool("plate", """{"name":"trout"}""", details = """{"step":"checking","shape":"4:3"}""")
        assertFalse("sent back for the short answer: nothing is waited for", researchPlate(listOf(order, early))!!.waits)
        val ready = tool("plate", """{"name":"trout"}""", details = """{"step":"ready","shape":"4:3","picture":{"file":"trout-0a1b2c3d.jpg","width":1200,"height":675}}""")
        researchPlate(listOf(early, ready))!!.let { assertEquals("trout-0a1b2c3d.jpg", it.file); assertEquals("as it was painted, not as ordered", 1200f / 675f, it.shape, .001f) }
        assertTrue(researchPlate(listOf(tool("plate", "{}", details = """{"step":"none","reason":"refused"}""")))!!.refused)
        assertFalse(researchPlate(listOf(tool("plate", "{}", details = """{"step":"none","reason":"limit"}""")))!!.refused)
        val drawn = tool("page", "{}", ToolStatus.Pending)
        researchPlate(listOf(read, drawn))!!.let { assertEquals("a page says so from the start", "drawing", it.step); assertTrue(it.waits) }
        assertEquals("again", researchPlate(listOf(drawn.copy(liveDetails = json("""{"step":"again"}"""))))!!.step)
        researchPlate(listOf(tool("chart", "{}", details = """{"chart":"x","look":1}""")))!!.let { assertEquals("it stands in the answer", "made", it.step); assertFalse(it.waits); assertTrue("no line for these steps", it.alone) }
        researchPlate(listOf(read, drawn.copy(liveDetails = json("""{"step":"drawing","html":"<svg><rect/>"}"""))))!!.let { assertEquals("what is written so far", "<svg><rect/>", it.html); assertEquals("drawing", it.step); assertEquals(drawn.toolCallId, it.call) }
        researchPlate(listOf(tool("page", "{}", details = """{"page":"jet","html":"<svg/>"}""")))!!.let { assertEquals("finished, until the answer shows it", "made", it.step); assertEquals("<svg/>", it.html) }
        val made = researchPlate(listOf(tool("page", "{}", details = """{"page":"jet","html":"<svg/>"}""")))!!
        fun answer(text: String, streaming: Boolean) = AssistantText("a9", 9, text, streaming = streaming)
        assertTrue("nothing is written yet", standsAlone(made, null, true)); assertTrue(standsAlone(made, answer("[[page:j", true), true))
        assertTrue("complete, but its page comes a moment later", standsAlone(made, answer("[[page:jet]]\n<!--more-->\nMore.", false), true))
        assertFalse("now it has its page", standsAlone(made, answer("```page\n<svg/>\n```", false), true)); assertFalse("an old chat", standsAlone(made, answer("In words.", false), false))
        assertNull("a tool that failed", researchPlate(listOf(tool("plate", "{}", ToolStatus.Error))))
    }

    @Test fun `an answer is new until he has seen what it says`() {
        fun row(last: Long, said: String?, running: Boolean = false) = ResearchRow(chat(1, last), "k", said, running, false)
        assertTrue("came after counting began", isNewAnswer(row(200, "Yes."), null, 100))
        assertFalse("was there before", isNewAnswer(row(90, "Yes."), null, 100))
        assertFalse("still being looked up", isNewAnswer(row(200, "Yes.", running = true), null, 100))
        assertFalse("nothing was said", isNewAnswer(row(200, null), null, 100))
        assertFalse("he looked after it had ended, its words came later", isNewAnswer(row(200, "Yes."), ResearchSeen(0, 210), 100))
        assertFalse("renamed: later, but the same words", isNewAnswer(row(300, "Yes."), ResearchSeen("Yes.".hashCode(), 210), 100))
        assertTrue("another answer since", isNewAnswer(row(300, "No."), ResearchSeen("Yes.".hashCode(), 210), 100))
    }
}
