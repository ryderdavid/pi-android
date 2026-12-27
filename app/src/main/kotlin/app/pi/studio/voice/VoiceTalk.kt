package app.pi.studio.voice

import app.pi.studio.agent.AgentMessage
import app.pi.studio.agent.AgentRules
import app.pi.protocol.AssistantText
import app.pi.protocol.ErrorText
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage

// What voice does and when it stops (openspec run-assistant-on-pi D13). No Android here, so that it is tested on the JVM.

internal sealed interface VoiceState {
    data object Quiet : VoiceState
    data object Listening : VoiceState
    /** The recording is with the Mac. */
    data object Understanding : VoiceState
    /** What was understood is in the message box for a moment before it is [sent]. */
    data class Understood(val text: String, val sent: Boolean = false) : VoiceState
    /** His answer to what was said is awaited. [told]: the waiting card the owner was told about. */
    data class Waiting(val told: String? = null) : VoiceState
    /** [key]: the answer that is read. Null: the words that a card waits, after which [back] goes on. */
    data class Speaking(val key: String?, val back: Waiting? = null) : VoiceState
}

/** What the owner is told when voice ends without having done its work. */
internal enum class VoiceNote { NothingHeard, CardWaits, Lost, Off, Limit, Key, Busy, Unreachable, NoSound }

internal sealed interface VoiceDo {
    data object Record : VoiceDo
    /** Ends the recording and keeps it. */
    data object Finish : VoiceDo
    data object Understand : VoiceDo
    /** Puts the text into the message box, after what is there. */
    data class Fill(val text: String) : VoiceDo
    data object Send : VoiceDo
    data class Say(val text: String) : VoiceDo
    data object SayCardWaits : VoiceDo
    /** Ends sound, recording and requests at once and drops them. */
    data object Hush : VoiceDo
    data class Tell(val note: VoiceNote) : VoiceDo
}

/** The conversation as far as voice is concerned. */
internal data class VoiceScene(
    val owner: String? = null,
    /** His finished answer to that message, by key and text. */
    val answer: Pair<String, String>? = null,
    /** The card that waits for a press. */
    val card: String? = null,
    /** The turn was stopped or failed: half an answer is not read. */
    val broken: Boolean = false,
) {
    companion object {
        fun of(transcript: List<TranscriptItem>, streaming: Boolean, card: String?): VoiceScene {
            val asked = transcript.indexOfLast { it is UserMessage }
            // Only what he says last: what he writes between two steps is about the work.
            val last = if (streaming) null else transcript.subList(asked + 1, transcript.size).lastOrNull {
                (it is AssistantText && !it.streaming && it.text.isNotBlank()) || (it is ErrorText && it.kind != ErrorText.Kind.Truncated)
            }
            return VoiceScene(transcript.getOrNull(asked)?.key, (last as? AssistantText)?.let { it.key to it.text }, card, last is ErrorText)
        }

        /** The same for his own screen. What the owner wrote counts once it is in the conversation, where it gets its lasting name. */
        fun ofAgent(messages: List<AgentMessage>, working: Boolean, waiting: List<AgentMessage>): VoiceScene {
            val own = messages.filterNot { it.id.startsWith("said:") || it.id.startsWith("wait:") || it.id.startsWith("ask:") }
            val asked = own.indexOfLast { it.mine }
            val last = if (working || messages.any { it.id.startsWith("wait:") }) null else own.subList(asked + 1, own.size).lastOrNull()
            val broken = last?.blocks.orEmpty().any { it.kind == "note" }
            val text = last?.blocks.orEmpty().filter { it.kind == "text" }.flatMap { AgentRules.parts(it.text) }.filterNot { it.card }.joinToString("\n\n") { it.text }
            return VoiceScene(own.getOrNull(asked)?.id, last?.let { it.id to text }?.takeIf { !broken && text.isNotBlank() }, waiting.lastOrNull()?.id, broken)
        }
    }
}

internal class VoiceTalk {
    var state: VoiceState = VoiceState.Quiet
        private set
    private var scene = VoiceScene()

    private fun to(next: VoiceState, vararg does: VoiceDo): List<VoiceDo> { state = next; return does.toList() }
    private fun quiet(vararg does: VoiceDo) = to(VoiceState.Quiet, *does)

    /** The Listen action on an answer. On the one being read it stops. */
    fun listen(key: String, text: String): List<VoiceDo> =
        if ((state as? VoiceState.Speaking)?.key == key) stop() else to(VoiceState.Speaking(key), VoiceDo.Hush, VoiceDo.Say(text))

    /** The Talk button. */
    fun press(): List<VoiceDo> = when (state) {
        VoiceState.Listening -> listOf(VoiceDo.Finish)
        VoiceState.Understanding, is VoiceState.Understood -> stop()
        else -> to(VoiceState.Listening, VoiceDo.Hush, VoiceDo.Record)
    }

    /** A tap on Stop, a call, another app's sound, unplugged headphones, or the chat is left. Text in the message box stays. */
    fun stop(): List<VoiceDo> = if (state == VoiceState.Quiet) emptyList() else quiet(VoiceDo.Hush)

    fun recorded(speech: Boolean): List<VoiceDo> = when {
        state != VoiceState.Listening -> emptyList()
        speech -> to(VoiceState.Understanding, VoiceDo.Understand)
        else -> quiet(VoiceDo.Hush, VoiceDo.Tell(VoiceNote.NothingHeard))
    }

    /** [free]: the message box is empty. Otherwise the owner is writing, and sends it himself. */
    fun understood(raw: String, free: Boolean, connected: Boolean): List<VoiceDo> {
        if (state != VoiceState.Understanding) return emptyList()
        val text = message(raw)
        return when {
            text.isEmpty() -> quiet(VoiceDo.Hush, VoiceDo.Tell(VoiceNote.NothingHeard))
            // A spoken "yes" must not even look like an answer to a card.
            scene.card != null -> quiet(VoiceDo.Fill(text), VoiceDo.Hush, VoiceDo.Tell(VoiceNote.CardWaits))
            !connected -> quiet(VoiceDo.Fill(text), VoiceDo.Hush, VoiceDo.Tell(VoiceNote.Lost))
            !free -> quiet(VoiceDo.Fill(text), VoiceDo.Hush)
            else -> to(VoiceState.Understood(text), VoiceDo.Fill(text))
        }
    }

    /** The moment to read what was understood is over. [box]: what the message box holds now. */
    fun shown(box: String, connected: Boolean): List<VoiceDo> {
        val said = (state as? VoiceState.Understood)?.takeIf { !it.sent } ?: return emptyList()
        return when {
            box != said.text -> quiet(VoiceDo.Hush)
            scene.card != null -> quiet(VoiceDo.Hush, VoiceDo.Tell(VoiceNote.CardWaits))
            !connected -> quiet(VoiceDo.Hush, VoiceDo.Tell(VoiceNote.Lost))
            // It becomes Waiting when the message is in the chat.
            else -> to(said.copy(sent = true), VoiceDo.Send)
        }
    }

    /** The conversation changed. */
    fun see(next: VoiceScene): List<VoiceDo> {
        val before = scene
        scene = next
        val wrote = next.owner != null && next.owner != before.owner
        val now = state
        return when {
            now is VoiceState.Understood && wrote -> { state = VoiceState.Waiting(); see(next) }
            // The owner's own message. The first look at a chat is not one.
            wrote && before.owner != null && (now is VoiceState.Speaking || now is VoiceState.Waiting) -> quiet(VoiceDo.Hush)
            now !is VoiceState.Waiting -> emptyList()
            next.broken -> quiet(VoiceDo.Hush)
            next.card != null && next.card != now.told -> to(VoiceState.Speaking(null, VoiceState.Waiting(next.card)), VoiceDo.SayCardWaits)
            next.answer != null && next.card == null -> to(VoiceState.Speaking(next.answer.first), VoiceDo.Say(next.answer.second))
            else -> emptyList()
        }
    }

    /** Everything was said. */
    fun said(): List<VoiceDo> {
        val now = state as? VoiceState.Speaking ?: return emptyList()
        if (now.back == null) return quiet(VoiceDo.Hush)
        state = now.back
        return see(scene)
    }

    /** What was said has left the phone and will not be in the conversation. There is no answer to wait for. */
    fun settled(): List<VoiceDo> = if ((state as? VoiceState.Understood)?.sent == true) quiet(VoiceDo.Hush) else emptyList()

    /** He is done and there is nothing to read. */
    fun silent(): List<VoiceDo> = if (state is VoiceState.Waiting) quiet(VoiceDo.Hush) else emptyList()

    /** The Mac has not been heard for a while. What is being read goes on; an answer cannot be waited for. */
    fun lost(): List<VoiceDo> = if (state is VoiceState.Waiting || (state as? VoiceState.Understood)?.sent == true) failed(VoiceNote.Lost) else emptyList()

    fun failed(note: VoiceNote): List<VoiceDo> = if (state == VoiceState.Quiet) emptyList() else quiet(VoiceDo.Hush, VoiceDo.Tell(note))

    companion object {
        /** Speech is a message, never a command: nothing said may run something on the Mac or open a menu. */
        fun message(raw: String): String = raw.trim().trimStart('/', '!', '！', ' ').trim()
    }
}

/** Notices when the owner has finished speaking, from the loudness of [FRAME_MS] of sound each. */
internal class SilenceWatch {
    enum class Verdict { Go, Done, Nothing }
    private var floor = FLOOR
    private var loud = 0
    private var still = 0
    private var frames = 0
    var speech = false; private set

    fun hear(level: Int): Verdict {
        frames++
        // The quietest that was heard, slowly forgotten when the place gets louder.
        floor = if (level < floor) level.toDouble().coerceAtLeast(1.0) else floor * 1.003
        if (level > maxOf(floor * 3, 300.0)) { loud++; still = 0 } else { loud = 0; still++ }
        if (loud >= 4) speech = true
        return when {
            frames >= LONGEST_MS / FRAME_MS -> if (speech) Verdict.Done else Verdict.Nothing
            speech && still >= PAUSE_MS / FRAME_MS -> Verdict.Done
            !speech && frames >= PATIENCE_MS / FRAME_MS -> Verdict.Nothing
            else -> Verdict.Go
        }
    }

    companion object {
        const val FRAME_MS = 20
        const val PAUSE_MS = 1_800
        const val PATIENCE_MS = 8_000
        /** The Mac takes a little more (HEAR_SECONDS). */
        const val LONGEST_MS = 120_000
        private const val FLOOR = 400.0
        /** Loudness of 16-bit samples. */
        fun level(samples: ShortArray, count: Int): Int {
            if (count <= 0) return 0
            var sum = 0.0
            for (i in 0 until count) sum += samples[i].toDouble() * samples[i]
            return kotlin.math.sqrt(sum / count).toInt()
        }
    }
}
