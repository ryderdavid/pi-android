package app.pi.studio.agent

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.pi.i18n.tr
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSecondaryButton
import app.pi.ui.components.PiTactile
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.screens.slimGroupColors
import app.pi.ui.screens.slimGroupSegment
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/** All coding sessions of the assistant on one card, on top of the list in Coding (openspec coding-updates-in-coding D1). A line opens what it is about; nothing is approved here. */
@Composable
internal fun CodingCard(
    sessions: List<CodingRow>, modifier: Modifier = Modifier,
    /** What can be done with its chat, on press and hold. */ onActions: ((CodingRow) -> Unit)? = null,
    onOpen: (CodingRow, String) -> Unit = { row, kind -> StudioPlaces.open(row.id, kind, comesBack = false) },
) {
    val palette = PiTheme.palette
    val waiting = sessions.filter { it.waits }
    val done = sessions.filter { it.status == "done" }
    val others = sessions.filterNot { it.waits || it.status == "done" }
    val unfolded = StudioCoding.unfolded
    // What is open in which row: "id/try" or "id/more".
    var open by rememberSaveable { mutableStateOf(listOf<String>()) }
    val toggle = { key: String -> open = if (key in open) open - key else open + key }
    val quiet = waiting.isEmpty()
    // The frame of the lists around it: each part draws its share (openspec coding-card-buttons D4).
    val folded = quiet && !unfolded
    val shown = if (folded) waiting else waiting + others + (if (StudioCoding.doneShown) done else emptyList())
    val doneLine = !folded && !StudioCoding.doneShown && done.isNotEmpty()
    val parts = 1 + shown.size + (if (doneLine) 1 else 0)
    val colors = slimGroupColors()
    fun part(index: Int) = Modifier.fillMaxWidth().slimGroupSegment(PiCardGroupPosition.of(index, parts), colors.container, colors.border, colors.divider)
    Column(modifier.fillMaxWidth().testTag("coding-card")) {
        Row(
            part(0)
                .then(if (quiet) Modifier.piClickable(role = Role.Button, haptic = PiHaptic.Tick, pressedScale = 1f, onClickLabel = if (unfolded) tr("收起", "Fold") else tr("展开", "Unfold")) { StudioCoding.unfolded = !unfolded } else Modifier)
                .heightIn(min = PiSpacing.tapTarget).padding(horizontal = PiSpacing.cardPadding, vertical = PiSpacing.inner).testTag("coding-head"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
        ) {
            Text(tr("编程会话", "Coding sessions"), Modifier.weight(1f).semantics { heading() }, style = PiType.rowTitle, color = MaterialTheme.colorScheme.onSurface)
            val working = others.count { it.status == "working" }; val stopped = others.size - working
            Text(
                when {
                    !quiet -> tr("${waiting.size} 个等你处理", if (waiting.size == 1) "1 needs you" else "${waiting.size} need you")
                    working > 0 -> tr("$working 个进行中", "$working working")
                    stopped > 0 -> tr("$stopped 个已停止", "$stopped stopped")
                    else -> tr("${done.size} 个已完成", "${done.size} done")
                },
                style = PiType.chipLabel.copy(fontWeight = FontWeight.SemiBold), color = if (quiet) palette.muted else palette.accent,
            )
            if (quiet) PiIcon(if (unfolded) PiIcons.ExpandLess else PiIcons.ExpandMore, size = PiIconSize.Inline, tint = palette.muted, contentDescription = null)
        }
        shown.forEachIndexed { index, row ->
            Box(part(index + 1)) { if (index < waiting.size) WaitingRow(row, open, toggle, onActions, onOpen) else QuietRow(row, open, toggle, onActions, onOpen) }
        }
        if (doneLine) Text(
            tr("已完成：", "Done: ") + done.joinToString(tr("、", ", ")) { it.name },
            part(parts - 1).piClickable(role = Role.Button, haptic = PiHaptic.Tick, pressedScale = 1f, onClickLabel = tr("展开", "Unfold")) { StudioCoding.doneShown = true }
                .heightIn(min = PiSpacing.tapTarget).padding(horizontal = PiSpacing.cardPadding, vertical = PiSpacing.pageHorizontal).testTag("coding-done"),
            style = PiType.body, color = palette.muted,
        )
    }
}

/** A session that waits for him: what it is about, the way there, and the rest after a tap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WaitingRow(row: CodingRow, open: List<String>, toggle: (String) -> Unit, onActions: ((CodingRow) -> Unit)?, onOpen: (CodingRow, String) -> Unit) {
    val palette = PiTheme.palette
    val trying = row.id + "/try"; val more = row.id + "/more"
    Column(Modifier.fillMaxWidth().padding(bottom = PiSpacing.inner).testTag("coding-row:" + row.id)) {
        RowHead(row, onActions) { toggle(more) }
        Column(Modifier.padding(horizontal = PiSpacing.cardPadding), verticalArrangement = Arrangement.spacedBy(PiSpacing.inner)) {
            val text = row.text.ifBlank { if (row.status == "stopped") tr("它在完成之前停下了。打开它即可继续。", "It stopped before it was done. Open it to go on.") else "" }
            if (text.isNotBlank()) Text(text, style = PiType.body, color = MaterialTheme.colorScheme.onSurface)
            if (row.command.isNotBlank()) Text(row.command, style = PiTheme.text.monoSmall, color = palette.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline), verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding), itemVerticalAlignment = Alignment.CenterVertically) {
                PiPrimaryButton(placeLabel(row.place), { onOpen(row, row.place) }, Modifier.roomForText().testTag("coding-open"), compact = true, glow = false, enabled = StudioPlaces.asking != row.id + "/" + row.place)
                if (row.attempt.isNotBlank()) PiTextAction(tr("试什么", "What to try"), { toggle(trying) }, Modifier.roomForText().testTag("coding-try"))
                PiTextAction(tr("详情", "Details"), { toggle(more) }, Modifier.roomForText().testTag("coding-more"))
            }
            if (trying in open) Text(row.attempt, Modifier.padding(bottom = PiSpacing.gutter).testTag("coding-attempt"), style = PiType.body, color = MaterialTheme.colorScheme.onSurface)
            if (more in open) Details(row, onOpen, link = row.place != StudioPlaces.SESSION)
        }
    }
}

/** One line; its details after a tap. */
@Composable
private fun QuietRow(row: CodingRow, open: List<String>, toggle: (String) -> Unit, onActions: ((CodingRow) -> Unit)?, onOpen: (CodingRow, String) -> Unit) = Column(Modifier.fillMaxWidth().testTag("coding-row:" + row.id)) {
    val more = row.id + "/more"
    RowHead(row, onActions) { toggle(more) }
    if (more in open) Column(Modifier.padding(horizontal = PiSpacing.cardPadding).padding(bottom = PiSpacing.gutter)) { Details(row, onOpen, link = true, result = true) }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun RowHead(row: CodingRow, onActions: ((CodingRow) -> Unit)?, onDetails: () -> Unit) {
    val look = lookOf(row)
    val view = LocalView.current
    Row(
        Modifier.fillMaxWidth().combinedClickable(
            role = Role.Button, onClickLabel = tr("详情", "Details"), onLongClickLabel = tr("会话操作", "Session actions"),
            onLongClick = onActions?.let { act -> { PiTactile.longPress(view); act(row) } },
        ) { PiTactile.tick(view); onDetails() }
            .heightIn(min = PiSpacing.tapTarget).padding(horizontal = PiSpacing.cardPadding, vertical = PiSpacing.inline).testTag("coding-name"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
    ) {
        PiIcon(look.icon, size = PiIconSize.Inline, tint = look.tint, contentDescription = null)
        // With large text the status goes below the name.
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            Text(row.name, Modifier.padding(end = PiSpacing.inline), style = PiType.rowTitle, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(look.label, style = PiType.chipLabel, color = look.tint)
        }
    }
}

@Composable
private fun Details(row: CodingRow, onOpen: (CodingRow, String) -> Unit, link: Boolean, /** Nothing above says it. */ result: Boolean = false) = Column(Modifier.fillMaxWidth().padding(bottom = PiSpacing.gutter).testTag("coding-details"), verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
    @Composable fun part(label: String, text: String) {
        if (text.isNotBlank()) Column {
            Text(label, style = PiType.caption, color = PiTheme.palette.muted)
            Text(text, style = PiType.body, color = MaterialTheme.colorScheme.onSurface)
        }
    }
    if (result) part(tr("结果", "Result"), row.text)
    part(tr("已检查", "Checked"), row.tests)
    part(tr("尚未检查", "Not checked yet"), row.untested)
    part(tr("其他未完成", "Also open"), row.left)
    if (row.title != row.name) part(tr("任务", "Task"), row.title)
    part(tr("项目", "Project"), listOf(row.project, row.branch).filter { it.isNotBlank() }.joinToString(" · "))
    if (link) PiSecondaryButton(placeLabel(StudioPlaces.SESSION), { onOpen(row, StudioPlaces.SESSION) }, Modifier.roomForText().testTag("coding-session"), compact = true)
}

/** The shared buttons have a fixed height. Large text gets the room it needs; at normal size this changes nothing. */
@Composable
private fun Modifier.roomForText() = heightIn(min = with(LocalDensity.current) { MaterialTheme.typography.labelLarge.lineHeight.toDp() } + PiSpacing.inline)

private fun placeLabel(kind: String) = when (kind) {
    StudioPlaces.APPROVAL -> tr("查看并批准", "Review and approve")
    StudioPlaces.CHECKLIST -> tr("打开清单", "Open checklist")
    StudioPlaces.DRAWINGS -> tr("查看设计稿", "See the drawings")
    else -> tr("打开会话", "Open session")
}

private class Look(val icon: ImageVector, val label: String, val tint: Color)
/** The word says it as well, so nobody depends on the colour. */
@Composable
private fun lookOf(row: CodingRow): Look {
    val palette = PiTheme.palette
    return when (row.status) {
        "working" -> Look(PiIcons.Timeline, tr("进行中", "Working"), palette.muted)
        "ok" -> Look(PiIcons.Verified, tr("需要你同意", "Needs your OK"), palette.accent)
        "try" -> Look(PiIcons.PlayCircle, tr("可以试用", "Ready to try"), palette.accent)
        "drawings" -> Look(PiIcons.Image, tr("有设计稿待看", "Mockup to review"), palette.accent)
        "answer" -> Look(PiIcons.Reply, tr("需要你回答", "Needs your answer"), palette.accent)
        "stopped" -> Look(PiIcons.PauseCircle, tr("已停止", "Stopped"), if (row.waits) palette.warning else palette.muted)
        "done" -> Look(PiIcons.CheckCircle, tr("已完成", "Done"), palette.success)
        // From a newer Mac.
        else -> Look(PiIcons.Info, if (row.waits) tr("等你处理", "Needs you") else "", palette.muted)
    }
}
