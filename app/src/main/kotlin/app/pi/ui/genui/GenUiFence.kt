package app.pi.ui.genui

import android.animation.ValueAnimator
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiIcons
import app.pi.ui.a2ui.Judged
import app.pi.ui.components.PiSkeletonBlock
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.components.rememberPiShimmerPhase
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/**
 * The fence renderer's entry point for a ` ```pi-ui ` block.
 *
 * [closed] is false while the fence is still streaming (no closing fence yet), which
 * always draws the skeleton; once it closes, the body is parsed exactly once per body.
 * The block is excluded from the message's text selection: its labels are controls,
 * and a long press on an option must not start a selection. The rest of the message
 * keeps its selection scope; the failed card's raw source opts back in on its own.
 */
@Composable
fun GenUiFence(body: String, closed: Boolean, modifier: Modifier = Modifier) {
    val parse = remember(body, closed) { parseGenBlock(body, closed) }
    DisableSelection {
        when (parse) {
            is GenParse.Ok -> Judged(body.takeIf { parse.block is GenBlock.Comparison || parse.block is GenBlock.Chart || parse.block is GenBlock.Flow || parse.block is GenBlock.Sketch }) { GenBlockView(parse.block, modifier) }
            is GenParse.Pending -> GenPendingCard(parse.type, modifier)
            is GenParse.Failed -> GenFailedCard(parse.reason, body, modifier)
        }
    }
}

/**
 * Draws one parsed block. [expanded] draws it large (the canvas pane or the full-height
 * sheet the host opens from [GenUiHost.expand]): no expand button, taller charts, and
 * nothing clipped to the inline preview.
 */
@Composable
fun GenBlockView(block: GenBlock, modifier: Modifier = Modifier, expanded: Boolean = false) {
    when (block) {
        is GenBlock.Comparison -> GenComparisonBlock(block, modifier, expanded)
        is GenBlock.Steps -> GenStepsBlock(block, modifier)
        is GenBlock.Choice -> GenChoiceBlock(block, modifier)
        is GenBlock.Chart -> GenChartBlock(block, modifier, expanded)
        is GenBlock.Flow -> GenFlowBlock(block, modifier, expanded)
        is GenBlock.Sketch -> GenSketchBlock(block, modifier, expanded)
        is GenBlock.Brief -> GenBriefBlock(block, modifier, expanded)
        is GenBlock.Sources -> GenSourcesRow(block, modifier)
        is GenBlock.Move -> GenMoveBlock(block, modifier)
        is GenBlock.Board -> app.pi.studio.board.BoardCard(block, modifier)
    }
}

/** What the skeleton says while a block of [type] is still arriving. */
internal fun genPendingLabel(type: String?): String = when (type) {
    "comparison" -> tr("正在绘制对比…", "Drawing a comparison…")
    "steps" -> tr("正在列出步骤…", "Laying out the steps…")
    "choice" -> tr("正在准备选项…", "Preparing the options…")
    "chart" -> tr("正在绘制图表…", "Drawing a chart…")
    "flow" -> tr("正在绘制流程…", "Drawing a flow…")
    "sketch" -> tr("正在画草图…", "Sketching a screen…")
    "brief" -> tr("正在写构建简报…", "Writing the brief…")
    "sources" -> tr("正在整理来源…", "Gathering sources…")
    "move" -> tr("正在准备…", "Preparing…")
    "board" -> tr("正在打开设计板…", "Opening the design board…")
    "page" -> tr("正在绘制图示…", "Drawing it…")
    else -> tr("正在绘制…", "Drawing…")
}

/**
 * `R-Blocks`' "Drawing a comparison…": a pulsing accent dot, the label, and three
 * shimmer bars. Its height is fixed, so the row does not jump while the fence streams.
 */
@Composable
internal fun GenPendingCard(type: String?, modifier: Modifier = Modifier, label: String = genPendingLabel(type), /** Of what will stand here, in one piece instead of three bars. */ room: Dp? = null) {
    val palette = PiTheme.palette
    val pulse = if (remember { ValueAnimator.areAnimatorsEnabled() }) {
        rememberInfiniteTransition(label = "gen-pending").animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(GEN_PULSE_MS, easing = PiMotion.emphasized),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "gen-pending-alpha",
        )
    } else {
        null
    }
    val phase = rememberPiShimmerPhase()
    GenBlockCard(
        glyph = null,
        name = label,
        meta = null,
        modifier = modifier.semantics { contentDescription = label },
        leading = {
            Box(
                modifier = Modifier
                    .padding(horizontal = PiSpacing.small)
                    .size(GenDotSize)
                    .graphicsLayer { alpha = pulse?.value ?: 1f }
                    .clip(CircleShape)
                    .background(palette.accent),
            )
        },
    ) {
        if (room != null) PiSkeletonBlock(Modifier.fillMaxWidth().height(room), PiShapes.cardInner, phase)
        else Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            PiSkeletonBlock(Modifier.fillMaxWidth(0.7f).height(GenBoneHeight), PiShapes.tag, phase)
            PiSkeletonBlock(Modifier.fillMaxWidth().height(GenBoneHeight), PiShapes.tag, phase)
            PiSkeletonBlock(Modifier.fillMaxWidth(0.86f).height(GenBoneHeight), PiShapes.tag, phase)
        }
    }
}

/**
 * "Could not draw this" (`R-Blocks`): error tint, and a "Show source" toggle that reveals
 * what the model wrote, in mono and selectable, so nothing in the answer is lost.
 */
@Composable
internal fun GenFailedCard(reason: String, source: String, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    var showSource by rememberSaveable(source) { mutableStateOf(false) }
    val shown = remember(source) { clip(source, GenLimits.MAX_BYTES) }
    GenBlockCard(
        glyph = PiIcons.Error,
        name = tr("无法绘制", "Could not draw this"),
        meta = null,
        modifier = modifier,
        containerColor = palette.toolErrorBg,
        nameColor = palette.error,
        glyphTint = palette.error,
        actions = {
            PiTextAction(
                label = if (showSource) tr("隐藏源码", "Hide source") else tr("查看源码", "Show source"),
                onClick = { showSource = !showSource },
                tone = palette.error,
                modifier = Modifier.heightIn(min = GenTouchTarget),
            )
        },
    ) {
        Text(
            text = tr("回答的其余部分不受影响。", "The rest of the answer is unaffected."),
            style = PiType.caption,
            color = palette.muted,
        )
        if (showSource) {
            Text(
                text = reason,
                modifier = Modifier.padding(top = PiSpacing.inline),
                style = PiTheme.text.monoSmall,
                color = palette.error,
            )
            SelectionContainer {
                Text(
                    text = shown,
                    modifier = Modifier
                        .padding(top = PiSpacing.small)
                        .fillMaxWidth()
                        .clip(PiShapes.cardInner)
                        .background(palette.cardBg)
                        .heightIn(max = GenSourceMaxHeight)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = PiSpacing.inner, vertical = PiSpacing.inline),
                    style = PiTheme.text.mono,
                    color = palette.text,
                    softWrap = false,
                )
            }
        }
    }
}

private const val GEN_PULSE_MS = 800
private val GenDotSize = 7.dp
private val GenBoneHeight = 10.dp
private val GenSourceMaxHeight = 280.dp
