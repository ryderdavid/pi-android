package app.pi.studio.agent

import app.pi.i18n.tr
import app.pi.ui.render.FoldedText
import app.pi.ui.StagedFile

/** What the character does. [wire] is the pose's name in the artwork's rules. */
internal enum class AgentPose(val wire: String) {
    Idle("idle"), Greet("greet"), Work("work"), Ask("ask"), Done("done"), Sad("sad");
    /** Marks a moment rather than a state. */
    val once: Boolean get() = this == Greet || this == Done
}

/** How somebody is spoken of. The owner sets it for each of the team; the assistant is he. */
internal enum class Spoken(val wire: String, val isRunning: String) {
    He("he", "he is running"), She("she", "she is running"), They("they", "they are running");
    val label get() = when (this) { He -> tr("他", "He / him"); She -> tr("她", "She / her"); They -> tr("TA", "They / them") }
    companion object { fun of(wire: String?) = entries.firstOrNull { it.wire == wire } ?: He }
}

/** The name plate: his name, or in words what he is doing or what is wrong. */
internal data class AgentPlate(val text: String, val tone: Tone) { enum class Tone { Name, Busy, Trouble } }

/** The conversation as far as it is loaded, oldest first. */
internal data class AgentHistory(val messages: List<AgentMessage> = emptyList(), val olderCursor: Long? = null)

internal object AgentRules {
    /** A celebration older than this is not worth showing any more. */
    private const val FRESH_MS = 60_000L

    /**
     * Puts the newest page on what was already loaded. If the two do not touch, because much was said while
     * the phone was away, the older part is dropped and read again on demand: a gap must never look complete.
     */
    fun merge(loaded: AgentHistory, view: AgentView): AgentHistory {
        val newest = view.messages.filterNot(::coding)
        val first = newest.firstOrNull()?.seq ?: return AgentHistory(olderCursor = view.olderCursor)
        val before = loaded.messages.filter { it.seq < first }
        val touches = loaded.messages.any { it.seq >= first }
        return if (before.isEmpty() || !touches) AgentHistory(newest, view.olderCursor)
        else AgentHistory(before + newest, loaded.olderCursor)
    }

    /** Puts an older page in front. A page that no longer fits, because the start moved meanwhile, is ignored. */
    fun prepend(loaded: AgentHistory, asked: Long, page: List<AgentMessage>, olderCursor: Long?): AgentHistory {
        if (loaded.olderCursor != asked) return loaded
        val known = loaded.messages.mapTo(HashSet()) { it.id }
        return AgentHistory(page.filter { it.id !in known && !coding(it) } + loaded.messages, olderCursor)
    }

    /** The live card of the coding sessions, which an older Mac still sends. It is in Coding now, and was never part of what was said. */
    private fun coding(m: AgentMessage) = m.blocks.any { it.sessions.isNotEmpty() }

    /** Written messages the conversation does not contain yet. */
    fun unsent(outbox: List<AgentOutgoing>, messages: List<AgentMessage>, over: List<String> = emptyList()): List<AgentOutgoing> {
        val places = messages.filter { it.mine }.mapTo(HashSet()) { it.seq.toLong() }
        val newest = messages.lastOrNull()?.seq ?: -1.0
        return outbox.filter { if (it.after != null) messages.none { m -> m.mine && m.seq >= it.after } else it.seq == null || (it.id !in over && it.seq !in places && it.seq > newest) }
    }

    /**
     * Notes which of the written messages the Mac already shows. It does so before it answers for them, as
     * `wait:<frame>`, and the frame ends with the name that the phone gave the message.
     */
    fun placed(outbox: List<AgentOutgoing>, messages: List<AgentMessage>): List<AgentOutgoing> {
        if (outbox.none { it.seq == null && it.place == null }) return outbox
        val waits = messages.filter { it.mine && it.id.startsWith("wait:") }
        return outbox.map { o -> if (o.seq != null || o.place != null) o else waits.firstOrNull { it.id.endsWith(o.id) }?.let { o.copy(place = it.seq.toLong()) } ?: o }
    }

    /** The written messages to draw below the conversation: not those that stand in it already, unless they were turned down. */
    fun drawn(outbox: List<AgentOutgoing>, messages: List<AgentMessage>): List<AgentOutgoing> {
        val newest = messages.lastOrNull()?.seq ?: -1.0
        return unsent(outbox, messages).filter { it.refused || it.seq != null || it.place == null || it.place > newest }
    }

    /** The one field that waits for words, which is answered in the message box. His Pi session only: Rakazo has forms for it. */
    fun field(view: AgentView?): String? =
        view?.takeIf { it.onPi }?.waiting.orEmpty().filter { m -> m.blocks.any { it.kind == "question" && it.pending && it.options.isEmpty() } }.singleOrNull()?.id

    /** Whether the staged files go with this draft. A field takes words only, and `/` and `!` are commands (openspec assistant-attachments D6). */
    fun takesFiles(draft: String, answersField: Boolean) = !answersField && draft.trimStart().firstOrNull().let { it != '/' && it != '!' }

    /** Whether Send is lit: there is something to say, and what would go with it has arrived. */
    fun ready(draft: String, answersField: Boolean, staged: List<StagedFile>): Boolean =
        if (staged.isEmpty() || !takesFiles(draft, answersField)) draft.isNotBlank() else staged.all { it.transfer == StagedFile.Transfer.Done && it.stored != null }

    /** Whether Stop is offered: he works, or a question of his holds the work up, which may be one that only the Mac can answer. */
    fun stoppable(view: AgentView?): Boolean = view?.mood == "working" || (view?.onPi == true && view.mood == "needs_you")

    /** Cards that wait but belong to a part of the conversation that is not loaded. */
    fun stray(view: AgentView, messages: List<AgentMessage>): List<AgentMessage> {
        val known = messages.mapTo(HashSet()) { it.id }
        return view.waiting.filter { it.id !in known }
    }

    /** The newest request to act on his screen that still waits. */
    fun request(messages: List<AgentMessage>): ComputerRequest? = messages.asReversed().firstNotNullOfOrNull { m ->
        m.blocks.firstOrNull { it.kind == "unsupported" && it.type == "computer" && it.waiting }?.takeIf { m.runId.isNotEmpty() }?.let { ComputerRequest(m.runId, it.label) }
    }

    /** [heard]: the Mac answers. [wish]: what Sessions knew when the chat was opened, which marks it read. */
    fun pose(view: AgentView?, heard: Boolean, wish: AgentWish? = null): AgentPose = when {
        !heard -> AgentPose.Sad
        // Just opened: Sessions knows already why he is wanted.
        view == null -> if (greets(wish)) AgentPose.Greet else if (wish?.kind == "question") AgentPose.Ask else AgentPose.Idle
        view.link == "unreachable" || view.link == "signed_out" -> AgentPose.Sad
        view.mood == "needs_you" -> AgentPose.Ask
        view.mood == "working" -> AgentPose.Work
        view.mood == "failed" -> AgentPose.Sad
        view.finishedLongAt != null && view.now - view.finishedLongAt < FRESH_MS -> AgentPose.Done
        view.unprompted || greets(wish) -> AgentPose.Greet
        else -> AgentPose.Idle
    }
    private fun greets(wish: AgentWish?) = wish?.kind == "done" && wish.unprompted

    fun down(onPi: Boolean) = if (onPi) tr("他启动不了", "He can’t start") else tr("连不上 Rakazo", "Can’t reach Rakazo")

    fun plate(name: String, view: AgentView?, heard: Boolean): AgentPlate = when {
        !heard -> AgentPlate(tr("连不上电脑", "Can’t reach the Mac"), AgentPlate.Tone.Trouble)
        view?.link == "signed_out" -> AgentPlate(tr("请在电脑上重新登录", "Sign in again on the Mac"), AgentPlate.Tone.Trouble)
        view?.link == "unreachable" -> AgentPlate(down(view.onPi), AgentPlate.Tone.Trouble)
        view?.stopping == true -> AgentPlate(tr("正在停止", "Stopping"), AgentPlate.Tone.Busy)
        view?.mood == "working" -> AgentPlate(activity(view.activity), AgentPlate.Tone.Busy)
        else -> AgentPlate(name, AgentPlate.Tone.Name)
    }
    /** What the message box says about a cloud model for one reply. A lasting choice is the owner's own setting: the mark shows it. */
    data class CloudLine(val name: String, val kind: Kind) {
        enum class Kind { Next, Sending, Answering, Missed }
        /** The owner can still go back to the Mac. */
        val backTo: Boolean get() = kind == Kind.Next
    }
    fun cloudLine(model: AgentModel?, chosen: String?, outbox: List<AgentOutgoing>, missed: String? = null): CloudLine? {
        if (model == null) return null
        fun name(id: String) = model.choices.firstOrNull { it.id == id }?.name ?: id.substringAfter('/')
        // A message on its way comes first: its choice is made.
        outbox.lastOrNull { it.model != null && !it.refused }?.let { return CloudLine(name(it.model!!), CloudLine.Kind.Sending) }
        if (chosen != null) return CloudLine(name(chosen), CloudLine.Kind.Next)
        if (model.once) model.now?.let { return CloudLine(it.name, CloudLine.Kind.Answering) }
        return missed?.let { CloudLine(name(it), CloudLine.Kind.Missed) }
    }

    /** What he says he is doing. */
    fun activity(raw: String?): String {
        val said = raw?.trim()?.trimEnd('.', '…').orEmpty()
        return if (said.isEmpty() || said.equals("working", ignoreCase = true)) tr("工作中", "Working")
        else said.replaceFirstChar { it.uppercase() }
    }

    /** A stretch of a reply: his words, or one card, which is drawn at full width outside the bubble. */
    data class Part(val card: Boolean, val text: String, /** What More opens under [text]. */ val full: String? = null, /** A card stands before these words. */ val under: Boolean = false) {
        /** All of the words, folded or not. */
        val all: String get() = listOfNotNull(text.takeIf { it.isNotBlank() }, full).joinToString("\n\n")
    }

    private val OPEN = Regex(""" {0,3}(`{3,}|~{3,})\s*(pi-ui|a2ui|mermaid)\s*""", RegexOption.IGNORE_CASE)

    /** A card in [text] sends something when it is pressed. */
    fun asksToPress(text: String): Boolean = parts(text).any { it.card && (Regex("\"event\"\\s*:").containsMatchIn(it.text) || Regex("\"type\"\\s*:\\s*\"choice\"").containsMatchIn(it.text)) }

    /** Splits a reply at its cards. A card whose end is missing runs to the end of the text. */
    fun parts(text: String, writing: Boolean = false): List<Part> {
        val out = ArrayList<Part>()
        val words = StringBuilder()
        fun flush() { 
            val under = out.any { it.card }
            if (words.isNotBlank()) for (p in FoldedText.parts(words.toString().trim('\n'), writing, under)) if (p.text.isNotBlank() || p.full != null) out += Part(false, p.text, p.full, under)
            words.clear()
        }
        val lines = text.split('\n')
        var i = 0
        while (i < lines.size) {
            val fence = OPEN.matchEntire(lines[i].trimEnd('\r'))?.groupValues?.get(1)
            if (fence == null) { words.append(lines[i++]).append('\n'); continue }
            flush()
            val end = (i + 1 until lines.size).firstOrNull { lines[it].trim().let { l -> l.length >= fence.length && l.all { c -> c == fence[0] } } }
            out += Part(true, lines.subList(i, (end ?: lines.lastIndex) + 1).joinToString("\n"))
            i = (end ?: lines.lastIndex) + 1
        }
        flush()
        return out
    }
}
