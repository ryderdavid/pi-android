package app.pi.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pi.i18n.tr
import app.pi.session.SessionSummary
import app.pi.studio.attention.AttentionKind
import app.pi.studio.attention.AttentionNotifier
import app.pi.studio.attention.ChatAttention
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.settings.PiSettingsMetrics
import app.pi.ui.theme.PiTheme

/** A chat in the attention section: its drawer row and project, when the drawer has read them. */
internal data class AttentionRow(val chat: ChatAttention, val summary: SessionSummary, val group: SessionGroup?)

/** Why a chat needs the owner. Only what waits on the owner is filled in, so it stands out from the other chips. */
@Composable
internal fun AttentionPill(kind: AttentionKind, modifier: Modifier = Modifier, left: Int? = null) {
    val palette = PiTheme.palette
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(6.dp)
    val (fill, text) = when (kind) {
        AttentionKind.Question, AttentionKind.Answer -> scheme.primary to scheme.onPrimary
        AttentionKind.Failed -> palette.error.copy(alpha = if (PiTheme.isDark) 0.18f else 0.12f) to palette.error
        AttentionKind.Done -> scheme.surface to scheme.onSurface
    }
    Row(
        modifier = modifier
            .clip(shape)
            .background(fill)
            .then(if (kind == AttentionKind.Done) Modifier.border(1.dp, scheme.outlineVariant, shape) else Modifier)
            .padding(horizontal = 6.dp, vertical = 1.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (kind == AttentionKind.Done) Box(Modifier.size(5.5.dp).clip(CircleShape).background(palette.accent))
        Text(
            text = when {
                kind == AttentionKind.Failed -> tr("出错", "Failed")
                kind == AttentionKind.Answer && left != null -> tr("$left 项待检查", "$left to check")
                else -> AttentionNotifier.title(kind)
            },
            style = PiType.label.copy(fontWeight = FontWeight.SemiBold),
            color = text,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** The number on the chat's Sessions button: filled while something waits on the owner, plain for unread replies. */
@Composable
internal fun AttentionCount(chats: List<ChatAttention>, modifier: Modifier = Modifier) {
    if (chats.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val urgent = chats.count { it.kind != AttentionKind.Done }
    Text(
        text = (if (urgent > 0) urgent else chats.size).let { if (it > 99) "99+" else it.toString() },
        modifier = modifier
            .clip(CircleShape)
            .background(if (urgent > 0) scheme.primary else scheme.surfaceContainerHighest)
            .defaultMinSize(minWidth = 18.dp)
            .padding(horizontal = 5.dp, vertical = 1.dp)
            .testTag("attention-count")
            .clearAndSetSemantics { },
        style = PiType.label.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum", textAlign = androidx.compose.ui.text.style.TextAlign.Center),
        color = if (urgent > 0) scheme.onPrimary else scheme.onSurface,
        maxLines = 1,
        softWrap = false,
    )
}

/** The drawer's top section (openspec chat-attention): what waits on the owner, then the latest unread replies. */
@Composable
internal fun AttentionSection(
    rows: List<AttentionRow>,
    /** All chats with attention; more than [rows] when there are many unread replies. */
    total: Int,
    showPath: Boolean,
    pinnedKeys: Set<String>,
    onClear: () -> Unit,
    onOpen: (AttentionRow) -> Unit,
    onActions: (AttentionRow) -> Unit,
) {
    val palette = PiTheme.palette
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("attention-section")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PiSettingsMetrics.pageHorizontal)
                .padding(start = 4.dp)
                .heightIn(min = 40.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = tr("需要关注", "Needs attention"),
                modifier = Modifier.semantics { heading() },
                style = PiType.rowTitle.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = if (total > rows.size) tr("$total 个，显示 ${rows.size} 个", "${rows.size} of $total") else "$total",
                modifier = Modifier.weight(1f),
                style = PiType.monoSmall.copy(fontFeatureSettings = "tnum"),
                color = palette.muted,
                maxLines = 1,
            )
            // A question that holds a turn cannot be put aside, only answered.
            if (rows.any { it.chat.clearable }) {
                Text(
                    text = tr("全部标为已读", "Mark all read"),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .piClickable(haptic = PiHaptic.None, onClick = onClear)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    style = PiType.label.copy(fontWeight = FontWeight.Medium),
                    color = palette.accent,
                    maxLines = 1,
                )
            }
        }
        rows.forEachIndexed { index, row ->
            DrawerSessionRow(
                summary = row.summary,
                context = SlimRowContext.Recent,
                position = PiCardGroupPosition.of(index, rows.size),
                active = false,
                running = false,
                pinned = row.chat.id in pinnedKeys,
                project = row.group?.let { SlimRowProject(it.label, it.scratch, !it.available) }
                    ?: SlimRowProject(app.pi.studio.projectLabel(row.chat.workspaceId), row.chat.workspaceId == app.pi.studio.SCRATCH_WORKSPACE),
                forkedFrom = null,
                archiveLabel = null,
                showPath = showPath,
                note = row.chat.text,
                attention = row.chat.kind,
                left = row.chat.left,
                onOpen = { onOpen(row) },
                onLongPress = { onActions(row) },
                onTrailing = { onActions(row) },
            )
        }
    }
}
