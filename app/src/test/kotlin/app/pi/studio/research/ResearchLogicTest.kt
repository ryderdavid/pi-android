package app.pi.studio.research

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
}
