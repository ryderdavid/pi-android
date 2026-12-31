package app.pi.ui.a2ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.protocol.a2ui.A2uiProblem
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiSkeletonBlock
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.components.rememberPiShimmerPhase
import app.pi.ui.genui.GenBlockCard
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import dev.ynagai.a2ui.compose.A2uiRenderer
import dev.ynagai.a2ui.core.protocol.Component
import dev.ynagai.a2ui.core.surface.JsonPointer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A skeleton bar of [height]: the row never shrinks while a surface streams (D7). */
@Composable
internal fun A2uiSkeleton(height: Dp, modifier: Modifier = Modifier) {
    val phase = rememberPiShimmerPhase()
    PiSkeletonBlock(modifier.fillMaxWidth().height(height), PiShapes.cardInner, phase)
}

@Composable
internal fun A2uiClippedNote(dropped: Int, modifier: Modifier = Modifier) {
    Text(
        text = tr("还有 $dropped 项未显示", "$dropped more not shown"),
        modifier = modifier.padding(vertical = PiSpacing.tiny),
        style = PiType.caption,
        color = PiTheme.palette.muted,
    )
}

/**
 * "Could not draw this" (D7): the Gen fallback card, with the source behind "Show source".
 * While an automatic repair is out it shows the Pi shimmer with "Redrawing…"; once the
 * repairs are used up it offers a manual "Try again" ([onRetry]).
 */
@Composable
internal fun A2uiFailedCard(
    problems: List<A2uiProblem>,
    source: String,
    repairing: Boolean,
    exhausted: Boolean,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val palette = PiTheme.palette
    var showSource by rememberSaveable(source) { mutableStateOf(false) }
    GenBlockCard(
        glyph = PiIcons.Error,
        name = tr("无法绘制", "Could not draw this"),
        meta = null,
        modifier = modifier,
        containerColor = palette.toolErrorBg,
        nameColor = palette.error,
        glyphTint = palette.error,
        actions = {
            PiTextAction(
                label = if (showSource) tr("隐藏源码", "Hide source") else tr("查看源码", "Show source"),
                onClick = { showSource = !showSource },
                tone = palette.error,
                modifier = Modifier.heightIn(min = 48.dp),
            )
        },
    ) {
        if (repairing) {
            val phase = rememberPiShimmerPhase()
            val label = tr("正在重绘…", "Redrawing…")
            Column(
                modifier = Modifier.semantics { contentDescription = label; liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(PiSpacing.inline),
            ) {
                Text(text = label, style = PiType.caption, color = palette.muted)
                PiSkeletonBlock(Modifier.fillMaxWidth(0.8f).height(10.dp), PiShapes.tag, phase)
                PiSkeletonBlock(Modifier.fillMaxWidth(0.6f).height(10.dp), PiShapes.tag, phase)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = tr("回答的其余部分不受影响。", "The rest of the answer is unaffected."),
                    style = PiType.caption,
                    color = palette.muted,
                    modifier = Modifier.weight(1f),
                )
                if (exhausted && onRetry != null) {
                    PiTextAction(label = tr("重试", "Try again"), onClick = onRetry, tone = palette.accent)
                }
            }
        }
        if (showSource) {
            Text(
                text = problems.joinToString("\n") { it.describe() },
                modifier = Modifier.padding(top = PiSpacing.inline),
                style = PiTheme.text.monoSmall,
                color = palette.error,
            )
            val shown = remember(source) { if (source.length > 64 * 1024) source.take(64 * 1024) + "\n…" else source }
            SelectionContainer {
                Text(
                    text = shown,
                    modifier = Modifier
                        .padding(top = PiSpacing.small)
                        .fillMaxWidth()
                        .clip(PiShapes.cardInner)
                        .background(palette.cardBg)
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = PiSpacing.inner, vertical = PiSpacing.inline),
                    style = PiTheme.text.mono,
                    color = palette.text,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * An answered surface collapsed to one line (D6): the surface's own title and the
 * answer. Tapping it shows the filled surface read-only; Change lives on the receipt.
 */
@Composable
internal fun A2uiAnsweredHeader(
    renderer: A2uiRenderer,
    surfaceId: String,
    summary: String,
    sending: Boolean,
    expanded: Boolean = false,
    onToggle: (() -> Unit)? = null,
) {
    val palette = PiTheme.palette
    val title = remember(renderer.state.surfaces[surfaceId]?.components) { surfaceTitle(renderer, surfaceId) }
    GenBlockCard(
        glyph = if (sending) null else PiIcons.CheckCircle,
        name = title,
        meta = if (sending) tr("正在发送…", "Sending…") else tr("已回答", "Answered"),
        glyphTint = palette.success,
        leading = if (sending) ({ app.pi.ui.components.PiSpinner(size = 16.dp) }) else null,
        actions = if (onToggle != null && !sending) ({
            app.pi.ui.genui.GenHeaderButton(
                icon = if (expanded) PiIcons.ExpandLess else PiIcons.ExpandMore,
                contentDescription = if (expanded) tr("收起", "Hide") else tr("查看填写内容", "Show what was filled in"),
                onClick = onToggle,
            )
        }) else null,
    ) {
        Text(
            text = summary,
            style = PiType.body,
            color = palette.muted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Shown under a surface reopened by Change: the next submit replaces the earlier answer. */
@Composable
internal fun A2uiChangeBar(onCancel: () -> Unit) {
    val palette = PiTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = PiSpacing.tiny),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(PiIcons.Edit, contentDescription = null, tint = palette.muted, modifier = Modifier.size(14.dp))
        Text(
            text = tr("正在修改答案：发送后将替换之前的回答", "Changing your answer: sending replaces the earlier one"),
            style = PiType.caption,
            color = palette.muted,
            modifier = Modifier.weight(1f).padding(start = PiSpacing.tiny),
        )
        PiTextAction(label = tr("保留原答案", "Keep it"), onClick = onCancel, tone = palette.muted)
    }
}

/** "Waiting for connection" under a disabled Send (D6, Offline), or why the last send failed. */
@Composable
internal fun A2uiSendCaption(env: A2uiSurfaceEnv?, modifier: Modifier = Modifier) {
    env ?: return
    val text = when {
        !env.interactive -> null
        !env.connected -> tr("等待连接", "Waiting for connection")
        env.sendFailed != null -> tr("没有发出去，再试一次", "Didn't send. Try again")
        else -> null
    } ?: return
    Text(
        text = text,
        modifier = modifier.padding(top = PiSpacing.tiny).semantics { liveRegion = LiveRegionMode.Polite },
        style = PiType.caption,
        color = PiTheme.palette.muted,
    )
}

/** The surface's own words for itself: its first Text (a heading, usually), else a generic name. */
internal fun surfaceTitle(renderer: A2uiRenderer, surfaceId: String): String {
    val surface = renderer.state.surfaces[surfaceId] ?: return tr("界面", "Surface")
    val text = surface.components.values.firstNotNullOfOrNull { c ->
        if (c.component != "Text") return@firstNotNullOfOrNull null
        (c.properties["text"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
    }
    return text?.lineSequence()?.firstOrNull()?.trimStart('#', ' ')?.take(80)?.takeIf { it.isNotBlank() }
        ?: (surface.root?.properties?.get("title") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.take(80)?.takeIf { it.isNotBlank() }
        ?: (surface.root?.component?.let(::componentLabel) ?: tr("界面", "Surface"))
}

internal fun componentLabel(type: String): String = when (type) {
    "Steps" -> tr("步骤", "Steps")
    "Choice", "ChoicePicker" -> tr("选择", "Choice")
    "Comparison" -> tr("对比", "Comparison")
    "PlanReview" -> tr("计划", "Plan")
    "Confirm" -> tr("确认", "Confirm")
    "Drafts" -> tr("草稿", "Drafts")
    "Shortlist" -> tr("候选", "Shortlist")
    "Places" -> tr("地点", "Places")
    "DayOut" -> tr("一日行程", "Day out")
    "Trip" -> tr("旅行", "Trip")
    "Waiting" -> tr("在等别人", "Waiting on")
    "Watch" -> tr("盯着", "Watch")
    "Deadline" -> tr("期限", "Deadline")
    "BuyCheck" -> tr("购买核对", "Buy check")
    "Offers" -> tr("报价", "Offers")
    "FamilyWeek" -> tr("家庭一周", "Family week")
    "Proof" -> tr("办妥的证据", "Proof of done")
    "MailReview" -> tr("重要邮件", "Important mail")
    "SignOff" -> tr("验收", "Sign-off")
    "Space" -> tr("小应用", "App")
    "HandOver" -> tr("待你发送", "For you to send")
    "Watching" -> tr("替你盯着", "Watching for you")
    "Element" -> tr("卡片", "Card")
    "Chats" -> tr("会话", "Chats")
    else -> tr("表单", "Form")
}

/**
 * Where an action's declared context came from: for Change (D6) each context value is
 * written back to the data-model path its action bound it from, so the reopened surface
 * shows the earlier answer.
 */
internal object A2uiRefill {
    fun paths(source: Component?, actionName: String): List<Pair<String, JsonPointer>> {
        source ?: return emptyList()
        val out = ArrayList<Pair<String, JsonPointer>>()
        for (value in source.properties.values) {
            val event = ((value as? JsonObject)?.get("event") as? JsonObject) ?: continue
            if ((event["name"] as? JsonPrimitive)?.contentOrNull != actionName) continue
            val context = event["context"] as? JsonObject ?: continue
            for ((key, bound) in context) {
                val path = ((bound as? JsonObject)?.get("path") as? JsonPrimitive)?.contentOrNull ?: continue
                if (!path.startsWith("/")) continue
                runCatching { JsonPointer.parse(path) }.getOrNull()?.let { out += key to it }
            }
        }
        return out
    }
}

@Composable
internal fun A2uiHostLine(host: String, modifier: Modifier = Modifier) {
    Box(modifier) {
        Text(text = host, style = PiTheme.text.monoSmall, color = PiTheme.palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * `openUrl` (D13): a link opens only on a tap, and only after the owner has seen its full
 * host. The renderer's opener parks the URL in [A2uiSessionStore.pendingUrl]; this asks.
 */
@Composable
fun A2uiLinkConfirm(store: A2uiSessionStore) {
    val url = store.pendingUrl ?: return
    val palette = PiTheme.palette
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val host = app.pi.protocol.a2ui.A2uiOutbound.host(url)
    app.pi.ui.components.PiDialog(onDismissRequest = { store.pendingUrl = null }) {
        Column(Modifier.padding(PiSpacing.cardPadding), verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            Text(tr("打开链接？", "Open this link?"), style = PiType.sectionTitle, color = palette.text)
            Text(host ?: url, style = PiType.body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = palette.text)
            Text(url, style = PiTheme.text.monoSmall, color = palette.muted, maxLines = 4, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline, Alignment.End)) {
                PiTextAction(label = tr("取消", "Cancel"), onClick = { store.pendingUrl = null }, tone = palette.muted)
                app.pi.ui.components.PiPrimaryButton(
                    label = tr("打开", "Open"),
                    compact = true,
                    onClick = {
                        store.pendingUrl = null
                        runCatching { uri.openUri(url) }
                    },
                )
            }
        }
    }
}
