package app.pi.studio.agent

import app.pi.studio.attention.AttentionKind
import app.pi.studio.attention.AttentionRules
import app.pi.studio.attention.ChatAttention
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentRulesTest {
    private fun said(seq: Int, mine: Boolean = false, vararg blocks: AgentBlock = arrayOf(AgentBlock(kind = "text", text = "m$seq"))) =
        AgentMessage(id = "m$seq", seq = seq.toDouble(), role = if (mine) "user" else "agent", blocks = blocks.toList())
    private fun view(messages: List<AgentMessage>, older: Long? = null) = AgentView(link = "live", messages = messages, olderCursor = older)
    private fun ids(h: AgentHistory) = h.messages.map { it.id }

    @Test fun `new messages follow the loaded ones once and in order`() {
        var h = AgentRules.merge(AgentHistory(), view((5..8).map(::said), older = 5))
        h = AgentRules.prepend(h, 5, (2..4).map(::said), 2)
        assertEquals((2..8).map { "m$it" }, ids(h))
        h = AgentRules.merge(h, view((7..10).map(::said), older = 7))
        assertEquals((2..10).map { "m$it" }, ids(h))
        assertEquals(2L, h.olderCursor)
    }

    @Test fun `specialists stand as tall as he does, and none is wider than the circle`() {
        // Cell of 208, body height and width as in real pictures: a tall one, a short one, and a short and wide one.
        val tall = AgentStance.of(208, 177, 98); val short = AgentStance.of(208, 142, 89); val wide = AgentStance.of(208, 119, 119)
        assertEquals(166.4f, 177 * tall.grow, 0.1f); assertEquals(166.4f, 142 * short.grow, 0.1f)
        assertEquals(1f, tall.circle, 0.001f); assertEquals(1f, short.circle, 0.001f)
        // It would be wider than the circle at full height, so the circle comes down to its head instead.
        assertEquals(149.8f, 119 * wide.grow, 0.1f); assertEquals(0.9f, wide.circle, 0.01f)
        assertTrue(119 * wide.grow < 208 * 0.76f)
        assertEquals(AgentStance.his, AgentStance.of(208, 0, 0))
    }

    @Test fun `a gap is never hidden - the older part is read again`() {
        val h = AgentRules.merge(AgentHistory((2..8).map(::said), 2), view((20..24).map(::said), older = 20))
        assertEquals((20..24).map { "m$it" }, ids(h))
        assertEquals(20L, h.olderCursor)
        // A page asked for before that no longer fits.
        assertEquals(h, AgentRules.prepend(h, 2, listOf(said(1)), null))
    }

    @Test fun `a cleared conversation is empty`() =
        assertEquals(AgentHistory(), AgentRules.merge(AgentHistory((2..8).map(::said), 2), view(emptyList())))

    @Test fun `a written message leaves the outbox only when the conversation has it`() {
        val waiting = AgentOutgoing("a", "one", 1); val sent = AgentOutgoing("b", "two", 2, seq = 9)
        assertEquals(listOf(waiting, sent), AgentRules.unsent(listOf(waiting, sent), (5..8).map(::said)))
        assertEquals(listOf(waiting), AgentRules.unsent(listOf(waiting, sent), (5..8).map(::said) + said(9, mine = true)))
        // It arrived, and so much was said since that its place is no longer loaded.
        assertEquals(listOf(waiting), AgentRules.unsent(listOf(waiting, sent), (20..24).map(::said)))
    }

    @Test fun `a message that the Mac shows before it has answered is drawn once`() {
        val before = (5..8).map(::said); val hi = AgentOutgoing("a1b2", "hi", 1); val next = AgentOutgoing("c3d4", "hi", 2)
        val wait = AgentMessage("wait:daemon:pi-studio-a1b2", 9.0, "user")
        assertEquals(listOf(hi, next), AgentRules.drawn(AgentRules.placed(listOf(hi, next), before), before))
        // The same words again are another message, and still on their way.
        val out = AgentRules.placed(listOf(hi, next), before + wait)
        assertEquals(listOf(next), AgentRules.drawn(out, before + wait))
        // It is kept until the Mac has answered, also when its line has become an entry of the conversation.
        val entry = before + said(9, mine = true)
        assertEquals(listOf("a1b2", "c3d4"), AgentRules.unsent(AgentRules.placed(out, entry), entry).map { it.id })
        assertEquals(listOf(next), AgentRules.drawn(AgentRules.placed(out, entry), entry))
        assertEquals(listOf(next), AgentRules.unsent(out.map { if (it.id == "a1b2") it.copy(seq = 9) else it }, entry))
        // Turned down after all: the owner sees it again, as not sent.
        val refused = out.map { if (it.id == "a1b2") it.copy(refused = true) else it }
        assertEquals(refused, AgentRules.drawn(refused, before + said(9)))
    }

    @Test fun `an old card that waits is still offered`() {
        val old = said(1, false, AgentBlock(kind = "approval", state = "pending")); val v = view((5..8).map(::said)).copy(waiting = listOf(old))
        assertEquals(listOf(old), AgentRules.stray(v, v.messages))
        assertEquals(emptyList<AgentMessage>(), AgentRules.stray(v, listOf(old) + v.messages))
        assertTrue(old.waits)
    }

    @Test fun `the pose follows the state`() {
        val v = view(emptyList()).copy(now = 1_000_000)
        assertEquals(AgentPose.Idle, AgentRules.pose(v, true))
        assertEquals(AgentPose.Greet, AgentRules.pose(v.copy(unprompted = true, unread = true), true))
        // Opening the chat marks it read, so what Sessions knew decides at first.
        val spoke = AgentWish("done", 1, "Hi", unprompted = true)
        assertEquals(AgentPose.Greet, AgentRules.pose(null, true, spoke)); assertEquals(AgentPose.Greet, AgentRules.pose(v, true, spoke))
        assertEquals(AgentPose.Idle, AgentRules.pose(null, true, spoke.copy(unprompted = false))); assertEquals(AgentPose.Sad, AgentRules.pose(null, false, spoke))
        assertEquals(AgentPose.Work, AgentRules.pose(v.copy(mood = "working", unprompted = true), true))
        assertEquals(AgentPose.Ask, AgentRules.pose(v.copy(mood = "needs_you"), true))
        assertEquals(AgentPose.Done, AgentRules.pose(v.copy(finishedLongAt = 990_000), true))
        assertEquals(AgentPose.Idle, AgentRules.pose(v.copy(finishedLongAt = 900_000), true))
        for (sad in listOf(v.copy(mood = "failed"), v.copy(link = "unreachable"), v.copy(link = "signed_out", mood = "working"))) assertEquals(AgentPose.Sad, AgentRules.pose(sad, true))
        assertEquals(AgentPose.Sad, AgentRules.pose(v.copy(mood = "working"), heard = false))
    }

    @Test fun `the plate says in words what he does or what is wrong`() {
        val v = view(emptyList()); fun text(view: AgentView, heard: Boolean = true) = AgentRules.plate("Test Agent", view, heard).let { it.text to it.tone }
        assertEquals("Test Agent" to AgentPlate.Tone.Name, text(v))
        assertEquals("Checking three calendars" to AgentPlate.Tone.Busy, text(v.copy(mood = "working", activity = "checking three calendars…")))
        assertEquals("Working" to AgentPlate.Tone.Busy, text(v.copy(mood = "working", activity = "working…")))
        assertEquals("Stopping" to AgentPlate.Tone.Busy, text(v.copy(mood = "working", stopping = true)))
        assertEquals("Can’t reach the Mac" to AgentPlate.Tone.Trouble, text(v.copy(mood = "working"), heard = false))
        assertEquals("Can’t reach Rakazo" to AgentPlate.Tone.Trouble, text(v.copy(link = "unreachable")))
        assertEquals("Sign in again on the Mac" to AgentPlate.Tone.Trouble, text(v.copy(link = "signed_out")))
    }

    @Test fun `frames from a newer Mac are read as far as they are known`() {
        val v = AgentJson.decodeFromJsonElement<AgentView>(json("""{"kind":"agent","id":"b","link":"live","brandNew":{"x":1},"finishedLongAt":null,"olderCursor":null,
            "messages":[{"id":"m","seq":3.5,"role":"agent","at":1,"blocks":[{"kind":"hologram","label":"Hi","x":[]},{"kind":"approval","effectId":"e","runId":"r","title":"T","facts":[{"label":"To","value":"A"}],"state":"pending"}]}]}"""))
        assertEquals(3.5, v.messages[0].seq, 0.0)
        assertEquals("Content this app can't show: Hi", unsupportedLabel(v.messages[0].blocks[0]))
        assertTrue(v.messages[0].blocks[1].pending)
    }

    @Test fun `each row of the page is a value or unavailable`() {
        val p = AgentPage.parse(json("""{"checkIns":{"ok":true,"value":[{"name":"Noon","nextAt":5}]},"work":{"ok":false},"notes":{"ok":true,"value":[]},"files":{"ok":true,"value":{"count":2,"more":false}},
            "approvals":{"ok":true,"value":"ask"},"hours":{"ok":true,"value":{"from":"09:00","to":"21:30"}},"computer":null,"version":{"name":"x","tested":false},"waiting":[]}"""))
        assertEquals(5L, p.checkIns!![0].nextAt)
        assertNull(p.work); assertNull(p.computer)
        assertEquals(0, p.notes!!.size)
        assertEquals(listOf("ask", "09:00", false), listOf(p.approvals, p.hours!!.from, p.version!!.tested))
    }

    @Test fun `artwork rules that do not fit are refused`() {
        val idle = ArtworkPose(listOf(listOf(0, 0, 200)))
        val good = ArtworkRules("abc1", ArtworkCell(192, 208), mapOf("idle" to idle))
        assertTrue(good.usable)
        assertEquals(idle, good.pose(AgentPose.Sad))
        assertFalse(good.copy(version = "../x").usable)
        assertFalse(good.copy(poses = mapOf("sad" to idle)).usable)
        assertFalse(good.copy(poses = mapOf("idle" to idle.copy(still = 3))).usable)
        assertFalse(good.copy(poses = mapOf("idle" to ArtworkPose(listOf(listOf(0, 0, 1))))).usable)
    }

    // ---- attention

    private fun agent(kind: String, unprompted: Boolean = false) = AgentSummary(id = "b", name = "Test Agent", attention = AgentWish(kind, 100, "Hello", unprompted))

    @Test fun `the agent joins the one attention list but keeps its own row`() {
        val a = AttentionRules.ofAgent(agent("question"))!!
        assertEquals(listOf("agent:b", "Test Agent", "Hello", true), listOf(a.id, a.name, a.text, a.agent))
        val chat = ChatAttention("11111111", AttentionKind.Done, 200, "n", "t", "repo:x", "/f")
        val shown = AttentionRules.shown(listOf(chat, a), null, emptySet())
        assertEquals(listOf(a, chat), shown)
        assertEquals(listOf(chat), AttentionRules.section(shown))
        assertEquals(listOf(chat), AttentionRules.shown(listOf(chat, a), "agent:b", emptySet()))
        assertNull(AttentionRules.ofAgent(null)); assertNull(AttentionRules.ofAgent(AgentSummary(id = "b"))); assertNull(AttentionRules.ofAgent(agent("hologram")))
    }

    @Test fun `he is announced once - unprompted also while the app is open, a reply only in the background`() {
        fun raised(a: ChatAttention, foreground: Boolean, known: Set<String> = emptySet()) = AttentionRules.toNotify(listOf(a), known, foreground, now = 1000).size
        val first = AttentionRules.ofAgent(agent("done", unprompted = true))!!; val reply = AttentionRules.ofAgent(agent("done"))!!
        assertEquals(1, raised(first, foreground = true))
        assertEquals(0, raised(first, foreground = true, known = setOf(first.key)))
        assertEquals(0, raised(reply, foreground = true)); assertEquals(1, raised(reply, foreground = false))
    }

    private fun json(s: String): JsonObject = AgentJson.parseToJsonElement(s).jsonObject

    @Test fun `cards stand between his words, and code stays inside them`() {
        val card = "```a2ui\n{\"version\":\"1.0\"}\n```"
        assertEquals(listOf(AgentRules.Part(false, "Two fit."), AgentRules.Part(true, card), AgentRules.Part(false, "Tell me.", under = true)), AgentRules.parts("Two fit.\n\n$card\n\nTell me.\n"))
        assertEquals(listOf(AgentRules.Part(true, card)), AgentRules.parts(card))
        assertEquals(listOf(AgentRules.Part(false, "```kotlin\nval a = 1\n```")), AgentRules.parts("```kotlin\nval a = 1\n```"))
        // Still being written: the end is missing.
        assertEquals(listOf(AgentRules.Part(false, "Look:"), AgentRules.Part(true, "```pi-ui\n{\"type\":\"ch")), AgentRules.parts("Look:\n```pi-ui\n{\"type\":\"ch"))
        assertEquals(emptyList<AgentRules.Part>(), AgentRules.parts("\n"))
    }

    @Test fun `the surfaces see his texts and the owner's answers, not the owner's words`() {
        val answer = AgentJson.parseToJsonElement("""{"id":"r1","name":"shortlist.submit","surfaceId":"stay1","sourceComponentId":"root","context":{"id":"a"},"summary":"Pine Lodge"}""").jsonObject
        val items = cardTranscript(listOf(said(1), said(2, mine = true), said(3, true, AgentBlock(kind = "receipt", card = answer))))
        assertEquals(listOf("m1/0", "m3/0"), items.map { it.key })
        val receipt = app.pi.protocol.a2ui.A2uiActions.receipt(items[1].key, (items[1] as app.pi.protocol.HookMessage).details)!!
        assertEquals(listOf("r1", "stay1", "Pine Lodge"), listOf(receipt.id, receipt.surfaceId, receipt.summary))
    }

    @Test fun aLastingAnswerIsOfferedOnlyWhenItsScopeIsKnown() {
        fun block(extra: String) = AgentJson.decodeFromString<AgentBlock>("""{"kind":"approval","state":"pending"$extra}""")
        assertEquals(null, block("").standing) // An older Mac.
        assertEquals(true, block(""","standing":{"scope":"tool"}""").standing!!.known)
        assertEquals(true, block(""","standing":{"scope":"site","site":"news.example.test"}""").standing!!.known)
        assertEquals(false, block(""","standing":{"scope":"site"}""").standing!!.known)
        assertEquals(false, block(""","standing":{"scope":"everything"}""").standing!!.known)
        assertEquals(false, block("").always)
    }

    @Test fun `the message box names a cloud model and nothing else`() {
        val opus = AgentModelChoice("anthropic/opus", "Opus 5.6", "Anthropic"); val m = AgentModel(here = "Qwen 4", choices = listOf(opus))
        fun line(model: AgentModel?, chosen: String? = null, vararg out: AgentOutgoing) = AgentRules.cloudLine(model, chosen, out.toList())?.let { it.name to it.kind }
        assertNull(line(m)); assertNull("an older Mac", line(null, "anthropic/opus"))
        assertEquals("Opus 5.6" to AgentRules.CloudLine.Kind.Next, line(m, "anthropic/opus"))
        // From the tap on Send until the reply has ended it never says that the message stays on the Mac.
        assertEquals("Opus 5.6" to AgentRules.CloudLine.Kind.Sending, line(m, null, AgentOutgoing("a", "hi", 1, model = "anthropic/opus")))
        assertEquals("Opus 5.6" to AgentRules.CloudLine.Kind.Answering, line(m.copy(now = opus, once = true)))
        // His own lasting setting needs no bar: the mark shows it.
        assertNull(line(m.copy(now = opus))); assertEquals(opus, m.copy(now = opus).always)
        assertNull("for one reply the setting stays the Mac", m.copy(now = opus, once = true).always)
        assertNull("a message that was turned down goes nowhere", line(m, null, AgentOutgoing("a", "hi", 1, refused = true, model = "anthropic/opus")))
        assertEquals(AgentRules.CloudLine("Opus 5.6", AgentRules.CloudLine.Kind.Missed), AgentRules.cloudLine(m, null, emptyList(), "anthropic/opus"))
        assertEquals("the next choice is what counts", AgentRules.CloudLine.Kind.Next, AgentRules.cloudLine(m, "anthropic/opus", emptyList(), "anthropic/opus")?.kind)
        assertEquals(listOf(true, false, false, false), AgentRules.CloudLine.Kind.entries.map { AgentRules.CloudLine("x", it).backTo })
    }

    @Test fun `an older Mac says nothing about models and an outgoing message keeps its own`() {
        assertNull(AgentJson.decodeFromString<AgentView>("""{"kind":"agent","id":"a"}""").model)
        assertNull(AgentJson.decodeFromString<AgentView>("""{"kind":"agent","id":"a","model":null}""").model)
        val kept = AgentOutgoing("a", "hi", 1, model = "anthropic/opus")
        assertEquals(kept, AgentJson.decodeFromString<AgentOutgoing>(AgentJson.encodeToString(AgentOutgoing.serializer(), kept)))
    }

    @Test fun `without a model on the Mac he goes back to his own`() {
        fun model(rest: String) = AgentJson.decodeFromString<AgentView>("""{"kind":"agent","id":"assistant","engine":"pi","model":{"here":"","now":{"id":"a/x","name":"X"},"choices":[{"id":"a/x","name":"X"},{"id":"a/y","name":"Y"}]$rest}}""")
        val plain = model(""); assertTrue(plain.onPi); assertTrue(plain.model!!.cloudOnly); assertEquals("a/x", plain.model.always?.id)
        assertEquals("a/y", model(""","once":true,"usual":{"id":"a/y","name":"Y"}""").model!!.always?.id)
        assertEquals(false, AgentJson.decodeFromString<AgentView>("""{"kind":"agent","id":"a","model":{"here":"Local","choices":[]}}""").model!!.cloudOnly)
    }

    @Test fun `a new conversation does not stand behind the old one, and what is on its way stays until it is there`() {
        val old = AgentHistory(listOf(AgentMessage("o1", 40.0, "user"), AgentMessage("o2", 41.0)))
        val cleared = AgentView(id = "assistant", messages = listOf(AgentMessage("n1", 1_000_000.0, "user")))
        assertEquals(listOf("n1"), AgentRules.merge(old, cleared).messages.map { it.id })
        val sent = AgentOutgoing("a", "hi", 1, seq = 42)
        assertEquals(listOf(sent), AgentRules.unsent(listOf(sent), old.messages))
        assertEquals(emptyList<AgentOutgoing>(), AgentRules.unsent(listOf(sent), old.messages + AgentMessage("wait:a", 42.0, "user")))
    }

    @Test fun `typed words answer the one open field, and Stop is there while a question holds him up`() {
        fun ask(id: String, vararg options: String, state: String = "pending") = AgentMessage(id, blocks = listOf(AgentBlock(kind = "question", state = state, options = options.map { AgentOption(it, it) })))
        val view = AgentView(id = "assistant", engine = "pi", mood = "needs_you")
        assertEquals("ask:1", AgentRules.field(view.copy(waiting = listOf(ask("ask:1"), ask("ask:2", "Yes", "No")))))
        assertNull("which of the two?", AgentRules.field(view.copy(waiting = listOf(ask("ask:1"), ask("ask:2")))))
        assertNull(AgentRules.field(view.copy(waiting = listOf(ask("ask:1", state = "answered")))))
        assertNull("Rakazo takes no such answer", AgentRules.field(view.copy(engine = "", waiting = listOf(ask("ask:1")))))
        assertNull(AgentRules.field(null))
        assertTrue(AgentRules.stoppable(view)); assertTrue(AgentRules.stoppable(view.copy(mood = "working", engine = "")))
        assertEquals(false, AgentRules.stoppable(view.copy(mood = "idle"))); assertEquals(false, AgentRules.stoppable(view.copy(engine = "")))
    }

    @Test fun `files hold Send until they have arrived, and stay out of fields and commands`() {
        val there = app.pi.ui.StagedFile("/x", "a.pdf", 1, stored = "id"); val coming = there.copy(stored = null, transfer = app.pi.ui.StagedFile.Transfer.Sending(0.5f))
        val failed = coming.copy(transfer = app.pi.ui.StagedFile.Transfer.Failed(app.pi.ui.StagedFile.Reason.Connection))
        assertTrue("a file needs no words", AgentRules.ready("", false, listOf(there)))
        assertFalse(AgentRules.ready("Look", false, listOf(there, coming))); assertFalse(AgentRules.ready("Look", false, listOf(failed)))
        assertFalse(AgentRules.ready("", false, emptyList())); assertTrue(AgentRules.ready("Look", false, emptyList()))
        // The words go alone.
        assertTrue(AgentRules.ready("Main St", true, listOf(coming))); assertFalse(AgentRules.ready("", true, listOf(there)))
        for (command in listOf("/wallet", " !ls")) { assertFalse(AgentRules.takesFiles(command, false)); assertTrue(AgentRules.ready(command, false, listOf(coming))) }
    }

    @Test fun `the live card that an older Mac still sends is not drawn, and the rest of the chat stays`() {
        fun card(seq: Double) = AgentMessage("sessions:$seq", seq, "agent", blocks = listOf(AgentBlock(kind = "text", text = "Coding sessions", sessions = listOf(CodingRow("cs-1", "Pause")))))
        val said = (0..3).map { AgentMessage("m$it", it.toDouble(), "agent") }
        val first = AgentRules.merge(AgentHistory(), view(said.take(3) + card(2.2)))
        assertEquals(listOf("m0", "m1", "m2"), first.messages.map { it.id })
        assertEquals(listOf("m0", "m1", "m2", "m3"), AgentRules.merge(first, view(said.drop(2) + card(3.2))).messages.map { it.id })
        assertEquals(listOf("m0", "m1"), AgentRules.prepend(AgentHistory(said.drop(1), 1), 1, listOf(said[0], card(0.2)), null).messages.take(2).map { it.id })
        // An older notice is a message like any other, with its button.
        val notice = AgentMessage("n", 4.0, "agent", blocks = listOf(AgentBlock(kind = "text", text = "\"Pause\" has finished."), AgentBlock(kind = "session", label = "Pause")))
        assertEquals("n", AgentRules.merge(first, view(said.drop(2) + notice)).messages.last().id)
    }

    @Test fun `the rows for Coding come with the list, and what is in sight is not named twice`() {
        val list = AgentJson.parseToJsonElement("""{"coding":[{"id":"cs-1","chat":"a","name":"Pause","status":"ok","waits":true,"project":"demo","later":1},{"id":"cs-2","chat":"b","status":"working","project":"other"},{"id":"cs-3","chat":"c","status":"done","project":"demo"},7]}""") as JsonObject
        val rows = StudioCoding.parse(list)
        assertEquals(listOf("cs-1", "cs-2", "cs-3"), rows.map { it.id }); assertEquals(emptyList<CodingRow>(), StudioCoding.parse(JsonObject(emptyMap())))
        assertEquals(setOf("a", "b"), StudioCoding.inSight(rows, false, false)); assertEquals(setOf("a", "b", "c"), StudioCoding.inSight(rows, false, true))
        // Nothing waits: folded, the card names nobody.
        assertEquals(emptySet<String>(), StudioCoding.inSight(rows.drop(1), false, true)); assertEquals(setOf("b"), StudioCoding.inSight(rows.drop(1), true, false))
        assertEquals(listOf("cs-1", "cs-3"), StudioCoding.of(rows, "/code/demo").map { it.id }); assertEquals(3, StudioCoding.of(rows, null).size); assertEquals(0, StudioCoding.of(rows, "scratch").size)
    }

    @Test fun `only an address of a session and a known kind is a place`() {
        assertEquals("cs-1a2b3c" to "checklist", StudioPlaces.parse("https://studio.invalid/session/cs-1a2b3c/checklist"))
        for (other in listOf("https://example.org/session/cs-1/session", "https://studio.invalid/session/cs-1", "https://studio.invalid/session/cs-1/approve", "https://studio.invalid/session/../session", "https://studio.invalid.example.org/session/cs-1/session", "intent://x"))
            assertNull(other, StudioPlaces.parse(other))
        assertFalse(StudioPlaces.follow("https://example.org"))
    }

    /** openspec short-handoff-card: a line says who gets it when a specialist's card can be pressed. */
    @Test fun aCardThatSendsSomethingIsToldFromOneThatOnlyShows() {
        assertTrue(AgentRules.asksToPress("Two fit.\n\n```a2ui\n{\"action\":{\"event\":{\"name\":\"element.ProductPicks.pick\"}}}\n```"))
        assertTrue(AgentRules.asksToPress("```pi-ui\n{\"type\": \"choice\"}\n```"))
        assertFalse(AgentRules.asksToPress("```pi-ui\n{\"type\":\"chart\"}\n```")); assertFalse(AgentRules.asksToPress("The \"event\": is on Friday."))
    }
}
