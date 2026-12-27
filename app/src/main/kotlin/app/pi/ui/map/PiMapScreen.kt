package app.pi.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.pi.i18n.tr
import app.pi.ui.components.ConfigurePiDialogWindow
import app.pi.ui.components.PiChip
import app.pi.ui.components.PiComposerField
import app.pi.ui.components.PiComposerSendButton
import app.pi.ui.components.PiComposerShell
import app.pi.ui.components.PiDivider
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSecondaryButton
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.piComposerCrown
import app.pi.ui.components.piFloatingCapsule
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.ProvidePiUiScale
import com.composables.icons.lucide.ArrowUpRight
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.flow.drop

/**
 * The opened map (openspec agent-everyday-cards): over the whole screen, with the chosen place below it, or with
 * the list beside it when there is room. [onAsk] sends a question about the chosen place; null hides the box.
 */
@Composable
internal fun PiMapScreen(
    title: String,
    places: List<MapPlace>,
    onClose: () -> Unit,
    /** The number of the place to open on. */
    start: Int = places.firstOrNull()?.number ?: 0,
    onAsk: ((MapPlace?, String) -> Unit)? = null,
    chosen: Set<String> = emptySet(),
    onChoose: ((MapPlace) -> Unit)? = null,
) {
    app.pi.ui.components.OverlayOpened()
    Dialog(onClose, DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        ProvidePiUiScale {
            ConfigurePiDialogWindow(isDark = PiTheme.isDark)
            val tags = remember(places) { places.flatMap { it.tags }.groupingBy { it }.eachCount().filter { it.value < places.size }.keys.take(6) }
            var tag by rememberSaveable { mutableStateOf<String?>(null) }
            val shown = remember(places, tag) { places.filter { tag == null || tag in it.tags } }
            var number by rememberSaveable { mutableIntStateOf(start) }
            fun filter(next: String?) {
                tag = next
                val left = places.filter { next == null || next in it.tags }
                if (left.none { it.number == number }) left.firstOrNull()?.let { number = it.number }
            }
            val detail: @Composable (MapPlace, Modifier) -> Unit = { p, m -> PlaceDetail(p, p.id in chosen, onChoose, m) }
            val top: @Composable (Modifier) -> Unit = { m ->
                Row(m.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline), verticalAlignment = Alignment.CenterVertically) {
                    for (t in tags) PiChip(t, { filter(if (tag == t) null else t) }, selected = tag == t)
                }
            }
            Box(Modifier.fillMaxSize().background(PiTheme.palette.cardBg).testTag("map-screen")) {
                if (LocalConfiguration.current.screenWidthDp >= 600) Row(Modifier.fillMaxSize()) {
                    Column(Modifier.width(360.dp).fillMaxHeight().windowInsetsPadding(WindowInsets.statusBars)) {
                        Row(Modifier.padding(horizontal = PiSpacing.cardPadding, vertical = PiSpacing.small), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                            CloseButton(onClose)
                            Column(Modifier.weight(1f)) {
                                Text(title, style = PiType.sectionTitle, color = PiTheme.palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(tr("${shown.size} 个地点", "${shown.size} places"), style = PiType.caption, color = PiTheme.palette.muted)
                            }
                        }
                        if (tags.isNotEmpty()) top(Modifier.padding(horizontal = PiSpacing.cardPadding, vertical = PiSpacing.small))
                        val list = rememberLazyListState()
                        LaunchedEffect(number, shown) { shown.indexOfFirst { it.number == number }.takeIf { it >= 0 }?.let { list.animateScrollToItem(it) } }
                        LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(horizontal = PiSpacing.cardPadding)) {
                            itemsIndexed(shown, key = { _, p -> p.number }) { i, p ->
                                if (i > 0) PiDivider()
                                PiPlaceRow(p, { number = p.number }, selected = p.number == number)
                                if (p.number == number) detail(p, Modifier.padding(bottom = PiSpacing.cardPadding))
                            }
                        }
                        Ask(shown.firstOrNull { it.number == number }, onAsk, onClose)
                    }
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        PiLiveMap(shown, number, { number = it }, PaddingValues(top = 48.dp, bottom = 32.dp), Modifier.fillMaxSize())
                        PiMapCredit(Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.navigationBars).padding(PiSpacing.small))
                    }
                } else {
                    val density = LocalDensity.current
                    var sheet by remember { mutableIntStateOf(0) }
                    val typing = WindowInsets.ime.getBottom(density) > 0
                    val below = with(density) { sheet.toDp() }
                    PiLiveMap(shown, number, { number = it }, PaddingValues(top = 104.dp, bottom = below), Modifier.fillMaxSize())
                    Row(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = PiSpacing.pageHorizontal, top = PiSpacing.tiny), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                        CloseButton(onClose)
                        top(Modifier.weight(1f))
                    }
                    // Measured without the keyboard, so the map keeps its place while the owner types.
                    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { if (!typing && it.height > sheet) sheet = it.height }.testTag("map-panel")) {
                        PiMapCredit(Modifier.padding(PiSpacing.inline))
                        Column(Modifier.fillMaxWidth().clip(PiShapes.sheet).background(PiTheme.palette.cardBg).padding(top = PiSpacing.cardPadding)) {
                            // A new filter is a new set of pages.
                            key(tag) { Column {
                                val pager = rememberPagerState(initialPage = shown.indexOfFirst { it.number == number }.coerceAtLeast(0)) { shown.size }
                                LaunchedEffect(number, shown) {
                                    val at = shown.indexOfFirst { it.number == number }
                                    if (at >= 0 && at != pager.settledPage) pager.animateScrollToPage(at)
                                }
                                LaunchedEffect(pager, shown) { snapshotFlow { pager.settledPage }.drop(1).collect { page -> shown.getOrNull(page)?.let { number = it.number } } }
                                HorizontalPager(pager, contentPadding = PaddingValues(horizontal = PiSpacing.pageHorizontal), pageSpacing = PiSpacing.pageHorizontal, verticalAlignment = Alignment.Top) { page ->
                                    shown.getOrNull(page)?.let { p ->
                                        Column {
                                            PlaceHead(p)
                                            detail(p, Modifier)
                                        }
                                    }
                                }
                                Text(tr("第 ${pager.currentPage + 1} 个，共 ${shown.size} 个", "${pager.currentPage + 1} of ${shown.size}"),
                                    Modifier.align(Alignment.CenterHorizontally).padding(vertical = PiSpacing.inline), style = PiType.label, color = PiTheme.palette.muted)
                            } }
                            Ask(shown.firstOrNull { it.number == number }, onAsk, onClose)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CloseButton(onClose: () -> Unit) {
    val label = tr("关闭地图", "Close the map")
    Box(Modifier.size(48.dp).piClickable(role = Role.Button, haptic = PiHaptic.Tick, indication = null, onClick = onClose).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(PiSpacing.chatTopBarAction).piFloatingCapsule(shape = CircleShape, lifted = false), contentAlignment = Alignment.Center) {
            PiIcon(PiIcons.Close, size = PiIconSize.Tile, tint = PiTheme.palette.text)
        }
    }
}

/** One place in a list: its number, its name, and until when it is open. */
@Composable
internal fun PiPlaceRow(place: MapPlace, onClick: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false) {
    val palette = PiTheme.palette
    Row(
        modifier.fillMaxWidth().piClickable(role = Role.Button, haptic = PiHaptic.Tick, onClick = onClick).heightIn(min = 48.dp)
            .semantics { this.selected = selected }.testTag("place:${place.number}"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner),
    ) {
        PiMapPinMark("${place.number}", selected = selected, quiet = !selected)
        Text(place.name, Modifier.weight(1f), style = PiType.rowTitle, color = palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        place.hours?.let { Text(it, style = PiType.caption, color = if (place.caution) palette.warning else palette.muted, maxLines = 1) }
    }
}

@Composable
private fun PlaceHead(p: MapPlace) {
    val palette = PiTheme.palette
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
        Column(Modifier.weight(1f)) {
            Text(p.name, style = PiType.sectionTitle, color = palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            p.hours?.let { Text(it, style = PiType.caption, color = if (p.caution) palette.warning else palette.muted) }
        }
        PiMapPinMark("${p.number}", selected = true)
    }
}

@Composable
private fun PlaceDetail(p: MapPlace, chosen: Boolean, onChoose: ((MapPlace) -> Unit)?, modifier: Modifier) {
    val palette = PiTheme.palette
    val uri = LocalUriHandler.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
        p.detail?.let { Text(it, Modifier.padding(top = PiSpacing.small), style = PiType.body, color = palette.text, maxLines = 4, overflow = TextOverflow.Ellipsis) }
        val facts = listOfNotNull(tr("位置未知，地图上没有标出", "Position unknown, so it isn’t on the map").takeIf { !p.pinned }, p.address, p.source)
        if (facts.isNotEmpty()) Text(facts.joinToString("\n"), style = PiType.caption, color = palette.muted, maxLines = 4, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            PiPrimaryButton(tr("Google 地图路线", "Route in Google Maps"), { PiMapMath.routeUrl(listOf(p))?.let { runCatching { uri.openUri(it) } } },
                Modifier.weight(1f).testTag("map-route"), leadingIcon = Lucide.ArrowUpRight)
            if (onChoose != null) PiSecondaryButton(if (chosen) tr("已加入", "Added") else tr("加入行程", "Add to day"), { onChoose(p) },
                Modifier.testTag("map-add"), leadingIcon = if (chosen) PiIcons.Check else null)
        }
    }
}

@Composable
private fun Ask(place: MapPlace?, onAsk: ((MapPlace?, String) -> Unit)?, onClose: () -> Unit) {
    val bottom = Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
    if (onAsk == null) { Box(bottom.padding(bottom = PiSpacing.inline)); return }
    var text by rememberSaveable { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    val hint = place?.let { tr("问问${it.name}", "Ask about ${it.name}") } ?: tr("问问这些地点", "Ask about these places")
    Box(bottom.padding(start = PiSpacing.composerPageMargin, end = PiSpacing.composerPageMargin, bottom = PiSpacing.composerBottomGap)) {
        PiComposerShell(focused = focused, busy = false) {
            Box(Modifier.piComposerCrown(focused = focused)) {
                PiComposerField(text, { text = it }, hint, Modifier.testTag("map-ask").semantics { contentDescription = hint }, maxLines = 3, onFocus = { focused = it }) {
                    PiComposerSendButton(ready = text.isNotBlank(), label = tr("发送", "Send"), onSend = {
                        if (text.isNotBlank()) { onAsk(place, text.trim()); onClose() }
                    }, modifier = Modifier.testTag("map-send"))
                }
            }
        }
    }
}
