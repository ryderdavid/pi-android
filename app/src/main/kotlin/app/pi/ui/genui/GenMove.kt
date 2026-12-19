package app.pi.ui.genui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import app.pi.protocol.HookMessage
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiTextAction
import app.pi.ui.theme.PiSpacing
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiTheme

/**
 * The move offer (openspec unify-chat-into-idea-mode D6): in Scratch, Pi suggests continuing this
 * conversation in one of the Mac's projects. One button; it only asks the host to copy the
 * conversation and open the copy ([GenUiHost.moveToProject]). Read-only when the project is not an
 * available workspace or with no live session; outside Scratch it has no button.
 */
@Composable
internal fun GenMoveBlock(block: GenBlock.Move, modifier: Modifier) {
    val palette = PiTheme.palette
    val host = LocalGenUiHost.current
    // Outside Scratch (the conversation already moved, or a history view) the block is just a record.
    val canMove = host.canMove
    val target = if (canMove) host.moveTarget(block.project) else null
    val footer: @Composable RowScope.() -> Unit = {
        if (canMove && target == null) {
            Text(
                tr("这台电脑上没有这个项目", "Not a project on your computer"),
                style = PiType.caption,
                color = palette.muted,
            )
        }
        Spacer(Modifier.weight(1f))
        PiPrimaryButton(
            label = tr("在 ${block.project} 中继续", "Continue in ${block.project}"),
            onClick = { target?.let(host::moveToProject) },
            enabled = target != null && host.canReply,
            compact = true,
            leadingIcon = PiIcons.FolderOpen,
        )
    }
    GenBlockCard(
        glyph = GenGlyphs.Move,
        name = block.title ?: tr("移到项目", "Move to project"),
        meta = block.project,
        modifier = modifier,
        footer = if (canMove) footer else null,
    ) {
        Text(
            block.reason ?: tr("把这段对话复制到项目里继续。原对话保留在 Scratch。", "Copies this conversation into the project and continues there. The original stays in Scratch."),
            style = PiType.body,
            color = palette.text,
        )
    }
}

/** The custom message type of the note a move leaves in the original (`server.ts` move endpoint). */
const val STUDIO_MOVED_TYPE = "studio.moved"

/** "Continued in reader", centred like a separator, with a way to open the copy while live. */
@Composable
internal fun GenMovedNote(item: HookMessage, modifier: Modifier) {
    val palette = PiTheme.palette
    val host = LocalGenUiHost.current
    val details = item.details as? JsonObject
    val workspaceId = (details?.get("workspaceId") as? JsonPrimitive)?.takeIf { it.isString }?.content
    val sessionFile = (details?.get("sessionFile") as? JsonPrimitive)?.takeIf { it.isString }?.content
    val project = workspaceId?.removePrefix("repo:")?.removePrefix("worktree:")
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = PiSpacing.tiny),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PiIcon(PiIcons.FolderOpen, size = PiIconSize.Inline, tint = palette.muted, contentDescription = null)
        Text(
            if (project != null) tr("已在 $project 中继续", "Continued in $project") else item.markdown,
            style = PiType.caption,
            color = palette.muted,
        )
        if (workspaceId != null && sessionFile != null && host.canReply) {
            PiTextAction(tr("打开", "Open"), { host.openMovedCopy(workspaceId, sessionFile) })
        }
    }
}
