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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.studio.attention.AttentionKind
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiType
import app.pi.ui.components.PiDepth
import app.pi.ui.components.piInteractiveSurface
import app.pi.ui.screens.AttentionPill
import app.pi.ui.settings.PiSettingsMetrics
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiTheme

/** The agent above every session: who he is, what he last said, and whether he wants something. */
@Composable
internal fun AgentSessionRow(agent: AgentSummary, onOpen: () -> Unit) {
    val palette = PiTheme.palette; val scheme = MaterialTheme.colorScheme
    val wish = AttentionKind.entries.firstOrNull { it.wire == agent.attention?.kind }
    val trouble = when {
        !AgentStore.heard -> tr("连不上电脑", "Can’t reach the Mac")
        agent.link == "signed_out" -> tr("请在电脑上重新登录", "Sign in again on the Mac")
        agent.link == "unreachable" -> tr("连不上 Rakazo", "Can’t reach Rakazo")
        else -> null
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PiSettingsMetrics.pageHorizontal).padding(top = 2.dp, bottom = 8.dp)
            .piInteractiveSurface(depth = PiDepth.Flat, shape = PiShapes.card, containerColor = scheme.surfaceContainerLow,
                role = Role.Button, haptic = PiHaptic.Click, onClick = onOpen)
            .heightIn(min = 72.dp).padding(horizontal = 12.dp, vertical = 8.dp).testTag("agent-session"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AgentCharacter(
            when {
                trouble != null || agent.mood == "failed" -> AgentPose.Sad
                agent.mood == "needs_you" -> AgentPose.Ask
                agent.mood == "working" -> AgentPose.Work
                else -> AgentPose.Idle
            },
            scale = 0.8f, disc = false, dimmed = trouble != null,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(agent.name, Modifier.weight(1f, fill = false), style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (wish != null) AttentionPill(wish)
                else if (agent.unread) Box(Modifier.size(8.dp).clip(CircleShape).background(palette.accent).testTag("agent-unread"))
            }
            Text(trouble ?: agent.attention?.text?.ifBlank { null } ?: agent.preview.ifBlank { tr("还没有消息", "No messages yet") }, style = PiType.body,
                color = if (trouble != null) palette.warning else palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (agent.at > 0) Text(agentTime(agent.at), style = PiType.label, color = palette.muted, maxLines = 1)
    }
}
