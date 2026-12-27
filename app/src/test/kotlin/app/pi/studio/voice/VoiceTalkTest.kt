package app.pi.studio.voice

import app.pi.studio.agent.AgentMessage
import app.pi.studio.agent.AgentBlock
import app.pi.protocol.AssistantText
import app.pi.protocol.ErrorText
import app.pi.protocol.UserMessage
import app.pi.studio.voice.SilenceWatch.Verdict
import app.pi.studio.voice.VoiceDo.Fill
import app.pi.studio.voice.VoiceDo.Finish
import app.pi.studio.voice.VoiceDo.Hush
import app.pi.studio.voice.VoiceDo.Record
import app.pi.studio.voice.VoiceDo.Say
import app.pi.studio.voice.VoiceDo.SayCardWaits
import app.pi.studio.voice.VoiceDo.Send
import app.pi.studio.voice.VoiceDo.Tell
import app.pi.studio.voice.VoiceDo.Understand
import app.pi.studio.voice.VoiceState.Listening
import app.pi.studio.voice.VoiceState.Quiet
import app.pi.studio.voice.VoiceState.Speaking
import app.pi.studio.voice.VoiceState.Understood
import app.pi.studio.voice.VoiceState.Waiting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec run-assistant-on-pi D13, specs/assistant-voice. */
class VoiceTalkTest {
    private val nothing = emptyList<VoiceDo>()
    private val asked = VoiceScene(owner = "u1")
    private val answered = VoiceScene(owner = "u1", answer = "a1" to "It rains.")
    private fun talk(scene: VoiceScene = VoiceScene(owner = "u0")) = VoiceTalk().also { it.see(scene) }
    /** Spoken and sent; his answer is awaited. */
    private fun waiting() = talk().apply {
        press(); recorded(true); understood("Weather?", free = true, connected = true); shown("Weather?", connected = true); see(asked)
        assertEquals(Waiting(), state)
    }

    @Test fun listenReadsOneAnswerAndATapStopsIt() {
        val t = talk(answered)
        assertEquals("nothing is read by itself", Quiet, t.state)
        assertEquals(listOf(Hush, Say("It rains.")), t.listen("a1", "It rains."))
        assertEquals(listOf(Hush, Say("Old.")), t.listen("a0", "Old."))
        assertEquals(Speaking("a0"), t.state)
        assertEquals(listOf(Hush), t.listen("a0", "Old."))
        assertEquals(Quiet, t.state)
        t.listen("a1", "It rains.")
        assertEquals(listOf(Hush), t.said())
        assertEquals(Quiet, t.state)
    }

    @Test fun theOwnersOwnMessageStopsIt() {
        val t = talk(answered)
        t.listen("a1", "It rains.")
        assertEquals("the same chat changes", nothing, t.see(answered.copy(answer = null)))
        assertEquals(listOf(Hush), t.see(VoiceScene(owner = "u2")))
        assertEquals(Quiet, t.state)
        val w = waiting()
        assertEquals(listOf(Hush), w.see(VoiceScene(owner = "u2")))
        assertEquals("his answer to something typed is not read", nothing, w.see(VoiceScene(owner = "u2", answer = "a2" to "Yes.")))
    }

    @Test fun talkGoesFromSpeechToHisVoice() {
        val t = talk()
        assertEquals(listOf(Hush, Record), t.press())
        assertEquals(listOf(Finish), t.press())
        assertEquals(listOf(Understand), t.recorded(speech = true))
        assertEquals(listOf(Fill("Weather?")), t.understood(" Weather? ", free = true, connected = true))
        assertEquals(Understood("Weather?"), t.state)
        assertEquals(listOf(Send), t.shown("Weather?", connected = true))
        assertEquals(nothing, t.see(asked))
        assertEquals(Waiting(), t.state)
        assertEquals(listOf(Say("It rains.")), t.see(answered))
        t.said()
        assertEquals("said once", nothing, t.see(answered))
        assertEquals(Quiet, t.state)
    }

    @Test fun pressingWhileHeReadsStopsHimAndListens() {
        val t = waiting()
        t.see(answered)
        assertEquals(listOf(Hush, Record), t.press())
        assertEquals(Listening, t.state)
        assertEquals("the old answer stays quiet", nothing, t.see(answered))
    }

    @Test fun aWaitingCardIsAnnouncedOnceAndASpokenYesDoesNotReachIt() {
        val t = waiting()
        val card = asked.copy(card = "c1")
        assertEquals(listOf(SayCardWaits), t.see(card))
        assertEquals(nothing, t.said())
        assertEquals("told once", nothing, t.see(card.copy(answer = null)))
        // He speaks instead of pressing: the words stay in the message box, and nothing is sent.
        t.press(); t.recorded(true)
        assertEquals(listOf(Fill("Yes"), Hush, Tell(VoiceNote.CardWaits)), t.understood("Yes", free = true, connected = true))
        assertEquals(Quiet, t.state)
        // A card that appears while the words are shown holds them back as well.
        val late = talk()
        late.press(); late.recorded(true); late.understood("Yes", free = true, connected = true)
        late.see(VoiceScene(owner = "u0", card = "c1"))
        assertEquals(listOf(Hush, Tell(VoiceNote.CardWaits)), late.shown("Yes", connected = true))
    }

    @Test fun afterTheCardWasPressedHisAnswerIsRead() {
        val t = waiting()
        t.see(asked.copy(card = "c1"))
        assertEquals("while he still speaks", nothing, t.see(answered))
        assertEquals(listOf(Say("It rains.")), t.said())
    }

    @Test fun aLostConnectionKeepsWhatWasUnderstood() {
        val t = talk()
        t.press(); t.recorded(true)
        assertEquals(listOf(Fill("Hello"), Hush, Tell(VoiceNote.Lost)), t.understood("Hello", free = true, connected = false))
        t.press(); t.recorded(true); t.understood("Hello", free = true, connected = true)
        assertEquals("nothing is taken out of the box", listOf(Hush, Tell(VoiceNote.Lost)), t.shown("Hello", connected = false))
        t.listen("a1", "Text")
        assertEquals(listOf(Hush, Tell(VoiceNote.Unreachable)), t.failed(VoiceNote.Unreachable))
        assertEquals("told once", nothing, t.failed(VoiceNote.Unreachable))
    }

    @Test fun whatTheOwnerWritesIsNeverSentForHim() {
        val t = talk()
        t.press(); t.recorded(true)
        assertEquals(listOf(Fill("and this"), Hush), t.understood("and this", free = false, connected = true))
        t.press(); t.recorded(true); t.understood("Hello", free = true, connected = true)
        assertEquals("changed meanwhile", listOf(Hush), t.shown("Hello you", connected = true))
        // He pressed Send himself before the moment was over: it is still his spoken message.
        t.press(); t.recorded(true); t.understood("Hello", free = true, connected = true)
        t.see(asked)
        assertEquals(nothing, t.shown("", connected = true))
        assertEquals(Waiting(), t.state)
    }

    @Test fun aCallOrLeavingStopsEveryState() {
        for (reach in listOf<VoiceTalk.() -> Unit>({ press() }, { press(); recorded(true) }, { press(); recorded(true); understood("a", true, true) }, { listen("a", "b") })) {
            val t = talk().apply(reach)
            assertEquals(listOf(Hush), t.stop())
            assertEquals(Quiet, t.state)
            // What comes in late changes nothing.
            assertEquals(nothing, t.recorded(true) + t.understood("a", true, true) + t.shown("a", true) + t.said() + t.stop())
        }
        assertEquals(listOf(Hush), waiting().stop())
    }

    @Test fun whatWillNeverBeAnsweredIsNotAwaited() {
        fun sent() = talk().apply { press(); recorded(true); understood("Hello", free = true, connected = true); assertEquals(listOf(VoiceDo.Send), shown("Hello", connected = true)) }
        assertEquals("sent once", nothing, sent().shown("Hello", connected = true))
        assertEquals("turned down, or a package took it", listOf(Hush), sent().settled())
        assertEquals(listOf(Hush, Tell(VoiceNote.Lost)), sent().lost())
        assertEquals(listOf(Hush, Tell(VoiceNote.Lost)), waiting().lost())
        // It is in the conversation: that it left the phone says nothing any more.
        assertEquals(nothing, waiting().settled())
        assertEquals("he is done without a word", listOf(Hush), waiting().silent())
        val reading = talk(answered).apply { listen("a1", "It rains.") }
        assertEquals("what is here is read to its end", nothing, reading.lost() + reading.settled() + reading.silent())
        val shown = talk().apply { press(); recorded(true); understood("Hello", free = true, connected = true) }
        assertEquals("not sent yet", nothing, shown.settled())
    }

    @Test fun nothingSaidIsNotSent() {
        val t = talk()
        t.press()
        assertEquals(listOf(Hush, Tell(VoiceNote.NothingHeard)), t.recorded(speech = false))
        t.press(); t.recorded(true)
        assertEquals(listOf(Hush, Tell(VoiceNote.NothingHeard)), t.understood(" ", free = true, connected = true))
    }

    @Test fun speechIsNeverACommand() {
        assertEquals("rm the file", VoiceTalk.message("!! rm the file"))
        assertEquals("clear", VoiceTalk.message(" /clear"))
        assertEquals("Yes! Do it / now.", VoiceTalk.message("Yes! Do it / now."))
    }

    @Test fun onlyHisLastFinishedWordsAreTheAnswer() {
        val user = UserMessage("u1", 0, "Weather?")
        val items = listOf(AssistantText("a0", 0, "Before"), user, AssistantText("a1", 0, "I look."), AssistantText("a2", 0, "It rains."), AssistantText("a3", 0, " "))
        assertEquals(VoiceScene("u1", "a2" to "It rains.", null), VoiceScene.of(items, streaming = false, card = null))
        assertEquals(VoiceScene("u1", null, "c"), VoiceScene.of(items, streaming = true, card = "c"))
        assertEquals("not the one before", VoiceScene("u1"), VoiceScene.of(items.take(2), streaming = false, card = null))
        assertEquals(VoiceScene(), VoiceScene.of(emptyList(), streaming = false, card = null))
    }

    @Test fun aStoppedOrFailedTurnIsNotReadAndNotAwaited() {
        val cut = listOf(UserMessage("u1", 0, "Weather?"), AssistantText("a1", 0, "It ra"), ErrorText("e1", 0, kind = ErrorText.Kind.Aborted))
        val scene = VoiceScene.of(cut, streaming = false, card = null)
        assertEquals(VoiceScene("u1", broken = true), scene)
        val t = waiting()
        assertEquals(listOf(Hush), t.see(scene))
        assertEquals(Quiet, t.state)
        // An error that was got over does not matter.
        assertEquals("a2" to "It rains.", VoiceScene.of(cut + AssistantText("a2", 0, "It rains."), streaming = false, card = null).answer)
    }

    private fun SilenceWatch.feed(level: Int, ms: Int): Verdict {
        repeat(ms / SilenceWatch.FRAME_MS) { val v = hear(level); if (v != Verdict.Go) return v }
        return Verdict.Go
    }

    @Test fun silenceEndsTheRecordingAndAShortPauseDoesNot() {
        val w = SilenceWatch()
        assertEquals(Verdict.Go, w.feed(60, 2_000))
        assertFalse(w.speech)
        assertEquals(Verdict.Go, w.feed(2_500, 1_000))
        assertTrue(w.speech)
        assertEquals(Verdict.Go, w.feed(60, 1_000))
        assertEquals(Verdict.Go, w.feed(2_500, 1_000))
        assertEquals(Verdict.Done, w.feed(60, 2_000))
        assertEquals("nobody speaks", Verdict.Nothing, SilenceWatch().feed(60, 9_000))
        // Speaking at once, in a loud room, and someone who never stops.
        val loud = SilenceWatch()
        assertEquals(Verdict.Go, loud.feed(4_000, 1_000)); assertTrue(loud.speech)
        assertEquals(Verdict.Done, loud.feed(450, 2_000))
        val long = SilenceWatch()
        var last = Verdict.Go
        repeat(121) { if (last == Verdict.Go) { last = long.feed(3_000, 800); if (last == Verdict.Go) last = long.feed(100, 200) } }
        assertEquals(Verdict.Done, last)
    }

    @Test fun loudness() {
        assertEquals(0, SilenceWatch.level(ShortArray(0), 0))
        assertEquals(1000, SilenceWatch.level(shortArrayOf(1000, -1000, 7), 2))
    }

    @Test fun hisOwnScreenIsReadAsAConversation() {
        fun said(id: String, seq: Double, text: String, mine: Boolean = false, note: String? = null) = AgentMessage(id, seq, if (mine) "user" else "agent",
            blocks = listOfNotNull(AgentBlock(kind = "text", text = text).takeIf { text.isNotEmpty() }, note?.let { AgentBlock(kind = "note", note = it) }))
        val ask = said("u1", 4.0, "Weather?", mine = true); val rain = said("a1", 6.0, "It rains.\n\n```a2ui\n{}\n```\n\nTake a coat.")
        fun scene(vararg m: AgentMessage, working: Boolean = false, card: List<AgentMessage> = emptyList()) = VoiceScene.ofAgent(m.toList(), working, card)
        assertEquals(VoiceScene(), scene())
        assertEquals("the card is not read", VoiceScene("u1", "a1" to "It rains.\n\nTake a coat."), scene(ask, rain))
        assertEquals("not while he works", VoiceScene("u1"), scene(ask, rain, working = true))
        assertEquals("nothing to read yet", VoiceScene("u1"), scene(ask))
        assertEquals("his answer to the one before is not the answer", VoiceScene("u2"), scene(ask, rain, said("u2", 7.0, "And now?", mine = true)))
        // On its way it has a passing name. Getting the lasting one must not look like another message.
        assertEquals(VoiceScene("u1"), scene(ask, rain, said("wait:x", 7.0, "And now?", mine = true)))
        assertEquals("a line about something else is not his answer", VoiceScene("u1", "a1" to "Yes."), scene(ask, said("a1", 6.0, "Yes."), said("said:1", 6.5, "Backup done.")))
        assertEquals("half an answer is not read", VoiceScene("u1", broken = true), scene(ask, said("a1", 6.0, "It ra", note = "stopped")))
        assertEquals("c1", scene(ask, card = listOf(said("c1", 6.3, "May I?"))).card)
    }
}
