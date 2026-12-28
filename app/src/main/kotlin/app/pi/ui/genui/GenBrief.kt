package app.pi.ui.genui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.studio.bench.BenchPulse
import app.pi.ui.components.PiChip
import app.pi.ui.components.PiDivider
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSectionHeader
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/**
 * `C-Handoff`'s build brief: the one block that can create something, so it wears an accent
 * outline. Its single primary action, "Set up change", only asks the host to begin the
 * consent flow ([GenUiHost.startInCode]); nothing is created from here.
 */
@Composable
internal fun GenBriefBlock(block: GenBlock.Brief, modifier: Modifier, expanded: Boolean) {
    val palette = PiTheme.palette
    val host = LocalGenUiHost.current
    val worker = host.workerOf(block)
    val footer: @Composable RowScope.() -> Unit = {
        if (block.sources.isNotEmpty()) {
            GenCitations(block.sources, Modifier.weight(1f))
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (worker != null) PiPrimaryButton(
            label = tr("打开执行对话", "Open worker chat"),
            onClick = worker.open,
            compact = true,
            leadingIcon = PiIcons.ChatOpen,
        ) else PiPrimaryButton(
            label = tr("设置变更", "Set up change"),
            onClick = { host.startInCode(block) },
            enabled = host.canReply,
            compact = true,
            leadingIcon = PiIcons.Code,
        )
    }
    GenBlockCard(
        glyph = GenGlyphs.Brief,
        name = tr("构建简报", "Build brief"),
        meta = if (worker != null) tr("已设置", "set up") else tr("草稿", "draft"),
        modifier = modifier,
        accentOutline = true,
        actions = genExpandAction(block, expanded),
        footer = footer,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.inner)) {
            Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.tiny)) {
                block.title?.let { Text(it, style = PiType.sectionTitle, color = palette.text) }
                block.summary?.let { Text(it, style = PiType.body, color = palette.muted) }
            }
            if (block.decisions.isNotEmpty()) {
                GenBriefList(
                    heading = tr("本次对话已决定", "Decided in this conversation"),
                    items = block.decisions,
                    icon = PiIcons.CheckCircle,
                    tint = palette.success,
                    textColor = palette.text,
                )
            }
            if (block.tasks.isNotEmpty()) {
                GenBriefList(
                    heading = tr("任务", "Tasks"),
                    items = block.tasks,
                    icon = GenGlyphs.StepTodo,
                    tint = palette.muted,
                    textColor = palette.text,
                )
            }
            if (block.repo != null || block.change != null) {
                GenBriefTarget(block.repo, block.change)
            }
            worker?.let { GenBriefWorker(it) }
        }
    }
}

/** Which chat works on it, and how it is doing. */
@Composable
private fun GenBriefWorker(worker: GenWorker) {
    val palette = PiTheme.palette
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
        if (worker.working) BenchPulse(size = GenGlyphSize)
        else Icon(PiIcons.ChatOpen, contentDescription = null, tint = palette.muted, modifier = Modifier.size(GenGlyphSize))
        Text(worker.name, Modifier.weight(1f, fill = false), style = PiType.body, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(worker.status, style = PiType.caption, color = palette.muted, maxLines = 1)
    }
}

@Composable
private fun GenBriefList(
    heading: String,
    items: List<String>,
    icon: ImageVector,
    tint: Color,
    textColor: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        PiSectionHeader(label = heading.uppercase())
        items.forEach { item ->
            Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier
                        .padding(top = PiSpacing.tiny)
                        .size(GenGlyphSize),
                )
                Text(item, modifier = Modifier.weight(1f), style = PiType.body, color = textColor)
            }
        }
    }
}

/** Where the work would land (`C-Handoff`'s inner box): the repository and the change name. */
@Composable
private fun GenBriefTarget(repo: String?, change: String?) {
    val palette = PiTheme.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PiShapes.cardInner)
            .background(palette.pageBg)
            .border(PiSpacing.hairlineThin, MaterialTheme.colorScheme.outlineVariant, PiShapes.cardInner)
            .padding(horizontal = PiSpacing.inner, vertical = PiSpacing.small),
    ) {
        val rows = listOfNotNull(
            repo?.let { Triple(PiIcons.Folder, it, tr("仓库", "repository")) },
            change?.let { Triple(GenGlyphs.Branch, it, tr("变更", "change")) },
        )
        rows.forEachIndexed { i, (icon, value, tag) ->
            if (i > 0) PiDivider()
            Row(
                modifier = Modifier.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
            ) {
                Icon(icon, contentDescription = null, tint = palette.muted, modifier = Modifier.size(GenGlyphSize))
                Text(
                    text = value,
                    modifier = Modifier.weight(1f),
                    style = PiTheme.text.monoSmall,
                    color = palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                GenTag(tag)
            }
        }
    }
}

/**
 * `C-Research`'s source row: the first two sources as chips and "+N" for the rest. A chip
 * opens its source ([GenUiHost.openSource]); "+N" opens the whole list
 * ([GenUiHost.showSources]).
 */
@Composable
internal fun GenSourcesRow(block: GenBlock.Sources, modifier: Modifier) {
    val host = LocalGenUiHost.current
    val first = block.items.take(GEN_SOURCE_CHIPS)
    val rest = block.items.size - first.size
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        first.forEach { source ->
            PiChip(
                text = source.title,
                onClick = { host.openSource(source) },
                leadingIcon = GenGlyphs.sourceKind(source.kind),
                modifier = Modifier.weight(1f, fill = false).widthIn(max = GenSourceChipMax),
            )
        }
        if (rest > 0) {
            val label = tr("全部 ${block.items.size} 个来源", "All ${block.items.size} sources")
            PiChip(
                text = "+$rest",
                onClick = { host.showSources(block.items) },
                modifier = Modifier.semantics { contentDescription = label },
            )
        }
    }
}

private const val GEN_SOURCE_CHIPS = 2
private val GenSourceChipMax = 200.dp
