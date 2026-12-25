package app.pi.studio.agent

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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.studio.attention.AttentionKind
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiType
import app.pi.ui.components.piBottomDock
import app.pi.ui.components.piClickable
import app.pi.ui.screens.AttentionPill
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.delay

/** How far the list runs beneath the dock, so that it shows behind the round corners. */
internal val AGENT_DOCK_OVERLAP = 24.dp
private val DockShape = RoundedCornerShape(topStart = AGENT_DOCK_OVERLAP, topEnd = AGENT_DOCK_OVERLAP)
private val ROW = 74.dp
private val STAND = 84.dp
private val PEEP = 10.dp

/**
 * The agent at the bottom of Sessions (openspec sessions-controls-on-top): who he is, what he last said or is
 * doing, and whether he wants something. Anywhere on it opens his chat. It covers the last [AGENT_DOCK_OVERLAP]
 * of what is above it and reaches [bottomInset] below his feet.
 */
@Composable
internal fun AgentDock(agent: AgentSummary, bottomInset: Dp, onOpen: () -> Unit) {
    val palette = PiTheme.palette; val scheme = MaterialTheme.colorScheme
    val down = when {
        !AgentStore.heard -> tr("连不上电脑", "Can’t reach the Mac")
        agent.link == "signed_out" -> tr("请在电脑上重新登录", "Sign in again on the Mac")
        agent.link == "unreachable" -> tr("连不上 Rakazo", "Can’t reach Rakazo")
        else -> null
    }
    // The connection is down for a moment whenever the app comes back.
    var lasting by remember { mutableStateOf(false) }
    LaunchedEffect(down != null) { lasting = false; if (down != null) { delay(2_000); lasting = true } }
    val trouble = down.takeIf { lasting }
    val wish = AttentionKind.entries.firstOrNull { it.wire == agent.attention?.kind }?.takeIf { it != AttentionKind.Done && trouble == null }
    val working = agent.mood == "working" && trouble == null && wish == null
    // What he is doing is only in the live view.
    if (working) DisposableEffect(Unit) { AgentStore.enter(); onDispose { AgentStore.leave() } }
    val said = trouble ?: if (working) AgentRules.activity(AgentStore.view?.activity)
        else agent.attention?.text?.ifBlank { null } ?: agent.preview.ifBlank { tr("还没有消息", "No messages yet") }

    Layout(
        modifier = Modifier
            .layout { measurable, constraints ->
                val placed = measurable.measure(constraints)
                val over = AGENT_DOCK_OVERLAP.roundToPx()
                layout(placed.width, (placed.height - over).coerceAtLeast(0)) { placed.place(0, -over) }
            }
            .fillMaxWidth().piBottomDock(AGENT_DOCK_OVERLAP),
        content = {
            Row(
                Modifier.fillMaxWidth().clip(DockShape).piClickable(role = Role.Button, pressedScale = 1f, haptic = PiHaptic.Click, onClick = onOpen)
                    .padding(bottom = bottomInset).heightIn(min = ROW).padding(start = 84.dp, end = 16.dp, top = 8.dp, bottom = 8.dp).testTag("agent-session"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(agent.name, Modifier.weight(1f, fill = false), style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (wish != null) AttentionPill(wish)
                            else if (agent.unread && trouble == null) {
                                val new = tr("新消息", "New message")
                                Box(Modifier.size(7.dp).clip(CircleShape).background(palette.accent).semantics { contentDescription = new }.testTag("agent-unread"))
                            }
                        }
                        if (working) Text(tr("现在", "now"), style = PiType.label, color = palette.accent, maxLines = 1)
                        else if (agent.at > 0 && trouble == null) Text(agentTime(agent.at), style = PiType.label, color = palette.muted, maxLines = 1, softWrap = false)
                    }
                    Text(said, Modifier.testTag("agent-said"), style = PiType.body, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = if (trouble != null) palette.warning else if (wish != null || working || agent.unread) scheme.onSurface else palette.muted)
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
                scale = 0.9f, disc = false, dimmed = trouble != null, stand = STAND,
            )
        },
    ) { (row, him), constraints ->
        val strip = row.measure(constraints)
        val body = him.measure(Constraints())
        val ground = strip.height - bottomInset.roundToPx()
        layout(strip.width, strip.height) {
            strip.place(0, 0)
            // Over the row, so that he may be taller. With large text he grows to stay above its edge.
            val grown = ((ground + PEEP.toPx()) / STAND.toPx()).coerceAtLeast(1f)
            body.placeWithLayer(44.dp.roundToPx() - body.width / 2, ground - body.height) {
                transformOrigin = TransformOrigin(0.5f, 1f); scaleX = grown; scaleY = grown
            }
        }
    }
}
