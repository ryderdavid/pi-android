package app.pi.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pi.i18n.tr
import app.pi.session.list.formatSessionDate
import app.pi.studio.ChatWork
import app.pi.studio.attention.AttentionKind
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIdTag
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiType
import app.pi.ui.components.PiWordTitle
import app.pi.ui.components.piClickable
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

// Slim 2-line session rows (openspec sessions-archive-and-chat-pin D9): one row anatomy for the
// drawer's Recent, By project, Pinned and Search lists and the Archived sheet. The row is
// stateless and takes plain values, so instrumented tests can render it with fake data.

/** Where a slim row is shown; decides the project chip and the trailing control. */
internal enum class SlimRowContext { Recent, ByProject, Pinned, Search, Archived }

/** One compact chip on a slim row's second line, in display order. */
@Immutable
internal sealed interface SlimRowChip {
    /** The session's project; Scratch gets the lightbulb and a warm tint. */
    data class Project(val label: String, val scratch: Boolean) : SlimRowChip

    /** On Studio, the project is no longer an available workspace on the Mac. */
    data object Unavailable : SlimRowChip

    /** The session is replying right now (green dot). */
    data object Replying : SlimRowChip

    /** Why the session needs the owner (openspec chat-attention D1). */
    data class Attention(val kind: AttentionKind, val left: Int? = null) : SlimRowChip

    /** A few quiet words. */
    data class Note(val label: String) : SlimRowChip

    /** Something is wrong that the owner can mend, such as a build that lacks another. */
    data class Warning(val label: String) : SlimRowChip

    /** Why the row is archived: `Archived`, `Auto > 30d`, `Project archived`. */
    data class Archive(val label: String) : SlimRowChip

    /** Forked from another session. */
    data class Fork(val label: String) : SlimRowChip
}

/** The row's trailing control: `…` opens the session's actions, `×` unpins (Pinned only). Open is no control: the arrow of a row on a card (openspec chat-cards). */
internal enum class SlimRowTrailing { More, Unpin, Open }

/** The project a row belongs to, as its chip shows it. */
internal data class SlimRowProject(val label: String, val scratch: Boolean = false, val unavailable: Boolean = false)

/** Fork-tree guide data for threaded rows under a project folder. */
@Immutable
internal data class SlimRowTree(val depth: Int, val isLast: Boolean, val ancestorContinues: List<Boolean>)

/** A project chip everywhere except under the row's own folder header in By project. */
internal fun slimRowShowsProjectChip(context: SlimRowContext): Boolean = context != SlimRowContext.ByProject

internal fun slimRowTrailing(context: SlimRowContext): SlimRowTrailing =
    if (context == SlimRowContext.Pinned) SlimRowTrailing.Unpin else SlimRowTrailing.More

/**
 * Line 2's chips: project (not under its own By-project folder), Unavailable, then Replying,
 * the archive reason and the fork chip. The message count is not a chip; the row shows it
 * at the end of line 2.
 */
internal fun slimRowChips(
    context: SlimRowContext,
    project: SlimRowProject?,
    running: Boolean,
    archiveLabel: String? = null,
    forkLabel: String? = null,
    attention: AttentionKind? = null,
    left: Int? = null,
): List<SlimRowChip> = buildList {
    if (slimRowShowsProjectChip(context) && project != null && project.label.isNotBlank()) {
        add(SlimRowChip.Project(project.label, project.scratch))
        if (project.unavailable) add(SlimRowChip.Unavailable)
    }
    when {
        // A turn stopped on a question still counts as running; the question is what matters.
        attention == AttentionKind.Question -> add(SlimRowChip.Attention(attention))
        running -> add(SlimRowChip.Replying)
        attention != null -> add(SlimRowChip.Attention(attention, left))
    }
    if (!archiveLabel.isNullOrBlank()) add(SlimRowChip.Archive(archiveLabel))
    if (!forkLabel.isNullOrBlank()) add(SlimRowChip.Fork(forkLabel))
}

/** Compact relative age for line 1: `now`, `5m`, `3h`, `2d`, `1w`, `2mo`, `1y` (`刚刚`, `5分钟`, `3小时`…). */
internal fun slimAgeLabel(ageMs: Long, zh: Boolean): String {
    val short = formatSessionDate(ageMs.coerceAtLeast(0L))
    if (short == "now") return if (zh) "刚刚" else "now"
    if (!zh) return short
    val digits = short.takeWhile { it.isDigit() }
    return digits + when (short.removePrefix(digits)) {
        "m" -> "分钟"
        "h" -> "小时"
        "d" -> "天"
        "w" -> "周"
        "mo" -> "个月"
        else -> "年"
    }
}

/** Compact message count for the end of line 2: `12 msgs`, `1 msg`, `12 条`. */
internal fun slimMessageCountLabel(count: Int, zh: Boolean): String =
    if (zh) "$count 条" else if (count == 1) "1 msg" else "$count msgs"

/** The fork chip: `From <parent>` for a short parent title, otherwise just `Fork`. */
internal fun slimForkLabel(parentTitle: String?, zh: Boolean): String? {
    val parent = parentTitle?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return when {
        parent.length > 10 -> if (zh) "分支" else "Fork"
        zh -> "自 $parent"
        else -> "From $parent"
    }
}

// ------------------------------------------------------------- container --

internal val SLIM_ROW_MIN_HEIGHT: Dp = 56.dp
internal val SLIM_GROUP_RADIUS: Dp = 14.dp
private val SLIM_TREE_UNIT = 16.dp
private val SLIM_TREE_ORIGIN = 6.dp
private val SLIM_ROW_START = 12.dp

internal fun slimSegmentShape(position: PiCardGroupPosition, radius: Dp = SLIM_GROUP_RADIUS): Shape = when (position) {
    PiCardGroupPosition.Single -> RoundedCornerShape(radius)
    PiCardGroupPosition.Top -> RoundedCornerShape(topStart = radius, topEnd = radius)
    PiCardGroupPosition.Middle -> RectangleShape
    PiCardGroupPosition.Bottom -> RoundedCornerShape(bottomStart = radius, bottomEnd = radius)
}

/**
 * One row's share of a hairline-divided rounded container: rows placed one after another
 * ([PiCardGroupPosition.of]) read as a single card with a hairline border and full-width dividers,
 * while each row stays its own LazyColumn item. Pure drawing, no subcomposition.
 */
internal fun Modifier.slimGroupSegment(
    position: PiCardGroupPosition,
    container: Color,
    border: Color,
    divider: Color,
    radius: Dp = SLIM_GROUP_RADIUS,
): Modifier = this
    .clip(slimSegmentShape(position, radius))
    .background(container)
    .drawBehind {
        val sw = PiSpacing.hairlineThin.toPx().coerceAtLeast(1f)
        val r = radius.toPx()
        val ext = 2 * r + sw
        val closedTop = position == PiCardGroupPosition.Top || position == PiCardGroupPosition.Single
        val closedBottom = position == PiCardGroupPosition.Bottom || position == PiCardGroupPosition.Single
        val top = if (closedTop) sw / 2 else -ext
        val bottom = if (closedBottom) size.height - sw / 2 else size.height + ext
        // An open edge extends past the row, so only the sides (and closed edges) land inside the clip.
        drawRoundRect(
            color = border,
            topLeft = Offset(sw / 2, top),
            size = Size(size.width - sw, bottom - top),
            cornerRadius = CornerRadius((r - sw / 2).coerceAtLeast(0f)),
            style = Stroke(width = sw),
        )
        if (!closedTop) {
            // Edge to edge, like the active row's tint, so the two always end in the same place.
            drawLine(divider, Offset(sw, sw / 2), Offset(size.width - sw, sw / 2), sw)
        }
    }

/** The palette colors of a slim row container (surfaceContainerLow card, outlineVariant hairlines). */
@Immutable
internal data class SlimGroupColors(val container: Color, val activeContainer: Color, val border: Color, val divider: Color)

@Composable
internal fun slimGroupColors(): SlimGroupColors {
    val isDark = PiTheme.isDark
    val base = MaterialTheme.colorScheme.surfaceContainerLow
    val outline = MaterialTheme.colorScheme.outlineVariant
    return SlimGroupColors(
        container = base,
        activeContainer = lerp(base, PiTheme.palette.accent, if (isDark) 0.11f else 0.065f),
        border = outline.copy(alpha = if (isDark) 0.42f else 0.62f),
        divider = outline.copy(alpha = if (isDark) 0.34f else 0.48f),
    )
}

// ------------------------------------------------------------------- row --

/**
 * The slim 2-line session row (D9), drawn as one segment of a hairline-divided container card.
 *
 * Line 1: optional active dot, single-line ellipsized [title], pin/named markers and the tabular
 * [ageText]. Line 2: [chips] and the tabular [countText]. A trailing `…` ([SlimRowTrailing.More])
 * or `×` ([SlimRowTrailing.Unpin]) calls [onTrailing]; [trailingMenu] is composed next to it so a
 * caller can anchor a menu there. The active row gets a subtle accent tint, never a left bar.
 * [SLIM_ROW_MIN_HEIGHT] is a minimum: larger text grows the row instead of clipping glyphs.
 *
 * @param detail optional extra line (the drawer's "Show file paths" option).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SlimSessionRow(
    title: String,
    ageText: String,
    countText: String,
    chips: List<SlimRowChip>,
    trailing: SlimRowTrailing,
    onOpen: () -> Unit,
    /** Null: there is nothing but opening it. */
    onLongPress: (() -> Unit)?,
    onTrailing: () -> Unit,
    modifier: Modifier = Modifier,
    position: PiCardGroupPosition = PiCardGroupPosition.Single,
    active: Boolean = false,
    /** The dot before the title of the [active] one. */
    dot: Boolean = active,
    pinned: Boolean = false,
    named: Boolean = false,
    tree: SlimRowTree? = null,
    detail: String? = null,
    /** What the chat asked or last said, in plain text. */
    note: String? = null,
    /** The spec and bead the chat is on (openspec show-session-work). */
    work: ChatWork? = null,
    /** One line in the place of the chips and the count, such as the answer of a question (openspec add-research-tab). */
    line: (@Composable () -> Unit)? = null,
    trailingMenu: @Composable () -> Unit = {},
) {
    val palette = PiTheme.palette
    val accent = palette.accent
    val colors = slimGroupColors()
    val levels = tree?.depth?.coerceIn(0, 3) ?: 0
    val lineColor = palette.borderMuted.copy(alpha = if (PiTheme.isDark) 0.65f else 0.78f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .slimGroupSegment(
                position = position,
                container = if (active) colors.activeContainer else colors.container,
                border = colors.border,
                divider = colors.divider,
            )
            .combinedClickable(
                onClickLabel = tr("打开会话", "Open session"),
                onLongClickLabel = if (onLongPress != null) tr("会话操作", "Session actions") else null,
                onClick = onOpen,
                onLongClick = onLongPress,
            )
            .heightIn(min = SLIM_ROW_MIN_HEIGHT)
            .then(if (tree != null && levels > 0) Modifier.slimTreeConnectors(tree, levels, lineColor) else Modifier)
            .padding(start = SLIM_ROW_START + SLIM_TREE_UNIT * levels, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .testTag(SlimRowTags.ROW),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (dot) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(accent))
                    }
                    Text(
                        text = PiWordTitle.text(title),
                        modifier = Modifier.weight(1f, fill = false).testTag(SlimRowTags.TITLE),
                        style = PiWordTitle.style(title, PiType.rowTitle.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = if (active || named || trailing == SlimRowTrailing.Open || chips.any { it is SlimRowChip.Attention }) FontWeight.SemiBold else FontWeight.Medium,
                        )),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (pinned) {
                        PiIcon(
                            icon = PiIcons.Pin,
                            size = PiIconSize.Inline,
                            tint = if (active) accent else palette.dim,
                            contentDescription = tr("已置顶", "Pinned"),
                        )
                    }
                    if (named) {
                        PiIcon(
                            icon = PiIcons.Bookmark,
                            size = PiIconSize.Inline,
                            tint = if (active) accent else palette.dim,
                            contentDescription = tr("已命名", "Named"),
                        )
                    }
                }
                Text(
                    text = ageText,
                    modifier = Modifier.testTag(SlimRowTags.AGE),
                    style = PiType.caption.copy(fontFeatureSettings = "tnum"),
                    color = if (active) accent.copy(alpha = 0.88f) else palette.muted,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (line != null) line() else Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Without chips, as under a project's folder, the work takes their place.
                if (chips.isEmpty() && work != null) SlimWorkLine(work, Modifier.weight(1f)) else Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    for (chip in chips) SlimChip(chip, Modifier.slimChipWeight(chip, this))
                }
                Text(
                    text = countText,
                    modifier = Modifier.testTag(SlimRowTags.COUNT),
                    style = PiType.monoSmall.copy(fontFeatureSettings = "tnum"),
                    color = palette.muted,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (chips.isNotEmpty() && work != null) SlimWorkLine(work, Modifier.fillMaxWidth())
            if (!note.isNullOrBlank()) {
                Text(
                    text = note,
                    modifier = Modifier.testTag(SlimRowTags.NOTE),
                    style = PiType.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    style = PiType.monoSmall,
                    color = palette.dim,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing == SlimRowTrailing.Open) {
            // The whole row opens it, so the arrow is only a sign.
            Box(Modifier.size(32.dp).testTag(SlimRowTags.OPEN), contentAlignment = Alignment.Center) {
                PiIcon(icon = PiIcons.ChevronRight, size = PiIconSize.Inline, tint = palette.muted, contentDescription = null)
            }
        } else Box(contentAlignment = Alignment.Center) {
            val unpin = trailing == SlimRowTrailing.Unpin
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .piClickable(
                        onClickLabel = if (unpin) tr("取消置顶", "Unpin") else tr("会话操作", "Session actions"),
                        pressedScale = PiMotion.pressScaleStrong,
                        haptic = if (unpin) PiHaptic.None else PiHaptic.Tick,
                        onClick = onTrailing,
                    )
                    .testTag(if (unpin) SlimRowTags.UNPIN else SlimRowTags.MORE),
                contentAlignment = Alignment.Center,
            ) {
                PiIcon(
                    icon = if (unpin) PiIcons.Close else PiIcons.MoreHorizontal,
                    size = PiIconSize.Inline,
                    tint = if (unpin) palette.dim else if (active) accent else palette.muted,
                    contentDescription = if (unpin) tr("取消置顶", "Unpin") else tr("更多操作", "More actions"),
                )
            }
            trailingMenu()
        }
    }
}

@Composable
private fun SlimWorkLine(work: ChatWork, modifier: Modifier) {
    Row(
        modifier = modifier.testTag(SlimRowTags.WORK),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PiIcon(
            icon = if (work.change != null) PiIcons.Checklist else PiIcons.Schedule,
            size = PiIconSize.Inline,
            tint = PiTheme.palette.accent,
            contentDescription = tr("正在处理", "Working on"),
        )
        Text(
            text = work.label,
            modifier = Modifier.weight(1f, fill = false),
            style = PiType.caption,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        work.issue?.let { PiIdTag(it, busy = true) }
    }
}

/** Test tags on the slim row's parts (unmerged tree). */
internal object SlimRowTags {
    const val ROW = "slim-row"
    const val TITLE = "slim-row-title"
    const val AGE = "slim-row-age"
    const val COUNT = "slim-row-count"
    const val PROJECT = "slim-row-project"
    const val WORK = "slim-row-work"
    const val NOTE = "slim-row-note"
    const val ATTENTION = "slim-row-attention"
    const val MORE = "slim-row-more"
    const val UNPIN = "slim-row-unpin"
    const val OPEN = "slim-row-open"
}

/** Long labels (project, fork) give way so the other chips and the count stay visible. */
private fun Modifier.slimChipWeight(chip: SlimRowChip, scope: androidx.compose.foundation.layout.RowScope): Modifier =
    when (chip) {
        is SlimRowChip.Project, is SlimRowChip.Fork -> with(scope) { this@slimChipWeight.weight(1f, fill = false) }
        else -> this
    }

@Composable
internal fun SlimChip(chip: SlimRowChip, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    val isDark = PiTheme.isDark
    when (chip) {
        is SlimRowChip.Project -> SlimChipShell(
            text = chip.label,
            icon = if (chip.scratch) PiIcons.Lightbulb else PiIcons.FolderOpen,
            iconTint = if (chip.scratch) palette.warning else palette.muted,
            background = if (chip.scratch) {
                palette.warning.copy(alpha = if (isDark) 0.16f else 0.11f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            textColor = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.testTag(SlimRowTags.PROJECT),
        )
        SlimRowChip.Unavailable -> SessionArchivePill(tr("不可用", "Unavailable"), modifier, icon = null)
        SlimRowChip.Replying -> Row(
            modifier = modifier
                .clip(RoundedCornerShape(6.dp))
                .background(palette.success.copy(alpha = if (isDark) 0.18f else 0.12f))
                .padding(horizontal = 6.dp, vertical = 1.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.size(5.5.dp).clip(CircleShape).background(palette.success))
            Text(
                text = tr("工作中", "Working"),
                style = PiType.label.copy(fontWeight = FontWeight.SemiBold),
                color = palette.success,
                maxLines = 1,
                softWrap = false,
            )
        }
        is SlimRowChip.Attention -> AttentionPill(chip.kind, modifier.testTag(SlimRowTags.ATTENTION), chip.left)
        is SlimRowChip.Note -> SessionArchivePill(chip.label, modifier, icon = null)
        is SlimRowChip.Warning -> SlimChipShell(
            text = chip.label,
            icon = PiIcons.Warning,
            iconTint = palette.warning,
            background = palette.warning.copy(alpha = if (isDark) 0.16f else 0.11f),
            textColor = palette.warning,
            modifier = modifier,
        )
        is SlimRowChip.Archive -> SessionArchivePill(chip.label, modifier)
        is SlimRowChip.Fork -> SlimChipShell(
            text = chip.label,
            icon = PiIcons.Tree,
            iconTint = palette.muted,
            background = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
            textColor = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
    }
}

@Composable
private fun SlimChipShell(
    text: String,
    icon: ImageVector,
    iconTint: Color,
    background: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .padding(horizontal = 6.dp, vertical = 1.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.5.dp),
    ) {
        PiIcon(icon = icon, size = PiIconSize.Inline, tint = iconTint, contentDescription = null)
        Text(
            text = text,
            style = PiType.label,
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Fork-tree guide lines inside the row's start indent, following the official tree flags. */
private fun Modifier.slimTreeConnectors(tree: SlimRowTree, levels: Int, color: Color): Modifier = drawBehind {
    val unit = SLIM_TREE_UNIT.toPx()
    val origin = SLIM_TREE_ORIGIN.toPx()
    val stroke = 1.25.dp.toPx()
    val mid = size.height / 2f
    val r = 6.dp.toPx()
    tree.ancestorContinues.forEachIndexed { i, continues ->
        if (i in 1 until levels && continues) {
            val x = origin + (i - 0.5f) * unit
            drawLine(color, Offset(x, 0f), Offset(x, size.height), stroke, cap = StrokeCap.Round)
        }
    }
    val x = origin + (levels - 0.5f) * unit
    val endX = origin + levels * unit - 3.dp.toPx()
    if (!tree.isLast) {
        drawLine(color, Offset(x, 0f), Offset(x, size.height), stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(x, mid), Offset(endX, mid), stroke, cap = StrokeCap.Round)
    } else {
        val elbow = Path().apply {
            moveTo(x, 0f)
            lineTo(x, (mid - r).coerceAtLeast(0f))
            quadraticTo(x, mid, (x + r).coerceAtMost(endX), mid)
            lineTo(endX, mid)
        }
        drawPath(elbow, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round))
    }
}
