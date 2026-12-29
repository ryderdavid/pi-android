package app.pi.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.pi.ui.theme.PiSpacing

private const val SLOT = "search-slot"
/** The field with its Clear button, so that it does not grow over the first row. */
private val SearchHeight = 44.dp

private class Shown(var query: String, var above: Boolean)

/**
 * A list with search below its first items: it scrolls with them and stops at the top (openspec pinned-model-tiles D1).
 *
 * Not a `stickyHeader`: a text field with focus in one makes Compose 1.13 recompose without end. The field stands over the
 * list and follows an empty slot in it, in the placement phase, so it also keeps the keyboard whatever the list shows.
 * Rows are cut off just below the stopped field; it needs no background of its own.
 */
@Composable
fun PiListWithSearch(
    state: LazyListState,
    query: String,
    onQuery: (String) -> Unit,
    placeholder: String,
    gap: Dp,
    modifier: Modifier = Modifier,
    /** Whether [above] has anything to show now. */
    hasAbove: Boolean,
    above: LazyListScope.() -> Unit,
    below: LazyListScope.() -> Unit,
) {
    // Where the slot is. Scrolled past: the top. Not reached yet, below many first items: out of sight.
    fun top(): Int {
        val info = state.layoutInfo
        val slot = info.visibleItemsInfo.firstOrNull { it.key == SLOT }
        return when {
            slot != null -> slot.offset.coerceAtLeast(0)
            info.visibleItemsInfo.firstOrNull()?.index == 0 -> info.viewportEndOffset
            else -> 0
        }
    }
    // Results are read from their first one, and first items that come back or are new are in sight. Asked for together with
    // the new content: a list keeps its place by key, so any earlier it would hold on to the slot, with them above the edge.
    val before = remember { Shown(query, hasAbove) }
    SideEffect {
        val appeared = hasAbove && !before.above && state.firstVisibleItemIndex == 0
        if (query != before.query || appeared) state.requestScrollToItem(0)
        before.query = query
        before.above = hasAbove
    }
    Box(modifier) {
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize().drawWithContent {
                val covered = if (top() == 0) (SearchHeight + PiSpacing.small).toPx() else 0f
                clipRect(left = -size.width, top = covered, right = size.width * 2) { this@drawWithContent.drawContent() }
            },
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            above()
            item(key = SLOT, contentType = SLOT) { Spacer(Modifier.fillMaxWidth().height(SearchHeight)) }
            below()
        }
        PiSearchField(
            value = query,
            onValueChange = onQuery,
            placeholder = placeholder,
            modifier = Modifier.offset { IntOffset(0, top()) },
            minHeight = SearchHeight,
            containerColor = PiSheetChromeMetrics.sheetCardBg,
        )
    }
}
