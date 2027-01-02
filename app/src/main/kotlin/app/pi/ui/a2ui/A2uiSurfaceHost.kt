package app.pi.ui.a2ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.protocol.a2ui.A2uiActions
import app.pi.protocol.a2ui.A2uiFenceScan
import app.pi.protocol.a2ui.A2uiFenceSource
import app.pi.protocol.a2ui.A2uiProblem
import app.pi.protocol.a2ui.A2uiSessionFold
import app.pi.protocol.a2ui.PiChatCatalog
import app.pi.protocol.a2ui.isFinal
import app.pi.ui.genui.GenPendingCard
import app.pi.ui.genui.LocalGenUiHost
import app.pi.ui.theme.PiSpacing
import dev.ynagai.a2ui.compose.A2uiPlaceholder
import dev.ynagai.a2ui.compose.A2uiPlaceholderReason
import dev.ynagai.a2ui.compose.A2uiRenderer
import dev.ynagai.a2ui.compose.A2uiSurface
import dev.ynagai.a2ui.core.protocol.ActionMessage
import dev.ynagai.a2ui.core.protocol.RendererToAgentMessage
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.debounce
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import dev.ynagai.a2ui.core.surface.JsonPointer

/**
 * The adapter (D3): the only API the chat uses to draw A2UI. Everything below it — the
 * pinned `a2ui-compose` renderer, its state and bindings — stays replaceable.
 *
 * - [LocalA2uiStore] gives rows the session's store, created on first use.
 * - [LocalA2uiItemKey] tells a fence which transcript item it is drawn in, so it can find
 *   its own key and draw exactly the surfaces it created (D2).
 * - [A2uiFence] is what `PiMarkdownComponents` calls for an ```` ```a2ui ```` fence.
 */
val LocalA2uiStore = staticCompositionLocalOf<(() -> A2uiSessionStore)?> { null }
val LocalA2uiItemKey = staticCompositionLocalOf<String?> { null }

/** What one fence row draws, sliced from the store view so other rows' changes never recompose it. */
@Immutable
internal data class RowSlice(
    val fenceKey: String?,
    val drawn: List<String>,
    val fenceProblems: List<A2uiProblem>,
    val failed: Map<String, A2uiProblem>,
    val repairing: Set<String>,
    val exhausted: Set<String>,
)

// Markdown parsing and transcript folding finish independently. A late body (e.g. the
// final parse without the streaming cursor) must resolve even if the store is now idle.
internal fun fenceRowState(view: State<A2uiStoreView>, itemKey: String, body: State<String>): State<RowSlice> =
    derivedStateOf(structuralEqualityPolicy()) { rowSlice(view.value, itemKey, body.value) }

private fun rowSlice(v: A2uiStoreView, itemKey: String, body: String): RowSlice {
    val key = v.fenceKey(itemKey, body)
    val drawn = key?.let { v.fold.drawn[it] }.orEmpty()
    return RowSlice(
        fenceKey = key,
        drawn = drawn,
        fenceProblems = key?.let { v.fold.problems[it] }.orEmpty().filter { it.surfaceId == null || it.surfaceId !in drawn },
        failed = drawn.mapNotNull { id -> v.fold.failed[id]?.let { id to it } }.toMap(),
        repairing = v.repairing,
        exhausted = v.exhausted,
    )
}

@Composable
fun A2uiFence(body: String, closed: Boolean, modifier: Modifier = Modifier) {
    val handle = LocalA2uiStore.current
    val itemKey = LocalA2uiItemKey.current
    DisableSelection {
        if (handle == null || itemKey == null) {
            A2uiStandaloneFence(body, closed, modifier)
            return@DisableSelection
        }
        val store = remember(handle) { handle() }
        val bodyState = rememberUpdatedState(body)
        val view = store.view.collectAsStateWithLifecycle()
        val slice by remember(store, itemKey) { fenceRowState(view, itemKey, bodyState) }
        val creates = remember(body) { A2uiFenceScan.createdSurfaceIds(body) }
        Column(modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(PiSpacing.blockGap)) {
            when {
                // The store has not seen this fence yet (it is one chunk behind): hold the space.
                slice.fenceKey == null -> if (creates.isNotEmpty()) {
                    // Transformed Markdown can differ from the indexed source permanently.
                    // Allow the normal background fold to win before using the read-only preview.
                    var preview by remember(itemKey, body, closed) { mutableStateOf(false) }
                    if (closed) LaunchedEffect(itemKey, body) {
                        kotlinx.coroutines.delay(500)
                        preview = true
                    }
                    if (preview) A2uiStandaloneFence(body, true, Modifier) else GenPendingCard("a2ui")
                }
                else -> {
                    for (id in slice.drawn) {
                        val problem = slice.failed[id]
                        if (problem != null) {
                            A2uiFailedCard(
                                problems = listOf(problem),
                                source = body,
                                repairing = id in slice.repairing,
                                exhausted = id in slice.exhausted,
                                onRetry = { store.retry(slice.fenceKey!!) },
                            )
                        } else {
                            // On the live bench, the conversation keeps a link in its place (add-live-bench D5).
                            val places = app.pi.studio.bench.LocalLiveBenchPlaces.current
                            if (places?.elsewhere(id) == true) {
                                app.pi.studio.bench.LiveBenchLink(surfaceTitle(store.renderer, id), places)
                            } else {
                                A2uiSurfaceRow(store, id, closed)
                            }
                        }
                    }
                    // A fence whose problem names no drawn surface (a malformed first line, an
                    // update for an unknown surface) shows the card in its own row.
                    if (slice.fenceProblems.isNotEmpty() && (slice.drawn.isEmpty() || closed)) {
                        val subject = "fence:${slice.fenceKey}"
                        A2uiFailedCard(
                            problems = slice.fenceProblems,
                            source = body,
                            repairing = subject in slice.repairing || slice.fenceProblems.any { it.surfaceId in slice.repairing },
                            exhausted = subject in slice.exhausted || slice.fenceProblems.any { it.surfaceId in slice.exhausted },
                            onRetry = { store.retry(slice.fenceKey!!) },
                        )
                    } else if (slice.drawn.isEmpty() && !closed && creates.isNotEmpty()) {
                        GenPendingCard("a2ui")
                    }
                }
            }
        }
    }
}

/**
 * Per-surface environment the component renderers read: whether actions can be sent now,
 * and the one place an action leaves the surface ([send]).
 */
@Stable
internal class A2uiSurfaceEnv(
    val surfaceId: String,
    val interactive: Boolean,
    val connected: Boolean,
    val sending: Boolean,
    val sendFailed: String?,
    val toolUrls: Set<String>,
    /** Stops the running turn (`session.abort`): cancel is not an action (D5). */
    val abort: () -> Unit = {},
    /** Agent functions (D11), or null where none can run (previews, history views). */
    val agent: A2uiSessionStore? = null,
    private val dispatchAction: (ActionMessage, String, String?) -> Unit,
) {
    /** Summary for the next dispatch; set by a renderer just before `scope.dispatch(action)`. */
    var nextSummary: String? = null
    var nextSourceType: String? = null
    /** Component-declared payload (a composite's answer) merged into the action's context. */
    var nextOverrides: Map<String, kotlinx.serialization.json.JsonElement>? = null

    /** True when a submit control may fire. */
    val canSend: Boolean get() = interactive && connected && !sending

    internal fun onMessage(message: RendererToAgentMessage) {
        val raw = message as? ActionMessage ?: return
        val overrides = nextOverrides
        val action = if (overrides.isNullOrEmpty()) raw else raw.copy(context = JsonObject(raw.context + overrides))
        val label = nextSummary ?: action.userMessage ?: action.name
        val summary = if (overrides == null) summarize(label, action.context) else label
        val source = nextSourceType
        nextSummary = null
        nextSourceType = null
        nextOverrides = null
        dispatchAction(action, summary, source)
    }
}

internal val LocalA2uiEnv = staticCompositionLocalOf<A2uiSurfaceEnv?> { null }

/** One surface in its row: live, answered (collapsed), or reopened by Change. */
@Composable
internal fun A2uiSurfaceRow(store: A2uiSessionStore, surfaceId: String, closed: Boolean) {
    // Only this surface's slice of the session view: other surfaces' updates never recompose it.
    val sliceFlow = remember(store, surfaceId) { store.view.map { surfaceSlice(it, surfaceId) }.distinctUntilChanged() }
    val view by sliceFlow.collectAsStateWithLifecycle(remember(store, surfaceId) { surfaceSlice(store.view.value, surfaceId) })
    val connected by store.connected.collectAsStateWithLifecycle()
    val host = LocalGenUiHost.current
    val renderer = store.renderer
    val receipt = view.receipt
    val changingId = store.changing[surfaceId]
    val reopened = receipt != null && changingId == receipt.id
    // Live controls (a task, a timer, a light) stay drawn after each action; questions collapse (D6).
    val persistent = PiChatCatalog.spec(view.rootType ?: "")?.live == true
    val sending = view.sending != null && !persistent
    val answered = receipt != null && !reopened && !persistent
    val env = remember(surfaceId, answered, connected, sending, view.sendFailed, view.toolUrls, reopened, receipt?.id) {
        A2uiSurfaceEnv(
            surfaceId = surfaceId,
            interactive = !answered && !sending,
            connected = connected,
            sending = sending,
            sendFailed = view.sendFailed,
            toolUrls = view.toolUrls,
            abort = { store.abort() },
            agent = store,
        ) { action, summary, sourceType ->
            val outgoing = A2uiActions.Outgoing(
                name = action.name,
                surfaceId = action.surfaceId,
                sourceComponentId = action.sourceComponentId,
                context = action.context,
                userMessage = action.userMessage,
                summary = summary,
                supersedes = if (reopened) receipt?.id else null,
                steer = PiChatCatalog.steers(sourceType),
                timestamp = action.timestamp,
            )
            if (host.act(outgoing) || store.act(outgoing)) store.changing.remove(surfaceId)
        }
    }
    if (answered || sending) {
        var peek by rememberSaveable(surfaceId) { mutableStateOf(false) }
        A2uiAnsweredHeader(
            renderer = renderer,
            surfaceId = surfaceId,
            summary = view.sending ?: receipt?.summary.orEmpty(),
            sending = sending,
            expanded = peek,
            onToggle = { peek = !peek },
        )
        if (peek) {
            // The filled surface, read-only: its env refuses every send.
            CompositionLocalProvider(LocalA2uiEnv provides env) {
                A2uiSurfaceBody(renderer, surfaceId, env, streaming = false, minHeight = 0.dp)
            }
        }
        return
    }
    val minHeight = PiChatCatalog.minHeightDp(view.rootType).dp
    A2uiKeepInput(renderer, surfaceId)
    CompositionLocalProvider(LocalA2uiEnv provides env) {
        // A chart or a drawing in it can be judged, under the name that the Mac finds it by (openspec graphics-library D19).
        val drawn = closed && renderer.state.surfaces[surfaceId]?.components?.values?.any { it.component in JUDGED_PARTS } == true
        Judged("a2ui:$surfaceId".takeIf { drawn }) {
            A2uiSurfaceBody(
                renderer = renderer,
                surfaceId = surfaceId,
                env = env,
                streaming = !closed,
                minHeight = minHeight,
            )
        }
        if (reopened) {
            A2uiChangeBar(onCancel = { store.changing.remove(surfaceId) })
        }
    }
}

/** As PARTS in pi-remote-daemon/src/graphics-library.ts. */
private val JUDGED_PARTS = setOf("Draw", "Canvas", "Chart", "Flow", "Comparison", "Sketch")

@Immutable
private data class SurfaceSlice(
    val receipt: A2uiActions.Receipt?,
    val rootType: String?,
    val sending: String?,
    val sendFailed: String?,
    val toolUrls: Set<String>,
)

private fun surfaceSlice(v: A2uiStoreView, id: String) =
    SurfaceSlice(v.receipts.answered[id], v.fold.rootTypes[id], v.sending[id], v.sendFailed[id], v.toolUrls)

/** Change on a receipt (D6): reopen the surface with the earlier answer filled in. */
internal fun A2uiSessionStore.reopen(receipt: A2uiActions.Receipt) {
    val surface = renderer.state.surfaces[receipt.surfaceId] ?: return
    // Write each declared context value back to the path its action bound it from.
    val source = surface.components[receipt.sourceComponentId]
    A2uiRefill.paths(source, receipt.name).forEach { (key, pointer) ->
        receipt.context[key]?.let { value -> renderer.write(receipt.surfaceId, pointer, value) }
    }
    changing[receipt.surfaceId] = receipt.id
}

/** True when Change is offered for [receipt] (D6): not replaced, surface still there, not final. */
internal fun A2uiStoreView.canChange(store: A2uiSessionStore, receipt: A2uiActions.Receipt): Boolean {
    if (receipt.id in receipts.superseded) return false
    if (receipts.answered[receipt.surfaceId]?.id != receipt.id) return false
    if (receipt.surfaceId in fold.deleted) return false
    if (PiChatCatalog.spec(fold.rootTypes[receipt.surfaceId] ?: "")?.live == true) return false
    val surface = store.renderer.state.surfaces[receipt.surfaceId] ?: return false
    return !isFinal(surface.dataModel)
}

@Composable
private fun A2uiSurfaceBody(
    renderer: A2uiRenderer,
    surfaceId: String,
    env: A2uiSurfaceEnv,
    streaming: Boolean,
    minHeight: androidx.compose.ui.unit.Dp,
) {
    val surface = renderer.state.surfaces[surfaceId]
    if (surface == null || !surface.isRenderable) {
        // Created, root not here yet: a skeleton at the root's declared height.
        A2uiSkeleton(minHeight)
        return
    }
    val registry = remember { PiA2uiRegistry.registry }
    val placeholder = remember(streaming) { piPlaceholder(streaming) }
    val pictures = remember(surfaceId) { CardPictures() }
    CompositionLocalProvider(LocalCardPictures provides pictures) { A2uiSurface(
        renderer = renderer,
        surfaceId = surfaceId,
        registry = registry,
        modifier = Modifier.fillMaxWidth().heightIn(min = if (streaming) minHeight else 0.dp),
        placeholder = placeholder,
        onMessage = env::onMessage,
    ) }
}

/** Missing components draw a skeleton at their declared minimum height while streaming (D7). */
private fun piPlaceholder(streaming: Boolean) = A2uiPlaceholder { reason, modifier ->
    when (reason) {
        is A2uiPlaceholderReason.MissingComponent -> if (streaming) A2uiSkeleton(PiChatCatalog.BASIC_MIN_HEIGHT_DP.dp, modifier)
        is A2uiPlaceholderReason.TooManyChildren -> A2uiClippedNote(reason.dropped, modifier)
        else -> Unit
    }
}

/**
 * A fence drawn outside a live chat (previews, search results): folded alone, read-only.
 * [interactive] draws it as a live chat would, with actions shown (the on-device golden gallery);
 * actions then go nowhere.
 */
@Composable
internal fun A2uiStandaloneFence(
    body: String, closed: Boolean, modifier: Modifier, interactive: Boolean = false,
    /** What a card may load by itself where it is only shown (openspec made-things-gallery D6). */
    agent: A2uiSessionStore? = null, toolUrls: Set<String> = emptySet(),
    /** For tests: what a live chat would send, and its receipt line. */
    onAction: (ActionMessage, String) -> Unit = { _, _ -> },
) {
    val folded = remember(body, closed) {
        val fold = A2uiSessionFold()
        val delta = fold.feed(listOf(A2uiFenceSource("standalone#0", body, closed)))
        val renderer = A2uiRenderer(PiChatCatalogDefinition.config { })
        delta.messages.forEach { runCatching { renderer.apply(it) } }
        renderer to delta.view
    }
    val (renderer, view) = folded
    val env = remember(interactive, agent, toolUrls) { A2uiSurfaceEnv("", interactive = interactive, connected = interactive || agent != null, sending = false, sendFailed = null, toolUrls = toolUrls, agent = agent) { action, summary, _ -> onAction(action, summary) } }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PiSpacing.blockGap)) {
        val drawn = view.drawn["standalone#0"].orEmpty()
        val problems = view.problems["standalone#0"].orEmpty()
        if (problems.isNotEmpty() && closed) {
            A2uiFailedCard(problems, body, repairing = false, exhausted = true, onRetry = null)
        }
        CompositionLocalProvider(LocalA2uiEnv provides env) {
            for (id in drawn) if (id !in view.failed) A2uiSurfaceBody(renderer, id, env, !closed, PiChatCatalog.minHeightDp(view.rootTypes[id]).dp)
        }
        if (drawn.isEmpty() && problems.isEmpty() && !closed) GenPendingCard("a2ui")
    }
}

/**
 * D6 (Offline): what the owner typed survives rotation (the store lives in the view model)
 * and process death (here: the surface's data model, saved with the row's saveable state
 * and written back once when the row returns with a fresh renderer).
 */
@Composable
private fun A2uiKeepInput(renderer: A2uiRenderer, surfaceId: String) {
    var saved by rememberSaveable(surfaceId) { mutableStateOf<String?>(null) }
    LaunchedEffect(renderer, surfaceId) {
        saved?.let { json ->
            val model = runCatching { Json.parseToJsonElement(json) }.getOrNull() as? JsonObject
            val current = renderer.state.surfaces[surfaceId]?.dataModel
            if (model != null && current != null && model != current) {
                renderer.write(surfaceId, JsonPointer.ROOT, model)
            }
        }
        snapshotFlow { renderer.state.surfaces[surfaceId]?.dataModel }
            .drop(1)
            .debounce(400)
            .collect { model ->
                val text = model?.toString()
                saved = text?.takeIf { it.length <= MAX_SAVED_MODEL }
            }
    }
}

private const val MAX_SAVED_MODEL = 64 * 1024

/** "Send: Ada, 2 guests" — a button's label and the plain values it sends, for the receipt. */
internal fun summarize(label: String, context: JsonObject): String {
    val values = context.values.mapNotNull { v ->
        when (v) {
            is kotlinx.serialization.json.JsonPrimitive -> v.takeIf { it !is kotlinx.serialization.json.JsonNull }?.content?.takeIf { it.isNotBlank() }
            is kotlinx.serialization.json.JsonArray -> v.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }.joinToString(", ").takeIf { it.isNotBlank() }
            else -> null
        }
    }
    val text = if (values.isEmpty()) label else "$label: ${values.joinToString(" · ")}"
    return if (text.length > app.pi.protocol.a2ui.A2uiActions.MAX_SUMMARY) text.take(app.pi.protocol.a2ui.A2uiActions.MAX_SUMMARY - 1) + "…" else text
}
