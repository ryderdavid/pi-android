package app.pi.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import app.pi.ui.navigation.LocalTabsAtSide
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pi.ui.theme.PiSpacing

/** How far the fade reaches beyond the floating parts. At rest the content is clear of it. */
private val FEATHER = PiSpacing.composerGradientFade

/** Where the content may show behind the top: behind a row of buttons or chips, which have a surface of their own. */
internal object PiBehind { val Controls = PiSpacing.tapTarget; /** Bare words or figures stand there: only the space below them. */ val Words = PiSpacing.inner }

/**
 * A page with parts that stay while its content scrolls (openspec floating-pages). The content fills the page and passes behind
 * them: it fades out behind the lowest row of the [top] and behind the [dock]'s box, as in the chats, and nothing of it shows above
 * the one or below the other.
 *
 * [floating]: the top is a pill of its own (`PiPlacePill`), and the content runs up behind it as behind the header of a chat.
 * [behind]: how much of the [top] is that lowest row. [under]: the space that the dock leaves below its box.
 * [content] gets the space that the parts take, for its own padding: a list gives it to `contentPadding`.
 */
@Composable
internal fun PiFloatingPage(
    top: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    dock: (@Composable () -> Unit)? = null,
    behind: Dp = PiBehind.Controls,
    under: Dp = PiSpacing.composerBottomGap,
    floating: Boolean = false,
    content: @Composable (PaddingValues) -> Unit,
) {
    val color = MaterialTheme.colorScheme.background
    // The parts are measured first, so that the content has its place in the same frame.
    SubcomposeLayout(modifier.fillMaxSize().piPage(color)) { constraints ->
        val across = constraints.copy(minWidth = constraints.maxWidth, minHeight = 0)
        // What passes behind the top cannot be tapped there.
        val head = subcompose("top") { Column(Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures { } }, content = top) }.single().measure(across)
        val foot = dock?.let { d -> subcompose("dock") { Box(Modifier.fillMaxWidth()) { d() } }.single().measure(across) }
        val headHeight = head.height.toDp(); val footHeight = foot?.height?.toDp() ?: 0.dp
        val clear = if (head.height == 0) 0.dp else FEATHER
        val space = PaddingValues(top = headHeight + clear, bottom = footHeight + if (foot != null) FEATHER else 0.dp)
        val body = subcompose("content") { Box(Modifier.fillMaxSize()) { content(space) } }.single().measure(constraints)
        val fades = subcompose("fades") {
            Box(Modifier.fillMaxSize()) {
                if (floating) PiChatEdge(headHeight + FEATHER, color, Modifier.align(Alignment.TopCenter), clock = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
                else if (head.height > 0) Column(Modifier.align(Alignment.TopCenter)) {
                    val shown = behind.coerceAtMost(headHeight)
                    Box(Modifier.fillMaxWidth().height(headHeight - shown).piPage(color))
                    PiEdgeScrim(isTop = true, color = color, modifier = Modifier.fillMaxWidth().height(shown + clear))
                }
                // Beside the tabs a list ends above the system's buttons, as it did above the bar (openspec add-research-tab D9).
                if (foot == null && LocalTabsAtSide.current) {
                    val system = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    PiDockScrim(dock = system + PiSpacing.composerGradientFade, under = system, color = color, modifier = Modifier.align(Alignment.BottomCenter))
                }
                if (foot != null) PiDockScrim(dock = footHeight, under = under, color = color, modifier = Modifier.align(Alignment.BottomCenter), above = foot[DockBox].let { if (it == AlignmentLine.Unspecified) 0.dp else it.toDp() })
            }
        }.single().measure(constraints)
        layout(constraints.maxWidth, constraints.maxHeight) {
            body.place(0, 0); fades.place(0, 0); head.place(0, 0); foot?.place(0, constraints.maxHeight - foot.height)
        }
    }
}

private val DockBox = HorizontalAlignmentLine(::minOf)

/** Marks the box of a dock. What the dock has above it, such as images, stands on the fade. */
internal fun Modifier.piDockBox(): Modifier = layout { measurable, constraints ->
    val box = measurable.measure(constraints)
    layout(box.width, box.height, mapOf(DockBox to 0)) { box.place(0, 0) }
}

/** The filters of a page: chips from edge to edge, the first and the last with the page's margin. */
@Composable
internal fun PiFilterRow(modifier: Modifier = Modifier, chips: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().then(modifier).horizontalScroll(rememberScrollState()).padding(horizontal = PiSpacing.pageHorizontal).heightIn(min = PiSpacing.tapTarget),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline), content = chips,
)
