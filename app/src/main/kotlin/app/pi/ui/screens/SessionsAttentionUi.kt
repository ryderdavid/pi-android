package app.pi.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.session.SessionSummary
import app.pi.studio.attention.AttentionKind
import app.pi.studio.attention.AttentionNotifier
import app.pi.studio.attention.ChatAttention
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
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

/** How many chats the folded section names, one line each. */
internal const val ATTENTION_SUMMARY_LINES = 3

/** How many of [total] chats the folded section, which lists the first of [listed] rows, has no line for. */
internal fun attentionSummaryMore(listed: Int, total: Int): Int = (total - listed.coerceAtMost(ATTENTION_SUMMARY_LINES)).coerceAtLeast(0)

/**
 * The drawer's top section (openspec chat-attention): what waits on the owner, then the latest unread
 * replies. It folds like Pinned, into a short summary (openspec fold-needs-attention).
 */
@Composable
internal fun AttentionSection(
    rows: List<AttentionRow>,
    /** All chats with attention; more than [rows] when there are many unread replies. */
    total: Int,
    showPath: Boolean,
    pinnedKeys: Set<String>,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onClear: () -> Unit,
    onOpen: (AttentionRow) -> Unit,
    onActions: (AttentionRow) -> Unit,
) {
    DrawerFoldCard(
        icon = PiIcons.Bell,
        title = tr("需要关注", "Needs attention"),
        count = if (!collapsed && total > rows.size) tr("$total 个，显示 ${rows.size} 个", "${rows.size} of $total") else "$total",
        collapsed = collapsed,
        foldLabel = tr("收起需要关注", "Collapse needs attention"),
        unfoldLabel = tr("展开需要关注", "Expand needs attention"),
        onToggle = onToggle,
        cardTag = AttentionTags.SECTION,
        headerTag = AttentionTags.HEADER,
        headerEnd = {
            // A question that holds a turn cannot be put aside, only answered. Folded, not everything is in sight.
            if (!collapsed && rows.any { it.chat.clearable }) {
                Text(
                    text = tr("全部标为已读", "Mark all read"),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .piClickable(haptic = PiHaptic.None, onClick = onClear)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    style = PiType.label.copy(fontWeight = FontWeight.Medium),
                    color = PiTheme.palette.accent,
                    maxLines = 1,
                )
            }
        },
        summary = { AttentionSummary(rows, total, onToggle, onOpen, onActions) },
    ) {
        rows.forEachIndexed { index, row ->
            DrawerSessionRow(
                summary = row.summary,
                context = SlimRowContext.Recent,
                // The header is the card's first segment.
                position = PiCardGroupPosition.of(index + 1, rows.size + 1),
                active = false,
                running = false,
                pinned = row.chat.id in pinnedKeys,
                project = row.group?.let { SlimRowProject(it.label, it.scratch, !it.available) }
                    ?: SlimRowProject(app.pi.studio.projectLabel(row.chat.workspaceId), row.chat.workspaceId == app.pi.studio.SCRATCH_WORKSPACE),
                forkedFrom = null,
                archiveLabel = null,
                showPath = showPath,
                contained = true,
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

/** What the folded section still says: the most urgent chats on one line each, and how many more there are. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AttentionSummary(
    rows: List<AttentionRow>,
    total: Int,
    onMore: () -> Unit,
    onOpen: (AttentionRow) -> Unit,
    onActions: (AttentionRow) -> Unit,
) {
    val colors = slimGroupColors()
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .slimGroupSegment(PiCardGroupPosition.Bottom, colors.container, colors.border, colors.divider)
            .padding(vertical = 4.dp),
    ) {
        for (row in rows.take(ATTENTION_SUMMARY_LINES)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClickLabel = tr("打开会话", "Open session"),
                        onLongClickLabel = tr("会话操作", "Session actions"),
                        onClick = { onOpen(row) },
                        onLongClick = { onActions(row) },
                    )
                    .heightIn(min = 36.dp)
                    .padding(horizontal = 12.dp)
                    .testTag(AttentionTags.LINE),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = scheme.onSurface, fontWeight = FontWeight.Medium)) { append(sessionTitleOf(row.summary)) }
                        if (row.chat.text.isNotBlank()) append("  " + row.chat.text.replace('\n', ' '))
                    },
                    modifier = Modifier.weight(1f),
                    style = PiType.caption,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                AttentionPill(row.chat.kind, left = row.chat.left)
            }
        }
        val more = attentionSummaryMore(rows.size, total)
        if (more > 0) {
            Text(
                text = tr("还有 $more 个", "+$more more"),
                modifier = Modifier
                    .fillMaxWidth()
                    .piClickable(onClickLabel = tr("展开需要关注", "Expand needs attention"), pressedScale = 1f, haptic = PiHaptic.None, onClick = onMore)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag(AttentionTags.MORE),
                style = PiType.label.copy(fontFeatureSettings = "tnum"),
                color = PiTheme.palette.muted,
                maxLines = 1,
            )
        }
    }
}

internal object AttentionTags {
    const val SECTION = "attention-section"
    const val HEADER = "attention-header"
    const val LINE = "attention-line"
    const val MORE = "attention-more"
}
