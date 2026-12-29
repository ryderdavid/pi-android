package app.pi.studio.made

import app.pi.ui.components.PiFilterRow
import app.pi.ui.components.PiBehind
import app.pi.ui.components.PiFloatingPage
import app.pi.ui.navigation.FillsTheScreen
import app.pi.studio.agent.OnTabAgain
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.pi.i18n.tr
import app.pi.studio.agent.AgentStore
import app.pi.studio.agent.RoundButton
import app.pi.protocol.Notice
import app.pi.ui.a2ui.A2uiSpaceApps
import app.pi.ui.components.ConfigurePiDialogWindow
import app.pi.ui.components.OverlayOpened
import app.pi.ui.components.PiChip
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiDialog
import app.pi.ui.components.PiDialogAction
import app.pi.ui.components.PiDialogActions
import app.pi.ui.components.PiDialogTitle
import app.pi.ui.components.PiDivider
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiMenu
import app.pi.ui.components.PiMenuItem
import app.pi.ui.components.PiMenuPlacement
import app.pi.ui.components.PiNoticeBar
import app.pi.ui.components.PiPopover
import app.pi.ui.components.PiSearchField
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.piSurface
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.ProvidePiUiScale
import com.composables.icons.lucide.AppWindow
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.LayoutTemplate
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.delay

private fun iconOf(type: String): ImageVector = when (type) { "space" -> Lucide.AppWindow; "report" -> Lucide.FileText; else -> Lucide.LayoutTemplate }

/**
 * Everything that was made for the owner (openspec made-things-gallery), as a place of the app (openspec app-tabs).
 * [covered]: something else lies over this screen. [onShowInChat] gets the message where a thing came up.
 */
@Composable
internal fun MadeScreen(covered: Boolean, onShowInChat: (String) -> Unit) {
    val context = LocalContext.current
    var look by remember { mutableStateOf(MadeStore.look(context)) }
    fun look(next: MadeLook) { look = next; MadeStore.keep(context, next) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var words by rememberSaveable { mutableStateOf("") }
    var held by remember { mutableStateOf<String?>(null) }
    var naming by remember { mutableStateOf<String?>(null) }
    var reading by rememberSaveable { mutableStateOf<String?>(null) }
    var gone by remember { mutableStateOf<String?>(null) }
    val all = MadeStore.items
    fun of(key: String?) = all?.firstOrNull { it.key == key }

    // What he makes while this is open is there when he has finished.
    val newest = AgentStore.history.messages.lastOrNull()?.id
    LaunchedEffect(newest, AgentStore.heard) { MadePreviews.again(); MadeStore.load() }
    LaunchedEffect(words) { MadeStore.find(words) }
    LaunchedEffect(gone) { if (gone != null) { delay(6000); gone = null } }
    val stopSearch = { searching = false; words = "" }
    OnTabAgain { stopSearch(); reading = null }
    FillsTheScreen { reading != null }
    BackHandler(enabled = !covered && searching) { stopSearch() }
    BackHandler(enabled = !covered && reading != null) { reading = null }

    val open: (MadeThing) -> Unit = { thing ->
        val space = thing.space
        if (space != null) AgentStore.surfaces.spaceApps.open = A2uiSpaceApps.Open(space, thing.title) else reading = thing.key
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("made-screen")) {
        MadeStage()
        PiFloatingPage(behind = if (all != null) PiBehind.Controls else PiBehind.Words, top = {
            Head(searching, words, { words = it }, look, ::look, onSearch = { searching = true }, onStopSearch = stopSearch)
            if (all != null) Filters(all, look, ::look)
        }) { space ->
            val shown = remember(all, look, MadeStore.found, words) {
                val hits = if (words.isBlank()) null else MadeStore.found ?: emptySet()
                MadeRules.sections(all.orEmpty().let { l -> if (hits == null) l else l.filter { it.key in hits } }, look, found = words.isNotBlank())
            }
            @Composable fun Middle(what: @Composable () -> Unit) = Box(Modifier.fillMaxSize().padding(space), contentAlignment = Alignment.Center) { what() }
            when {
                all == null && MadeStore.failed -> Middle { MadeTrouble(Modifier) { MadeStore.load() } }
                all == null || (words.isNotBlank() && MadeStore.found == null) -> Middle { PiSpinner(size = 24.dp) }
                shown.isEmpty() -> Middle { Nothing(words.isNotBlank(), look.narrowed) }
                else -> Wall(shown, marks = look.narrowed || words.isNotBlank(), space, onOpen = open, onHold = { held = it.key })
            }
        }
        of(reading)?.let { thing -> MadeReader(thing, onClose = { reading = null }, onShowInChat = onShowInChat) }
        val lost = of(gone)
        if (lost != null) PiNoticeBar(
            Notice.Tone.Info, Modifier.align(Alignment.BottomCenter).widthIn(max = 520.dp).windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)).padding(PiSpacing.cardPadding).testTag("made-undo").semantics { liveRegion = LiveRegionMode.Polite },
            actionLabel = tr("撤销", "Undo"), onAction = { MadeStore.archive(lost, false); gone = null },
        ) { Text(tr("已归档：${lost.name}", "${lost.name} is archived"), it, style = PiType.body, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
    of(held)?.let { thing ->
        Held(thing, onDismiss = { held = null }, buildList {
            if (!thing.archived) add(HeldAction(PiIcons.Pin, if (thing.pinned) tr("取消置顶", "Unpin") else tr("置顶", "Pin to the top")) { MadeStore.pin(thing, !thing.pinned) })
            add(HeldAction(PiIcons.Edit, tr("改名", "Rename")) { naming = thing.key })
            thing.message?.let { at -> add(HeldAction(PiIcons.ChatOpen, tr("在对话中显示", "Show in the chat")) { onShowInChat(at) }) }
            if (thing.archived) add(HeldAction(PiIcons.ArchiveRestore, tr("取回", "Take back"), apart = true) { MadeStore.archive(thing, false) })
            else add(HeldAction(PiIcons.Archive, tr("归档", "Archive"), apart = true) { MadeStore.archive(thing, true); gone = thing.key })
        })
    }
    of(naming)?.let { thing -> Rename(thing) { naming = null } }
}

@Composable
private fun Head(searching: Boolean, words: String, onWords: (String) -> Unit, look: MadeLook, onLook: (MadeLook) -> Unit, onSearch: () -> Unit, onStopSearch: () -> Unit) {
    Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).heightIn(min = PiSpacing.topBarHeight).padding(horizontal = PiSpacing.pageHorizontal), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.gutter)) {
        if (searching) {
            val field = remember { FocusRequester() }
            LaunchedEffect(Unit) { field.requestFocus() }
            RoundButton(PiIcons.ArrowBack, tr("结束搜索", "End the search"), onClick = onStopSearch)
            PiSearchField(words, onWords, tr("名称或内容", "Names and what is inside"), Modifier.weight(1f).focusRequester(field).testTag("made-search"), minHeight = 48.dp)
            return@Row
        }
        Text(tr("作品", "Artifacts"), Modifier.weight(1f).padding(horizontal = PiSpacing.small).semantics { heading() }, style = PiType.screenTitle, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        RoundButton(PiIcons.Search, tr("搜索", "Search"), onClick = onSearch)
        var sorting by remember { mutableStateOf(false) }
        Box {
            RoundButton(PiIcons.Sort, tr("排序和分组", "Sort and group")) { sorting = true }
            if (sorting) PiPopover({ sorting = false }, below = 52.dp, Modifier.width(244.dp).testTag("made-sort"), alignEnd = true) {
                Label(tr("排序", "Sort by"))
                for ((sort, name) in listOf(MadeSort.Changed to tr("最近改动", "Last changed"), MadeSort.Made to tr("制作日期", "Date made"), MadeSort.Name to tr("名称", "Name")))
                    Choice(name, look.sort == sort) { onLook(look.copy(sort = sort)); sorting = false }
                PiDivider(Modifier.padding(vertical = PiSpacing.small))
                Label(tr("分组", "Group by"))
                for ((group, name) in listOf(MadeGroup.Date to tr("日期", "Date"), MadeGroup.Type to tr("类型", "Type"), MadeGroup.Who to tr("制作者", "Who made it"), MadeGroup.None to tr("不分组", "Nothing")))
                    Choice(name, look.group == group) { onLook(look.copy(group = group)); sorting = false }
            }
        }
    }
}
@Composable
private fun Label(text: String) = Text(text, Modifier.padding(start = 16.dp, top = PiSpacing.inline, bottom = PiSpacing.tiny), style = PiType.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
@Composable
private fun Choice(text: String, chosen: Boolean, onClick: () -> Unit) {
    val tone = if (chosen) PiTheme.palette.accent else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().piClickable(role = Role.RadioButton, haptic = PiHaptic.Tick, onClick = onClick).heightIn(min = PiSpacing.tapTarget).padding(horizontal = 16.dp)
            .semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = chosen },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), style = PiType.body, color = tone)
        if (chosen) PiIcon(PiIcons.Check, size = PiIconSize.Control, tint = tone)
    }
}

/** One row to swipe. A type, a time or a person that would find nothing is not there. */
@Composable
private fun Filters(all: List<MadeThing>, look: MadeLook, onLook: (MadeLook) -> Unit) {
    val types = remember(all) { MadeRules.types(all) }; val people = remember(all) { MadeRules.people(all) }
    val archived = all.any { it.archived }
    // The last one was taken back or archived.
    LaunchedEffect(archived, types) { if (look.archived && !archived) onLook(look.copy(archived = false)); if (look.type != null && look.type !in types) onLook(look.copy(type = null)) }
    PiFilterRow(Modifier.testTag("made-filters")) {
        PiChip(tr("全部", "All"), { onLook(look.copy(type = null, since = MadeSince.Any, by = null, archived = false)) }, selected = !look.narrowed)
        if (types.size > 1) for (type in types) PiChip(MadeRules.typeName(type, true), { onLook(look.copy(type = type.takeIf { it != look.type }, archived = false)) }, Modifier.testTag("made-type-$type"), selected = look.type == type)
        val times = listOf(MadeSince.Any to tr("任何时间", "Any time"), MadeSince.Today to tr("今天", "Today"), MadeSince.Week to tr("近 7 天", "Past 7 days"), MadeSince.Month to tr("近 30 天", "Past 30 days"))
        Picker(times.first { it.first == look.since }.second, look.since != MadeSince.Any, times.map { (since, name) -> Triple(name, since == look.since) { onLook(look.copy(since = since)) } }, "made-time")
        val anyone = tr("任何人", "Anyone")
        if (people.size > 1) Picker(look.by ?: anyone, look.by != null, listOf(Triple(anyone, look.by == null) { onLook(look.copy(by = null)) }) + people.map { who -> Triple(who, who == look.by) { onLook(look.copy(by = who)) } }, "made-by")
        if (archived) PiChip(tr("已归档", "Archived"), { onLook(look.copy(archived = !look.archived, type = null)) }, Modifier.testTag("made-archived"), selected = look.archived, leadingIcon = PiIcons.Archive)
    }
}
@Composable
private fun Picker(label: String, chosen: Boolean, choices: List<Triple<String, Boolean, () -> Unit>>, tag: String) {
    var open by remember { mutableStateOf(false) }
    Box {
        PiChip(label, { open = true }, Modifier.testTag(tag), selected = chosen, trailingIcon = PiIcons.ExpandMore)
        PiMenu(open, { open = false }, choices.map { (name, on, pick) -> PiMenuItem(name, symbol = if (on) "✓" else "", onSelect = pick) }, PiMenuPlacement.Below)
    }
}

/** [marks]: pinned things are marked, as they don't stand by themselves here. */
@Composable
private fun Wall(sections: List<MadeSection>, marks: Boolean, space: PaddingValues, onOpen: (MadeThing) -> Unit, onHold: (MadeThing) -> Unit) {
    val below = app.pi.ui.navigation.spaceBelowPage()
    LazyVerticalGrid(
        GridCells.Adaptive(104.dp), Modifier.fillMaxSize().testTag("made-wall"), rememberLazyGridState(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = space.calculateTopPadding(), bottom = below + PiSpacing.cardPadding),
        horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner), verticalArrangement = Arrangement.spacedBy(PiSpacing.pageHorizontal),
    ) {
        for (section in sections) {
            item(key = "head:" + section.title, span = { GridItemSpan(maxLineSpan) }, contentType = "head") {
                Text(section.title, Modifier.padding(start = PiSpacing.small, top = PiSpacing.inline).semantics { heading() }, style = PiType.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(section.items, key = { it.key }, contentType = { "thing" }) { thing -> Tile(thing, marked = marks && thing.pinned, onOpen = { onOpen(thing) }, onHold = { onHold(thing) }) }
        }
    }
}

@Composable
private fun Tile(thing: MadeThing, marked: Boolean, onOpen: () -> Unit, onHold: () -> Unit) {
    val line = madeLine(thing); val pinned = tr("已置顶", "pinned")
    Column(
        Modifier.clip(PiShapes.card).combinedClickable(role = Role.Button, onLongClickLabel = tr("更多", "More"), onLongClick = onHold, onClick = onOpen).testTag("made-thing")
            .semantics(mergeDescendants = true) { contentDescription = listOfNotNull(thing.name, line, pinned.takeIf { thing.pinned }).joinToString(", ") },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MadePreview(thing, Modifier.fillMaxWidth())
        Row(Modifier.padding(top = PiSpacing.gutter, bottom = PiSpacing.tiny).padding(horizontal = PiSpacing.tiny), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
            if (marked) PiIcon(PiIcons.Pin, size = PiIconSize.Inline, tint = PiTheme.palette.accent)
            Text(thing.name, style = PiType.label, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The thing itself as a rounded square, or the icon of its type until there is a picture. */
@Composable
private fun MadePreview(thing: MadeThing, modifier: Modifier) {
    val picture = rememberMadePreview(thing, PiTheme.isDark)
    Box(modifier.aspectRatio(1f).piSurface(depth = PiDepth.Card, shape = PiShapes.card, containerColor = MaterialTheme.colorScheme.surfaceContainerLow), contentAlignment = Alignment.Center) {
        if (picture != null) Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else PiIcon(iconOf(thing.type), size = PiIconSize.Hero, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Nothing(searched: Boolean, narrowed: Boolean) = Box(Modifier.fillMaxSize().padding(40.dp), contentAlignment = Alignment.Center) {
    val name = AgentStore.view?.name.orEmpty()
    Text(
        when {
            searched -> tr("没有找到。名称和内容都查过了。", "Nothing found, in names or inside.")
            narrowed -> tr("这样筛选没有东西。", "Nothing matches these filters.")
            else -> tr("${name}为你制作的清单、比较和报告会出现在这里。", "Lists, comparisons and reports that $name makes for you appear here.")
        },
        style = PiType.body, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
    )
}

private class HeldAction(val icon: ImageVector, val label: String, val apart: Boolean = false, val run: () -> Unit)

/** One thing, larger, with what can be done with it. */
@Composable
private fun Held(thing: MadeThing, onDismiss: () -> Unit, actions: List<HeldAction>) {
    OverlayOpened()
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        ProvidePiUiScale {
            ConfigurePiDialogWindow(isDark = PiTheme.isDark, blurBehind = true)
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = 0.82f)).piClickable(haptic = PiHaptic.Tick, indication = null, pressedScale = 1f, onClickLabel = tr("关闭", "Close"), onClick = onDismiss)
                    .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.navigationBars)).testTag("made-held"),
                contentAlignment = Alignment.Center,
            ) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    MadePreview(thing, Modifier.width(214.dp))
                    Text(thing.name, Modifier.padding(top = PiSpacing.cardPadding), style = PiType.sectionTitle, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                    Text(madeLine(thing), Modifier.padding(bottom = 16.dp), style = PiType.caption, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    Column(Modifier.width(264.dp).piSurface(depth = PiDepth.Floating, shape = PiShapes.card, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh).padding(vertical = PiSpacing.small)) {
                        for (a in actions) {
                            if (a.apart) PiDivider(Modifier.padding(vertical = PiSpacing.small))
                            Row(Modifier.fillMaxWidth().piClickable(role = Role.Button, haptic = PiHaptic.Tick) { onDismiss(); a.run() }.heightIn(min = PiSpacing.tapTarget).padding(horizontal = PiSpacing.unit), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
                                PiIcon(a.icon, size = PiIconSize.Control, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(a.label, style = PiType.body, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Rename(thing: MadeThing, onClose: () -> Unit) {
    var name by remember { mutableStateOf(thing.name) }
    val field = remember { FocusRequester() }
    PiDialog(onClose) {
        LaunchedEffect(Unit) { field.requestFocus() }
        PiDialogTitle(tr("改名", "Rename"))
        PiTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth().padding(top = PiSpacing.cardPadding).focusRequester(field).testTag("made-name"), placeholder = tr("留空则用原来的名称", "Empty: the name it had"), singleLine = true)
        PiDialogActions {
            PiDialogAction(tr("取消", "Cancel"), onClose, primary = false)
            PiDialogAction(tr("保存", "Save"), { if (name.trim() != thing.name) MadeStore.rename(thing, name); onClose() }, primary = true)
        }
    }
}
