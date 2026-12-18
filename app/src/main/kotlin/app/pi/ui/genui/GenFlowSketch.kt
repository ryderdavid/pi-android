package app.pi.ui.genui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/**
 * Flow v1 (`R-Blocks`): nodes top to bottom in node order with a chevron between each
 * pair; when an edge joins two neighbours and has a label, the label sits beside its
 * chevron. A highlighted node takes `selectedBg` and an accent outline.
 */
@Composable
internal fun GenFlowBlock(block: GenBlock.Flow, modifier: Modifier, expanded: Boolean) {
    val palette = PiTheme.palette
    val n = block.nodes.size
    GenBlockCard(
        glyph = GenGlyphs.Flow,
        name = block.title ?: tr("流程", "Flow"),
        meta = tr("$n 步", if (n == 1) "1 step" else "$n steps"),
        modifier = modifier,
        actions = genExpandAction(block, expanded),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            block.nodes.forEachIndexed { i, node ->
                GenFlowNode(node)
                if (i < n - 1) {
                    val next = block.nodes[i + 1]
                    val label = block.edges.firstOrNull { it.from == node.id && it.to == next.id }?.label
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(Modifier.weight(1f))
                        Icon(
                            imageVector = PiIcons.ChevronDown,
                            contentDescription = null,
                            tint = palette.muted,
                            modifier = Modifier.size(GenGlyphSize),
                        )
                        Box(Modifier.weight(1f).padding(start = PiSpacing.inline)) {
                            if (label != null) {
                                Text(
                                    text = label,
                                    style = PiTheme.text.meta,
                                    color = palette.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GenFlowNode(node: GenBlock.Flow.Node) {
    val palette = PiTheme.palette
    val ink = if (node.highlight) palette.accent else palette.text
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PiShapes.cardInner)
            .background(if (node.highlight) palette.selectedBg else palette.pageBg)
            .border(
                width = if (node.highlight) PiSpacing.hairline else PiSpacing.hairlineThin,
                color = if (node.highlight) palette.accent else MaterialTheme.colorScheme.outlineVariant,
                shape = PiShapes.cardInner,
            )
            .padding(horizontal = PiSpacing.inner, vertical = PiSpacing.inline),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = node.label, style = PiType.chipLabel, color = ink, textAlign = TextAlign.Center)
        node.detail?.let {
            Text(
                text = it,
                style = PiTheme.text.meta,
                color = if (node.highlight) palette.accent else palette.muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * A deliberately low-fidelity wireframe (`R-Blocks` sketch): greyscale only, inside a
 * dashed outline, so nobody mistakes it for a design.
 */
@Composable
internal fun GenSketchBlock(block: GenBlock.Sketch, modifier: Modifier, expanded: Boolean) {
    val palette = PiTheme.palette
    val outline = palette.dim
    val note = block.note
    val footer: (@Composable RowScope.() -> Unit)? =
        if (note != null) ({ GenFooterText(note, Modifier.weight(1f)) }) else null
    GenBlockCard(
        glyph = GenGlyphs.Sketch,
        name = tr("草图", "Sketch"),
        meta = block.title,
        modifier = modifier,
        actions = genExpandAction(block, expanded),
        footer = footer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val stroke = PiSpacing.hairline.toPx()
                    val dash = 4.dp.toPx()
                    val r = GenSketchRadius.toPx()
                    drawRoundRect(
                        color = outline,
                        topLeft = androidx.compose.ui.geometry.Offset(stroke / 2f, stroke / 2f),
                        size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash), 0f)),
                    )
                }
                .padding(PiSpacing.inner),
            verticalArrangement = Arrangement.spacedBy(PiSpacing.inline),
        ) {
            block.elements.forEach { GenSketchElement(it) }
        }
    }
}

@Composable
private fun GenSketchElement(e: GenBlock.Sketch.Element) {
    val palette = PiTheme.palette
    val line = palette.dim
    val fill = MaterialTheme.colorScheme.surfaceContainer
    val ink = palette.muted
    when (e.el) {
        "bar" -> Row(
            modifier = Modifier.fillMaxWidth().height(GenSketchControl),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
        ) {
            if (e.text != null) {
                Text(e.text, style = PiType.chipLabel, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            } else {
                Box(Modifier.weight(1f)) { GenBone(0.4f, line) }
            }
            repeat(2) { Box(Modifier.size(GenSketchDot).clip(CircleShape).background(fill)) }
        }
        "search" -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(GenSketchControl)
                .border(PiSpacing.hairline, line, CircleShape)
                .padding(horizontal = PiSpacing.inner),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(PiIcons.Search, contentDescription = null, tint = ink, modifier = Modifier.size(13.dp))
            Text(e.text ?: tr("搜索", "Search"), style = PiTheme.text.meta, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        "text" -> if (e.text != null) {
            Text(e.text, style = PiType.caption, color = ink)
        } else {
            GenBone(0.6f, fill)
        }
        "row" -> Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
        ) {
            if (e.thumb) Box(Modifier.size(GenSketchThumb).clip(GenSketchSmallShape).background(fill))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (e.text != null) {
                    Text(e.text, style = PiType.caption, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else {
                    GenBone(0.8f, line)
                }
                repeat((e.lines - 1).coerceAtLeast(if (e.text == null) 1 else 0)) { k ->
                    GenBone(if (k % 2 == 0) 0.5f else 0.66f, fill)
                }
            }
        }
        "button" -> Box(
            modifier = Modifier
                .height(GenSketchControl)
                .clip(CircleShape)
                .then(
                    if (e.primary) Modifier.background(line)
                    else Modifier.border(PiSpacing.hairline, line, CircleShape),
                )
                .padding(horizontal = PiSpacing.cardPadding + PiSpacing.small),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = e.text ?: tr("按钮", "Button"),
                style = PiType.chipLabel,
                color = if (e.primary) palette.cardBg else ink,
                maxLines = 1,
            )
        }
        "chips" -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val items = e.items.ifEmpty { listOf("", "") }
            items.take(GEN_SKETCH_CHIPS).forEachIndexed { i, chip ->
                Box(
                    modifier = Modifier
                        .heightIn(min = GenSketchChip)
                        .clip(CircleShape)
                        .then(if (i == 0) Modifier.background(fill) else Modifier.border(PiSpacing.hairline, line, CircleShape))
                        .padding(horizontal = PiSpacing.inner),
                    contentAlignment = Alignment.Center,
                ) {
                    if (chip.isNotEmpty()) {
                        Text(chip, style = PiTheme.text.meta, color = ink, maxLines = 1)
                    } else {
                        Box(Modifier.width(28.dp))
                    }
                }
            }
        }
        "image" -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(GenSketchImage)
                .clip(GenSketchSmallShape)
                .background(fill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(PiIcons.Image, contentDescription = null, tint = line, modifier = Modifier.size(GenGlyphSize))
        }
        "divider" -> Box(Modifier.fillMaxWidth().height(PiSpacing.hairline).background(line))
        "field" -> Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
            e.text?.let { Text(it, style = PiTheme.text.meta, color = ink) }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(GenSketchControl)
                    .border(PiSpacing.hairline, line, GenSketchSmallShape),
            )
        }
    }
}

/** A greyscale text stand-in: a 6dp rounded bar at [fraction] of the width. */
@Composable
private fun GenBone(fraction: Float, color: Color, height: Dp = 6.dp) {
    Box(
        Modifier
            .fillMaxWidth(fraction)
            .height(height)
            .clip(PiShapes.tag)
            .background(color),
    )
}

private const val GEN_SKETCH_CHIPS = 6
private val GenSketchRadius = 12.dp
private val GenSketchControl = 30.dp
private val GenSketchChip = 24.dp
private val GenSketchThumb = 26.dp
private val GenSketchDot = 18.dp
private val GenSketchImage = 72.dp
private val GenSketchSmallShape = PiShapes.tag
