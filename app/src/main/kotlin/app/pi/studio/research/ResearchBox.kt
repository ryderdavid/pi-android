package app.pi.studio.research

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import app.pi.i18n.tr
import app.pi.ui.PiSeg
import app.pi.ui.components.PiComposerAttachButton
import app.pi.ui.components.PiComposerSendButton
import app.pi.ui.components.PiComposerShell
import app.pi.ui.components.PiComposerStopButton
import app.pi.ui.components.PiComposerText
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiMenuItem
import app.pi.ui.components.PiMenuPanel
import app.pi.ui.components.PiMenuPlacement
import app.pi.ui.components.PiMenuRow
import app.pi.ui.components.PiProviderIcons
import app.pi.ui.components.PiQuietPill
import app.pi.ui.components.piComposerCrown
import app.pi.ui.screens.ChatBox
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlin.math.roundToInt

/** The service's own mark. Before the Mac has said who serves it, by its name. */
internal fun ResearchService.maker(): String = when (id) { "chatgpt" -> "openai"; "claude" -> "anthropic"; "gemini" -> "google"; else -> provider ?: id }

/**
 * The message box of Research (openspec add-research-tab, board research-tab): one line at rest, and while something is
 * written the text above its controls. [now]: how hard it thinks; [other] names a model that is none of the levels.
 */
@Composable
internal fun ResearchBox(
    box: ChatBox,
    hint: String,
    services: List<ResearchService>,
    now: Pair<ResearchService, ResearchLevel>?,
    other: String?,
    onLevel: (ResearchService, ResearchLevel) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    // The keyboard goes while the menu is open, as with every menu, and comes back after it.
    var writing by remember { mutableStateOf(false) }
    val field = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val seen = remember { intArrayOf(box.focusRevision) }
    LaunchedEffect(box.focusRevision) { if (box.focusRevision != seen[0]) { seen[0] = box.focusRevision; runCatching { field.requestFocus() }; keyboard?.show() } }
    LaunchedEffect(choosing) { if (!choosing && writing) { writing = false; runCatching { field.requestFocus() }; keyboard?.show() } }
    val up = focused || box.text.isNotEmpty()
    val opened by animateFloatAsState(if (up) 1f else 0f, PiMotion.standard(), label = "researchBox")
    val roomy = LocalConfiguration.current.screenWidthDp >= 380
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        PiComposerShell(focused = focused, busy = box.working, modifier = Modifier.widthIn(max = app.pi.ui.screens.CHAT_WIDEST).testTag("research-box")) {
            Layout(modifier = Modifier.piComposerCrown(focused = focused), contents = listOf(
                { PiComposerText(box.text, box.onText, hint, Modifier.focusRequester(field).testTag("research-field"), maxLines = if (up) 6 else 1, onFocus = { focused = it }) },
                { PiComposerAttachButton(tr("添加图片或文件", "Attach image or file"), box.onAttach, Modifier.testTag("research-attach")) },
                {
                    val label = now?.second?.let { levelName(it) } ?: other ?: tr("选择", "Choose")
                    val says = now?.let { (s, l) -> tr("${s.name}，${levelName(l)}。点按更改", "${s.name}, ${levelName(l)}. Tap to change") } ?: tr("$label。点按更改", "$label. Tap to change")
                    PiQuietPill(label, Modifier.height(32.dp).semantics { contentDescription = says }.testTag("research-level"), arrow = roomy,
                        leading = now?.first?.let { s -> { PiIcon(PiProviderIcons.of(s.maker()), size = PiIconSize.Inline, tint = PiTheme.palette.text) } }) { writing = focused; choosing = true }
                },
                {
                    if (box.working && !box.ready) PiComposerStopButton(tr("停止", "Stop"), PiTheme.palette.accent, box.onStop, Modifier.testTag("research-stop"))
                    else PiComposerSendButton(ready = box.ready, label = tr("发送", "Send"), onSend = box.onSend, modifier = Modifier.testTag("research-send"))
                },
            )) { (text, clip, pill, go), constraints ->
                val o = opened.coerceIn(0f, 1f)
                fun px(dp: Int) = dp.dp.roundToPx()
                val w = constraints.maxWidth; val any = Constraints(); val edge = px(7)
                val send = go.first().measure(any); val attach = clip.first().measure(any)
                val level = pill.first().measure(Constraints(maxWidth = (w * 0.5f).roundToInt()))
                // At rest it stands between the paperclip and the level; written, it has the whole width.
                val restX = edge + attach.width + px(4); val restEnd = w - edge - send.width - px(8) - level.width - px(4)
                val words = text.first().measure(Constraints.fixedWidth(if (up) w - px(32) else (restEnd - restX).coerceAtLeast(px(40))))
                val restHeight = send.height + 2 * edge
                val openHeight = edge + words.height + px(6) + send.height + edge
                val h = lerp(restHeight, openHeight, o)
                val row = h - edge - send.height
                layout(w, h) {
                    words.place(if (up) lerp(restX, px(16), o) else restX, if (up) lerp((restHeight - words.height) / 2, edge, o) else row + (send.height - words.height) / 2)
                    attach.place(edge, row)
                    level.place(lerp(restEnd + px(4), restX, o), row + (send.height - level.height) / 2)
                    send.place(w - edge - send.width, row)
                }
            }
        }
        if (choosing) LevelMenu(services, now, onDismiss = { choosing = false }, onLevel = { s, l -> choosing = false; onLevel(s, l) }, onModels = { choosing = false; writing = false; box.onModels() })
    }
}

/** The levels in the words of the app. A new one from the Mac keeps its own name. */
internal fun levelName(level: ResearchLevel): String = when (level.id) {
    "quick" -> tr("快速", "Quick"); "standard" -> tr("标准", "Standard"); "deep" -> tr("深入", "Deep"); "deepest" -> tr("最深", "Deepest"); else -> level.name
}
private fun levelAbout(level: ResearchLevel): String = when (level.id) {
    "quick" -> tr("直接回答", "Straight answer"); "standard" -> tr("查证后回答", "Looks it up"); "deep" -> tr("比较多个来源", "Compares several sources")
    "deepest" -> tr("持续深挖，完成后通知", "Keeps digging, tells you when done"); else -> level.about
}
private fun effortName(effort: String): String = when (effort) { "low" -> tr("低", "low"); "medium" -> tr("中", "medium"); "high" -> tr("高", "high"); else -> effort }

@Composable
private fun LevelMenu(services: List<ResearchService>, now: Pair<ResearchService, ResearchLevel>?, onDismiss: () -> Unit, onLevel: (ResearchService, ResearchLevel) -> Unit, onModels: () -> Unit) {
    var shown by remember { mutableStateOf(now?.first?.id ?: ResearchStore.choice?.service) }
    val service = services.firstOrNull { it.id == shown } ?: services.firstOrNull()
    PiMenuPanel(onDismiss, PiMenuPlacement.Above, Modifier.width(332.dp).testTag("research-levels"), alignEnd = true) {
        if (service != null) {
            PiSeg(services.map { it.name }, services.indexOf(service), { shown = services[it].id }, Modifier.padding(horizontal = PiSpacing.gutter).padding(bottom = PiSpacing.gutter), fillWidth = true,
                figure = { i, color -> PiIcon(PiProviderIcons.of(services[i].maker()), size = PiIconSize.Inline, tint = color) })
            for (level in service.levels) {
                // Another service shows the level that is in use, so that a change of service alone is one tap.
                val same = level.id == (now?.second?.id ?: ResearchStore.choice?.level)
                PiMenuRow(PiMenuItem(
                    levelName(level), selected = same && service.id == now?.first?.id, enabled = level.model != null, tag = "research-level-" + level.id,
                    about = if (level.model == null) tr("电脑上没有 ${level.called}", "No ${level.called} on your Mac") else levelAbout(level),
                    aside = level.called + " · " + effortName(level.effort),
                ) { onLevel(service, level) }, onDismiss = {})
            }
            HorizontalDivider(Modifier.padding(horizontal = PiSpacing.unit, vertical = PiSpacing.gutter), thickness = PiSpacing.hairlineThin, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f))
        }
        PiMenuRow(PiMenuItem(tr("其他模型", "Other models"), leads = true, tag = "research-other-models") { onModels() }, onDismiss = {})
    }
}
