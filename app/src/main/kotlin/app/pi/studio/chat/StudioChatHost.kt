package app.pi.studio.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.ui.PiSessionViewModel
import app.pi.ui.genui.GenBlock
import app.pi.ui.genui.GenSource
import app.pi.ui.genui.GenUiHost
import app.pi.ui.genui.LocalGenUiHost
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * What the chat is currently showing beside (or over) the conversation: the Sources
 * list, one source's detail, an expanded block, or the Code handoff of a brief.
 *
 * On the cover screen each of these is a sheet drawn by [StudioChatHost]. Phase 2's
 * unfolded canvas pane reads the same holder through [LocalStudioCanvas] and draws
 * the same state in a side pane instead (then [GenUiHost.hasCanvas] becomes true).
 */
@Stable
internal class StudioCanvasState {
    /** Non-null while the Sources list is open. */
    var sources by mutableStateOf<List<GenSource>?>(null)
    /** A non-web source the user asked to read; shown inside the Sources surface. */
    var source by mutableStateOf<GenSource?>(null)
    /** A block opened large. */
    var expanded by mutableStateOf<GenBlock?>(null)
    /** A brief whose "Start in Code" consent flow is open. */
    var brief by mutableStateOf<GenBlock.Brief?>(null)

    fun showSources(list: List<GenSource>) {
        expanded = null
        brief = null
        source = null
        sources = list
    }

    fun closeSources() {
        sources = null
        source = null
    }
}

/** The chat's canvas state, or null outside a Chat screen. */
internal val LocalStudioCanvas = staticCompositionLocalOf<StudioCanvasState?> { null }

/**
 * The [GenUiHost] blocks talk to inside a live chat. Reads that drive recomposition
 * ([canReply]) come from snapshot state, so one stable instance serves the whole screen.
 */
@Stable
private class StudioGenUiHost(
    private val session: PiSessionViewModel,
    private val canvas: StudioCanvasState,
    private val replyable: State<Boolean>,
    private val uriHandler: State<UriHandler>,
) : GenUiHost {
    override val canReply: Boolean get() = replyable.value
    override val hasCanvas: Boolean get() = false

    override fun reply(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || !replyable.value) return
        // The composer's own path: `send` steers into a running turn and queues during a
        // compaction, exactly as a typed message would (PiSessionTurnOps.sendImpl).
        session.send(trimmed)
    }

    override fun showSources(sources: List<GenSource>) {
        val list = if (sources.isEmpty()) {
            StudioSourceScan.conversationSources(session.state.value.transcript)
        } else {
            StudioSourceScan.dedupe(sources)
        }
        canvas.showSources(list)
    }

    override fun openSource(source: GenSource) {
        val url = webUrl(source)
        if (url != null) {
            runCatching { uriHandler.value.openUri(url) }
            return
        }
        // Notes, mail and calendar refs are citations, not links: show them, never open them.
        if (canvas.sources == null) canvas.sources = listOf(source)
        canvas.source = source
    }

    override fun openCitation(n: Int) {
        val all = StudioSourceScan.conversationSources(session.state.value.transcript)
        val hit = all.lastOrNull { it.n == n }
        if (hit != null) openSource(hit) else if (all.isNotEmpty()) canvas.showSources(all)
    }

    override fun startInCode(brief: GenBlock.Brief) {
        canvas.expanded = null
        canvas.closeSources()
        canvas.brief = brief
    }

    override fun expand(block: GenBlock) {
        canvas.closeSources()
        canvas.expanded = block
    }
}

/** An https link a web source may open in the browser; every other scheme stays a citation. */
internal fun webUrl(source: GenSource): String? {
    val ref = source.ref.trim()
    if (!ref.startsWith("https://", ignoreCase = true)) return null
    return runCatching { java.net.URI(ref) }.getOrNull()
        ?.takeIf { it.scheme.equals("https", ignoreCase = true) && !it.host.isNullOrBlank() }
        ?.toString()
}

/**
 * Wraps the chat screen and supplies [LocalGenUiHost] so generated blocks can reply,
 * show sources, open large and start the Code handoff. Also provides [LocalStudioCanvas].
 */
@Composable
internal fun StudioChatHost(session: PiSessionViewModel, content: @Composable () -> Unit) {
    // Only the one boolean is observed, so streaming tokens never recompose this wrapper.
    val replyable = remember(session) {
        combine(session.state, session.host.session) { ui, engine -> ui.engineLive() && engine != null }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = session.state.value.engineLive())
    val uriHandler = rememberUpdatedState(LocalUriHandler.current)
    val canvas = remember(session) { StudioCanvasState() }
    val host = remember(session, canvas) { StudioGenUiHost(session, canvas, replyable, uriHandler) }
    CompositionLocalProvider(LocalGenUiHost provides host, LocalStudioCanvas provides canvas) {
        content()
        StudioCanvasSheets(session, canvas)
    }
}

/** Cover-screen presentation of [StudioCanvasState]: one sheet at a time. */
@Composable
private fun StudioCanvasSheets(session: PiSessionViewModel, canvas: StudioCanvasState) {
    val sources = canvas.sources
    val expanded = canvas.expanded
    val brief = canvas.brief
    when {
        brief != null -> StudioHandoffSheet(session, brief, onDismiss = { canvas.brief = null })
        sources != null -> StudioSourcesSheet(
            sources = sources,
            selected = canvas.source,
            onSelect = { canvas.source = it },
            onBack = { canvas.source = null },
            onDismiss = { canvas.closeSources() },
        )
        expanded != null -> StudioExpandedSheet(expanded, onDismiss = { canvas.expanded = null })
    }
}
