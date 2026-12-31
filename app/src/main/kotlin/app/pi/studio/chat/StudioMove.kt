package app.pi.studio.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import app.pi.i18n.tr
import app.pi.protocol.Notice
import app.pi.remote.RemoteTailscaleTransport
import app.pi.remote.StudioHttpException
import app.pi.remote.Workspace
import app.pi.studio.FolderPinButton
import app.pi.studio.PinnedFolderHeader
import app.pi.studio.PinnedFoldersStore
import app.pi.studio.SCRATCH_WORKSPACE
import app.pi.studio.projectLabel
import app.pi.studio.resolvePinnedFolders
import app.pi.ui.PiSessionViewModel
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiCardGroupRow
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiSearchField
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Moving a Scratch conversation into a project (openspec unify-chat-into-idea-mode D6). The daemon
 * copies the conversation into the project (`POST /sessions/:id/move`) and the phone opens the copy
 * there through the ordinary open-in-its-own-workspace path. The original stays in Scratch.
 */
internal fun PiSessionViewModel.moveStudioConversation(workspaceId: String) {
    val transport = studioTransport()
    if (transport == null || transport.workspace != SCRATCH_WORKSPACE || workspaceId == SCRATCH_WORKSPACE) return
    val warn = { text: String -> pushNotice(text, Notice.Tone.Warning) }
    if (isTurnRunning()) {
        pushNotice(tr("请等 Pi 结束这一轮后再移动。", "Wait for Pi to finish this turn, then move it."), Notice.Tone.Info)
        return
    }
    viewModelScope.launch {
        val moved = withContext(Dispatchers.IO) { runCatching { transport.api.move(transport.sessionId, workspaceId) } }
        val file = moved.getOrNull()
        if (file == null) {
            when ((moved.exceptionOrNull() as? StudioHttpException)?.status) {
                409 -> warn(tr("Pi 还在回答。请等这一轮结束后再移动。", "Pi is still answering. Wait for the turn to finish, then move it."))
                422 -> warn(tr("还没有可以移动的对话：先发一条消息。", "There is nothing to move yet: send a message first."))
                404 -> warn(tr("请先更新电脑上的 Pi Studio，再移动对话。", "Update Pi Studio on your computer to move conversations."))
                else -> warn(tr("无法移动这段对话。", "Couldn’t move this conversation."))
            }
            return@launch
        }
        android.util.Log.i("PiStudio", "moved conversation to a project")
        // From Research it goes on in Coding, and the question stays where it is.
        if (place == app.pi.di.SessionPlace.Research) app.pi.studio.research.ResearchStore.continued = workspaceId to file else openStudioConversation(workspaceId, null, file)
    }
}

/** The Mac's projects a move may target, by the names Pi uses for them. */
internal class StudioMoveTargets(workspaces: List<Workspace>) {
    private val projects = workspaces.filter { it.id != SCRATCH_WORKSPACE }
    private val byName = projects.associateBy { it.name.lowercase() } + projects.associateBy { projectLabel(it.id).lowercase() }

    /** The workspace id for a project Pi named, or null when it is not an available project. */
    fun workspaceFor(project: String): String? {
        val key = project.trim().removePrefix("repo:").lowercase()
        return byName[key]?.id
    }

    val all: List<Workspace> get() = projects
}

/** Loads the move targets while the conversation is in Scratch; null elsewhere or until loaded. */
@Composable
internal fun rememberMoveTargets(transport: RemoteTailscaleTransport?): StudioMoveTargets? {
    val scratch = transport?.takeIf { it.workspace == SCRATCH_WORKSPACE }
    val targets by produceState<StudioMoveTargets?>(null, scratch) {
        value = scratch?.let { link ->
            withContext(Dispatchers.IO) { runCatching { StudioMoveTargets(link.api.workspaces()) }.getOrNull() }
        }
    }
    return targets
}

/** Opened from "Move to project" in the ⋯ sheet. */
internal object StudioMoveRequests {
    val open = MutableStateFlow(false)
    fun open() { open.value = true }
}

/** The project picker for "Move to project". */
@Composable
internal fun StudioMoveSheet(session: PiSessionViewModel, targets: StudioMoveTargets?, onDismiss: () -> Unit) {
    val palette = PiTheme.palette
    val context = LocalContext.current
    LaunchedEffect(context) { PinnedFoldersStore.ensureLoaded(context) }
    val pinnedKeys = PinnedFoldersStore.keys
    val pinnedSet = remember(pinnedKeys) { pinnedKeys.toSet() }
    var filter by remember { mutableStateOf("") }
    PiSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PiSpacing.pageHorizontal)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding),
        ) {
            val researches = session.place == app.pi.di.SessionPlace.Research
            Text(if (researches) tr("在编程中继续", "Continue in Coding") else tr("移到项目", "Move to project"), style = PiType.title, color = palette.text)
            Text(
                if (researches) tr("把这段对话复制到所选项目里，在那里继续。原问题保留在研究中。", "Copies this conversation into the project you pick and continues it there. The question stays in Research.")
                else tr("把这段对话复制到所选项目里，在那里继续。原对话保留在 Scratch。",
                    "Copies this conversation into the project you pick and continues it there. The original stays in Scratch."),
                style = PiType.caption,
                color = palette.muted,
            )
            if (targets == null) {
                PiSpinner()
                return@Column
            }
            PiSearchField(filter, { filter = it }, tr("查找项目", "Find a project"), Modifier.fillMaxWidth())
            val matches = targets.all.filter { it.name.contains(filter, ignoreCase = true) }
            val pinnedMatches = remember(pinnedKeys, matches, filter) {
                if (filter.isNotBlank()) emptyList()
                else resolvePinnedFolders(pinnedKeys, matches) { it.id }
            }
            if (matches.isEmpty()) Text(tr("没有匹配的项目", "No matching projects"), style = PiType.caption, color = palette.muted)
            if (pinnedMatches.isNotEmpty()) {
                PinnedFolderHeader(pinnedMatches.size)
                Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.composerChipGap)) {
                    pinnedMatches.forEachIndexed { index, workspace ->
                        PiCardGroupRow(PiCardGroupPosition.of(index, pinnedMatches.size), Modifier.fillMaxWidth(), onClick = {
                            onDismiss()
                            session.moveStudioConversation(workspace.id)
                        }) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                PiIcon(PiIcons.Folder, size = PiIconSize.Inline, tint = palette.muted, contentDescription = null)
                                Text(workspace.name, modifier = Modifier.weight(1f), style = PiType.rowTitle, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                FolderPinButton(pinned = true, onToggle = { PinnedFoldersStore.toggle(context, workspace.id) })
                            }
                        }
                    }
                }
                Text(
                    tr("所有项目", "All projects"),
                    modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                    style = PiTheme.text.meta.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.muted,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.composerChipGap)) {
                matches.forEachIndexed { index, workspace ->
                    PiCardGroupRow(PiCardGroupPosition.of(index, matches.size), Modifier.fillMaxWidth(), onClick = {
                        onDismiss()
                        session.moveStudioConversation(workspace.id)
                    }) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PiIcon(PiIcons.Folder, size = PiIconSize.Inline, tint = palette.muted, contentDescription = null)
                            Text(workspace.name, modifier = Modifier.weight(1f), style = PiType.rowTitle, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            FolderPinButton(pinned = workspace.id in pinnedSet, onToggle = { PinnedFoldersStore.toggle(context, workspace.id) })
                        }
                    }
                }
            }
        }
    }
}
