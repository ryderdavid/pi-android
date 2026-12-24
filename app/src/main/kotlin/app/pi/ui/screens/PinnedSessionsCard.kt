package app.pi.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pi.i18n.tr
import app.pi.studio.attention.AttentionKind
import app.pi.studio.attention.ChatAttention
import app.pi.studio.library.sessionRecordKey
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.settings.PiSettingsMetrics
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiTheme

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

    val rows = remember { MutableTransitionState(!collapsed) }
    rows.targetState = !collapsed
    // The header keeps its square lower corners until the last row is gone.
    val alone = !rows.currentState && !rows.targetState
    val angle by animateFloatAsState(if (collapsed) 0f else 180f, PiMotion.tweenQuick(), label = "pinned-chevron")
    val palette = PiTheme.palette
    val colors = slimGroupColors()
    val state = if (collapsed) tr("已收起", "Folded") else tr("已展开", "Unfolded")

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PiSettingsMetrics.pageHorizontal)
            .padding(bottom = 12.dp)
            .clip(RoundedCornerShape(SLIM_GROUP_RADIUS))
            .testTag(PinnedCardTags.CARD),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .slimGroupSegment(
                    position = if (alone) PiCardGroupPosition.Single else PiCardGroupPosition.Top,
                    container = colors.container,
                    border = colors.border,
                    divider = colors.divider,
                )
                .piClickable(
                    onClickLabel = if (collapsed) tr("展开置顶", "Expand pinned") else tr("收起置顶", "Collapse pinned"),
                    pressedScale = 1f,
                    haptic = PiHaptic.None,
                    onClick = onToggle,
                )
                .heightIn(min = 48.dp)
                // The chevron is centred over the rows' trailing controls.
                .padding(start = 12.dp, end = 13.dp)
                .semantics(mergeDescendants = true) { heading(); stateDescription = state }
                .testTag(PinnedCardTags.HEADER),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PiIcon(icon = PiIcons.Pin, size = PiIconSize.Inline, tint = palette.muted, contentDescription = null)
            Text(
                text = tr("置顶会话", "Pinned"),
                style = PiType.rowTitle.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = "${entries.size}",
                modifier = Modifier.weight(1f),
                style = PiType.monoSmall.copy(fontFeatureSettings = "tnum"),
                color = palette.muted,
                maxLines = 1,
            )
            if (collapsed) {
                pinnedHeaderChip(entries.mapNotNull { need(it)?.kind }, entries.any(::running))?.let { SlimChip(it) }
            }
            PiIcon(
                icon = PiIcons.ChevronDown,
                modifier = Modifier.graphicsLayer { rotationZ = angle },
                size = PiIconSize.Inline,
                tint = palette.muted,
                contentDescription = null,
            )
        }
        AnimatedVisibility(
            visibleState = rows,
            enter = expandVertically(PiMotion.tweenStandard()) + fadeIn(PiMotion.tweenQuick()),
            exit = shrinkVertically(PiMotion.tweenStandard()) + fadeOut(PiMotion.tweenQuick()),
        ) {
            Column {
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
                        onOpen = { onOpen(entry, active(entry)) },
                        onLongPress = { onLongPress(entry) },
                        onTrailing = { onUnpin(entry) },
                    )
                }
            }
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
