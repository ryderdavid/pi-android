package app.pi.studio.agent

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.studio.attention.AttentionKind
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.render.PiMarkdownText
import app.pi.ui.screens.AttentionPill
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

// Work that he handed to a specialist, as his chat shows it (openspec assistant-crew D8).

/** What a specialist does while its work stands like this. */
internal fun crewPose(state: String): AgentPose = when (state) {
    "running" -> AgentPose.Work
    "needs_owner" -> AgentPose.Ask
    "failed" -> AgentPose.Sad
    // Only where the picture says that it is done; elsewhere somebody who is finished simply stands there.
    "done" -> AgentPose.Done
    else -> AgentPose.Idle
}
/** How it stands, in words, or null where a mark says it. */
internal fun crewWords(state: String, activity: String?): String = when (state) {
    "running" -> AgentRules.activity(activity)
    "needs_owner" -> tr("需要你", "Needs you")
    "failed" -> tr("没有完成", "Didn’t finish")
    "stopped" -> tr("已停止", "Stopped")
    else -> tr("已完成", "Finished")
}

/** In a row: as in his header, only smaller. The place is as wide as the circle, and as high as from its top to the feet. */
/** How tall somebody stands: in a list, in the row of the team, and where a character is chosen. */
internal object FigureSize { val Line = 34.dp; /** Under his message, where a row is as high as what can be pressed. */ val Job = 42.dp; val Row = 44.dp; val Team = 58.dp; val Choice = 84.dp }
private val FIGURE = FigureSize.Row
private val PLACE_WIDTH = 42.dp
private val PLACE_HEIGHT = 50.dp

/** [tall]: how tall it stands. Its place grows with it. */
@Composable
internal fun Figure(who: String?, state: String, moves: Boolean, tall: Dp = FIGURE, /** With the circle behind it. */ disc: Boolean = true) = Box(Modifier.size(PLACE_WIDTH * (tall / FIGURE), PLACE_HEIGHT * (tall / FIGURE))) {
    // The picture has empty margins and is larger than its place. Without this it would be squeezed into it.
    AgentCharacter(crewPose(state), Modifier.wrapContentSize(Alignment.BottomCenter, unbounded = true), scale = 0.65f * (tall / FIGURE), disc = disc, stand = tall, who = who, still = !moves)
}
/** How far a figure without its circle goes up, so that its body stands in the middle of its place. */
internal fun Modifier.bodyInTheMiddle(tall: Dp) = offset(y = -(PLACE_HEIGHT * (tall / FIGURE) - tall) / 2)

/** From his message down to whoever has the work. */
@Composable
private fun AgentElbow(modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.outline
    Canvas(modifier) {
        val width = 1.5.dp.toPx(); val x = width / 2; val y = size.height; val bend = minOf(size.width - x, y)
        val path = Path().apply { moveTo(x, 0f); lineTo(x, y - bend); quadraticTo(x, y - x, x + bend, y - x) }
        drawPath(path, line, style = Stroke(width, cap = StrokeCap.Round))
    }
}

/**
 * Under his message: who has the work, what it is and how it stands. Above a result that came back: from whom it is.
 * The state comes from the newest list, because a row may be older than what has happened since.
 */
@Composable
internal fun CrewRow(block: AgentBlock, onOpen: (String) -> Unit) {
    val crew = AgentStore.crew
    val thread = crew.thread(block.id)
    val state = thread?.state ?: block.state
    val who = crew.member(block.who)
    val name = who?.name ?: tr("专员", "Specialist")
    val palette = PiTheme.palette; val scheme = MaterialTheme.colorScheme
    val said = if (block.report) tr("$name 的回报：${block.label}", "From $name: ${block.label}")
        else "$name: ${block.label}, " + crewWords(state, thread?.activity)
    if (block.quiet) return Row(
        Modifier.clip(PiShapes.cardInner).piClickable(role = Role.Button, haptic = PiHaptic.Click, onClickLabel = tr("打开对话", "Open the conversation")) { onOpen(block.id) }
            .heightIn(min = PiSpacing.tapTarget).padding(horizontal = PiSpacing.pageHorizontal).testTag("crew-row:" + block.id).clearAndSetSemantics { contentDescription = said },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.small),
    ) {
        Text(tr("$name 已回报：${block.label}", "$name reported back: ${block.label}"), Modifier.weight(1f, fill = false), style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(PiIcons.ChevronRight, null, Modifier.size(14.dp), tint = palette.muted)
    }
    Row(
        Modifier.fillMaxWidth().padding(start = if (block.report) 0.dp else PiSpacing.pageHorizontal), verticalAlignment = Alignment.Top,
    ) {
        if (!block.report) AgentElbow(Modifier.size(12.dp, 28.dp))
        Row(
            Modifier.weight(1f, fill = false).clip(PiShapes.cardInner)
                .piClickable(role = Role.Button, haptic = PiHaptic.Click, onClickLabel = tr("打开对话", "Open the conversation")) { onOpen(block.id) }
                .heightIn(min = PiSpacing.tapTarget).padding(end = PiSpacing.inner)
                .testTag("crew-row:" + block.id).clearAndSetSemantics { contentDescription = said },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
        ) {
            Figure(block.who, if (block.report) "finished" else if (state == "finished") "done" else state, moves = !block.report && state == "running", tall = if (block.report) FigureSize.Row else FigureSize.Job)
            if (block.report) {
                Text(name, style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = scheme.onSurface, maxLines = 1, softWrap = false)
                Text(block.label, Modifier.weight(1f, fill = false), style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else Column(Modifier.weight(1f, fill = false)) {
                    Text(block.label, style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (state == "running") name + " · " + crewWords(state, thread?.activity) else name, Modifier.testTag("crew-state"), style = PiType.caption,
                        color = if (state == "running") palette.accent else palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!block.report) CrewMark(state)
        }
    }
}

/**
 * A coding session he opened, under his message: a delegation like any other (openspec quiet-coding-handoffs D1). How it
 * stands comes from the list in Coding, so an old line is never wrong. One that is not listed any more has no mark.
 */
@Composable
internal fun CodingLine(message: AgentMessage, block: AgentBlock) {
    val row = StudioCoding.rows.firstOrNull { it.id == block.id && block.id.isNotEmpty() }
    val title = row?.name?.ifBlank { null } ?: block.label
    val coding = tr("编程", "Coding")
    val working = row?.status == "working"
    val words = when {
        row == null -> coding
        working -> "$coding · " + tr("进行中", "Working")
        else -> coding
    }
    val state = when { row == null || working -> "running"; row.status == "stopped" -> if (row.waits) "failed" else "stopped"; row.waits -> "needs_owner"; else -> "finished" }
    val palette = PiTheme.palette
    Row(Modifier.fillMaxWidth().padding(start = PiSpacing.pageHorizontal), verticalAlignment = Alignment.Top) {
        AgentElbow(Modifier.size(12.dp, 28.dp))
        Row(
            Modifier.weight(1f, fill = false).clip(PiShapes.cardInner)
                .piClickable(enabled = block.sessionFile.isNotBlank(), role = Role.Button, haptic = PiHaptic.Click, onClickLabel = tr("打开会话", "Open the session")) {
                    StudioPlaces.show(StudioPlace(StudioPlaces.SESSION, title, block.workspaceId, block.sessionFile))
                }
                .heightIn(min = PiSpacing.tapTarget).padding(end = PiSpacing.inner)
                .testTag("agent-session").clearAndSetSemantics { contentDescription = "$title, $words" + if (row != null && !working) ", " + crewWords(state, null) else "" },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
        ) {
            Box(Modifier.size(PiSpacing.composerSendSize).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                Icon(PiIcons.Pi, null, Modifier.size(22.dp), tint = palette.accent)
            }
            Column(Modifier.weight(1f, fill = false)) {
                Text(title, style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(words, Modifier.testTag("coding-line-state"), style = PiType.caption, color = if (working) palette.accent else palette.muted, maxLines = 1)
            }
            if (row != null && !working) CrewMark(state)
        }
    }
}

/** How it stands, as a mark at the end of a row. While it works its character says so. */
@Composable
private fun CrewMark(state: String) = when (state) {
    "needs_owner" -> AttentionPill(AttentionKind.Answer)
    "failed" -> AttentionPill(AttentionKind.Failed)
    "finished" -> Icon(PiIcons.Check, null, Modifier.size(18.dp), tint = PiTheme.palette.success)
    "stopped" -> Text(crewWords(state, null), style = PiType.caption, color = PiTheme.palette.muted)
    else -> Unit
}

/** What he wrote to the specialist. Folded, because the owner has said most of it himself. */
@Composable
internal fun BriefCard(text: String) {
    var open by rememberSaveable { mutableStateOf(false) }
    val lines = remember(text) { text.lines().dropWhile { it.isBlank() } }
    // The first line is for the specialist: "Work from ...".
    val body = remember(lines) { lines.drop(1).joinToString("\n").trim() }
    // The first thing after the title is what is wanted.
    val short = remember(body) { body.split("\n\n").filter { it.isNotBlank() && !it.startsWith("# ") }.firstOrNull().orEmpty().replace('\n', ' ') }
    val captain = AgentStore.summary?.name ?: AgentStore.view?.name.orEmpty()
    Box(Modifier.fillMaxWidth(0.88f)) {
        Column(
            Modifier.fillMaxWidth().bubble().piClickable(role = Role.Button, haptic = PiHaptic.Tick, onClickLabel = if (open) tr("收起", "Fold") else tr("展开", "Unfold")) { open = !open }
                .padding(horizontal = PiSpacing.pageHorizontal, vertical = PiSpacing.inner).testTag("crew-brief"),
            verticalArrangement = Arrangement.spacedBy(PiSpacing.small),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.gutter)) {
                Text(tr("$captain 交代的事", "What $captain asked for"), Modifier.weight(1f), style = PiType.caption, color = PiTheme.palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(if (open) PiIcons.ChevronUp else PiIcons.ChevronDown, null, Modifier.size(16.dp), tint = PiTheme.palette.muted)
            }
            if (open) PiMarkdownText(body) else Text(short, style = PiType.body, color = MaterialTheme.colorScheme.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** On his page: the newest side conversations, and everybody (openspec assistant-crew). */
@Composable
internal fun CrewOnPage(onOpen: (String) -> Unit, /** The way to his team, where it can be changed. */ onTeam: (() -> Unit)? = null) {
    val crew = AgentStore.crew
    var all by rememberSaveable { mutableStateOf(false) }
    val now = crew.threads.filter { it.state == "running" || it.state == "needs_owner" }
    Column(Modifier.testTag("crew-page")) {
        for (thread in (now + (crew.threads - now.toSet())).take(maxOf(3, now.size))) CrewThreadRow(thread) { onOpen(thread.id) }
        Row(
            Modifier.fillMaxWidth().clip(PiShapes.cardInner).piClickable(role = Role.Button, haptic = PiHaptic.Click) { onTeam?.invoke() ?: run { all = true } }
                .heightIn(min = PiSpacing.tapTarget).padding(horizontal = PiSpacing.gutter, vertical = PiSpacing.small).testTag("crew-all"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.pageHorizontal),
        ) {
            Icon(PiIcons.Users, null, Modifier.size(21.dp), tint = PiTheme.palette.muted)
            Text(tr("他的团队", "His crew"), Modifier.weight(1f), style = PiType.prose, color = MaterialTheme.colorScheme.onSurface)
            Text(crew.members.size.toString(), style = PiType.body, color = PiTheme.palette.muted)
        }
    }
    if (all) DetailSheet(tr("他的团队", "His crew"), listOf(0), "", { all = false }) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
            for (m in crew.members) Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("crew-member:" + m.id), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
                Figure(m.id, "finished", moves = false)
                Column(Modifier.weight(1f)) {
                    Text(m.name, style = PiType.rowTitle, color = MaterialTheme.colorScheme.onSurface)
                    Text(m.role, style = PiType.caption, color = PiTheme.palette.muted)
                }
            }
            if (crew.threads.isNotEmpty()) Text(tr("对话", "Conversations"), Modifier.padding(top = PiSpacing.inner), style = PiType.sectionTitle, color = MaterialTheme.colorScheme.onSurface)
            for (thread in crew.threads) CrewThreadRow(thread) { all = false; onOpen(thread.id) }
        }
    }
}

@Composable
internal fun CrewThreadRow(thread: CrewThread, /** It leads somewhere, which its place does not say by itself. */ arrow: Boolean = false, onClick: () -> Unit) {
    val name = AgentStore.crew.member(thread.who)?.name ?: tr("专员", "Specialist")
    val words = if (thread.state == "running") crewWords(thread.state, thread.activity) else agentTime(thread.at)
    Row(
        Modifier.fillMaxWidth().clip(PiShapes.cardInner).piClickable(role = Role.Button, haptic = PiHaptic.Click, onClick = onClick)
            .heightIn(min = 52.dp).padding(horizontal = 0.dp, vertical = PiSpacing.small).testTag("crew-thread:" + thread.id)
            .semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.gutter),
    ) {
        Figure(thread.who, thread.state, moves = thread.state == "running")
        Column(Modifier.weight(1f)) {
            // As under his message in the chat: what goes on now has the accent colour.
            Text(thread.title, style = PiType.topBarTitle, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$name · $words", Modifier.testTag("crew-thread-words"), style = PiType.caption, color = if (thread.state == "running") PiTheme.palette.accent else PiTheme.palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        CrewMark(thread.state)
        if (arrow) PiIcon(PiIcons.ChevronRight, size = PiIconSize.Inline, tint = PiTheme.palette.muted, contentDescription = null)
    }
}
