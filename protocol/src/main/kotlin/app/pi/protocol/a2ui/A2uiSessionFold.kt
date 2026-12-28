package app.pi.protocol.a2ui

import dev.ynagai.a2ui.core.protocol.AgentToRendererMessage
import dev.ynagai.a2ui.core.protocol.Component
import dev.ynagai.a2ui.core.protocol.CreateSurfaceMessage
import dev.ynagai.a2ui.core.protocol.DeleteSurfaceMessage
import dev.ynagai.a2ui.core.protocol.UpdateComponentsMessage
import dev.ynagai.a2ui.core.protocol.UpdateDataModelMessage
import dev.ynagai.a2ui.core.surface.MessageProcessor
import dev.ynagai.a2ui.core.surface.RendererState

/** One `a2ui` fence of the conversation, in transcript order. */
data class A2uiFenceSource(
    /** Stable for the life of the fence: the transcript item key plus the fence's index in it. */
    val key: String,
    val body: String,
    /** False while the fence is still streaming (no closing fence yet). */
    val closed: Boolean,
)

/** Why a fence, or one of its surfaces, could not be drawn (D7). */
data class A2uiProblem(
    val kind: Kind,
    val detail: String,
    /** The surface the problem belongs to, when one could be named. */
    val surfaceId: String? = null,
) {
    enum class Kind { Malformed, UnknownComponent, UnknownSurface, UnknownCatalog, SurfaceExists, Limit }

    /** One line for the model (`a2ui.error`) and for "Show source". */
    fun describe(): String = when (kind) {
        Kind.Malformed -> "Malformed line: $detail"
        Kind.UnknownComponent -> "Unknown component \"$detail\" (not in the basic catalog or ${PiChatCatalog.ID})"
        Kind.UnknownSurface -> "Message for unknown surface \"$detail\" (send createSurface first)"
        Kind.UnknownCatalog -> "Unknown catalogId \"$detail\" (use \"${PiChatCatalog.ID}\")"
        Kind.SurfaceExists -> "Surface \"$detail\" already exists (update it, or deleteSurface first)"
        Kind.Limit -> "Limit exceeded: $detail"
    }
}

/** The limits of D7. */
data class A2uiLimits(
    val maxFenceBytes: Int = 128 * 1024,
    val maxComponentsPerSurface: Int = 200,
    val maxLiveSurfaces: Int = 20,
    /** The assistant's own cards count for themselves: his chat never ends (openspec assistant-made-elements D6). */
    val maxElements: Int = 100,
)

/** What the conversation's fences add up to, for drawing. Immutable. */
data class A2uiFoldView(
    /** Surface id → key of the fence whose row draws it (the fence that created it first). */
    val owners: Map<String, String>,
    /** Fence key → the surfaces it draws, in creation order. */
    val drawn: Map<String, List<String>>,
    /** Fence key → its problems, in order. A fence with a problem draws the "Could not draw this" card. */
    val problems: Map<String, List<A2uiProblem>>,
    /** Surfaces whose last message failed; their owner row draws the failed card until a valid resend. */
    val failed: Map<String, A2uiProblem>,
    /** Surface id → how many messages from fences other than its owner have touched it (D2 live updates). */
    val remoteRevisions: Map<String, Int>,
    /** Surface id → component type of its root, once known. */
    val rootTypes: Map<String, String>,
    /** Surfaces that were deleted by the agent (Change is hidden for them, D6). */
    val deleted: Set<String>,
) {
    companion object {
        val EMPTY = A2uiFoldView(emptyMap(), emptyMap(), emptyMap(), emptyMap(), emptyMap(), emptyMap(), emptySet())
    }
}

/**
 * Folds every `a2ui` fence of a session into surface state, incrementally (D1, D2, D7).
 *
 * The transcript is the source of truth: surfaces live in the session JSONL with the
 * answers that wrote them, so a reload or a `/tree` branch simply folds again. While an
 * answer streams only its last fence grows, so [feed] applies just the new complete
 * messages; anything else (a branch switch, a reload, an edited history) resets and folds
 * from the start.
 *
 * The fold keeps an *agent-only* shadow of the renderer's state ([state]). It decides what
 * is valid; the caller applies exactly the [Delta.messages] it returns to the live renderer,
 * so the two stay in step while the renderer also holds what the owner has typed.
 *
 * Not thread-safe; one caller drives it (the session store, off the main thread).
 */
class A2uiSessionFold(private val limits: A2uiLimits = A2uiLimits()) {

    private class FenceState(
        val key: String,
        var body: String,
        var closed: Boolean,
        var consumed: Int = 0,
        var clipped: Boolean = false,
    )

    /** The result of one [feed]. */
    data class Delta(
        /** True when the caller must drop its renderer state and start over. */
        val reset: Boolean,
        /** Messages to apply to the live renderer, in order. */
        val messages: List<AgentToRendererMessage>,
        val view: A2uiFoldView,
        /** Fences that gained a problem in this feed (for the automatic repair, D7). */
        val newProblems: List<Pair<String, A2uiProblem>>,
    )

    var state: RendererState = RendererState()
        private set

    private val fences = ArrayList<FenceState>()
    private val owners = LinkedHashMap<String, String>()
    private val drawn = LinkedHashMap<String, MutableList<String>>()
    private val problems = LinkedHashMap<String, MutableList<A2uiProblem>>()
    private val failed = LinkedHashMap<String, A2uiProblem>()
    private val remote = LinkedHashMap<String, Int>()
    private val roots = LinkedHashMap<String, String>()
    private val deleted = LinkedHashSet<String>()
    /** The assistant's own cards that are drawn in full, oldest first. */
    private val elements = LinkedHashSet<String>()
    /** Those that became plain rows because there were too many. */
    private val faded = LinkedHashSet<String>()
    private var view = A2uiFoldView.EMPTY

    fun view(): A2uiFoldView = view

    fun feed(sources: List<A2uiFenceSource>): Delta {
        val reset = !extends(sources)
        if (reset) clear()
        val out = ArrayList<AgentToRendererMessage>()
        val fresh = ArrayList<Pair<String, A2uiProblem>>()
        var changed = reset
        sources.forEachIndexed { index, source ->
            val fence = if (index < fences.size) fences[index] else FenceState(source.key, "", false).also { fences += it }
            if (fence.body == source.body && fence.closed == source.closed) return@forEachIndexed
            fence.body = source.body
            fence.closed = source.closed
            if (consume(fence, out, fresh)) changed = true
        }
        if (changed) view = snapshot()
        return Delta(reset, out, view, fresh)
    }

    /** True when [sources] only appends to, or grows the last of, the fences already folded. */
    private fun extends(sources: List<A2uiFenceSource>): Boolean {
        if (sources.size < fences.size) return false
        for (i in fences.indices) {
            val old = fences[i]
            val new = sources[i]
            if (old.key != new.key) return false
            if (old.closed && (new.body != old.body || !new.closed)) return false
            if (!new.body.startsWith(old.body)) return false
        }
        return true
    }

    private fun clear() {
        state = RendererState()
        fences.clear(); owners.clear(); drawn.clear(); problems.clear(); failed.clear()
        remote.clear(); roots.clear(); deleted.clear(); elements.clear(); faded.clear()
    }

    /** Applies the fence's new complete messages. True when anything visible changed. */
    private fun consume(
        fence: FenceState,
        out: MutableList<AgentToRendererMessage>,
        fresh: MutableList<Pair<String, A2uiProblem>>,
    ): Boolean {
        var body = fence.body
        var clipNow = false
        if (utf8Length(body) > limits.maxFenceBytes) {
            body = clipUtf8(body, limits.maxFenceBytes)
            clipNow = !fence.clipped
            fence.clipped = true
        }
        val chunks = A2uiWire.split(body, complete = fence.closed || fence.clipped)
        var changed = false
        while (fence.consumed < chunks.size) {
            val chunk = chunks[fence.consumed++]
            changed = true
            when (val line = A2uiWire.parse(chunk)) {
                is A2uiWire.Line.Malformed -> problem(fence.key, A2uiProblem(A2uiProblem.Kind.Malformed, line.reason), fresh)
                is A2uiWire.Line.Message -> apply(fence.key, line.message, out, fresh)
            }
        }
        if (clipNow) {
            problem(fence.key, A2uiProblem(A2uiProblem.Kind.Limit, "fence larger than ${limits.maxFenceBytes / 1024} KiB; the rest was dropped"), fresh)
            changed = true
        }
        return changed
    }

    private fun apply(
        key: String,
        message: AgentToRendererMessage,
        out: MutableList<AgentToRendererMessage>,
        fresh: MutableList<Pair<String, A2uiProblem>>,
    ) {
        when (message) {
            is CreateSurfaceMessage -> create(key, message, out, fresh)
            is UpdateComponentsMessage -> {
                val id = message.surfaceId
                if (state.surface(id) == null) {
                    problem(key, A2uiProblem(A2uiProblem.Kind.UnknownSurface, id, id), fresh); return
                }
                val catalogId = state.surface(id)?.catalogId
                val unknown = message.components.firstOrNull { !PiChatCatalog.renders(it.component, it.catalogId ?: catalogId) }
                if (unknown != null) {
                    fail(key, id, A2uiProblem(A2uiProblem.Kind.UnknownComponent, unknown.component, id), fresh); return
                }
                if (id in elements || message.components.any { it.component in A2uiElements.BLOCKS }) {
                    // A finished element does not change: a new version is a new card.
                    problem(key, A2uiProblem(A2uiProblem.Kind.Malformed, "the parts of an element cannot be changed afterwards", id), fresh); return
                }
                val kept = clipComponents(key, id, message.components, fresh)
                commit(UpdateComponentsMessage(id, kept), out)
                touched(key, id)
                kept.firstOrNull { it.id == ROOT }?.let { roots[id] = it.component }
            }
            is UpdateDataModelMessage -> {
                val id = message.surfaceId
                if (state.surface(id) == null) {
                    problem(key, A2uiProblem(A2uiProblem.Kind.UnknownSurface, id, id), fresh); return
                }
                if (!commit(message, out)) {
                    problem(key, A2uiProblem(A2uiProblem.Kind.Malformed, "updateDataModel at ${message.path ?: "/"} was refused", id), fresh)
                    return
                }
                touched(key, id)
            }
            is DeleteSurfaceMessage -> {
                val id = message.surfaceId
                if (state.surface(id) == null) {
                    problem(key, A2uiProblem(A2uiProblem.Kind.UnknownSurface, id, id), fresh); return
                }
                commit(message, out)
                elements -= id; faded -= id
                deleted += id
                failed.remove(id)
            }
            // Renderer functions and agent-function responses never arrive in a fence: D11
            // answers travel over `a2ui.call`, not through the conversation.
            else -> problem(key, A2uiProblem(A2uiProblem.Kind.Malformed, "only createSurface, updateComponents, updateDataModel and deleteSurface belong in a fence"), fresh)
        }
    }

    private fun create(
        key: String,
        message: CreateSurfaceMessage,
        out: MutableList<AgentToRendererMessage>,
        fresh: MutableList<Pair<String, A2uiProblem>>,
    ) {
        val id = message.surfaceId
        if (!PiChatCatalog.knowsCatalog(message.catalogId)) {
            problem(key, A2uiProblem(A2uiProblem.Kind.UnknownCatalog, message.catalogId.orEmpty(), id), fresh); return
        }
        val catalogId = message.catalogId ?: PiChatCatalog.ID
        val exists = state.surface(id) != null
        val replacing = exists && id in failed
        if (exists && !replacing) {
            // A space holds only its name, so showing it again is no conflict (openspec spaces-in-the-timeline D9).
            if (roots[id] == SPACE && message.components.orEmpty().firstOrNull { it.id == ROOT }?.component == SPACE) {
                drawn.getOrPut(key) { ArrayList() }.let { if (id !in it) it += id }
                return
            }
            problem(key, A2uiProblem(A2uiProblem.Kind.SurfaceExists, id, id), fresh); return
        }
        val given = message.components.orEmpty()
        val made = given.any { it.component in A2uiElements.BLOCKS }
        val element = made || id.startsWith(ELEMENT)
        val live = state.surfaces.size - elements.size - faded.size - (if (replacing) 1 else 0)
        if (!element && live >= limits.maxLiveSurfaces) {
            problem(key, A2uiProblem(A2uiProblem.Kind.Limit, "more than ${limits.maxLiveSurfaces} live surfaces in this session; delete one first", id), fresh)
            return
        }
        val unknown = message.components.orEmpty().firstOrNull { !PiChatCatalog.renders(it.component, it.catalogId ?: catalogId) }
        if (replacing) commit(DeleteSurfaceMessage(id), out)
        // Judged as a whole: a part that is left out could be the one that says what a button does.
        val refused = if (made) A2uiElements.refusal(given, message.dataModel) else null
        val components = when {
            refused != null -> A2uiElements.plain(given, refused)
            made -> given
            else -> message.components?.let { clipComponents(key, id, it, fresh) }
        }
        commit(message.copy(catalogId = catalogId, components = components), out)
        deleted.remove(id)
        failed.remove(id)
        if (element) fade(id, out)
        if (id !in owners) {
            owners[id] = key
            drawn.getOrPut(key) { ArrayList() } += id
        } else {
            touched(key, id)
        }
        components?.firstOrNull { it.id == ROOT }?.let { roots[id] = it.component }
        if (unknown != null) fail(key, id, A2uiProblem(A2uiProblem.Kind.UnknownComponent, unknown.component, id), fresh)
    }

    /** Counts [id] among the assistant's cards; past the limit the oldest becomes plain rows. */
    private fun fade(id: String, out: MutableList<AgentToRendererMessage>) {
        elements += id
        if (elements.size <= limits.maxElements) return
        val old = elements.first()
        elements -= old
        val surface = state.surface(old) ?: return
        val rows = A2uiElements.plain(surface.components.values, "it is an old card")
        commit(DeleteSurfaceMessage(old), out)
        commit(CreateSurfaceMessage(surfaceId = old, catalogId = PiChatCatalog.ID, components = rows), out)
        roots[old] = "Card"
        faded += old
    }

    /** Keeps at most the per-surface component limit (counting what the surface already holds). */
    private fun clipComponents(
        key: String,
        surfaceId: String,
        components: List<Component>,
        fresh: MutableList<Pair<String, A2uiProblem>>,
    ): List<Component> {
        val held = state.surface(surfaceId)?.components?.keys.orEmpty()
        val room = limits.maxComponentsPerSurface - held.size
        var newOnes = 0
        val kept = components.filter { c ->
            if (c.id in held) true else if (newOnes < room) { newOnes++; true } else false
        }
        if (kept.size < components.size) {
            problem(
                key,
                A2uiProblem(A2uiProblem.Kind.Limit, "more than ${limits.maxComponentsPerSurface} components in surface \"$surfaceId\"; ${components.size - kept.size} dropped", surfaceId),
                fresh,
            )
        }
        return kept
    }

    private fun commit(message: AgentToRendererMessage, out: MutableList<AgentToRendererMessage>): Boolean {
        val result = runCatching { MessageProcessor.apply(state, message) }.getOrNull() ?: return false
        state = result.state
        out += message
        return true
    }

    private fun touched(key: String, surfaceId: String) {
        if (owners[surfaceId] != key) remote[surfaceId] = (remote[surfaceId] ?: 0) + 1
    }

    private fun fail(key: String, surfaceId: String, p: A2uiProblem, fresh: MutableList<Pair<String, A2uiProblem>>) {
        failed[surfaceId] = p
        problem(key, p, fresh)
    }

    private fun problem(key: String, p: A2uiProblem, fresh: MutableList<Pair<String, A2uiProblem>>) {
        problems.getOrPut(key) { ArrayList() } += p
        fresh += key to p
    }

    private fun snapshot() = A2uiFoldView(
        owners = LinkedHashMap(owners),
        drawn = drawn.mapValues { it.value.toList() },
        problems = problems.mapValues { it.value.toList() },
        failed = LinkedHashMap(failed),
        remoteRevisions = LinkedHashMap(remote),
        rootTypes = LinkedHashMap(roots),
        deleted = LinkedHashSet(deleted),
    )

    companion object {
        const val ROOT = "root"
        const val SPACE = "Space"
        /** How pi-elements names the surfaces of its cards, also of those made of the app's older parts. */
        const val ELEMENT = "element-"

        fun utf8Length(s: String): Int {
            var n = 0
            var i = 0
            while (i < s.length) {
                val c = s[i]
                n += when {
                    c.code < 0x80 -> 1
                    c.code < 0x800 -> 2
                    Character.isHighSurrogate(c) && i + 1 < s.length && Character.isLowSurrogate(s[i + 1]) -> { i++; 4 }
                    else -> 3
                }
                i++
            }
            return n
        }

        /** The longest prefix of [s] whose UTF-8 encoding fits in [max] bytes. */
        fun clipUtf8(s: String, max: Int): String {
            var n = 0
            var i = 0
            while (i < s.length) {
                val c = s[i]
                val pair = Character.isHighSurrogate(c) && i + 1 < s.length && Character.isLowSurrogate(s[i + 1])
                val w = when {
                    c.code < 0x80 -> 1
                    c.code < 0x800 -> 2
                    pair -> 4
                    else -> 3
                }
                if (n + w > max) break
                n += w
                i += if (pair) 2 else 1
            }
            return s.substring(0, i)
        }
    }
}
