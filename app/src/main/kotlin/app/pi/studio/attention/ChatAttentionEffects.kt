package app.pi.studio.attention

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import app.pi.i18n.tr
import app.pi.remote.RemoteTailscaleTransport
import app.pi.studio.agent.AgentStore
import app.pi.studio.chat.engineLive
import app.pi.studio.chat.openSessionRow
import app.pi.studio.library.sessionRecordKey
import app.pi.ui.PiSessionViewModel
import java.io.File
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import app.pi.studio.agent.StudioPlacesEffects
import app.pi.studio.research.ResearchStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Tells [StudioAttention] which chat the owner is looking at, opens the chat of a tapped notification,
 * and asks once for permission to notify. [chatShown]: the chat is the visible page, with nothing over it.
 */
@Composable
internal fun ChatAttentionEffects(
    session: PiSessionViewModel,
    chatShown: Boolean,
    /** The owner's agent is the visible page, with nothing over it. */
    agentShown: Boolean,
    onOpenChat: () -> Unit,
    onOpenAgent: () -> Unit,
    onOpenResearch: () -> Unit,
) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val foreground = lifecycle.isAtLeast(Lifecycle.State.STARTED)
    val chat by remember(session) {
        // While another chat is being opened, the page already shows that one, not the attached session.
        session.state.map { s -> if (s.fresh != null) null else s.meta.sessionFile?.let(::sessionRecordKey) }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    val agent = AgentStore.summary?.id
    val researched = ResearchStore.looking
    LaunchedEffect(chat, chatShown, agentShown, agent, researched, foreground) {
        val page = researched ?: if (agentShown) agent?.let(AttentionRules::agentKey) else chat.takeIf { chatShown }
        StudioAttention.looking(page.takeIf { foreground }, foreground)
    }
    DisposableEffect(Unit) { onDispose { StudioAttention.looking(null, false) } }

    // From a notice, a card or a link, wherever it is.
    val toResearch = ResearchStore.opening
    LaunchedEffect(toResearch) { if (toResearch != null) onOpenResearch() }
    val opening = StudioAttention.opening
    LaunchedEffect(opening) {
        val wanted = opening ?: return@LaunchedEffect
        if (wanted.agent) {
            // Its page shows by itself whether the Mac can be reached.
            StudioAttention.opening = null
            onOpenAgent()
            return@LaunchedEffect
        }
        if (ResearchStore.owns(wanted.workspaceId)) {
            ResearchStore.opening = wanted.row(File(wanted.sessionFile))
            StudioAttention.opening = null
            return@LaunchedEffect
        }
        onOpenChat()
        // After a cold start the Mac is still being connected.
        val ready = withTimeoutOrNull(45_000L) {
            combine(session.state, session.host.session) { ui, engine -> ui.engineLive() && engine?.process is RemoteTailscaleTransport }.first { it }
        }
        if (ready == null) {
            session.pushNotice(tr("无法连接电脑。", "Couldn't reach your computer."), app.pi.protocol.Notice.Tone.Warning)
        } else {
            val file = session.sessionLibrary.hostFileOf(wanted.sessionFile) ?: File(wanted.sessionFile)
            val current = session.state.value.meta.sessionFile?.let(::sessionRecordKey) == wanted.id
            session.openSessionRow(wanted.row(file), wanted.workspaceId, isActive = current, onOpened = {})
        }
        StudioAttention.opening = null
    }

    StudioPlacesEffects(session, chatShown, onOpenAgent)
    AskToNotify(session)
}

/** Android's own question, once, the first time this phone is connected to a Mac. Settings has the way back. */
@Composable
private fun AskToNotify(session: PiSessionViewModel) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(session) {
        val prefs = context.getSharedPreferences("pi_studio_attention.v1", Context.MODE_PRIVATE)
        if (prefs.getBoolean("asked", false)) return@LaunchedEffect
        combine(session.state, session.host.session) { ui, engine -> ui.engineLive() && engine?.process is RemoteTailscaleTransport }.first { it }
        prefs.edit().putBoolean("asked", true).apply()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
