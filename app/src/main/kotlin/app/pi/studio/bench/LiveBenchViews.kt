package app.pi.studio.bench

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.studio.chat.StudioCanvasLayout
import app.pi.ui.PiSessionViewModel
import app.pi.ui.a2ui.A2uiSurfaceRow
import app.pi.ui.a2ui.liveLabel
import app.pi.ui.a2ui.surfaceTitle
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.piSurface
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/**
 * Where each surface is drawn (openspec add-live-bench D5). A fence asks [elsewhere] before drawing
 * a surface; while it is on the bench, in the open bar or in the sheet, the row shows a link instead.
 */
@Stable
internal class LiveBenchPlaces(private val session: PiSessionViewModel) {
    /** The bench column is on screen. */
    var column by mutableStateOf(false)
    /** The sheet is open over a narrow chat. */
    var sheet by mutableStateOf(false)
    /** The question the open bar draws. */
    var barQuestion by mutableStateOf<String?>(null)
    /** Something else has the pane; closing it shows the bench again. */
    var reveal: () -> Unit = {}

    fun elsewhere(surfaceId: String): Boolean =
        barQuestion == surfaceId || ((column || sheet) && BenchCard.Surface(surfaceId) in session.liveBench.cards)
}

internal val LocalLiveBenchPlaces = staticCompositionLocalOf<LiveBenchPlaces?> { null }

/** The bench beside the chat, inside the slot `StudioCanvasPane` uses. */
@Composable
internal fun LiveBenchColumn(session: PiSessionViewModel, places: LiveBenchPlaces, widthDp: Int) {
    DisposableEffect(places) {
        places.column = true
        onDispose { places.column = false }
    }
    Column(
        Modifier
            .fillMaxHeight()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
            .padding(top = 6.dp, end = StudioCanvasLayout.PANE_END_GAP_DP.dp, bottom = PiSpacing.composerBottomGap)
            .width(widthDp.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { LiveBenchCards(session) }
        PiTextAction(
            tr("收起", "Collapse"), { session.liveBench.collapsed = true },
            Modifier.align(Alignment.End).heightIn(min = 48.dp), tone = PiTheme.palette.muted, leadingIcon = PiIcons.ChevronDown,
        )
    }
}

/** The collapsed bench on a wide screen: one strip above the composer (D10). A narrow screen uses [LiveBenchPills]. */
@Composable
internal fun LiveBenchStrip(session: PiSessionViewModel, typing: Boolean, modifier: Modifier = Modifier) {
    val places = LocalLiveBenchPlaces.current ?: return
    val bench = session.liveBench
    val wide = StudioCanvasLayout.wide(LocalConfiguration.current.screenWidthDp)
    val question = bench.question.takeIf { bench.collapsed && wide }
    DisposableEffect(places, question) {
        places.barQuestion = question
        onDispose { places.barQuestion = null }
    }
    if (places.sheet) LiveBenchSheet(session, places)
    if (!wide || bench.cards.isEmpty() || !bench.collapsed) return
    val holder = modifier.fillMaxWidth().padding(horizontal = PiSpacing.composerPageMargin).padding(bottom = PiSpacing.blockGap)
    if (question != null) {
        BackHandler { bench.putAway(question) }
        Column(holder) {
            Box(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.55f).dp).verticalScroll(rememberScrollState())) {
                A2uiSurfaceRow(session.a2ui, question, closed = true)
            }
            PiTextAction(tr("稍后", "Later"), { bench.putAway(question) }, Modifier.align(Alignment.End).heightIn(min = 48.dp), tone = PiTheme.palette.muted)
        }
        return
    }
    // The keyboard needs the room; a question stays, since the owner may be typing into it.
    if (typing) return
    Row(
        holder
            .piSurface(depth = PiDepth.Floating, shape = PiShapes.card, containerColor = PiTheme.palette.cardBg)
            .piClickable(role = Role.Button, onClickLabel = tr("打开实时面板", "Open the live cards")) { bench.collapsed = false }
            .height(IntrinsicSize.Min).heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        bench.cards.take(3).forEachIndexed { i, card ->
            if (i > 0) Box(Modifier.width(PiSpacing.hairlineThin).fillMaxHeight().background(PiTheme.palette.borderMuted))
            Segment(session, card, Modifier.weight(if (i == 0) 1.5f else 1f))
        }
        PiIcon(PiIcons.OpenInFull, Modifier.padding(end = 16.dp, start = 4.dp), size = PiIconSize.Inline, tint = PiTheme.palette.muted)
    }
}

/** True when the bench belongs in the status strip: a narrow screen with something to show. */
@Composable
internal fun liveBenchInStrip(session: PiSessionViewModel): Boolean =
    LocalLiveBenchPlaces.current != null && !StudioCanvasLayout.wide(LocalConfiguration.current.screenWidthDp) && session.liveBench.cards.isNotEmpty()

/** The bench summed up in the status strip below the composer (openspec bench-jump-and-gutter D6). */
@Composable
internal fun LiveBenchPills(session: PiSessionViewModel) {
    val places = LocalLiveBenchPlaces.current ?: return
    val bench = session.liveBench
    val texts = LiveBench.pills(bench.cards, bench.facts, bench.change, bench.plan, bench.surfaces, bench.tests, runningFor(session, bench.facts.running))
    for (text in texts) app.pi.ui.extension.StatusStripPill(tr("打开实时面板", "Open the live cards"), onClick = { places.sheet = true }) {
        Text(text, style = PiTheme.text.monoSmall, color = PiTheme.palette.text, maxLines = 1)
    }
}

@Composable
private fun LiveBenchSheet(session: PiSessionViewModel, places: LiveBenchPlaces) {
    val wide = StudioCanvasLayout.wide(LocalConfiguration.current.screenWidthDp)
    // Unfolding with the sheet open: the bench beside the chat takes over.
    DisposableEffect(wide) {
        if (wide) places.sheet = false
        onDispose { }
    }
    PiSheet(onDismiss = { places.sheet = false }) {
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { LiveBenchCards(session, onLeave = { places.sheet = false }) }
    }
}

@Composable
private fun RowScope.Segment(session: PiSessionViewModel, card: BenchCard, modifier: Modifier) {
    val bench = session.liveBench
    val facts = bench.facts
    Row(modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (card == BenchCard.Running) BenchPulse()
        Column(Modifier.weight(1f)) {
            when (card) {
                is BenchCard.Change -> bench.change?.let { c ->
                    val section = bench.plan?.let { LiveBench.currentSection(c, facts, it) }?.let(c.sections::get)
                    val count = tr("已完成 ${c.completed} / ${c.total}", "${c.completed} of ${c.total} tasks done")
                    Lines(section?.title?.ifBlank { null } ?: c.name, listOfNotNull(section?.issues?.firstOrNull(), count).joinToString(tr("，", ", ")))
                    Spacer(Modifier.height(6.dp))
                    BenchSections(c, height = 5.dp)
                }
                is BenchCard.Surface -> {
                    val renderer = session.a2ui.renderer
                    val asks = bench.surfaces.any { it.id == card.id && it.question }
                    if (asks) Lines(surfaceTitle(renderer, card.id), tr("等你回答", "Waiting for you")) else Lines(liveLabel(renderer, card.id), tr("实时", "Live"))
                }
                BenchCard.Running -> {
                    val step = facts.running
                    val tests = bench.tests?.takeIf { step?.gradle == true && !it.finished }
                    val title = if (step == null) tr("正在处理", "Working") else if (step.tool == "bash") step.target.lineSequence().first() else step.tool
                    Lines(tests?.summary() ?: title, runningFor(session, step))
                }
                BenchCard.Files -> {
                    Lines(fileCount(facts.files.size), null)
                    BenchDelta(facts.files.sumOf { it.added }, facts.files.sumOf { it.removed })
                }
                BenchCard.Pages -> Lines(tr("读过的网页", "Pages read"), facts.pages.size.toString())
                BenchCard.Next -> bench.plan?.let { p ->
                    Lines(tr("接下来", "What’s next"), tr("${p.changes.count { it.inProgress }} 个进行中，${p.readyTotal} 个可以开始", "${p.changes.count { it.inProgress }} in progress, ${p.readyTotal} ready"))
                }
            }
        }
    }
}

@Composable
private fun Lines(title: String, detail: String?) {
    Text(title, style = PiType.body.copy(fontWeight = FontWeight.SemiBold), color = PiTheme.palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    detail?.let { Text(it, style = PiType.caption, color = PiTheme.palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** What a fence draws in place of a surface that is on the bench. */
@Composable
internal fun LiveBenchLink(title: String, places: LiveBenchPlaces) {
    Row(
        Modifier.fillMaxWidth()
            .piSurface(depth = PiDepth.Flat, shape = PiShapes.cardInner, containerColor = PiTheme.palette.cardBg)
            .piClickable(role = Role.Button, onClickLabel = tr("显示", "Show it"), onClick = { places.reveal() })
            .heightIn(min = 48.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        PiIcon(PiIcons.Layers, size = PiIconSize.Inline, tint = PiTheme.palette.accent)
        Text(title, Modifier.weight(1f), style = PiType.body, color = PiTheme.palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (places.barQuestion != null) tr("在输入框上方", "above the message box") else tr("在旁边", "beside the chat"), style = PiType.caption, color = PiTheme.palette.muted)
    }
}
