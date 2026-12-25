package app.pi.studio.agent

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.studio.attention.AttentionKind
import app.pi.studio.attention.AttentionNotifier
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.piHairline
import app.pi.ui.screens.AttentionPill
import app.pi.ui.screens.slimGroupColors
import app.pi.ui.settings.PiSettingsMetrics
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.delay

// The agent in Sessions (openspec agent-beside-search): a round button in the search row, and above it a
// bubble that is there only while he has something to say.

private val FACE = 48.dp
private val STAND = 52.dp
private val FEET = 4.dp
private val TAIL = 7.dp
/** The bubble's tail points at the middle of the button beneath it. */
private val BubbleShape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val r = CornerRadius(18.dp.toPx()); val lower = size.height - TAIL.toPx(); val x = (FACE / 2).toPx(); val half = 8.dp.toPx()
        val box = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, lower, r)) }
        val tail = Path().apply { moveTo(x - half, lower - 1f); lineTo(x, size.height); lineTo(x + half, lower - 1f); close() }
        Outline.Generic(Path.combine(PathOperation.Union, box, tail))
    }
}

/** Why he cannot be reached, or null. */
@Composable
private fun trouble(agent: AgentSummary): String? = when {
    !AgentStore.heard -> tr("连不上电脑", "Can’t reach the Mac")
    agent.link == "signed_out" -> tr("请在电脑上重新登录", "Sign in again on the Mac")
    agent.link == "unreachable" -> tr("连不上 Rakazo", "Can’t reach Rakazo")
    else -> null
}
private fun wish(agent: AgentSummary) = AttentionKind.entries.firstOrNull { it.wire == agent.attention?.kind }?.takeIf { it != AttentionKind.Done }

/** He himself, left of the search field. */
@Composable
internal fun AgentFace(agent: AgentSummary, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    val trouble = trouble(agent); val wish = wish(agent).takeIf { trouble == null }
    val news = trouble == null && (wish != null || agent.unread)
    val state = trouble ?: wish?.let { if (it == AttentionKind.Failed) tr("出错", "Failed") else AttentionNotifier.title(it) } ?: if (news) tr("新消息", "New message") else ""
    val label = tr("打开与${agent.name}的对话", "Open the chat with ${agent.name}")
    Layout(
        modifier = modifier.size(FACE)
            .piClickable(role = Role.Button, haptic = PiHaptic.Click, indication = null, pressedScale = PiMotion.pressScale, onClick = onOpen)
            .semantics { contentDescription = label; if (state.isNotEmpty()) stateDescription = state }.testTag("agent-session"),
        content = {
            Box(Modifier.size(FACE).background(slimGroupColors().activeContainer, CircleShape)
                .border(if (wish != null) 2.dp else 1.dp, if (wish != null) palette.accent else piHairline(), CircleShape))
            AgentCharacter(
                when {
                    trouble != null || agent.mood == "failed" -> AgentPose.Sad
                    agent.mood == "needs_you" -> AgentPose.Ask
                    agent.mood == "working" -> AgentPose.Work
                    agent.unread -> AgentPose.Greet
                    else -> AgentPose.Idle
                },
                scale = 0.6f, disc = false, dimmed = trouble != null, stand = STAND,
            )
            if (news || trouble != null) Box(
                Modifier.size(12.dp).background(MaterialTheme.colorScheme.background, CircleShape).padding(2.dp)
                    .background(if (trouble != null) palette.warning else palette.accent, CircleShape).testTag("agent-unread"),
            )
        },
    ) { parts, _ ->
        val side = FACE.roundToPx()
        val circle = parts[0].measure(Constraints()); val him = parts[1].measure(Constraints()); val dot = parts.getOrNull(2)?.measure(Constraints())
        layout(side, side) {
            circle.place(0, 0)
            // Taller than the circle, so his head is above it. Without artwork the neutral icon sits in its middle.
            him.place((side - him.width) / 2, if (AgentArtwork.sprite == null) (side - him.height) / 2 else side - FEET.roundToPx() - him.height)
            dot?.place(side - dot.width, 0)
        }
    }
}

/** What he says, above the search row. [quiet] while the space is needed for something else. */
@Composable
internal fun AgentBubble(agent: AgentSummary, quiet: Boolean, onOpen: () -> Unit) {
    val now = trouble(agent)
    // The connection is down for a moment whenever the app comes back.
    var lasting by remember { mutableStateOf(false) }
    LaunchedEffect(now != null) { lasting = false; if (now != null) { delay(2_000); lasting = true } }
    val speaks = if (now != null) lasting else wish(agent) != null || agent.unread
    // Keeps its words while it closes.
    var said by remember { mutableStateOf(agent to now) }
    if (speaks && said != agent to now) said = agent to now
    AnimatedVisibility(
        visible = speaks && !quiet,
        enter = expandVertically(PiMotion.tweenStandard()) + fadeIn(PiMotion.tweenQuick()),
        exit = shrinkVertically(PiMotion.tweenQuick()) + fadeOut(PiMotion.tweenFast()),
    ) { Bubble(said.first, said.second, onOpen) }
}

@Composable
private fun Bubble(agent: AgentSummary, trouble: String?, onOpen: () -> Unit) {
    val palette = PiTheme.palette; val scheme = MaterialTheme.colorScheme
    val wish = wish(agent)
    Column(
        Modifier.fillMaxWidth().padding(start = PiSettingsMetrics.pageHorizontal, end = PiSettingsMetrics.pageHorizontal, top = 4.dp, bottom = 10.dp)
            .clip(BubbleShape).background(slimGroupColors().activeContainer).border(1.dp, piHairline(), BubbleShape)
            .piClickable(role = Role.Button, pressedScale = 1f, haptic = PiHaptic.Click, onClick = onOpen)
            .padding(start = 14.dp, end = 14.dp, top = 9.dp, bottom = 9.dp + TAIL).testTag("agent-bubble"),
    ) {
        if (trouble != null) Text(trouble, style = PiType.body, color = palette.warning)
        else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(agent.name, Modifier.weight(1f, fill = false), style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (wish != null) AttentionPill(wish)
                }
                if (agent.at > 0) Text(agentTime(agent.at), style = PiType.label, color = palette.muted, maxLines = 1, softWrap = false)
            }
            Text(agent.attention?.text?.ifBlank { null } ?: agent.preview, style = PiType.body, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
