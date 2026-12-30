package app.pi.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pi.i18n.PiLocale
import app.pi.i18n.tr
import app.pi.session.SessionSummary
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiMenu
import app.pi.ui.components.PiMenuItem
import app.pi.ui.components.PiMenuPlacement
import app.pi.ui.components.PiTactile
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.settings.PiSettingsMetrics
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiTheme

/**
 * Lets another screen ask the Sessions drawer to open its Archived sheet (Settings → Messages →
 * `Manage archived`, openspec sessions-archive-and-chat-pin task 3.1). The drawer consumes the
 * request when it is shown. Callers that hold an [ArchivePartition] can show [ArchivedSessionsSheet]
 * directly instead.
 */
internal object ArchivedSessionsSheetRequest {
    var pending by mutableStateOf(false)

    fun request() {
        pending = true
    }
}

/**
 * The Archived browser (openspec sessions-archive-and-chat-pin D3): archived items grouped by
 * project. A project the owner archived shows a `Project archived` pill and `Unarchive`; each
 * session is a slim 2-line row (D9) with its project chip, age, message count and reason pill; it
 * opens on tap, and its trailing `…` (or a long press) offers the restore action (Unarchive,
 * Unarchive project, or Keep pinned for auto-archived rows) and Delete.
 *
 * Pure presentation: pass [ArchivePartition.archived] and wire the callbacks to the stores, so the
 * drawer and Settings share one sheet.
 */
@Composable
internal fun ArchivedSessionsSheet(
    archived: List<ArchivedSessionGroup>,
    onDismiss: () -> Unit,
    onOpen: (SessionSummary, SessionGroup) -> Unit,
    onUnarchiveProject: (SessionGroup) -> Unit,
    onRestoreSession: (ArchivedSessionRow, ArchivedSessionGroup) -> Unit,
    onDelete: (SessionSummary) -> Unit,
) {
    val palette = PiTheme.palette
    val zh = PiLocale.isZh
    val now = remember(archived) { System.currentTimeMillis() }
    PiSheet(onDismiss = onDismiss, fullHeight = true) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(
                    start = PiSettingsMetrics.pageHorizontal,
                    end = PiSettingsMetrics.pageHorizontal,
                    top = PiSettingsMetrics.sheetHeadTop,
                    bottom = PiSettingsMetrics.sheetHeadBottom,
                ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PiIcon(PiIcons.Archive, size = PiIconSize.Control, tint = palette.muted, contentDescription = null)
                Text(
                    tr("已归档", "Archived"),
                    style = PiType.title,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
            Text(
                tr("这些会话不会显示在列表里，也不会被删除；搜索仍能找到。", "Hidden from the drawer, never deleted. Search still finds them."),
                modifier = Modifier.padding(top = PiSettingsMetrics.supportingGap),
                style = PiTheme.text.meta,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (archived.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                Text(tr("没有已归档的内容", "Nothing is archived"), style = PiTheme.text.meta, color = palette.muted)
            }
        } else LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(
                start = PiSettingsMetrics.pageHorizontal,
                end = PiSettingsMetrics.pageHorizontal,
                bottom = 20.dp,
            ),
        ) {
            archived.forEach { entry ->
                val group = entry.group
                item(key = "ahdr:${group.cwd}:${group.scratch}", contentType = "archived_hdr") {
                    ArchivedGroupHeader(entry = entry, onUnarchive = { onUnarchiveProject(group) })
                }
                itemsIndexed(
                    entry.rows,
                    key = { _, r -> "arow:" + r.summary.file.absolutePath },
                    contentType = { _, _ -> "archived_row" },
                ) { index, row ->
                    ArchivedSlimRow(
                        row = row,
                        entry = entry,
                        position = PiCardGroupPosition.of(index, entry.rows.size),
                        ageText = slimAgeLabel(now - row.summary.lastActivityAt, zh),
                        onOpen = { onOpen(row.summary, group) },
                        onRestore = { onRestoreSession(row, entry) },
                        onDelete = { onDelete(row.summary) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ArchivedGroupHeader(entry: ArchivedSessionGroup, onUnarchive: () -> Unit) {
    val palette = PiTheme.palette
    val group = entry.group
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            PiIcon(
                icon = if (group.scratch) PiIcons.Lightbulb else PiIcons.FolderOpen,
                size = PiIconSize.Inline,
                tint = palette.muted,
                contentDescription = null,
            )
        }
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text(
                text = group.label,
                modifier = Modifier.weight(1f, fill = false),
                style = PiType.rowTitle.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.projectArchived) SessionArchivePill(tr("项目已归档", "Project archived"))
            if (!group.available) SessionArchivePill(tr("不可用", "Unavailable"), icon = null)
        }
        if (entry.projectArchived) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .piClickable(
                        onClickLabel = tr("取消归档项目", "Unarchive project"),
                        pressedScale = PiMotion.pressScaleStrong,
                        haptic = PiHaptic.Tick,
                        onClick = onUnarchive,
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PiIcon(PiIcons.ArchiveRestore, size = PiIconSize.Inline, tint = palette.accent, contentDescription = null)
                Text(
                    tr("取消归档", "Unarchive"),
                    style = PiType.label.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.accent,
                    maxLines = 1,
                )
            }
        } else {
            Text(
                text = "${entry.rows.size}",
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                    .padding(horizontal = 7.dp, vertical = 1.5.dp),
                style = PiType.monoSmall.copy(fontFeatureSettings = "tnum"),
                color = palette.muted,
                maxLines = 1,
            )
        }
    }
}

/**
 * An archived session as a slim 2-line row (D9): project chip and reason pill on line 2; tap opens
 * it, and the trailing `…` (or a long press) offers the restore action and Delete.
 */
@Composable
private fun ArchivedSlimRow(
    row: ArchivedSessionRow,
    entry: ArchivedSessionGroup,
    position: PiCardGroupPosition,
    ageText: String,
    onOpen: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val view = LocalView.current
    val summary = row.summary
    val group = entry.group
    var menuOpen by remember { mutableStateOf(false) }
    val restoreLabel = when (sessionArchiveBadge(row.reason)?.action) {
        ArchiveBadgeAction.UnarchiveProject -> tr("取消归档项目", "Unarchive project")
        ArchiveBadgeAction.KeepPinned -> tr("置顶保留", "Keep pinned")
        else -> tr("取消归档", "Unarchive")
    }
    SlimSessionRow(
        modifier = Modifier.padding(
            bottom = if (position == PiCardGroupPosition.Bottom || position == PiCardGroupPosition.Single) 6.dp else 0.dp,
        ),
        title = summary.displayName,
        ageText = ageText,
        countText = slimMessageCountLabel(summary.messageCount, PiLocale.isZh),
        chips = slimRowChips(
            context = SlimRowContext.Archived,
            // The folder header above already carries the Unavailable pill.
            project = SlimRowProject(group.label, scratch = group.scratch),
            running = false,
            archiveLabel = archiveReasonLabel(row.reason),
        ),
        trailing = slimRowTrailing(SlimRowContext.Archived),
        onOpen = {
            PiTactile.click(view)
            onOpen()
        },
        onLongPress = {
            PiTactile.longPress(view)
            menuOpen = true
        },
        onTrailing = { menuOpen = true },
        position = position,
        named = !summary.name.isNullOrBlank(),
        trailingMenu = {
            PiMenu(
                expanded = menuOpen,
                onDismiss = { menuOpen = false },
                placement = PiMenuPlacement.Below,
                alignEnd = true,
                items = listOf(
                    PiMenuItem(restoreLabel, icon = PiIcons.ArchiveRestore) {
                        menuOpen = false
                        PiTactile.tick(view)
                        onRestore()
                    },
                    PiMenuItem(tr("删除会话", "Delete session"), icon = PiIcons.Delete, dividerBefore = true, destructive = true) {
                        menuOpen = false
                        onDelete()
                    },
                ),
            )
        },
    )
}

/**
 * The muted archive pill (`Archived`, `Auto > 30d`, `Project archived`) shared by search hits and
 * the Archived sheet, so the slim-row refactor can carry it over unchanged.
 */
@Composable
internal fun SessionArchivePill(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = PiIcons.Archive,
) {
    val palette = PiTheme.palette
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.5.dp),
    ) {
        if (icon != null) PiIcon(icon = icon, size = PiIconSize.Inline, tint = palette.dim, contentDescription = null)
        Text(text = text, style = PiType.label, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
