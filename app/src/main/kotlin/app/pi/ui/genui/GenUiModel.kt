package app.pi.ui.genui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Generated blocks ("A2UI"): structured UI the model draws inside an answer.
 *
 * Wire format: a fenced code block whose language is `pi-ui` and whose body is one
 * JSON object with a `type` field. The grammar is documented in
 * docs/design/chat-mode/IMPLEMENTATION.md and taught to the model by the Mac daemon's
 * chat extension. Everything here is plain data; nothing in a block can run code,
 * load a URL on its own, or touch files.
 */
@Immutable
sealed interface GenBlock {
    val title: String?

    data class Comparison(
        override val title: String?,
        val columns: List<String>,
        val rows: List<Row>,
        /** Index into [columns] of the recommended option, or null. */
        val recommended: Int?,
        val note: String?,
        val sources: List<Int>,
    ) : GenBlock {
        /** [cells] has one entry per column. "2/3" draws rating dots, "yes"/"no" draw a check or cross. */
        data class Row(val label: String, val cells: List<String>)
    }

    data class Steps(override val title: String?, val items: List<Item>) : GenBlock {
        data class Item(val label: String, val state: State, val detail: String?)
        enum class State { Done, Active, Todo }
    }

    data class Choice(
        override val title: String?,
        val multi: Boolean,
        val options: List<Option>,
    ) : GenBlock {
        data class Option(val label: String, val detail: String?, val fact: String? = null, val image: String? = null)

        /** Only Yes and No to pick from: drawn as two buttons that send on one tap (openspec yes-no-card). */
        val yesNo: Boolean
            get() = !multi && options.size == 2 && options.all { it.detail == null && it.image == null } &&
                options.map { it.label.trim().lowercase() } in YES_NO

        private companion object {
            val YES_NO = setOf(listOf("yes", "no"), listOf("是", "否"))
        }
    }

    data class Chart(
        override val title: String?,
        val kind: Kind,
        val unit: String?,
        val xLabel: String?,
        val yLabel: String?,
        val points: List<Point>,
        val note: String?,
    ) : GenBlock {
        enum class Kind { Bar, Line, Scatter }
        /** [x] is only used by scatter charts; bar and line charts use list order. */
        data class Point(val label: String, val value: Double, val x: Double?, val highlight: Boolean)
    }

    data class Flow(override val title: String?, val nodes: List<Node>, val edges: List<Edge>) : GenBlock {
        data class Node(val id: String, val label: String, val detail: String?, val highlight: Boolean)
        data class Edge(val from: String, val to: String, val label: String?)
    }

    /** A deliberately low-fidelity wireframe of one screen. */
    data class Sketch(override val title: String?, val elements: List<Element>, val note: String?) : GenBlock {
        data class Element(
            /** One of: bar, search, text, row, button, chips, image, divider, field. */
            val el: String,
            val text: String?,
            val items: List<String>,
            val lines: Int,
            val thumb: Boolean,
            val primary: Boolean,
        )
    }

    /** A build brief the owner may set up as an OpenSpec change. */
    data class Brief(
        override val title: String?,
        val repo: String?,
        val change: String?,
        val summary: String?,
        val decisions: List<String>,
        val tasks: List<String>,
        val sources: List<Int>,
        /** Which card this is ([briefFingerprint]): the Mac sets up exactly this one. */
        val fingerprint: String,
    ) : GenBlock

    data class Sources(override val title: String?, val items: List<GenSource>) : GenBlock

    /**
     * Scratch only (openspec unify-chat-into-idea-mode D6): an offer to continue this conversation
     * in [project], one of the Mac's project folders. Nothing moves until the owner taps.
     */
    data class Move(override val title: String?, val project: String, val reason: String?) : GenBlock

    /** A design board on the Mac (openspec add-design-board-viewer): [path] is `design/boards/<name>`. */
    data class Board(override val title: String?, val path: String) : GenBlock
}

@Immutable
data class GenSource(
    val n: Int,
    val title: String,
    /** notes, web, mail, calendar or other. */
    val kind: String,
    /** A vault path for notes, an https URL for web, otherwise an opaque citation string. */
    val ref: String,
    val excerpt: String?,
)

/** The chat that works on a brief (openspec link-handoff-chats D5). [status] is a few words, such as "waiting for you". */
@Immutable
class GenWorker(val name: String, val status: String, val working: Boolean, val open: () -> Unit)

/** Result of reading one `pi-ui` fence. */
sealed interface GenParse {
    data class Ok(val block: GenBlock) : GenParse
    /** The fence is still streaming; [type] is known once the model has written it. */
    data class Pending(val type: String?) : GenParse
    data class Failed(val reason: String) : GenParse
}

/**
 * What a rendered block may ask the surrounding screen to do. Provided by the chat
 * screen; the default does nothing, so blocks render safely in previews, history
 * viewers and any surface that has no live session.
 */
@Stable
interface GenUiHost {
    /** False when no turn can be sent (no live session, or a history view). Blocks then render read-only. */
    val canReply: Boolean get() = false
    /** Send [text] as an ordinary user message, exactly as if it had been typed. */
    fun reply(text: String) {}
    /**
     * What the owner said after each choice block that is no longer open ([answeredChoices]). Null until the
     * conversation has been read. A yes or no card sends on one tap, so it stays disabled until then.
     */
    val answers: Map<GenBlock.Choice, String>? get() = emptyMap()
    /** Says something for a moment above the message box. False: this chat has no place for it. */
    fun notice(text: String, warning: Boolean = false): Boolean = false
    fun openSource(source: GenSource) {}
    /**
     * Open citation number [n] of the current answer. Comparison and brief blocks carry
     * only the numbers (`"sources":[1,2]`); the host resolves them against the answer's
     * `sources` block, as the prose's own citation chips do.
     */
    fun openCitation(n: Int) {}
    /** Show every source of the current answer (bottom sheet on the cover screen, side pane unfolded). */
    fun showSources(sources: List<GenSource>) {}
    /** Begin the consent flow that sets [brief] up as an OpenSpec change. Must never write anything by itself. */
    fun startInCode(brief: GenBlock.Brief) {}
    /** The chat [brief] was handed to, or null while there is none. */
    fun workerOf(brief: GenBlock.Brief): GenWorker? = null
    /**
     * The workspace a move block for [project] continues in: an available project of the Mac while this
     * conversation is in Scratch. Null otherwise, and the block is then read-only.
     */
    fun moveTarget(project: String): String? = null
    /** True while this conversation is in Scratch and the Mac's projects are known: move blocks can act. */
    val canMove: Boolean get() = false
    /** Copy this Scratch conversation into [workspaceId] and open the copy there. Only a tap calls this. */
    fun moveToProject(workspaceId: String) {}
    /** Open the copy a move made ([sessionFile] in [workspaceId]), from the note left in the original. */
    fun openMovedCopy(workspaceId: String, sessionFile: String) {}
    /** True when a side canvas exists (unfolded). Blocks then show an "in canvas" affordance. */
    val hasCanvas: Boolean get() = false
    /** Open [block] large: side canvas unfolded, full-height sheet otherwise. */
    fun expand(block: GenBlock) {}
    /** Open the design board at [path] full screen. */
    fun openBoard(path: String) {}
    /**
     * Send a typed A2UI action (`a2ui.action`, D5): structured input to the agent, never
     * retyped as chat text. False when nothing was sent (no live session, offline, or over
     * the limits); nothing is ever queued for later.
     */
    fun act(action: app.pi.protocol.a2ui.A2uiActions.Outgoing): Boolean = false
}

private object NoGenUiHost : GenUiHost

val LocalGenUiHost = staticCompositionLocalOf<GenUiHost> { NoGenUiHost }

const val GEN_UI_FENCE_LANGUAGE = "pi-ui"
