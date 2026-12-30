package app.pi.studio.agent

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.pi.i18n.tr
import app.pi.ui.chat.activity.ACTIVITY_CARD_SHAPE
import app.pi.ui.chat.activity.ActivityStatusEmblem
import app.pi.ui.chat.activity.rememberActivityPulse
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSecondaryButton
import app.pi.ui.components.PiSheetActionBar
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.piSurface
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.delay

/** What he asks the owner to do on his screen, and the run that waits for it. */
internal data class ComputerRequest(val run: String, val reason: String)

/** The agent's screen over the whole chat (openspec agent-live-view). [request]: what he waits for, if anything. */
@Composable
internal fun AgentComputerLayer(computer: AgentComputer, request: ComputerRequest?, covered: Boolean, onClose: () -> Unit) {
    val activity = LocalActivity.current
    DisposableEffect(computer) { computer.open(); onDispose { if (activity?.isChangingConfigurations != true) computer.close() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { computer.away() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { computer.back() }
    BackHandler(enabled = !covered, onBack = onClose)
    // On its side a phone has no height to spare: everything goes into one row.
    val low = LocalConfiguration.current.screenHeightDp < 480
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            // Nothing beneath may be touched through it.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)).testTag("agent-computer"),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp), if (low) Arrangement.spacedBy(10.dp) else Arrangement.SpaceBetween, Alignment.CenterVertically) {
            RoundButton(PiIcons.Close, tr("关闭画面", "Close the screen"), onClick = onClose)
            NamePlate(plate(computer), if (low) Modifier else Modifier.weight(1f, fill = false).padding(horizontal = 8.dp), outlined = true)
            if (low) {
                Note(computer, request, lines = 2, Modifier.weight(1f))
                PiSheetActionBar(Modifier.weight(1f)) { Actions(computer, request, onClose) }
            } else Spacer(Modifier.size(48.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Picture(computer)
            if (computer.phase != AgentComputer.Phase.Live) Waiting(computer)
        }
        if (!low) Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Note(computer, request, lines = 4)
            PiSheetActionBar { Actions(computer, request, onClose) }
        }
    }
}

@Composable
private fun Picture(computer: AgentComputer, glance: Boolean = false) {
    val page = computer.page ?: return
    key(page.serial) {
        AndroidView(
            { context -> AgentScreenPage.view(context, page.url, page.control, glance) { computer.heard(page.serial, it) } ?: android.view.View(context).also { computer.heard(page.serial, "failed") } },
            Modifier.fillMaxSize().testTag("agent-computer-page"),
            onRelease = { (it as? android.webkit.WebView)?.run { stopLoading(); destroy() } },
        )
    }
}

/**
 * His screen in small, on the message box, while he uses it (openspec live-view-in-chat). Folded it is one row, made like
 * the "Working…" card of the main chat, with the live picture in it. Unfolded the same picture stands below the row, and
 * a touch on it opens the full screen. While there is no picture the row is not there either.
 */
@Composable
internal fun AgentLiveStrip(computer: AgentComputer, name: String, working: Boolean, unfolded: Boolean, onMinimize: () -> Unit, onFold: () -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val activity = LocalActivity.current
    DisposableEffect(computer) { computer.open(glance = true); onDispose { if (activity?.isChangingConfigurations != true) computer.close() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { computer.away() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { computer.back() }
    val failed = computer.phase == AgentComputer.Phase.Failed
    // He still drives, or this would not be here: look again now and then.
    LaunchedEffect(failed) { if (failed) { delay(10_000); computer.restart() } }
    if (failed) return
    val palette = PiTheme.palette
    val turn by animateFloatAsState(if (unfolded) 90f else 0f, PiMotion.tweenQuick(), label = "live-chevron")
    val fold = if (unfolded) tr("收起画面", "Fold his screen") else tr("展开画面", "Unfold his screen")
    val full = tr("以全屏打开${name}的画面", "Open $name’s screen in full")
    // One layout for both, so that folding only moves the picture and never loads it again.
    Layout(
        modifier = modifier.widthIn(max = 480.dp).fillMaxWidth().piSurface(
            depth = PiDepth.Flat, shape = ACTIVITY_CARD_SHAPE,
            containerColor = if (working) lerp(palette.cardBg, palette.accent, 0.055f) else palette.cardBg,
            borderColor = if (working) palette.accent.copy(alpha = 0.44f) else palette.borderMuted.copy(alpha = 0.64f),
        ).testTag("agent-live"),
        content = {
            Row(
                Modifier.fillMaxWidth().piClickable(role = Role.Button, onClickLabel = fold, haptic = PiHaptic.Tick, onClick = onFold)
                    .heightIn(min = 48.dp).padding(end = 12.dp).testTag("agent-live-row"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val minimize = tr("最小化电脑画面", "Minimize computer preview")
                Box(Modifier.size(48.dp).testTag("agent-live-minimize")
                    .piClickable(role = Role.Button, haptic = PiHaptic.Tick, onClick = onMinimize)
                    .semantics { contentDescription = minimize }, contentAlignment = Alignment.Center) {
                    PiIcon(PiIcons.Remove, size = PiIconSize.Control, tint = palette.text)
                }
                if (working) ActivityStatusEmblem(isRunning = true, activeTone = palette.accent, pulse = rememberActivityPulse())
                else PiIcon(PiIcons.Monitor, Modifier.padding(horizontal = 2.dp), size = PiIconSize.Control, tint = palette.muted)
                Text(if (working) tr("正在使用他的电脑", "Using his computer") else tr("他的画面", "His screen"), Modifier.weight(1f).padding(start = 9.dp, end = if (unfolded) 9.dp else THUMB + 18.dp),
                    style = PiTheme.text.meta.copy(fontWeight = FontWeight.Medium), color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                PiIcon(PiIcons.ChevronRight, Modifier.graphicsLayer { rotationZ = turn }, size = PiIconSize.Inline, tint = if (working) palette.accent.copy(alpha = 0.85f) else palette.muted)
            }
            Box(Modifier.clip(if (unfolded) PiShapes.cardInner else PiShapes.dialog).background(palette.pageBg)) {
                Picture(computer, glance = true)
                // Takes the touch, so that it never reaches his screen.
                val touch = if (unfolded) onOpen else onFold
                Box(Modifier.matchParentSize().testTag("agent-live-picture").clickable(interactionSource = null, indication = null, role = Role.Button, onClick = touch)
                    .then(if (unfolded) Modifier.semantics { contentDescription = full } else Modifier.clearAndSetSemantics { testTag = "agent-live-picture" }))
            }
        },
    ) { (row, picture), limits ->
        val head = row.measure(limits.copy(minHeight = 0))
        val margin = 8.dp.roundToPx()
        // Always as large as unfolded. Folded it is only drawn small: a page that changes its size is zoomed and cut.
        val wide = head.width - 2 * margin
        val shown = picture.measure(Constraints.fixed(wide, (wide / 1.6f).toInt()))
        layout(head.width, if (unfolded) head.height + shown.height + margin else head.height) {
            head.place(0, 0)
            if (unfolded) shown.place(margin, head.height)
            else {
                val small = THUMB.toPx() / shown.width
                shown.placeWithLayer(head.width - THUMB.roundToPx() - 34.dp.roundToPx(), ((head.height - shown.height * small) / 2).toInt()) {
                    transformOrigin = TransformOrigin(0f, 0f); scaleX = small; scaleY = small
                }
            }
        }
    }
}
private val THUMB = 56.dp

/** What went wrong, or else what he asks for. */
@Composable
private fun Note(computer: AgentComputer, request: ComputerRequest?, lines: Int, modifier: Modifier = Modifier) {
    val say = trouble(computer.trouble) ?: request?.reason
    if (say.isNullOrBlank()) Spacer(modifier)
    else Text(say, modifier.testTag("agent-computer-note").semantics { liveRegion = LiveRegionMode.Polite }, maxLines = lines, overflow = TextOverflow.Ellipsis,
        style = PiType.body, color = if (computer.trouble != null) PiTheme.palette.warning else MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun RowScope.Actions(computer: AgentComputer, request: ComputerRequest?, onClose: () -> Unit) {
    val ready = !computer.busy
    val wide = Modifier.weight(1f)
    if (request != null) PiSecondaryButton(tr("跳过", "Skip"), { computer.answer(request.run, done = false, onDone = onClose) }, wide.testTag("agent-computer-skip"), enabled = ready)
    when {
        computer.lease == null -> PiPrimaryButton(tr("由我操作", "Take control"), computer::take, wide.testTag("agent-computer-take"), enabled = ready && computer.phase == AgentComputer.Phase.Live)
        request != null -> PiPrimaryButton(tr("我做完了", "I’m done"), { computer.answer(request.run, done = true, onDone = onClose) }, wide.testTag("agent-computer-done"), enabled = ready)
        else -> PiPrimaryButton(tr("交还给他", "Hand back"), computer::handBack, wide.testTag("agent-computer-give"), enabled = ready)
    }
}

@Composable
private fun Waiting(computer: AgentComputer) = Column(
    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp).testTag("agent-computer-waiting"),
    verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
) {
    if (computer.phase == AgentComputer.Phase.Failed) {
        Text(tr("看不到他的画面。", "His screen can’t be shown."), style = PiType.body, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
        PiSecondaryButton(tr("重试", "Try again"), computer::restart, Modifier.testTag("agent-computer-retry"))
    } else {
        PiSpinner(size = 26.dp)
        Text(if (computer.phase == AgentComputer.Phase.Waking) tr("正在唤醒他的电脑…", "Waking his computer…") else tr("正在连接…", "Connecting…"),
            style = PiType.body, color = PiTheme.palette.muted)
    }
}

private fun plate(computer: AgentComputer) = when {
    computer.phase == AgentComputer.Phase.Failed -> AgentPlate(tr("没有画面", "No picture"), AgentPlate.Tone.Trouble)
    computer.lease != null -> AgentPlate(tr("由你操作", "You have control"), AgentPlate.Tone.Busy)
    else -> AgentPlate(tr("他的电脑", "His computer"), AgentPlate.Tone.Name)
}
private fun trouble(what: AgentComputer.Trouble?): String? = when (what) {
    AgentComputer.Trouble.Refused -> tr("现在无法由你操作，请稍后再试。", "You can’t take control right now. Try again in a moment.")
    AgentComputer.Trouble.Ended -> tr("你的操作已结束，画面仍可观看。", "Your control ended. You can still watch.")
    AgentComputer.Trouble.TooLate -> tr("他已不再等待。", "He is no longer waiting.")
    AgentComputer.Trouble.Unreached -> tr("没有送达，请重试。", "That didn’t get through. Try again.")
    null -> null
}
