package app.pi.ui.components

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pi.i18n.tr
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/** One of several things to show. [apart]: a line above it in the menu. */
internal data class PiPlaceChoice(val label: String, val selected: Boolean, val tag: String? = null, val apart: Boolean = false, /** Something new is there. */ val dot: Boolean = false, /** How many wait there. Null: nothing is counted. */ val count: Int? = null, /** Before its word. */ val icon: ImageVector? = null, val onSelect: () -> Unit)
/** A filter of a page. [narrows]: something else than everything is chosen. [spread]: all its choices side by side, if there is room. */
internal data class PiPlaceFilter(val tag: String, val choices: List<PiPlaceChoice>, val narrows: Boolean, val spread: Boolean = false,
    /** What stands there while nothing is narrowed. Else the choice itself. */ val name: String? = null, /** In a [PiSwitchPill], before what is chosen: of which kind it is. */ val icon: ImageVector? = null,
) {
    val word get() = (if (narrows) null else name) ?: (choices.firstOrNull { it.selected } ?: choices.first()).label
}

/** As high as the title of a chat. A filter in it is a circle at its narrowest. */
private val PILL = 42.dp
private val SEGMENT = 34.dp
private val MARK = 28.dp
private val MARK_INSET = 7.dp
private val SEGMENT_SIDE = 9.dp
/** Left of a drop-down in a [PiSwitchPill], and between a figure there and what follows. */
private val PICK_SIDE = 12.dp
private val FIGURE_GAP = 5.dp
private val HAIR = 1.dp

/**
 * The header of a page as one floating pill (openspec floating-page-headers): [icon] or how many things are [unread], the title with
 * its [line], and the [filters]. It stands in the `top` of a `PiFloatingPage(floating = true)`. [lines]: every line that can stand there,
 * so that the filters do not change their form with it. [lifted]: something is behind it. [end]: round buttons beside it.
 */
@Composable
internal fun PiPlacePill(
    title: String, icon: ImageVector, filters: List<PiPlaceFilter>, lifted: Boolean,
    line: String? = null, warns: Boolean = false, /** The [line] says that something is going on. */ busy: Boolean = false, lines: List<String> = emptyList(), unread: Int = 0, unreadWords: (Int) -> String = { tr("$it 条未读", "$it unread") }, end: @Composable () -> Unit = {},
) = Row(
    Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = PiSpacing.cardPadding, end = PiSpacing.inner, top = PiSpacing.gutter, bottom = PiSpacing.gutter).heightIn(min = PiSpacing.tapTarget),
    verticalAlignment = Alignment.CenterVertically,
) {
    val palette = PiTheme.palette
    val titleStyle = titleStyle()
    val lineStyle = PiType.label.copy(lineHeight = (PiType.label.lineHeight.value - 1).sp)
    val segment = PiType.chipLabel
    BoxWithConstraints(Modifier.weight(1f).padding(end = PiSpacing.inline)) {
        val single = filters.singleOrNull()?.takeIf { it.spread }
        val spread = single != null && run {
            val measurer = rememberTextMeasurer(); val density = LocalDensity.current
            val needed = remember(title, lines, single.choices.map { it.label }, titleStyle, segment, density) {
                fun wide(text: String, style: TextStyle): Dp = with(density) { measurer.measure(text, style, maxLines = 1).size.width.toDp() }
                val words = maxOf(wide(title, titleStyle), lines.maxOfOrNull { wide(it, lineStyle) } ?: 0.dp)
                MARK_INSET + MARK + MARK_INSET + words + PiSpacing.inner + HAIR + PiSpacing.small + PiSpacing.small +
                    single.choices.fold(0.dp) { sum, c -> sum + maxOf(SEGMENT, wide(c.label, segment) + SEGMENT_SIDE * 2) } + 1.dp
            }
            needed <= maxWidth
        }
        Row(Modifier.heightIn(min = PILL).piFloatingCapsule(shape = CircleShape, lifted = lifted).testTag("place-pill"), verticalAlignment = Alignment.CenterVertically) {
            Mark(icon, unread, unreadWords)
            // One filter keeps its words and the line gives way; several scroll.
            val several = filters.size > 1
            Column(Modifier.then(if (several) Modifier else Modifier.weight(1f, fill = false)).padding(start = MARK_INSET, end = if (filters.isEmpty()) PiSpacing.cardPadding + PiSpacing.small else PiSpacing.inner)) {
                Text(title, Modifier.testTag("place-title").semantics { heading() }, style = titleStyle, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (line != null) Text(line, Modifier.testTag("place-line"), style = lineStyle, color = if (warns) palette.warning else if (busy) palette.success else palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (filters.isNotEmpty()) {
                Spacer(Modifier.padding(end = PiSpacing.small).width(HAIR).height(PiSpacing.unit).background(piHairline()))
                Row(
                    Modifier.then(if (several) Modifier.weight(1f, fill = false).clip(PiShapes.chip).horizontalScroll(rememberScrollState()) else Modifier).testTag("place-filters"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (filter in filters) if (spread) for (c in filter.choices) Segment(c.label, c.selected, segment, Modifier.then(if (c.tag != null) Modifier.testTag(c.tag) else Modifier), onClick = c.onSelect)
                    else Picker(filter, segment)
                }
                Spacer(Modifier.width(PiSpacing.small))
            }
        }
    }
    end()
}

@Composable
private fun Mark(icon: ImageVector, unread: Int, words: (Int) -> String) {
    val palette = PiTheme.palette
    Box(
        Modifier.padding(start = MARK_INSET).size(MARK).then(if (unread > 0) Modifier.clip(CircleShape).background(palette.accent) else Modifier).testTag("place-mark")
            .clearAndSetSemantics { if (unread > 0) contentDescription = words(unread) },
        contentAlignment = Alignment.Center,
    ) {
        if (unread > 0) Text(minOf(unread, 99).toString(), style = PiType.body.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onPrimary, maxLines = 1, softWrap = false)
        else PiIcon(icon, size = PiIconSize.Control, tint = palette.accent, contentDescription = null)
    }
}

@Composable
private fun Picker(filter: PiPlaceFilter, style: TextStyle, modifier: Modifier = Modifier, side: Dp = SEGMENT_SIDE, figure: ImageVector? = null) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Segment(filter.word, filter.narrows, style, Modifier.testTag(filter.tag).says(filter), arrow = true, side = side, figures = listOfNotNull(figure)) { open = true }
        PiMenu(open, { open = false }, filter.choices.map { PiMenuItem(it.label, selected = it.selected, dividerBefore = it.apart, tag = it.tag, count = it.count ?: 0, onSelect = it.onSelect) }, PiMenuPlacement.Below)
    }
}

@Composable
private fun Segment(text: String, chosen: Boolean, style: TextStyle, modifier: Modifier, arrow: Boolean = false, dot: Boolean = false, side: Dp = SEGMENT_SIDE, figures: List<ImageVector> = emptyList(), onClick: () -> Unit) {
    val palette = PiTheme.palette; val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val ground = MaterialTheme.colorScheme.surfaceContainerHigh
    // As strong as a selected PiChip.
    val fill by animateColorAsState(if (chosen) palette.accent.copy(alpha = if (PiTheme.isDark) 0.18f else 0.13f).compositeOver(ground) else ground.copy(alpha = 0f), PiMotion.tweenQuick(), label = "place-segment")
    val ink by animateColorAsState(if (chosen) palette.accent else palette.muted, PiMotion.tweenQuick(), label = "place-segment-ink")
    Box {
    Row(
        modifier.height(SEGMENT).widthIn(min = SEGMENT).clip(PiShapes.chip).background(fill)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button) { PiTactile.tick(view); onClick() }
            .semantics { selected = chosen }.padding(start = side, end = SEGMENT_SIDE),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        for (figure in figures) PiIcon(figure, Modifier.padding(end = FIGURE_GAP), size = PiIconSize.Inline, tint = ink, contentDescription = null)
        // Its capitals stood half a dp above the middle.
        Text(text, Modifier.weight(1f, fill = false).widthIn(max = WORD).offset(y = 0.5.dp), style = style, color = ink, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        if (arrow) PiIcon(PiIcons.ExpandMore, Modifier.padding(start = 3.dp).offset(x = 3.dp), size = PiIconSize.Inline, tint = ink, contentDescription = null)
    }
    if (dot) {
        val said = tr("有新内容", "New")
        Box(Modifier.align(Alignment.TopEnd).offset(x = (-4).dp, y = 7.dp).size(6.dp).clip(CircleShape).background(palette.accent).semantics { contentDescription = said })
    }
    }
}

/** The longest name of a choice in a pill. */
private val WORD = 180.dp
private val COUNT = 18.dp
private val COUNT_GAP = 5.dp
private val FILTER_MENU = 272.dp

@Composable
private fun countStyle() = PiType.label.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")

/** How many wait for the owner, on a circle in the accent. Nothing at none. */
@Composable
internal fun PiCount(count: Int, modifier: Modifier = Modifier) {
    if (count > 0) Box(modifier.widthIn(min = COUNT).heightIn(min = COUNT).clip(CircleShape).background(PiTheme.palette.accent).padding(horizontal = COUNT_GAP), contentAlignment = Alignment.Center) {
        Text(minOf(count, 99).toString(), style = countStyle(), color = MaterialTheme.colorScheme.onPrimary, maxLines = 1, softWrap = false)
    }
}

private fun Modifier.says(filter: PiPlaceFilter) = semantics { if (filter.name != null) contentDescription = filter.name + ": " + (filter.choices.firstOrNull { it.selected } ?: filter.choices.first()).label }

/** One filter by itself, such as at the end of a search field. */
@Composable
internal fun PiPillPicker(filter: PiPlaceFilter, modifier: Modifier = Modifier) = Picker(filter, PiType.chipLabel, modifier)

/** The title of a page, such as in [PiPlacePill], and each view that a [PiSwitchPill] switches. */
@Composable
private fun titleStyle() = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold, lineHeight = PiType.body.lineHeight)

/**
 * The header of a page with several views (openspec coding-floating-pill, coding-pill-bolder): their switch, in the type of a title, and
 * one drop-down. That is the [list], or with [few] one Filter for both, at every width. What is chosen stands in it behind the figure of its
 * kind, and a long name is cut short. [start], [end]: buttons beside the pill.
 */
@Composable
internal fun PiSwitchPill(views: List<PiPlaceChoice>, list: PiPlaceFilter?, lifted: Boolean, few: PiPlaceFilter? = null, start: (@Composable () -> Unit)? = null, end: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().padding(start = if (start != null) PiSpacing.gutter else PiSpacing.cardPadding, end = PiSpacing.inner, top = PiSpacing.gutter, bottom = PiSpacing.gutter).heightIn(min = PiSpacing.tapTarget),
    verticalAlignment = Alignment.CenterVertically,
) {
    start?.invoke()
    val style = PiType.chipLabel; val title = titleStyle()
    BoxWithConstraints(Modifier.weight(1f).padding(end = PiSpacing.inline)) {
        val measurer = rememberTextMeasurer(); val density = LocalDensity.current
        fun wide(text: String, style: TextStyle): Dp = with(density) { measurer.measure(text, style, maxLines = 1).size.width.toDp() }
        val word = tr("筛选", "Filter")
        // By the usual word with all figures, so that no choice changes whether it scrolls.
        val figures = listOfNotNull(few, list)
        val least = PiSpacing.small * 2 + views.fold(0.dp) { sum, v -> sum + maxOf(SEGMENT, wide(v.label, title) + SEGMENT_SIDE * 2) } + if (figures.isEmpty()) 0.dp else
            PiSpacing.small * 2 + HAIR + PICK_SIDE + (PiIconSize.Inline.glyph + FIGURE_GAP) * figures.size + wide(if (few != null) word else list?.name.orEmpty(), style) + ARROW + SEGMENT_SIDE
        val fits = least <= maxWidth
        Row(
            Modifier.height(PILL).testTag("place-pill").piFloatingCapsule(shape = CircleShape, lifted = lifted).then(if (fits) Modifier else Modifier.clip(CircleShape).horizontalScroll(rememberScrollState())).padding(horizontal = PiSpacing.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (v in views) Segment(v.label, v.selected, title, if (v.tag != null) Modifier.testTag(v.tag) else Modifier, dot = v.dot, onClick = v.onSelect)
            if (figures.isNotEmpty()) Spacer(Modifier.padding(horizontal = PiSpacing.small).width(HAIR).height(PiSpacing.unit).background(piHairline()))
            val gives = if (fits) Modifier.weight(1f, fill = false) else Modifier
            if (few != null) Joined(word, list, few, style, gives)
            else if (list != null) Picker(list, style, gives, PICK_SIDE, list.icon.takeIf { list.narrows })
        }
    }
    end()
}

/** The arrow with its space. */
private val ARROW = 3.dp + PiIconSize.Inline.box

/** Two filters in one menu. It stays open, so that both can be set. */
@Composable
private fun Joined(word: String, list: PiPlaceFilter?, few: PiPlaceFilter, style: TextStyle, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    val on = listOfNotNull(few, list).filter { it.narrows }
    val said = (listOf(word) + on.map { it.word }).joinToString(": ")
    Box(modifier) {
        // The longer name says what is chosen; the few are known by their figure.
        Segment(on.lastOrNull()?.word ?: word, on.isNotEmpty(), style, Modifier.testTag("place-filter").semantics { contentDescription = said }, arrow = true, side = PICK_SIDE, figures = on.mapNotNull { it.icon }) { open = true }
        if (open) PiMenuPanel({ open = false }, PiMenuPlacement.Below, Modifier.width(FILTER_MENU).testTag("place-filter-menu")) {
            val measurer = rememberTextMeasurer(); val density = LocalDensity.current
            val bold = PiType.chipLabel.copy(fontWeight = FontWeight.SemiBold)
            // As wide as each needs. In large type the figures give way to the words.
            val words = few.choices.map { c -> with(density) { measurer.measure(c.label, bold, maxLines = 1).size.width.toDp() } + if ((c.count ?: 0) > 0) COUNT + PiSpacing.small else 0.dp }
            val figures = few.choices.all { it.icon != null } && words.fold(0.dp) { a, b -> a + b } + (PiIconSize.Inline.glyph + PiSpacing.small * 3) * words.size <= FILTER_MENU - PiSpacing.inner * 2 - PiSpacing.inner * 2
            app.pi.ui.PiSeg(
                few.choices.map { it.label }, few.choices.indexOfFirst { it.selected }, { few.choices[it].onSelect() },
                Modifier.padding(start = PiSpacing.inner, end = PiSpacing.inner, top = PiSpacing.small, bottom = if (list != null) PiSpacing.inline else PiSpacing.small), fillWidth = true,
                figure = if (figures) { i, tint -> PiIcon(few.choices[i].icon!!, size = PiIconSize.Inline, tint = tint, contentDescription = null) } else null, dense = true,
                shares = words.map { it.value + if (figures) 34f else 16f }, counts = few.choices.mapIndexed { i, c -> i to (c.count ?: 0) }.toMap(),
            )
            for (c in list?.choices.orEmpty()) {
                if (c.apart) PiMenuLine()
                val seen = remember { BringIntoViewRequester() }
                if (c.selected && list?.narrows == true) LaunchedEffect(Unit) { seen.bringIntoView() }
                PiMenuRow(PiMenuItem(c.label, selected = c.selected, tag = c.tag, onSelect = c.onSelect), {}, modifier = Modifier.bringIntoViewRequester(seen))
            }
        }
    }
}
