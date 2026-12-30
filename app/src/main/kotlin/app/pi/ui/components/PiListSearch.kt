package app.pi.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiSpacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val SLOT = "search-slot"
/** The field with its Clear button, so that it does not grow over the first row. */
private val SearchHeight = 44.dp
/** Another input method may open right after this one has closed; until then the field keeps the focus. */
private const val KEYBOARD_SWITCH_MS = 300L

private class Shown(var query: String, var above: Boolean)

/**
 * A titled list with search below its first items. At rest the field scrolls with them and is held inside the list, at the
 * top as at the bottom. Tapped, it slides up and covers everything here with what it finds; without a text it goes back
 * down with the keyboard, with one on the next Back (openspec model-search-to-top, board model-search-to-top).
 *
 * Not a `stickyHeader`: a text field with focus in one makes Compose 1.13 recompose without end. The field stands over the
 * list and follows an empty slot in it, in the placement phase. It is the same node in both places, so it keeps the keyboard.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PiListWithSearch(
    state: LazyListState,
    query: String,
    onQuery: (String) -> Unit,
    placeholder: String,
    gap: Dp,
    margin: Dp,
    modifier: Modifier = Modifier,
    /** Whether [above] has anything to show now. */
    hasAbove: Boolean,
    header: @Composable ColumnScope.() -> Unit,
    footer: @Composable ColumnScope.() -> Unit,
    above: LazyListScope.() -> Unit,
    below: LazyListScope.() -> Unit,
    /** What [query] finds; everything while it is empty. */
    found: LazyListScope.() -> Unit,
) {
    val density = LocalDensity.current
    val fieldPx = with(density) { SearchHeight.roundToPx() }
    val gapPx = with(density) { gap.roundToPx() }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }

    // ---- at rest: where the slot is, but never outside the list.
    var listTop by remember { mutableIntStateOf(0) }
    fun slot(): Int? = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == SLOT }?.offset
    fun bottomPlace(): Int = (state.layoutInfo.viewportEndOffset - fieldPx).coerceAtLeast(0)
    fun place(): Int = slot()?.coerceIn(0, bottomPlace())
        ?: if (state.layoutInfo.visibleItemsInfo.firstOrNull()?.index == 0) bottomPlace() else 0

    // ---- the slide
    var searching by remember { mutableStateOf(query.isNotEmpty()) }
    var covering by remember { mutableStateOf(searching) }
    var slide by remember { mutableStateOf(Animatable(1f)) }
    var from by remember { mutableIntStateOf(0) }
    var foundState by remember { mutableStateOf(LazyListState()) }
    fun fieldTop(): Int {
        val to = if (searching) 0 else listTop + place()
        return if (slide.value == 1f) to else lerp(from, to, slide.value)
    }
    fun search(on: Boolean) {
        if (on == searching) return
        from = fieldTop()
        if (on) {
            // The found list goes on where the list below it was scrolled to.
            val first = state.layoutInfo.visibleItemsInfo.firstOrNull()?.index ?: 0
            val at = slot()
            val slotIndex = if (hasAbove) 1 else 0
            foundState = when {
                at != null -> LazyListState(0, (-at).coerceAtLeast(0))
                first > slotIndex -> LazyListState(first - slotIndex - 1, state.firstVisibleItemScrollOffset + fieldPx + gapPx)
                else -> LazyListState()
            }
            covering = true
        } else {
            onQuery("")
            state.requestScrollToItem(0)
        }
        searching = on
        val run = Animatable(0f)
        slide = run
        scope.launch {
            run.animateTo(1f, PiMotion.standard())
            if (slide === run) covering = searching
        }
    }

    // The keyboard's goal, not its height: search goes down together with it.
    val keyboard = rememberUpdatedState(WindowInsets.imeAnimationTarget.getBottom(density) > 0)
    val text = rememberUpdatedState(query)
    LaunchedEffect(Unit) {
        var wasOpen = false
        snapshotFlow { keyboard.value }.collectLatest { open ->
            if (open && focused) search(true)
            if (!open && wasOpen) {
                if (text.value.isEmpty()) search(false)
                delay(KEYBOARD_SWITCH_MS)
                focusManager.clearFocus()
                wasOpen = false
            }
            if (open) wasOpen = true
        }
    }
    BackHandler(enabled = searching) {
        focusManager.clearFocus()
        search(false)
    }

    // Results are read from their first one, and first items that come back or are new are in sight. Asked for together with
    // the new content: a list keeps its place by key, so any earlier it would hold on to the slot, with them above the edge.
    val before = remember { Shown(query, hasAbove) }
    SideEffect {
        if (query != before.query) foundState.requestScrollToItem(0)
        if (hasAbove && !before.above && state.firstVisibleItemIndex == 0) state.requestScrollToItem(0)
        before.query = query
        before.above = hasAbove
    }

    // What is covered stands still: the keyboard goes over it and does not squeeze it.
    val configuration = LocalConfiguration.current
    val tallest = remember(configuration.screenHeightDp, configuration.screenWidthDp) { intArrayOf(0) }
    Box(modifier.clipToBounds()) {
        Column(
            Modifier
                .layout { measurable, constraints ->
                    tallest[0] = maxOf(tallest[0], constraints.maxHeight)
                    val placeable = measurable.measure(constraints.copy(minHeight = tallest[0], maxHeight = tallest[0]))
                    layout(placeable.width, constraints.maxHeight) { placeable.place(0, 0) }
                }
                .fillMaxSize()
                .padding(horizontal = margin)
                .then(if (searching) Modifier.clearAndSetSemantics {} else Modifier),
            verticalArrangement = Arrangement.spacedBy(PiSpacing.inner),
        ) {
            header()
            LazyColumn(
                state = state,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onPlaced { listTop = it.positionInParent().y.toInt() }
                    .drawWithContent {
                        // Rows are cut off beside the field where it is held; it needs no background of its own.
                        val at = place()
                        val slot = slot()
                        val beside = PiSpacing.inline.toPx()
                        val top = if (at == 0) fieldPx + beside else 0f
                        val bottom = if (at > 0 && (slot == null || slot > at)) at - beside else size.height
                        clipRect(left = -size.width, top = top, right = size.width * 2, bottom = bottom) { this@drawWithContent.drawContent() }
                    },
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                above()
                item(key = SLOT, contentType = SLOT) { Spacer(Modifier.fillMaxWidth().height(SearchHeight)) }
                below()
            }
            footer()
        }
        // Placed after the list, so it knows this frame's place.
        Column(
            Modifier
                .fillMaxSize()
                .offset { IntOffset(0, fieldTop()) }
                .then(
                    if (!covering) Modifier
                    else Modifier
                        .background(PiSheetChromeMetrics.containerColor)
                        // What is covered must not be pressed.
                        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
                )
                .padding(horizontal = margin),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            PiSearchField(
                value = query,
                onValueChange = {
                    onQuery(it)
                    // Cleared with the keyboard away: ready for the next word.
                    if (it.isEmpty() && !keyboard.value) {
                        focus.requestFocus()
                        keyboardController?.show()
                    }
                },
                placeholder = placeholder,
                modifier = Modifier
                    .focusRequester(focus)
                    .onFocusChanged {
                        focused = it.hasFocus
                        if (it.hasFocus) search(true)
                    },
                minHeight = SearchHeight,
                containerColor = PiSheetChromeMetrics.sheetCardBg,
            )
            if (covering) {
                LazyColumn(
                    state = foundState,
                    modifier = Modifier.fillMaxWidth().weight(1f).testTag("search-found"),
                    contentPadding = PaddingValues(bottom = PiSpacing.inline),
                    verticalArrangement = Arrangement.spacedBy(gap),
                    content = found,
                )
            }
        }
    }
}
