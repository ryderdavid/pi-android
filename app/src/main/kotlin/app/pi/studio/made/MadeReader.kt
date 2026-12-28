package app.pi.studio.made

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.studio.agent.AgentStore
import app.pi.studio.agent.RoundButton
import app.pi.studio.chat.StudioExpandedSheet
import app.pi.studio.chat.webUrl
import app.pi.ui.a2ui.A2uiStandaloneFence
import app.pi.ui.a2ui.LocalA2uiStore
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiSecondaryButton
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiType
import app.pi.ui.genui.GenBlock
import app.pi.ui.genui.GenSource
import app.pi.ui.genui.GenUiHost
import app.pi.ui.genui.LocalGenUiHost
import app.pi.ui.render.PiMarkdownText
import app.pi.ui.theme.PiSpacing

/** Nothing in a thing that is only looked at can answer or send (openspec made-things-gallery D6). */
private class OnlyShown(private val open: (String) -> Unit, private val large: (GenBlock) -> Unit) : GenUiHost {
    override fun openSource(source: GenSource) { webUrl(source)?.let(open) }
    override fun expand(block: GenBlock) = large(block)
}

/** A card or a report, to be read. */
@Composable
internal fun MadeContent(text: String) {
    val card = remember(text) { CARD.matchEntire(text.trim())?.groupValues?.get(1) }
    val uri = LocalUriHandler.current
    var large by remember { mutableStateOf<GenBlock?>(null) }
    val host = remember(uri) { OnlyShown({ url -> runCatching { uri.openUri(url) } }, { large = it }) }
    CompositionLocalProvider(LocalGenUiHost provides host, LocalA2uiStore provides null) {
        if (card == null) PiMarkdownText(text)
        else {
            val urls = if (AgentStore.surfacesStarted) AgentStore.surfaces.view.collectAsState().value.toolUrls else emptySet()
            A2uiStandaloneFence(card, closed = true, Modifier, agent = MadeStore.reader, toolUrls = urls)
        }
        large?.let { StudioExpandedSheet(it, onDismiss = { large = null }) }
    }
}
private val CARD = Regex("""```a2ui[ \t]*\n([\s\S]*?)\n[ \t]*```""")

/** One card or report on a screen of its own, in the gallery's place. */
@Composable
internal fun MadeReader(thing: MadeThing, onClose: () -> Unit, onShowInChat: ((String) -> Unit)?) {
    var tries by remember { mutableIntStateOf(0) }
    var text by remember(thing.key) { mutableStateOf<String?>(null) }
    var failed by remember(thing.key) { mutableStateOf(false) }
    LaunchedEffect(thing.key, thing.rev, tries) { failed = false; MadeStore.text(thing).let { if (it != null) text = it else failed = text == null } }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.statusBars).testTag("made-reader")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            RoundButton(PiIcons.ArrowBack, tr("返回全部", "Back to everything"), onClick = onClose)
            Column(Modifier.weight(1f)) {
                Text(thing.title, Modifier.semantics { heading() }, style = PiType.rowTitle, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(madeLine(thing), style = PiType.caption, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val at = thing.message
            if (at != null && onShowInChat != null) RoundButton(PiIcons.ChatOpen, tr("在对话中显示", "Show in the chat")) { onShowInChat(at) } else Spacer(Modifier.size(48.dp))
        }
        Box(Modifier.fillMaxSize()) {
            val shown = text
            if (shown != null) Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 14.dp, vertical = PiSpacing.cardPadding).windowInsetsPadding(WindowInsets.navigationBars)) { MadeContent(shown) }
            }
            else if (!failed) PiSpinner(Modifier.align(Alignment.Center), size = 24.dp)
            else MadeTrouble(Modifier.align(Alignment.Center)) { tries++ }
        }
    }
}

@Composable
internal fun MadeTrouble(modifier: Modifier, onRetry: () -> Unit) = Column(modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
    Text(tr("连不上你的 Mac。", "No connection to your Mac."), style = PiType.body, color = MaterialTheme.colorScheme.onSurface)
    PiSecondaryButton(tr("再试一次", "Try again"), onRetry, Modifier.testTag("made-retry"))
}

/** "Space by Alex, changed Friday" */
internal fun madeLine(thing: MadeThing): String {
    val type = MadeRules.typeName(thing.type, false); val day = MadeRules.changed(thing.changed)
    return tr("${thing.by}的$type，${day}改动", "$type by ${thing.by}, changed $day")
}
