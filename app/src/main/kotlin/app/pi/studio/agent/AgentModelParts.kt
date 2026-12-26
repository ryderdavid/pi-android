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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiDivider
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiSwitchRow
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

// What he thinks with, in the message box (openspec agent-mail-and-model): a mark while everything stays on the
// Mac, a line that names a cloud model, and the picker that takes the keyboard's place.

/** The mark in the message box. It is only there while messages stay on the Mac. */
@Composable
internal fun AgentModelMark(open: Boolean, onClick: () -> Unit) {
    val palette = PiTheme.palette
    Box(
        Modifier.size(PiSpacing.composerSendSize).clip(CircleShape).background(if (open) palette.accent.copy(alpha = 0.2f) else Color.Transparent)
            .piClickable(role = Role.Button, haptic = PiHaptic.Tick, pressedScale = PiMotion.pressScale, onClick = onClick)
            .semantics { contentDescription = tr("在这台 Mac 上思考。更改", "Thinks on this Mac. Change") }.testTag("agent-model-mark"),
        contentAlignment = Alignment.Center,
    ) { PiIcon(PiIcons.Laptop, size = PiIconSize.Tile, tint = if (open) palette.accent else palette.muted) }
}

/** Names the cloud model on top of the message box. [onBack] is null while a reply is being written with it. */
@Composable
internal fun AgentCloudLine(line: AgentRules.CloudLine, onOpen: (() -> Unit)?, onBack: (() -> Unit)?) {
    val palette = PiTheme.palette
    val rest = when (line.kind) {
        AgentRules.CloudLine.Kind.Next, AgentRules.CloudLine.Kind.Sending -> tr("用于这次回复", "for this reply")
        AgentRules.CloudLine.Kind.Answering -> tr("正在回答", "is answering")
        AgentRules.CloudLine.Kind.Stays -> tr("一直使用中", "stays on")
        AgentRules.CloudLine.Kind.Missed -> tr("没有用上：他已经在写回复了", "wasn’t used, he was already writing")
    }
    Column(Modifier.testTag("agent-cloud-line").semantics { liveRegion = LiveRegionMode.Polite }) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 16.dp, end = PiSpacing.small), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).then(if (onOpen == null) Modifier else Modifier.piClickable(role = Role.Button, haptic = PiHaptic.Tick, onClickLabel = tr("选择模型", "Choose a model"), onClick = onOpen)).padding(vertical = PiSpacing.inline),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
            ) {
                if (line.kind == AgentRules.CloudLine.Kind.Missed) PiIcon(PiIcons.Laptop, size = PiIconSize.Inline, tint = palette.muted, contentDescription = tr("在这台 Mac 上", "On this Mac"))
                else PiIcon(PiIcons.Cloud, size = PiIconSize.Inline, tint = palette.accent, contentDescription = tr("云端", "In the cloud"))
                Text(buildAnnotatedString { withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)) { append(line.name) }; append(" $rest") },
                    style = PiType.caption, color = palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (onBack != null) PiTextAction(tr("回到这台 Mac", "Back to this Mac"), onBack, Modifier.testTag("agent-back-to-mac"))
        }
        PiDivider()
    }
}

/**
 * The choice itself. A tap on a cloud model is for one reply, unless the switch says to stay.
 * [busy]: he is writing a reply, which a message now would join, whatever is chosen here.
 */
@Composable
internal fun AgentModelPicker(model: AgentModel, chosen: String?, busy: Boolean, failed: Boolean, onOnce: (String?) -> Unit, onStay: (String?) -> Unit, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    val stays = model.now != null && !model.once
    var stay by rememberSaveable(stays) { mutableStateOf(stays) }
    val current = chosen ?: model.now?.id
    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).testTag("agent-model-picker")) {
        PiDivider()
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = PiSpacing.composerPageMargin, vertical = PiSpacing.inline)) {
            Column(Modifier.selectableGroup()) {
                ModelRow(PiIcons.Laptop, tr("这台 Mac", "This Mac"), tr("${model.here}。你写的内容留在这里", "${model.here}. What you write stays here"), current == null, !busy || stays, "here") { if (stays) onStay(null) else onOnce(null) }
                for (c in model.choices) ModelRow(PiIcons.Cloud, c.name, if (stay) c.by else tr("${c.by}，只用于一次回复", "${c.by}, for one reply"), current == c.id, !busy, c.id) { if (stay) onStay(c.id) else onOnce(c.id) }
            }
            if (model.choices.isNotEmpty()) PiSwitchRow(tr("留在云端，直到我切换回来", "Stay in the cloud until I switch back"), null, stay, { stay = it }, Modifier.testTag("agent-model-stay"), enabled = !busy)
            Text(
                when {
                    failed -> tr("没有更改。请检查连接后重试。", "Nothing was changed. Check the connection and try again.")
                    busy -> tr("他正在工作。现在发送的消息会并入他正在写的回复。", "He’s working. A message now joins the reply he’s writing.")
                    model.choices.isEmpty() -> tr("Rakazo 中没有连接云端账户。", "No cloud account is connected in Rakazo.")
                    else -> tr("使用云端时，你的消息、他的笔记以及他为回复而读的邮件都会离开这台 Mac。", "In the cloud, your messages, his notes and any mail he reads for the reply leave this Mac.")
                },
                Modifier.padding(horizontal = 14.dp).padding(bottom = PiSpacing.small).testTag("agent-model-note"), style = PiType.caption, color = if (failed) palette.warning else palette.muted,
            )
        }
    }
}

@Composable
private fun ModelRow(icon: ImageVector, title: String, detail: String, selected: Boolean, enabled: Boolean, tag: String, onClick: () -> Unit) {
    val palette = PiTheme.palette
    Row(
        Modifier.fillMaxWidth().clip(PiShapes.cardInner).background(if (selected) palette.accent.copy(alpha = 0.17f) else Color.Transparent)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick).heightIn(min = 54.dp).alpha(if (enabled || selected) 1f else 0.45f)
            .padding(horizontal = 14.dp, vertical = 7.dp).testTag("agent-model:$tag"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding),
    ) {
        PiIcon(icon, size = PiIconSize.Tile, tint = if (selected) palette.accent else palette.muted)
        Column(Modifier.weight(1f)) {
            Text(title, style = PiType.rowTitle, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = PiType.caption, color = palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (selected) PiIcon(PiIcons.Check, size = PiIconSize.Tile, tint = palette.accent)
    }
}
