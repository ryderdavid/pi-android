package app.pi.ui.components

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
internal data class PiPlaceChoice(val label: String, val selected: Boolean, val tag: String? = null, val apart: Boolean = false, val onSelect: () -> Unit)
/** A filter of a page. [narrows]: something else than everything is chosen. [spread]: all its choices side by side, if there is room. */
internal data class PiPlaceFilter(val tag: String, val choices: List<PiPlaceChoice>, val narrows: Boolean, val spread: Boolean = false)

/** As high as the title of a chat. A filter in it is a circle at its narrowest. */
private val PILL = 42.dp
private val SEGMENT = 34.dp
private val MARK = 28.dp
private val MARK_INSET = 7.dp
private val SEGMENT_SIDE = 9.dp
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
    val titleStyle = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold, lineHeight = PiType.body.lineHeight)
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
private fun Picker(filter: PiPlaceFilter, style: TextStyle) {
    var open by remember { mutableStateOf(false) }
    Box {
        Segment(filter.choices.firstOrNull { it.selected }?.label ?: filter.choices.first().label, filter.narrows, style, Modifier.testTag(filter.tag), arrow = true) { open = true }
        PiMenu(open, { open = false }, filter.choices.map { PiMenuItem(it.label, selected = it.selected, dividerBefore = it.apart, tag = it.tag, onSelect = it.onSelect) }, PiMenuPlacement.Below)
    }
}

@Composable
private fun Segment(text: String, chosen: Boolean, style: TextStyle, modifier: Modifier, arrow: Boolean = false, onClick: () -> Unit) {
    val palette = PiTheme.palette; val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val ground = MaterialTheme.colorScheme.surfaceContainerHigh
    // As strong as a selected PiChip.
    val fill by animateColorAsState(if (chosen) palette.accent.copy(alpha = if (PiTheme.isDark) 0.18f else 0.13f).compositeOver(ground) else ground.copy(alpha = 0f), PiMotion.tweenQuick(), label = "place-segment")
    val ink by animateColorAsState(if (chosen) palette.accent else palette.muted, PiMotion.tweenQuick(), label = "place-segment-ink")
    Row(
        modifier.height(SEGMENT).widthIn(min = SEGMENT).clip(PiShapes.chip).background(fill)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button) { PiTactile.tick(view); onClick() }
            .semantics { selected = chosen }.padding(horizontal = SEGMENT_SIDE),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        // Its capitals stood half a dp above the middle.
        Text(text, Modifier.offset(y = 0.5.dp), style = style, color = ink, maxLines = 1, softWrap = false)
        if (arrow) PiIcon(PiIcons.ExpandMore, Modifier.padding(start = 3.dp).offset(x = 3.dp), size = PiIconSize.Inline, tint = ink, contentDescription = null)
    }
}
