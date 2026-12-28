package app.pi.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.pi.i18n.tr
import app.pi.studio.attention.AttentionKind
import app.pi.studio.attention.ChatAttention
import app.pi.studio.library.sessionRecordKey
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiIcons

/**
 * The pinned chats (openspec sessions-drawer-pinned-card): one rounded card at the page margin whose
 * first row is its header. Tapping the header folds the rest away. A chat shown here is in no other
 * list, so it also shows what it needs from the owner, and the folded header shows the most urgent.
 */
@Composable
internal fun PinnedSessionsCard(
    entries: List<PinnedSessionEntry>,
    activeFile: String?,
    activeTurnRunning: Boolean,
    runningSessionKeys: Set<String>,
    attention: List<ChatAttention>,
    showPath: Boolean,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onOpen: (PinnedSessionEntry, Boolean) -> Unit,
    onLongPress: (PinnedSessionEntry) -> Unit,
    onUnpin: (PinnedSessionEntry) -> Unit,
) {
    fun active(e: PinnedSessionEntry) = e.summary.isCurrent || (activeFile != null && e.summary.file.name == activeFile)
    fun running(e: PinnedSessionEntry) = (active(e) && activeTurnRunning) || e.summary.file.absolutePath in runningSessionKeys
    val needs = remember(attention) { attention.associateBy { it.id } }
    fun need(e: PinnedSessionEntry) = needs[sessionRecordKey(e.summary.file.absolutePath)]

    DrawerFoldCard(
        icon = PiIcons.Pin,
        title = tr("置顶会话", "Pinned"),
        count = "${entries.size}",
        collapsed = collapsed,
        foldLabel = tr("收起置顶", "Collapse pinned"),
        unfoldLabel = tr("展开置顶", "Expand pinned"),
        onToggle = onToggle,
        cardTag = PinnedCardTags.CARD,
        headerTag = PinnedCardTags.HEADER,
        headerEnd = {
            if (collapsed) {
                pinnedHeaderChip(entries.mapNotNull { need(it)?.kind }, entries.any(::running))?.let { SlimChip(it) }
            }
        },
    ) {
        entries.forEachIndexed { index, entry ->
            val need = need(entry)
            DrawerSessionRow(
                summary = entry.summary,
                context = SlimRowContext.Pinned,
                // The header is the card's first segment.
                position = PiCardGroupPosition.of(index + 1, entries.size + 1),
                active = active(entry),
                running = running(entry),
                pinned = true,
                project = SlimRowProject(entry.group.label, entry.group.scratch, !entry.group.available),
                forkedFrom = null,
                archiveLabel = null,
                showPath = showPath,
                contained = true,
                note = need?.text,
                attention = need?.kind,
                left = need?.left,
                onOpen = { onOpen(entry, active(entry)) },
                onLongPress = { onLongPress(entry) },
                onTrailing = { onUnpin(entry) },
            )
        }
    }
}

/** What the folded header says for the chats inside: as on a row, a waiting question comes before a running turn. */
internal fun pinnedHeaderChip(kinds: List<AttentionKind>, running: Boolean): SlimRowChip? =
    slimRowChips(SlimRowContext.Pinned, project = null, active = false, running = running, attention = kinds.minOrNull()).firstOrNull()

internal object PinnedCardTags {
    const val CARD = "pinned-card"
    const val HEADER = "pinned-header"
}
