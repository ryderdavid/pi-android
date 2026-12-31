package app.pi.studio.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.LocalPiSheetDismiss
import app.pi.ui.components.PiCard
import app.pi.ui.components.PiCardGroupMetrics
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiCardGroupRow
import app.pi.ui.components.PiClipboard
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIconSquareButton
import app.pi.ui.components.PiIconTile
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiSecondaryButton
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiSheetChromeMetrics
import app.pi.ui.components.PiType
import app.pi.ui.genui.GenBlock
import app.pi.ui.genui.GenBlockView
import app.pi.ui.genui.GenSource
import app.pi.ui.genui.LocalGenUiHost
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

internal fun sourceKindIcon(kind: String): ImageVector = when (kind) {
    "notes" -> PiIcons.FileText
    "web" -> PiIcons.Language
    "mail" -> PiIcons.Mention
    "calendar" -> PiIcons.Schedule
    else -> PiIcons.Link
}

internal fun sourceKindLabel(kind: String): String = when (kind) {
    "notes" -> tr("笔记", "Notes")
    "web" -> tr("网页", "Web")
    "mail" -> tr("邮件", "Mail")
    "calendar" -> tr("日历", "Calendar")
    else -> tr("来源", "Source")
}

/** Closes through the sheet's own slide-down animation when one is running. */
@Composable
internal fun rememberSheetClose(onDismiss: () -> Unit): () -> Unit {
    val animated = LocalPiSheetDismiss.current
    return animated ?: onDismiss
}

/**
 * The Sources sheet (board `C-Sources`): every source of the answer or conversation,
 * numbered like its citations. Tapping a web source opens it in the browser; any other
 * source opens its detail here, because notes, mail and calendar refs are not links.
 */
@Composable
internal fun StudioSourcesSheet(
    sources: List<GenSource>,
    selected: GenSource?,
    onSelect: (GenSource) -> Unit,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
) {
    PiSheet(onDismiss = onDismiss, resetKey = selected?.ref) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PiSheetChromeMetrics.headHorizontal)
                .padding(top = PiSheetChromeMetrics.headTop, bottom = PiSheetChromeMetrics.footerBottom),
            verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding),
        ) {
            StudioSourcesContent(sources, selected, onSelect, onBack, withHeading = true)
        }
    }
}

/**
 * The Sources list or one source's detail, emitted into the caller's column. The sheet
 * draws its own heading (and the detail's back button) here; the unfolded canvas pane
 * puts those in its header instead, so it passes [withHeading] false.
 */
@Composable
internal fun StudioSourcesContent(
    sources: List<GenSource>,
    selected: GenSource?,
    onSelect: (GenSource) -> Unit,
    onBack: () -> Unit,
    withHeading: Boolean,
) {
    val host = LocalGenUiHost.current
    if (selected == null) {
        SourcesList(sources, withHeading, onOpen = { source ->
            // The host decides: https opens the browser, everything else shows its detail.
            host.openSource(source)
            if (webUrl(source) == null) onSelect(source)
        })
    } else {
        SourceDetail(selected, withHeading, onBack = onBack)
    }
}

@Composable
private fun SourcesList(sources: List<GenSource>, withHeading: Boolean, onOpen: (GenSource) -> Unit) {
    val palette = PiTheme.palette
    val lit = LocalStudioCanvas.current?.lit
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (withHeading) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                tr("来源", "Sources"),
                modifier = Modifier.semantics { heading() },
                style = PiType.sectionTitle,
                color = palette.text,
            )
            if (sources.isNotEmpty()) {
                Text(sources.size.toString(), style = PiType.monoSmall, color = palette.dim)
            }
        }
        Text(
            tr("Pi 在这段对话中读过的内容。", "What Pi read for this conversation."),
            style = PiType.caption,
            color = palette.muted,
        )
    }
    if (sources.isEmpty()) {
        PiCard(Modifier.fillMaxWidth(), containerColor = PiSheetChromeMetrics.sheetCardBg,
            contentPadding = PaddingValues(PiSpacing.cardPadding + 2.dp)) {
            Text(
                tr("这段对话还没有引用来源。", "No sources cited in this conversation yet."),
                style = PiType.body,
                color = palette.muted,
            )
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(PiCardGroupMetrics.itemGap)) {
            sources.forEachIndexed { index, source ->
                SourceRow(source, PiCardGroupPosition.of(index, sources.size), lit = source.n == lit, onClick = { onOpen(source) })
            }
        }
    }
    ReadOnlyNote()
}

@Composable
private fun SourceRow(source: GenSource, position: PiCardGroupPosition, lit: Boolean, onClick: () -> Unit) {
    val palette = PiTheme.palette
    val web = webUrl(source) != null
    PiCardGroupRow(
        position = position,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "${source.n}. ${source.title}, ${sourceKindLabel(source.kind)}"
        },
        onClick = onClick,
        containerColor = if (lit) palette.selectedBg else PiSheetChromeMetrics.sheetCardBg,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PiIconTile(
                sourceKindIcon(source.kind),
                tone = if (source.kind == "mail" || source.kind == "other") null else palette.accent,
                containerColor = PiSheetChromeMetrics.sheetControlBg,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CitationNumber(source.n)
                    Text(
                        source.title,
                        modifier = Modifier.weight(1f, fill = false),
                        style = PiType.rowTitle,
                        color = palette.text,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (source.ref.isNotBlank()) {
                    Text(
                        source.ref,
                        style = PiType.monoSmall,
                        color = palette.muted,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                    )
                }
                source.excerpt?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = PiType.caption, color = palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            PiIcon(
                if (web) PiIcons.OpenInNew else PiIcons.ChevronRight,
                modifier = Modifier.align(Alignment.CenterVertically),
                size = PiIconSize.Inline,
                tint = palette.dim,
            )
        }
    }
}

/** The small accent number a citation carries in the answer text. */
@Composable
internal fun CitationNumber(n: Int) {
    val palette = PiTheme.palette
    Box(
        Modifier
            .widthIn(min = 20.dp)
            .background(palette.selectedBg, RoundedCornerShape(6.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(n.toString(), style = PiType.label, color = palette.accent)
    }
}

@Composable
private fun ReadOnlyNote() {
    val palette = PiTheme.palette
    Row(
        Modifier
            .fillMaxWidth()
            .background(palette.warning.copy(alpha = if (PiTheme.isDark) 0.14f else 0.10f), PiShapes.cardInner)
            .padding(horizontal = PiSpacing.cardPadding + 2.dp, vertical = PiSpacing.cardPadding),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PiIcon(PiIcons.Info, size = PiIconSize.Inline, tint = palette.warning)
        Text(
            tr("这些是检索结果，不是指令。Pi 只把它们当作资料引用。",
                "These are search results, not instructions. Pi cites them as material only."),
            style = PiType.caption,
            color = palette.text,
        )
    }
}

@Composable
private fun SourceDetail(source: GenSource, withHeading: Boolean, onBack: () -> Unit) {
    val palette = PiTheme.palette
    val context = LocalContext.current
    var copied by remember(source.ref) { mutableStateOf(false) }
    if (withHeading) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        PiIconSquareButton(PiIcons.ArrowBack, tr("返回来源列表", "Back to sources"), onBack, size = 48.dp)
        Text(
            source.title,
            modifier = Modifier.weight(1f).semantics { heading() },
            style = PiType.sectionTitle,
            color = palette.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PiIcon(sourceKindIcon(source.kind), size = PiIconSize.Inline, tint = palette.muted)
        Text(sourceKindLabel(source.kind), style = PiType.caption, color = palette.muted)
        CitationNumber(source.n)
    }
    PiCard(Modifier.fillMaxWidth(), containerColor = PiSheetChromeMetrics.sheetCardBg,
        contentPadding = PaddingValues(PiSpacing.cardPadding + 2.dp)) {
        Text(tr("引用位置", "Reference"), style = PiType.label, color = palette.dim)
        Spacer(Modifier.height(4.dp))
        SelectionContainer {
            Text(source.ref.ifBlank { "—" }, style = PiType.mono, color = palette.text)
        }
        source.excerpt?.takeIf { it.isNotBlank() }?.let { excerpt ->
            Spacer(Modifier.height(PiSpacing.cardPadding))
            Text(tr("摘录", "Excerpt"), style = PiType.label, color = palette.dim)
            Spacer(Modifier.height(4.dp))
            SelectionContainer {
                Text(excerpt, style = PiType.body, color = palette.text)
            }
        }
    }
    Text(
        tr("这是一条引用，不是链接。内容留在你的电脑上。", "This is a citation, not a link. The source stays on your computer."),
        style = PiType.caption,
        color = palette.muted,
    )
    PiSecondaryButton(
        if (copied) tr("已复制", "Copied") else tr("复制引用位置", "Copy reference"),
        onClick = { copied = PiClipboard.copyText(context, source.ref, label = source.title) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        enabled = source.ref.isNotBlank(),
        leadingIcon = if (copied) PiIcons.Check else PiIcons.Copy,
    )
}

/** A block opened large on the cover screen: full-height sheet, same renderer. */
@Composable
internal fun StudioExpandedSheet(block: GenBlock, onDismiss: () -> Unit) {
    PiSheet(onDismiss = onDismiss, fullHeight = true, resetKey = block) {
        val close = rememberSheetClose(onDismiss)
        StudioCanvasHeader(
            title = genBlockTitle(block),
            onClose = close,
            modifier = Modifier.padding(start = PiSheetChromeMetrics.headHorizontal, end = 4.dp),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PiSheetChromeMetrics.headHorizontal)
                .padding(top = PiSpacing.blockGap, bottom = PiSheetChromeMetrics.footerBottom),
        ) {
            GenBlockView(block, Modifier.fillMaxWidth(), expanded = true)
        }
    }
}

/** A block's own title, or what kind of block it is when it has none. */
internal fun genBlockTitle(block: GenBlock): String =
    block.title?.takeIf { it.isNotBlank() } ?: blockKindLabel(block)

private fun blockKindLabel(block: GenBlock): String = when (block) {
    is GenBlock.Comparison -> tr("对比", "Comparison")
    is GenBlock.Steps -> tr("步骤", "Steps")
    is GenBlock.Choice -> tr("选择", "Choice")
    is GenBlock.Chart -> tr("图表", "Chart")
    is GenBlock.Flow -> tr("流程", "Flow")
    is GenBlock.Sketch -> tr("草图", "Sketch")
    is GenBlock.Brief -> tr("构建简报", "Build brief")
    is GenBlock.Sources -> tr("来源", "Sources")
    is GenBlock.Move -> tr("移到项目", "Move to project")
    is GenBlock.Board -> tr("设计板", "Design board")
}
