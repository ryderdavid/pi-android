package app.pi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pi.i18n.tr
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/** The approved board is measured in the width of a column, not the width of the device. */
internal data class BoardSize(val width: Dp) {
    val tiny = width <= 220.dp
    val compact = width <= 285.dp
    val inset = if (tiny) 6.dp else 8.dp
    val pad = when { tiny -> 8.dp; compact -> 10.dp; else -> 12.dp }
    val gap = when { tiny -> 3.dp; compact -> 4.dp; width <= 332.dp -> 5.dp; else -> 6.dp }
}

/** Inline checks keep the full line box even on the first and last line (r11 .try and .review). */
internal object BoardReview {
    val rowInset = 5.dp
    val buttonGap = 3.dp
    private val leading = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None,
        mode = LineHeightStyle.Mode.Minimum,
    )
    val label @Composable get() = PiType.body.copy(
        fontWeight = FontWeight.Medium, lineHeight = PiType.caption.lineHeight, lineHeightStyle = leading,
    )
    val caption @Composable get() = PiType.caption.copy(
        lineHeight = PiType.caption.fontSize * 1.35f, lineHeightStyle = leading, letterSpacing = 0.sp,
    )
}

private val laneShape = RoundedCornerShape(19.dp)
private val paperShape = RoundedCornerShape(13.dp)
private val recordShape = RoundedCornerShape(9.dp)

@Composable
private fun BoardCount(n: Int, accent: Boolean) {
    val p = PiTheme.palette
    Box(Modifier.defaultMinSize(22.dp, 22.dp)
        .background(if (accent) p.accent else p.muted.copy(alpha = .11f), RoundedCornerShape(11.dp))
        .padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
        Text(n.toString(), style = PiType.chipLabel, color = if (accent) MaterialTheme.colorScheme.onPrimary else p.muted)
    }
}

@Composable
private fun FoldIcon(open: Boolean) {
    Box(Modifier.size(18.dp)) {
        val first = if (open) PiIcons.ChevronRight else PiIcons.ChevronLeft
        val last = if (open) PiIcons.ChevronLeft else PiIcons.ChevronRight
        val color = if (open) PiTheme.palette.muted else PiTheme.palette.accent
        PiIcon(first, Modifier.offset(x = (-5).dp).size(18.dp), tint = color)
        PiIcon(last, Modifier.offset(x = 5.dp).size(18.dp), tint = color)
    }
}

@Composable
private fun BoardArrow(back: Boolean, tag: String, click: () -> Unit) {
    Box(Modifier.size(PiSpacing.tapTarget).testTag(tag).piClickable(role = Role.Button, onClick = click), contentAlignment = Alignment.Center) {
        PiIcon(if (back) PiIcons.ChevronLeft else PiIcons.ChevronRight, Modifier.size(19.dp),
            tint = PiTheme.palette.muted, contentDescription = if (back) tr("上一阶段", "Previous stage") else tr("下一阶段", "Next stage"))
    }
}

/** A folded lane is a single target. Compose extends a 40 dp clickable to 48 dp in the 12 dp gutters. */
@Composable
internal fun BoardLane(
    id: String, label: String, count: Int, accent: Boolean, size: BoardSize, folded: Boolean,
    state: LazyListState, modifier: Modifier, color: Color, outline: Color, bottom: Dp,
    toggle: (() -> Unit)?, previous: (() -> Unit)?, next: (() -> Unit)?, rows: LazyListScope.() -> Unit,
) {
    val p = PiTheme.palette
    val surface = modifier.testTag("lane-$id").clip(laneShape).background(color).border(.6.dp, outline, laneShape)
    if (folded) {
        Box(surface) {
        Column(Modifier.fillMaxSize().testTag("fold-$id").piClickable(role = Role.Button, onClickLabel = tr("展开 $label", "Expand $label"),
            onClick = checkNotNull(toggle)).padding(top = 15.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            FoldIcon(false)
            Spacer(Modifier.height(15.dp))
            BoardCount(count, accent)
            Spacer(Modifier.height(12.dp))
            Text(label, Modifier.layout { measurable, c ->
                val t = measurable.measure(Constraints(maxWidth = c.maxHeight, maxHeight = c.maxWidth))
                layout(t.height, t.width) { t.place((t.height - t.width) / 2, (t.width - t.height) / 2) }
            }.rotate(90f), style = PiType.rowTitle.copy(fontWeight = FontWeight.Bold), color = p.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        }
        return
    }
    val scrolled by remember(state) { derivedStateOf { state.canScrollBackward } }
    var head by remember { mutableStateOf(PiSpacing.tapTarget) }
    Box(surface) {
        LazyColumn(Modifier.fillMaxWidth().testTag("list-$id"), state = state,
            contentPadding = PaddingValues(start = size.inset, end = size.inset, top = head, bottom = bottom + 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), content = rows)
        if (scrolled) PiEdgeScrim(true, color, Modifier.fillMaxWidth().height(head + PiSpacing.composerGradientFade))
        val enabled = toggle != null
        val density = androidx.compose.ui.platform.LocalDensity.current
        Box(Modifier.fillMaxWidth().testTag("heading-$id")) {
        Row(Modifier.fillMaxWidth().heightIn(min = PiSpacing.tapTarget)
            .then(if (enabled) Modifier.testTag("fold-$id").piClickable(role = Role.Button,
                onClickLabel = tr("收起 $label", "Fold $label"), onClick = toggle!!) else Modifier)
            .onSizeChanged { head = with(density) { it.height.toDp() } }
            .padding(start = if (size.width <= 295.dp) 10.dp else 14.dp, end = 5.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (size.width <= 295.dp) 4.dp else 8.dp)) {
                Text(label, Modifier.weight(1f, fill = false), color = p.text,
                    style = (if (size.width <= 265.dp) PiType.body else PiType.rowTitle).copy(fontWeight = FontWeight.Bold, lineHeight = 18.sp))
                BoardCount(count, accent)
            }
            if (enabled) FoldIcon(true)
            if (previous != null) BoardArrow(true, "prev-$id", previous)
            if (next != null) BoardArrow(false, "next-$id", next)
        }
        }
    }
}

@Composable
internal fun BoardPaper(id: String, content: @Composable ColumnScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shade = if (PiTheme.isDark) scheme.surfaceContainerHigh else scheme.surfaceBright
    Column(Modifier.fillMaxWidth().testTag("card-$id").shadow(1.dp, paperShape).background(shade)
        .border(.65.dp, scheme.outlineVariant.copy(alpha = .65f), paperShape)
        .padding(bottom = 1.dp), content = content)
}

@Composable
internal fun BoardTitle(id: String, size: BoardSize, title: String, project: String, branch: String?, click: () -> Unit) {
    val p = PiTheme.palette
    Column(Modifier.fillMaxWidth().heightIn(min = 60.dp).testTag("change-$id").piClickable(role = Role.Button, onClick = click)
        .padding(start = size.pad, end = size.pad, top = if (size.compact) 11.dp else 13.dp, bottom = 1.dp)) {
        Text(title, style = PiType.topBarTitle.copy(lineHeight = 20.sp), color = p.text)
        Spacer(Modifier.height(5.dp))
        val style = if (size.compact) PiType.label.copy(lineHeight = 18.sp, letterSpacing = 0.sp) else PiType.chipLabel
        @Composable fun projectLabel() {
            Text(project, Modifier.widthIn(max = if (size.tiny) size.width else size.width * .5f), style = style,
                color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        @Composable fun branchLabel() {
            if (!branch.isNullOrEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                PiIcon(PiIcons.Tree, Modifier.size(14.dp), tint = p.muted)
                Text(branch, style = style.copy(fontWeight = FontWeight.Normal), color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (size.tiny) { projectLabel(); branchLabel() }
        else Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { projectLabel(); branchLabel() }
    }
}

@Composable
internal fun RowScope.BoardRecord(id: String, size: BoardSize, label: String, short: String, icon: ImageVector, click: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val stretch = size.width <= 255.dp
    Box((if (stretch) Modifier.weight(1f) else Modifier).defaultMinSize(PiSpacing.tapTarget, PiSpacing.tapTarget)
        .testTag(id).piClickable(role = Role.Button, onClickLabel = label, onClick = click), contentAlignment = Alignment.Center) {
        Row((if (stretch) Modifier.fillMaxWidth() else Modifier).heightIn(min = 30.dp)
            .background(if (PiTheme.isDark) scheme.surfaceContainer else scheme.surface, recordShape).border(.6.dp, scheme.outlineVariant.copy(alpha = .7f), recordShape)
            .padding(horizontal = when { stretch -> 2.dp; size.compact -> 6.dp; else -> 9.dp }),
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            if (size.width > 332.dp) PiIcon(icon, Modifier.size(15.dp), tint = PiTheme.palette.muted)
            Text(if (size.tiny) short else label, style = PiType.label.copy(letterSpacing = 0.sp), color = PiTheme.palette.text)
        }
    }
}

@Composable
internal fun BoardAction(id: String, text: String, detail: String? = null, icon: ImageVector? = null,
    warn: Boolean = false, muted: Boolean = false, expanded: Boolean? = null, onClick: (() -> Unit)? = null) {
    val p = PiTheme.palette
    val tone = when { warn -> p.warning; muted -> p.muted; else -> p.accent }
    Box(Modifier.fillMaxWidth().height(.5.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f)))
    Row(Modifier.fillMaxWidth().heightIn(min = if (onClick == null) 40.dp else PiSpacing.tapTarget).testTag(id)
        .then(if (onClick != null) Modifier.piClickable(role = Role.Button, onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (icon != null) PiIcon(icon, Modifier.size(17.dp), tint = tone)
        Text(text, if (detail == null) Modifier.weight(1f) else Modifier, color = tone, style = if (muted || warn) PiType.chipLabel else PiType.body.copy(fontWeight = FontWeight.SemiBold))
        if (detail != null) Text(detail, Modifier.weight(1f), style = PiType.label.copy(letterSpacing = 0.sp, fontWeight = FontWeight.Normal), color = p.muted, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        if (onClick != null) {
            PiIcon(when (expanded) { true -> PiIcons.ChevronUp; false -> PiIcons.ChevronDown; null -> PiIcons.ChevronRight },
                Modifier.size(17.dp), tint = tone)
        }
    }
}
