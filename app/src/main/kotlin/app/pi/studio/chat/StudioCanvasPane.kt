package app.pi.studio.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.PiSessionViewModel
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIconSquareButton
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiSheetChromeMetrics
import app.pi.ui.components.PiType
import app.pi.ui.components.piSurface
import app.pi.ui.genui.GenBlock
import app.pi.ui.genui.GenBlockView
import app.pi.ui.genui.GenSource
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/** What the canvas shows. One thing at a time, sheet or pane. */
internal enum class StudioCanvasView { Brief, Sources, Expanded }

/**
 * Which of the open canvas states wins. Brief first (it is a consent flow the user
 * started), then Sources, then an expanded block: the order `StudioCanvasSheets` always used.
 */
internal fun studioCanvasView(brief: Boolean, sources: Boolean, expanded: Boolean): StudioCanvasView? = when {
    brief -> StudioCanvasView.Brief
    sources -> StudioCanvasView.Sources
    expanded -> StudioCanvasView.Expanded
    else -> null
}

/**
 * Canvas pane sizes, from board `O-Canvas` (`.col` 378, `.pane` margin `10 12 8 0`) and
 * the app's list/detail convention (`PiWidthClass`, `PiPanes`).
 */
internal object StudioCanvasLayout {
    /** The conversation column of `O-Canvas`; the pane takes what is left. */
    const val CONVERSATION_DP = 378
    /** Same floor as `PiPanes.detailMin`: a narrower pane cannot hold a source or a table. */
    const val PANE_MIN_DP = 320
    /** Past this the pane stops growing and a big screen gives the width to the chat. */
    const val PANE_MAX_DP = 420
    /** The pane's right margin, equal to the composer's page margin. */
    const val PANE_END_GAP_DP = 12
    /**
     * A two-pane width class (`PiWidthClass` starts at 600) that also leaves the chat at
     * least `PiPanes.listMedium` (320) beside a minimum pane. The Fold 8 cover (392) is
     * below it, the unfolded screen (756) above.
     */
    const val WIDE_MIN_DP = 320 + PANE_MIN_DP

    /** True when the canvas and the live bench sit beside the conversation: unfolded, whatever Idea mode is. */
    fun wide(widthDp: Int): Boolean = widthDp >= WIDE_MIN_DP

    /** The pane's own width (without its end gap) for a window [widthDp] wide. */
    fun paneWidthDp(widthDp: Int): Int =
        (widthDp - CONVERSATION_DP - PANE_END_GAP_DP).coerceIn(PANE_MIN_DP, PANE_MAX_DP)
}

/**
 * The title row shared by the canvas pane and the canvas sheets (`.pane-h`): optional back
 * or leading icon, a title with an optional subtitle, trailing meta, and a close button.
 */
@Composable
internal fun StudioCanvasHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    meta: String? = null,
    onBack: (() -> Unit)? = null,
    backLabel: String = tr("返回", "Back"),
    onClose: (() -> Unit)? = null,
    enabled: Boolean = true,
    actions: @Composable () -> Unit = {},
) {
    val palette = PiTheme.palette
    Row(
        modifier.fillMaxWidth().heightIn(min = 50.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            PiIconSquareButton(PiIcons.ArrowBack, backLabel, onBack, enabled = enabled, size = 48.dp)
        } else if (icon != null) {
            PiIcon(icon, size = PiIconSize.Inline, tint = palette.accent)
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                modifier = Modifier.semantics { heading() },
                style = PiType.sectionTitle,
                color = palette.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.let { Text(it, style = PiType.caption, color = palette.muted) }
        }
        meta?.let {
            Text(it, modifier = Modifier.padding(start = 8.dp), style = PiType.monoSmall, color = palette.dim, maxLines = 1)
        }
        actions()
        if (onClose != null) {
            PiIconSquareButton(PiIcons.Close, tr("关闭", "Close"), onClose, enabled = enabled, size = 48.dp)
        }
    }
}

/**
 * The last thing the pane drew, kept while it animates out: by then the canvas state is
 * already cleared, and an empty card sliding away reads as a glitch. Plain fields, written
 * during composition and read only by the same composition.
 */
private class PaneSnapshot {
    var view: StudioCanvasView? = null
    var sources: List<GenSource> = emptyList()
    var source: GenSource? = null
    var expanded: GenBlock? = null
    var handoff: StudioHandoffState? = null
}

/** Horizontal padding of the pane body (`.pane-b`). */
private val PaneBodyHorizontal = 16.dp

/**
 * The unfolded canvas (boards `O-Canvas`, `O-Research`, `O-Handoff`): a floating card to the
 * right of the conversation that draws the same [StudioCanvasState] the cover screen shows
 * as sheets, so the chat stays readable and the composer usable beside it.
 */
@Composable
internal fun StudioCanvasPane(
    session: PiSessionViewModel,
    canvas: StudioCanvasState,
    handoff: StudioHandoffState?,
    paneWidthDp: Int,
) {
    val snap = remember { PaneSnapshot() }
    val live = studioCanvasView(handoff != null, canvas.sources != null, canvas.expanded != null)
    if (live != null) {
        snap.view = live
        snap.sources = canvas.sources.orEmpty()
        snap.source = canvas.source
        snap.expanded = canvas.expanded
        snap.handoff = handoff
    }
    val view = snap.view ?: return
    val brief = view == StudioCanvasView.Brief
    val busy = snap.handoff?.busy == true

    // Back steps out of a source's detail first, then closes the pane, as the sheet would.
    BackHandler(enabled = live != null && !busy) {
        when (live) {
            StudioCanvasView.Brief -> canvas.brief = null
            StudioCanvasView.Sources -> if (canvas.source != null) canvas.source = null else canvas.closeSources()
            StudioCanvasView.Expanded -> canvas.expanded = null
            null -> Unit
        }
    }

    val palette = PiTheme.palette
    Column(
        Modifier
            .fillMaxHeight()
            // The chat draws edge to edge and insets itself; the pane does the same so it
            // sits under the status bar and above the navigation bar or the keyboard.
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
            .padding(top = 10.dp, end = StudioCanvasLayout.PANE_END_GAP_DP.dp, bottom = PiSpacing.composerBottomGap)
            .width(paneWidthDp.dp)
            .piSurface(
                depth = PiDepth.Floating,
                shape = RoundedCornerShape(PiSpacing.composerRadius),
                containerColor = PiSheetChromeMetrics.containerColor,
                // `O-Handoff`: the brief keeps its accent outline in the canvas.
                borderColor = if (brief) palette.borderAccent else null,
            ),
    ) {
        val headerPadding = PaddingValues(start = 16.dp, end = 4.dp, top = 4.dp)
        when (view) {
            StudioCanvasView.Brief -> {
                val state = snap.handoff ?: return@Column
                StudioHandoffFlow(
                    session = session,
                    state = state,
                    onDismiss = { canvas.brief = null },
                    close = { canvas.brief = null },
                    headerPadding = headerPadding,
                    bodyHorizontal = PaneBodyHorizontal,
                    footerPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    fillBody = true,
                )
            }
            StudioCanvasView.Sources -> {
                val selected = snap.source
                StudioCanvasHeader(
                    title = selected?.title ?: tr("来源", "Sources"),
                    icon = PiIcons.Layers,
                    meta = if (selected == null && snap.sources.isNotEmpty()) snap.sources.size.toString() else null,
                    onBack = if (selected != null) ({ canvas.source = null }) else null,
                    backLabel = tr("返回来源列表", "Back to sources"),
                    onClose = { canvas.closeSources() },
                    modifier = Modifier.padding(headerPadding),
                )
                PaneBody(resetKey = selected?.ref) {
                    StudioSourcesContent(
                        sources = snap.sources,
                        selected = selected,
                        onSelect = { canvas.source = it },
                        onBack = { canvas.source = null },
                        withHeading = false,
                    )
                }
            }
            StudioCanvasView.Expanded -> {
                val block = snap.expanded ?: return@Column
                StudioCanvasHeader(
                    title = genBlockTitle(block),
                    onClose = { canvas.expanded = null },
                    modifier = Modifier.padding(headerPadding),
                )
                PaneBody(resetKey = block) {
                    GenBlockView(block, Modifier.fillMaxWidth(), expanded = true)
                }
            }
        }
    }
}

/** The pane's scrolling body (`.pane-b`): the header stays put, the content scrolls. */
@Composable
private fun ColumnScope.PaneBody(resetKey: Any?, content: @Composable () -> Unit) {
    // A new source or block starts at the top, as the sheet's `resetKey` does.
    val scroll = remember(resetKey) { ScrollState(0) }
    Column(
        Modifier
            .fillMaxWidth()
            .weight(1f)
            .verticalScroll(scroll)
            .padding(horizontal = PaneBodyHorizontal)
            .padding(top = 4.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding),
    ) {
        content()
    }
}
