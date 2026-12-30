package app.pi.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import app.pi.ui.components.PiCarvedMark
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pi.i18n.tr
import app.pi.protocol.DateSeparator
import app.pi.protocol.Notice
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import app.pi.ui.blocks.NoticeBlock
import app.pi.ui.chat.TailFollow
import app.pi.ui.chat.activity.ChatRow
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiTactile
import app.pi.ui.components.PiType
import app.pi.ui.components.piSurface
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn
import java.util.Calendar

/**
 * Unobtrusive floating capsule shown near the top edge ONLY while an older active-branch SDK page
 * is actively loading or when a page fetch failed and needs a manual retry. Never occupies a
 * `LazyColumn` slot, so item indices and key anchoring remain completely undisturbed.
 */
@Composable
internal fun HistoryLoadStatusPill(
    loading: Boolean,
    errorReason: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = PiTheme.palette
    val view = LocalView.current
    val shape = RoundedCornerShape(999.dp)
    val isError = !loading && errorReason != null
    val bg = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f)
    val borderColor = if (isError) palette.error.copy(alpha = 0.45f) else palette.borderMuted.copy(alpha = 0.65f)
    Row(
        modifier = modifier
            .piSurface(
                depth = PiDepth.Floating,
                shape = shape,
                containerColor = bg,
                borderColor = borderColor,
                borderWidth = PiSpacing.hairlineThin,
            )
            .then(
                if (isError) {
                    Modifier.clickable(
                        onClickLabel = tr("重试加载更早记录", "Retry loading earlier history"),
                        onClick = {
                            PiTactile.tick(view)
                            onRetry()
                        },
                    )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            PiSpinner(size = 13.dp, strokeWidth = 1.6.dp, color = palette.accent)
            Text(
                text = tr("正在加载更早记录…", "Loading earlier…"),
                style = PiTheme.text.meta,
                color = palette.muted,
                maxLines = 1,
            )
        } else if (errorReason != null) {
            Text(
                text = errorReason,
                style = PiTheme.text.meta,
                color = palette.error,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                text = tr("重试", "Retry"),
                style = PiTheme.text.meta.copy(fontWeight = FontWeight.SemiBold),
                color = palette.accent,
                maxLines = 1,
            )
        }
    }
}

/**
 * The palette is open exactly while the first token is still being typed: the
 * draft starts with `/` and no whitespace has been typed yet. Returns the query, or
 * null when the palette should be hidden.
 */
internal fun paletteQueryOf(draft: String): String? {
    val trimmed = draft.trimStart()
    if (!trimmed.startsWith("/")) return null
    if (trimmed.any { it.isWhitespace() }) return null
    return trimmed.removePrefix("/")
}

/**
 * The 0-based index of the user-message row [key] among the list's user-message
 * rows, or -1 when the list does not hold it.
 */
internal fun userMessageOrdinal(items: List<TranscriptItem>, key: String): Int {
    var ordinal = 0
    for (item in items) {
        if (item !is UserMessage) continue
        if (item.key == key) return ordinal
        ordinal++
    }
    return -1
}

internal const val MENTION_DEBOUNCE_MS: Long = 150L
internal const val ARG_COMPLETION_DEBOUNCE_MS: Long = 120L
internal const val FRESH_ROW_KEYS_MAX = 200

internal data class TailObservation(
    val revision: Int,
    val renderedCount: Int,
    val poke: Long,
    val totalItems: Int,
    val firstVisibleIndex: Int,
    val firstVisibleOffsetPx: Int,
    val lastVisibleIndex: Int,
    val lastVisibleOffsetPx: Int,
    val lastVisibleSizePx: Int,
    val viewportEndOffsetPx: Int,
    val afterContentPaddingPx: Int,
    val isScrollInProgress: Boolean,
    val atBottom: Boolean,
)

/** Beside the pieces of the welcome. */
private val WELCOME_MARGIN = 28.dp

/**
 * 极简空对话欢迎画布（纯静态无状态组件，零修改官方 Pi SDK）：
 *  - 品牌 π 以刻痕形式刻入页面背景，只有光与影，随主题变化（openspec carved-pi）；
 *  - 一行按本地时段自然问候（工作区、模型与引擎状态均由顶栏/底栏承载，零冗余动画与重组）。
 */
@Composable
internal fun ChatEmptyWelcome(
    modifier: Modifier = Modifier,
    /** What Pi or an extension said before the conversation began, in the place it has in the chat. */
    notes: List<Notice> = emptyList(),
    noteGap: Dp = 0.dp,
    showTimestamps: Boolean = false,
) {
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = when (hour) {
        in 5..11 -> tr("早上好，今天想一起做点什么？", "Good morning — what shall we build?")
        in 12..13 -> tr("中午好，有什么需要帮忙？", "Good afternoon — how can I help?")
        in 14..17 -> tr("下午好，随时可以开始", "Good afternoon — ready when you are")
        in 18..22 -> tr("晚上好，今天进展如何？", "Good evening — what are we working on?")
        else -> tr("夜深了，需要我协助什么？", "Working late — how can I help?")
    }
    WelcomePieces(modifier.fillMaxWidth(), margin = WELCOME_MARGIN, notes = { if (notes.isNotEmpty()) WelcomeNotes(notes, noteGap, showTimestamps) }) {
        PiCarvedMark(bleed = WELCOME_MARGIN, Modifier.welcomePiece(WelcomePiece.Emblem).semantics { contentDescription = "Pi" })
        Text(
            text = greeting,
            modifier = Modifier.welcomePiece(WelcomePiece.Greeting),
            style = PiType.title.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.25).sp,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        app.pi.studio.StudioWelcomeFolder()
    }
}

/** Scrolls where there is more than fits; the newest is in view. */
@Composable
internal fun WelcomeNotes(notes: List<Notice>, gap: Dp, showTimestamps: Boolean) {
    val scroll = rememberScrollState()
    LaunchedEffect(notes.last().key, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Column(
        Modifier.fillMaxWidth().testTag("welcome-notes").verticalScroll(scroll).padding(top = PiSpacing.inline, start = PiSpacing.pageHorizontal, end = PiSpacing.pageHorizontal),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        notes.forEach { note -> key(note.key) { NoticeBlock(note, showTimestamps = showTimestamps) } }
    }
}

/**
 * Whether the empty chat's welcome is still due (openspec notices-keep-the-welcome D1): dates and notes are not
 * conversation. The working card is drawn in the list, so a note beside a turn that is [working] shows the list.
 */
internal fun chatNotStarted(rows: List<ChatRow>, working: Boolean): Boolean {
    val said = rows.mapNotNull { row -> if (row is ChatRow.Single) row.item.takeIf { it !is DateSeparator } else row }
    return said.isEmpty() || (!working && said.all { it is Notice })
}

@Composable
internal fun ScrollArrowButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    unreadCount: Int = 0,
    dimmed: Boolean = false,
) {
    val palette = PiTheme.palette
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh),
        label = "scrollBtnScale",
    )
    val hasUnread = unreadCount > 0
    val targetAlpha = when {
        pressed || hasUnread -> 1f
        dimmed -> 0.42f
        else -> 0.96f
    }
    val smoothAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(240),
        label = "scrollBtnAlpha",
    )
    val shape = RoundedCornerShape(999.dp)
    val containerBg = if (hasUnread) {
        palette.accent.copy(alpha = smoothAlpha)
    } else {
        palette.cardBg.copy(alpha = (0.94f * smoothAlpha).coerceIn(0f, 1f))
    }
    val borderColor = if (hasUnread) {
        palette.accent.copy(alpha = smoothAlpha)
    } else {
        palette.borderMuted.copy(alpha = (0.58f * smoothAlpha).coerceIn(0f, 1f))
    }
    val fg = if (hasUnread) {
        palette.contrastOn(palette.accent).copy(alpha = smoothAlpha)
    } else {
        palette.text.copy(alpha = (0.86f * smoothAlpha).coerceIn(0f, 1f))
    }
    // 绝不对带阴影的圆形按钮外层施加 graphicsLayer.alpha < 1f，
    // 否则离屏硬件层会按矩形边界把圆形投影硬切成「四方形罩子」。
    Row(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .piSurface(
                depth = PiDepth.Raised,
                shape = shape,
                containerColor = containerBg,
                borderColor = borderColor,
                borderWidth = PiSpacing.hairlineThin,
                shadowColor = Color.Black,
                shadowAlpha = if (dimmed && !hasUnread && !pressed) 0f else (if (hasUnread) 0.08f else 0.05f) * smoothAlpha,
                rimTopAlpha = 0.25f * smoothAlpha,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClickLabel = label,
                onClick = {
                    PiTactile.tick(view)
                    onClick()
                },
            )
            .padding(
                horizontal = if (hasUnread) 11.dp else 8.dp,
                vertical = 8.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            modifier = Modifier.size(16.dp),
            tint = fg,
        )
        if (hasUnread) {
            Text(
                text = if (unreadCount > 99) "99+" else "$unreadCount",
                style = PiTheme.text.monoSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                color = fg,
                maxLines = 1,
            )
        }
    }
}

internal val TailFollowSaver: Saver<TailFollow, Any> = listSaver(
    save = { it.savedState() },
    restore = { saved -> TailFollow.fromSavedState(saved) },
)
