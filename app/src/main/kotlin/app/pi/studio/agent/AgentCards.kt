package app.pi.studio.agent

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalUriHandler
import app.pi.protocol.AssistantText
import app.pi.protocol.HookMessage
import app.pi.protocol.ToolCall
import app.pi.protocol.TranscriptItem
import app.pi.protocol.a2ui.A2uiActions
import app.pi.studio.chat.StudioExpandedSheet
import app.pi.studio.chat.webUrl
import app.pi.ui.a2ui.A2uiLinkConfirm
import app.pi.ui.a2ui.A2uiSessionStore
import app.pi.ui.a2ui.A2uiSpaceScreen
import app.pi.ui.a2ui.A2uiSpaceTalk
import app.pi.ui.a2ui.LocalA2uiStore
import app.pi.ui.a2ui.LocalMacPictures
import app.pi.ui.a2ui.SpaceSaid
import app.pi.ui.genui.GenBlock
import app.pi.ui.genui.GenSource
import app.pi.ui.genui.GenTurn
import app.pi.ui.genui.GenUiHost
import app.pi.ui.genui.LocalGenUiHost
import app.pi.ui.genui.answeredChoices

// Cards in the agent's chat (openspec agent-rich-replies): the main chat's renderers, wired to him.

/** Whom the conversation on screen is with: him, or one of his specialists in a side conversation (openspec assistant-crew). */
internal interface AgentTalk {
    val name: String?
    val history: AgentHistory
    /** What is written now arrives. */
    val live: Boolean
    val busy: Boolean
    val surfaces: A2uiSessionStore
    val surfacesStarted: Boolean
    fun say(text: String)
}
internal object HisTalk : AgentTalk {
    override val name: String? get() = AgentStore.summary?.name ?: AgentStore.view?.name?.ifBlank { null }
    override val history get() = AgentStore.history
    override val live get() = AgentStore.heard && AgentStore.view?.link == "live"
    override val busy get() = AgentStore.view?.mood == "working" || AgentStore.outbox.isNotEmpty()
    override val surfaces get() = AgentStore.surfaces
    override val surfacesStarted get() = AgentStore.surfacesStarted
    override fun say(text: String) { AgentStore.say(text) }
}
internal val LocalAgentTalk = staticCompositionLocalOf<AgentTalk> { HisTalk }

/** Names one text of a message for the surfaces it creates. */
internal fun cardKey(message: AgentMessage, block: Int) = "${message.id}/$block"

/** The conversation as the surface store reads it: his texts, and the owner's answers as receipts. */
internal fun cardTranscript(messages: List<AgentMessage>): List<TranscriptItem> = buildList {
    for (m in messages) m.blocks.forEachIndexed { i, b ->
        when {
            b.kind == "text" && !m.mine -> {
                // What his own picture search found, as the tool result that his conversation does not show.
                if (b.links.isNotEmpty()) add(ToolCall("${cardKey(m, i)}/links", m.at, "", "space", output = b.links.joinToString("\n")))
                add(AssistantText(cardKey(m, i), m.at, b.text))
            }
            b.kind == "receipt" -> receiptOf(m, i, b)?.let(::add)
        }
    }
}
internal fun receiptOf(message: AgentMessage, index: Int, block: AgentBlock): HookMessage? =
    block.card?.let { HookMessage(cardKey(message, index), message.at, A2uiActions.ACTION_TYPE, details = it) }

/** Everything a card in his chat may ask for. What belongs to coding chats stays switched off. */
private class AgentGenUiHost(private val talk: AgentTalk, private val open: (String) -> Unit, private val onExpand: (GenBlock) -> Unit) : GenUiHost {
    override val canReply: Boolean get() = talk.live
    override fun reply(text: String) { talk.say(text) }
    override val answers by derivedStateOf {
        answeredChoices(talk.history.messages.asSequence().flatMap { m ->
            m.blocks.asSequence().filter { it.kind == "text" }.map { GenTurn(m.mine, it.text) }
        })
    }
    override fun openSource(source: GenSource) { webUrl(source)?.let(open) }
    override fun expand(block: GenBlock) = onExpand(block)
    override fun act(action: A2uiActions.Outgoing): Boolean = talk.surfaces.act(action)
}

/** Writing to him from the full screen of a space (openspec space-screen-glass D5). */
private class AgentSpaceTalk(private val talk: AgentTalk) : A2uiSpaceTalk {
    override val name: String get() = talk.name ?: "Pi"
    override val ready: Boolean get() = talk.live
    override val busy: Boolean get() = talk.busy
    override val last: SpaceSaid? get() = talk.history.messages.lastOrNull { !it.mine && it.blocks.isNotEmpty() }?.let { m ->
        SpaceSaid(m.id, m.blocks.filter { it.kind == "text" }.joinToString("\n") { it.text }, asks = m.waits)
    }
    override fun say(text: String) { talk.say(text) }
}

@Composable
internal fun AgentCards(talk: AgentTalk = HisTalk, content: @Composable () -> Unit) {
    val uri = LocalUriHandler.current
    var large by remember { mutableStateOf<GenBlock?>(null) }
    val host = remember(uri, talk) { AgentGenUiHost(talk, { url -> runCatching { uri.openUri(url) } }, { large = it }) }
    val space = remember(talk) { AgentSpaceTalk(talk) }
    CompositionLocalProvider(LocalAgentTalk provides talk, LocalGenUiHost provides host, LocalA2uiStore provides { talk.surfaces }, LocalMacPictures provides AgentStore::picture) {
        content()
        large?.let { StudioExpandedSheet(it, onDismiss = { large = null }) }
        if (talk.surfacesStarted) { A2uiLinkConfirm(talk.surfaces); A2uiSpaceScreen(talk.surfaces) { space } }
    }
}
