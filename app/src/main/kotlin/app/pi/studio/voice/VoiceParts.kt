package app.pi.studio.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.pi.i18n.tr
import app.pi.studio.agent.AgentCharacter
import app.pi.studio.agent.AgentMessage
import app.pi.studio.agent.AgentPose
import app.pi.studio.agent.AgentStore
import app.pi.studio.agent.AgentView
import app.pi.ui.chat.MessageAction
import app.pi.ui.chat.activity.ACTIVITY_CARD_SHAPE
import app.pi.ui.components.PiComposerSendButton
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiStopSquareGlyph
import app.pi.ui.components.piClickable
import app.pi.ui.components.piQuietDisc
import app.pi.ui.components.piSurface
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.delay

/** A line about voice for the owner, shown for a few seconds where voice shows what it is doing. */
@Stable
internal class VoiceNotice {
    var line by mutableStateOf<String?>(null); private set
    /** Counts, so that the same line said twice is shown long enough. */
    var turn by mutableIntStateOf(0); private set
    fun say(text: String) { line = text; turn++ }
    fun clear() { line = null }
}

/** The Listen action on his words, or null where there is no voice. */
internal fun listenAction(key: String, text: String): MessageAction? {
    if (text.isBlank() || !StudioVoice.available) return null
    val reads = (StudioVoice.state as? VoiceState.Speaking)?.key == key
    return MessageAction(if (reads) PiIcons.Stop else PiIcons.VolumeUp, if (reads) tr("停止朗读", "Stop reading") else tr("朗读", "Listen")) { StudioVoice.listen(key, text) }
}

/**
 * What voice is doing, above the message box; a tap stops it. It also keeps voice to this screen and to what happens
 * in the conversation. [hidden]: something else covers the chat, and with it the way to stop. [onSent]: something spoken was sent.
 */
@Composable
internal fun VoiceStrip(view: AgentView?, messages: List<AgentMessage>, notice: VoiceNotice, hidden: Boolean = false, onSent: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val onPi = view?.onPi == true
    LaunchedEffect(onPi, view?.id, AgentStore.heard) { if (!onPi) StudioVoice.ask(context, null) else if (AgentStore.heard) StudioVoice.ask(context, AgentStore.artworkSource()) }
    if (!onPi) return
    val scene = remember(view, messages) { VoiceScene.ofAgent(messages, view.mood == "working", view.waiting) }
    LaunchedEffect(scene) { StudioVoice.see(scene) }
    var spoken by remember { mutableStateOf<String?>(null) }
    // Turned down, or taken by a package for itself: it will never be in the conversation, so nothing more is to be heard.
    LaunchedEffect(spoken, AgentStore.outbox, messages) {
        val name = spoken ?: return@LaunchedEffect
        val waits = AgentStore.outbox.any { it.id == name && !it.refused } || messages.any { it.id.startsWith("wait:") }
        if (!waits) { spoken = null; StudioVoice.settled() }
    }
    LaunchedEffect(hidden) { if (hidden) StudioVoice.stop() }
    // He has finished without words to read, such as with only a card, or there is no turn at all.
    val idle = StudioVoice.state is VoiceState.Waiting && view.mood == "idle"
    LaunchedEffect(idle) { if (idle) { delay(SILENT_MS); StudioVoice.silent() } }
    val linked = AgentStore.heard && view.link == "live"
    LaunchedEffect(linked) { if (!linked) { delay(LOST_MS); StudioVoice.lost() } }
    val sent by rememberUpdatedState(onSent)
    DisposableEffect(notice) {
        val box = VoiceBox({ AgentStore.draft }, { AgentStore.edit(it, typed = false) }, { spoken = AgentStore.send(); sent() })
        StudioVoice.box = box
        StudioVoice.tell = { notice.say(it.text()) }
        StudioVoice.connected = { AgentStore.heard && AgentStore.view?.link == "live" }
        onDispose {
            if (activity?.isChangingConfigurations != true) StudioVoice.stop()
            if (StudioVoice.box === box) { StudioVoice.box = null; StudioVoice.tell = {} }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (activity?.isChangingConfigurations != true) StudioVoice.stop() }
    LaunchedEffect(notice.turn) { if (notice.line != null) { delay(NOTICE_MS); notice.clear() } }

    val state = StudioVoice.state
    val quiet = state == VoiceState.Quiet
    val words = if (quiet) notice.line ?: return else state.words()
    // The owner looks away while he listens, and a dark screen would end it.
    val window = LocalView.current
    DisposableEffect(window, quiet) { window.keepScreenOn = !quiet; onDispose { window.keepScreenOn = false } }
    val palette = PiTheme.palette
    Row(
        Modifier.padding(horizontal = PiSpacing.composerPageMargin).padding(bottom = PiSpacing.blockGap).widthIn(max = 480.dp).fillMaxWidth()
            .piSurface(depth = PiDepth.Flat, shape = ACTIVITY_CARD_SHAPE, containerColor = lerp(palette.cardBg, palette.accent, 0.055f), borderColor = palette.accent.copy(alpha = 0.44f))
            .piClickable(role = Role.Button, onClickLabel = if (quiet) tr("关闭", "Close") else tr("停止", "Stop"), haptic = PiHaptic.Tick, onClick = { notice.clear(); StudioVoice.stop() })
            .heightIn(min = 48.dp).padding(horizontal = 12.dp).testTag("voice-strip"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(Modifier.size(40.dp, 44.dp).clipToBounds().wrapContentSize(Alignment.BottomCenter, unbounded = true)) {
            AgentCharacter(state.pose(), scale = 0.5f, disc = false, stand = 38.dp)
        }
        Text(words, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = PiTheme.text.meta.copy(fontWeight = FontWeight.Medium),
            color = palette.text, maxLines = if (quiet) 3 else 1, overflow = TextOverflow.Ellipsis)
        // A cross drops what was said; the square in the message box means it is finished. The whole strip takes the tap.
        Box(Modifier.size(32.dp).piQuietDisc(), contentAlignment = Alignment.Center) {
            PiIcon(PiIcons.Close, size = PiIconSize.Inline, tint = palette.accent)
        }
    }
}

private const val NOTICE_MS = 7_000L
private const val SILENT_MS = 5_000L
/** A Mac that only restarts its daemon is back before this. */
private const val LOST_MS = 15_000L

private fun VoiceState.pose() = when (this) {
    VoiceState.Quiet, VoiceState.Listening -> AgentPose.Ask
    is VoiceState.Speaking -> AgentPose.Greet
    else -> AgentPose.Work
}

private fun VoiceState.words() = when (this) {
    VoiceState.Quiet -> ""
    VoiceState.Listening -> tr("正在听…", "Listening…")
    VoiceState.Understanding -> tr("正在识别…", "Understanding…")
    is VoiceState.Understood -> tr("正在发送…", "Sending…")
    is VoiceState.Waiting -> tr("正在等他回答…", "Waiting for his answer…")
    is VoiceState.Speaking -> tr("正在朗读", "Reading aloud")
}

private fun VoiceNote.text() = when (this) {
    VoiceNote.NothingHeard -> tr("没有听到内容", "Nothing was heard")
    VoiceNote.CardWaits -> tr("有一张卡片在等你确认，语音不能代替。你说的话留在输入框里，没有发送", "A card waits for your press; voice cannot answer it. What you said is in the message box, not sent")
    VoiceNote.Lost -> tr("与电脑的连接断开了，语音已停止", "The connection to your computer was lost, so voice stopped")
    VoiceNote.Off -> tr("电脑上没有设置语音", "Voice is not set up on your computer")
    VoiceNote.Limit -> tr("本月的语音额度已用完", "This month's voice limit is used up")
    VoiceNote.Key -> tr("语音服务不接受电脑上的设置", "The voice service does not accept your computer's setup")
    VoiceNote.Busy -> tr("语音服务正忙，请稍后再试", "The voice service is busy. Try again in a moment")
    VoiceNote.Unreachable -> tr("无法连接语音服务", "The voice service cannot be reached")
    VoiceNote.NoSound -> tr("现在无法使用麦克风或扬声器", "The microphone or speaker cannot be used right now")
}

/** The Talk button of the message box. */
@Composable
internal fun VoiceTalkButton(notice: VoiceNotice) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val prefs = remember(context) { context.getSharedPreferences("pi_studio_voice.v1", Context.MODE_PRIVATE) }
    fun mayAsk() = activity?.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO) == true
    var asked by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        when {
            granted -> StudioVoice.press()
            !prefs.getBoolean("explained", false) -> {
                prefs.edit { putBoolean("explained", true) }
                notice.say(tr("没有麦克风权限就不能说话，其他功能不受影响。再按一次可以重新授权", "Talking needs the microphone. Everything else works without it. Press again to allow it"))
            }
            // Android did not ask any more: the way back is its own page. Who was asked and said no is left alone.
            !asked -> runCatching {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            }
        }
    }
    val listening = StudioVoice.state == VoiceState.Listening
    PiComposerSendButton(
        ready = true,
        label = if (listening) tr("说完了", "Done speaking") else tr("说话", "Talk"),
        onSend = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) StudioVoice.press()
            else { asked = mayAsk(); ask.launch(Manifest.permission.RECORD_AUDIO) }
        },
        modifier = Modifier.testTag("voice-talk"),
        quiet = !listening,
        glyph = { if (listening) PiStopSquareGlyph(it) else PiIcon(PiIcons.Mic, size = PiIconSize.Control, tint = it) },
    )
}
