package app.pi.studio.attention

import org.junit.Assert.assertTrue
import app.pi.ui.screens.SlimRowChip
import app.pi.ui.screens.SlimRowContext
import app.pi.ui.screens.slimRowChips
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class AttentionRulesTest {
    private fun chat(id: String, kind: AttentionKind, at: Long = 1_000) =
        ChatAttention(id, kind, at, "Chat $id", "text", "repo:reader", "/s/2026_$id.jsonl")

    private val asks = chat("asks", AttentionKind.Question, 1)
    private val failed = chat("failed", AttentionKind.Failed, 5)
    private val old = chat("old", AttentionKind.Done, 2)
    private val new = chat("new", AttentionKind.Done, 9)
    private val all = listOf(new, old, failed, asks)

    @Test fun `reads the Mac's list and skips what it does not know`() {
        val list = AttentionRules.parse(Json.parseToJsonElement("""{"now":5,"items":[
            {"id":"a","kind":"answer","at":3,"name":null,"text":"Go on?","workspaceId":"knowledge","sessionFile":"/x_a.jsonl"},
            {"id":"b","kind":"later","at":3,"text":"","workspaceId":"knowledge","sessionFile":"/x_b.jsonl"},{"id":"c"}]}""").jsonObject)
        assertEquals(listOf("a"), list.map { it.id })
        assertEquals("Go on?", list.single().text)
    }

    @Test fun `urgent first, then newest`() =
        assertEquals(listOf(asks, failed, new, old), AttentionRules.shown(all, null, emptySet()))

    @Test fun `the chat on screen is left out, archived ones too unless they hold a question`() {
        assertEquals(listOf(asks, old), AttentionRules.shown(all, "new", setOf("asks", "failed")))
    }

    @Test fun `many unread replies never hide what waits`() {
        val many = List(9) { chat("d$it", AttentionKind.Done, 100L + it) } + asks
        val section = AttentionRules.section(AttentionRules.shown(many, null, emptySet()))
        assertEquals(1 + AttentionRules.SHOWN_REPLIES, section.size)
        assertEquals(asks, section.first())
    }

    @Test fun `replies notify only in the background, each occurrence once, nothing stale`() {
        val shown = AttentionRules.shown(all, null, emptySet())
        assertEquals(listOf(asks, failed), AttentionRules.toNotify(shown, emptySet(), foreground = true, now = 10))
        assertEquals(listOf(new, old), AttentionRules.toNotify(shown, setOf(asks.key, failed.key), foreground = false, now = 10))
        assertEquals(listOf(new.copy(at = 10)), AttentionRules.toNotify(listOf(new.copy(at = 10)), setOf(new.key), foreground = false, now = 10))
        assertEquals(emptyList<ChatAttention>(), AttentionRules.toNotify(shown, emptySet(), false, now = 10 + AttentionRules.NOTIFY_WITHIN_MS))
    }

    @Test fun `a question outranks Replying on the row, a finished reply does not`() {
        fun chips(kind: AttentionKind?, running: Boolean) = slimRowChips(SlimRowContext.Recent, null, active = true, running = running, attention = kind)
        assertEquals(listOf(SlimRowChip.Attention(AttentionKind.Question)), chips(AttentionKind.Question, running = true))
        assertEquals(listOf(SlimRowChip.Replying), chips(AttentionKind.Done, running = true))
        assertEquals(listOf(SlimRowChip.Attention(AttentionKind.Done)), chips(AttentionKind.Done, running = false))
        assertEquals(listOf(SlimRowChip.Active), chips(null, running = false))
    }

    @Test fun `a package's wait is not put aside by looking, and says how many are left`() {
        val held = AttentionRules.parse(Json.parseToJsonElement("""{"items":[
            {"id":"a","kind":"answer","at":3,"text":"Voicebar","workspaceId":"w","sessionFile":"/x_a.jsonl","hold":{"count":4,"text":"Voicebar"}},
            {"id":"b","kind":"failed","at":3,"text":"no such model","workspaceId":"w","sessionFile":"/x_b.jsonl","hold":{"count":null,"text":"Voicebar"}},
            {"id":"c","kind":"answer","at":3,"text":"Go on?","workspaceId":"w","sessionFile":"/x_c.jsonl"}]}""").jsonObject)
        assertEquals(listOf(4, null, null), held.map { it.left })
        assertEquals("a failure in between can be put aside", listOf(false, true, true), held.map { it.clearable })
        assertEquals(listOf(SlimRowChip.Attention(AttentionKind.Answer, 4)),
            slimRowChips(SlimRowContext.ByProject, project = null, active = false, running = false, attention = AttentionKind.Answer, left = 4))
    }

    @Test fun `his session is never a coding chat, whatever an older Mac lists`() {
        val list = AttentionRules.parse(Json.parseToJsonElement("""{"items":[
            {"id":"sess_a","kind":"question","at":3,"text":"May I?","workspaceId":"assistant","sessionFile":"/x_a.jsonl"},
            {"id":"b","kind":"answer","at":3,"text":"Go on?","workspaceId":"w","sessionFile":"/x_b.jsonl"}]}""").jsonObject)
        assertEquals(listOf("b"), list.map { it.id })
        // A notification that was raised before the update still opens his screen.
        assertTrue(list[0].copy(workspaceId = "assistant").agent)
    }

    @Test fun `a chat that the assistant's card speaks for is listed and not notified`() {
        val list = AttentionRules.parse(Json.parseToJsonElement("""{"items":[
            {"id":"a","kind":"question","at":3,"text":"May I?","workspaceId":"w","sessionFile":"/x_a.jsonl","quiet":true},
            {"id":"b","kind":"answer","at":3,"text":"Go on?","workspaceId":"w","sessionFile":"/x_b.jsonl"}]}""").jsonObject)
        assertEquals(listOf("a", "b"), AttentionRules.shown(list, null, emptySet()).map { it.id })
        assertEquals(listOf("b"), AttentionRules.toNotify(list, emptySet(), foreground = false, now = 10).map { it.id })
    }
}
