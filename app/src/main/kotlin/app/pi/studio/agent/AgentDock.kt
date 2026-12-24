package app.pi.studio.agent

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pi.i18n.tr
import app.pi.studio.attention.AttentionKind
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.screens.AttentionPill
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/** How far the list runs beneath the dock, so that it shows behind the round corners. */
internal val AGENT_DOCK_OVERLAP = 24.dp
private val DockShape = RoundedCornerShape(topStart = AGENT_DOCK_OVERLAP, topEnd = AGENT_DOCK_OVERLAP)
private val STAND = 76.dp
private val PEEP = 8.dp

/**
 * The bottom of Sessions while an agent is configured (openspec agent-in-sessions-dock): one raised surface with
 * the agent on top and the list's own [controls] beneath him. It covers the last [AGENT_DOCK_OVERLAP] of the list.
 */
@Composable
internal fun AgentDock(agent: AgentSummary, showAgent: Boolean, onOpen: () -> Unit, controls: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dark = PiTheme.isDark
    val line = scheme.outlineVariant.copy(alpha = if (dark) 0.42f else 0.62f)
    Column(
        Modifier
            .layout { measurable, constraints ->
                val placed = measurable.measure(constraints)
                val over = AGENT_DOCK_OVERLAP.roundToPx()
                layout(placed.width, (placed.height - over).coerceAtLeast(0)) { placed.place(0, -over) }
            }
            .fillMaxWidth()
            .dropShadow(DockShape, Shadow(radius = 24.dp, color = Color.Black.copy(alpha = if (dark) 0.34f else 0.09f), offset = DpOffset(0.dp, (-6).dp)))
            .background(scheme.surfaceContainerHigh, DockShape)
            .drawBehind {
                // Only the upper edge is drawn; the other sides are the screen's.
                val sw = PiSpacing.hairlineThin.toPx().coerceAtLeast(1f)
                val r = AGENT_DOCK_OVERLAP.toPx()
                clipRect(bottom = r) {
                    drawRoundRect(line, Offset(0f, sw / 2), Size(size.width, size.height + 2 * r), CornerRadius(r), Stroke(sw))
                }
            }
            .testTag("agent-dock"),
    ) {
        AnimatedVisibility(
            visible = showAgent,
            // Unclipped: his head is above the row.
            enter = expandVertically(PiMotion.tweenStandard(), clip = false) + fadeIn(PiMotion.tweenQuick()),
            exit = shrinkVertically(PiMotion.tweenQuick(), clip = false) + fadeOut(PiMotion.tweenFast()),
        ) { AgentStrip(agent, line, onOpen) }
        controls()
    }
}

/** Who he is, what he last said, and whether he wants something. Anywhere on it opens his chat. */
@Composable
private fun AgentStrip(agent: AgentSummary, line: Color, onOpen: () -> Unit) {
    val palette = PiTheme.palette; val scheme = MaterialTheme.colorScheme
    val wish = AttentionKind.entries.firstOrNull { it.wire == agent.attention?.kind }?.takeIf { it != AttentionKind.Done }
    val trouble = when {
        !AgentStore.heard -> tr("连不上电脑", "Can’t reach the Mac")
        agent.link == "signed_out" -> tr("请在电脑上重新登录", "Sign in again on the Mac")
        agent.link == "unreachable" -> tr("连不上 Rakazo", "Can’t reach Rakazo")
        else -> null
    }
    val lines = if (wish != null && trouble == null) 2 else 1
    val name = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
    val said = PiType.body.copy(lineHeight = 18.sp)
    Layout(content = {
        Row(
            Modifier.fillMaxWidth().clip(DockShape)
                .piClickable(role = Role.Button, pressedScale = 1f, haptic = PiHaptic.Click, onClick = onOpen)
                .drawBehind {
                    val sw = PiSpacing.hairlineThin.toPx().coerceAtLeast(1f)
                    drawLine(line, Offset(0f, size.height - sw / 2), Offset(size.width, size.height - sw / 2), sw)
                }
                .heightIn(min = if (lines == 2) 68.dp else 60.dp).padding(start = 76.dp, end = 16.dp, top = 6.dp, bottom = 6.dp).testTag("agent-session"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(agent.name, Modifier.weight(1f, fill = false), style = name, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        // Out of reach he cannot be answered, so nothing is asked for.
                        if (trouble != null) Unit
                        else if (wish != null) AttentionPill(wish)
                        else if (agent.unread) {
                            val new = tr("新消息", "New message")
                            Box(Modifier.size(7.dp).clip(CircleShape).background(palette.accent).semantics { contentDescription = new }.testTag("agent-unread"))
                        }
                    }
                    if (agent.at > 0 && trouble == null) Text(agentTime(agent.at), style = PiType.label, color = palette.muted, maxLines = 1, softWrap = false)
                }
                Text(
                    trouble ?: agent.attention?.text?.ifBlank { null } ?: agent.preview.ifBlank { tr("还没有消息", "No messages yet") },
                    style = said, maxLines = lines, overflow = TextOverflow.Ellipsis,
                    color = if (trouble != null) palette.warning else if (wish != null || agent.unread) scheme.onSurface else palette.muted,
                )
            }
        }
        AgentCharacter(
            when {
                trouble != null || agent.mood == "failed" -> AgentPose.Sad
                agent.mood == "needs_you" -> AgentPose.Ask
                agent.mood == "working" -> AgentPose.Work
                agent.unread -> AgentPose.Greet
                else -> AgentPose.Idle
            },
            scale = 0.8f, disc = false, dimmed = trouble != null, stand = STAND,
        )
    }) { (row, him), constraints ->
        val strip = row.measure(constraints)
        val body = him.measure(Constraints())
        layout(strip.width, strip.height) {
            strip.place(0, 0)
            // Over the row, on its lower line. When large text makes the row tall, he grows to stay above its edge.
            val grown = ((strip.height + PEEP.toPx()) / STAND.toPx()).coerceAtLeast(1f)
            body.placeWithLayer(40.dp.roundToPx() - body.width / 2, strip.height - body.height) {
                transformOrigin = TransformOrigin(0.5f, 1f); scaleX = grown; scaleY = grown
            }
        }
    }
}
