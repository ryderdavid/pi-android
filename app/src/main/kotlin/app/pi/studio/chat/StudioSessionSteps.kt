package app.pi.studio.chat

import android.app.Application
import app.pi.engine.PiEngineSession
import app.pi.engine.PiEngineHost
import app.pi.remote.RemoteTailscaleTransport
import app.pi.studio.SCRATCH_WORKSPACE
import app.pi.studio.StudioProfile
import app.pi.studio.StudioSettings
import app.pi.ui.Boot
import app.pi.ui.PiSessionViewModel
import app.pi.ui.beginFreshChat
import app.pi.ui.beginOpening
import app.pi.ui.switchSessionImpl
import app.pi.ui.endFreshChat
import app.pi.ui.switchStudio
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** The live Mac transport, or null when the session runs on the phone or is between engines. */
internal fun PiSessionViewModel.studioTransport(): RemoteTailscaleTransport? =
    host.session.value?.process as? RemoteTailscaleTransport

/** True when the attached engine is the Mac's Scratch workspace. */
internal fun PiSessionViewModel.inStudioScratch(): Boolean = studioTransport()?.workspace == SCRATCH_WORKSPACE

/** The saved Mac pairing, or null when the phone was never paired (or the key store refused). */
internal suspend fun loadStudioProfile(app: Application): StudioProfile? = withContext(Dispatchers.IO) {
    runCatching { StudioSettings(app).load() }.getOrNull()
}

/** [switchStudio] as a suspend call. Must run on the main thread, like the callback version. */
internal suspend fun PiSessionViewModel.switchStudioAwait(profile: StudioProfile): Boolean =
    suspendCancellableCoroutine { cont ->
        switchStudio(profile) { ok -> if (cont.isActive) cont.resume(ok) }
    }

/** True when a live engine is attached and a turn could be sent. */
internal fun PiSessionViewModel.UiState.engineLive(): Boolean =
    boot is Boot.Ready && (engine == PiEngineSession.EngineState.Ready || engine == PiEngineSession.EngineState.Busy)

/**
 * Waits until an engine attached to [workspace] reports a session id that is not [notSessionId].
 * Returns that id, or null after [timeoutMs].
 */
internal suspend fun PiSessionViewModel.awaitAttached(
    workspace: String?,
    notSessionId: String?,
    timeoutMs: Long = 60_000L,
): String? = withTimeoutOrNull(timeoutMs) {
    combine(state, host.session) { ui, engine ->
        val transport = engine?.process as? RemoteTailscaleTransport
        val id = ui.meta.sessionId
        val workspaceOk = workspace == null || transport?.workspace == workspace
        if (ui.engineLive() && workspaceOk && id != null && id != notSessionId) id else null
    }.first { it != null }
}

/**
 * Shows a conversation that is live in another Mac process ([sessionId]), or asks the daemon to
 * open [sessionFile] in a fresh process first. The phone only changes which process it watches: the
 * one it leaves keeps running, turn included (openspec list-all-studio-projects-in-sessions D3).
 */
internal fun PiSessionViewModel.openStudioConversation(
    workspaceId: String,
    sessionId: String?,
    sessionFile: String?,
    /** The conversation already on screen for this, from [beginOpening]. */
    opening: Long? = null,
) {
    val generation = ++sessionOpenGeneration
    val shown = opening ?: beginOpening(workspaceId, title = null, file = sessionFile)
    val couldNotOpen = app.pi.i18n.tr("无法打开这个会话。", "Couldn't open that session.")
    viewModelScope.launch {
        var opened = false
        try {
            val saved = loadStudioProfile(getApplication())
            val profile = saved?.let { StudioProfile(it.endpoint, it.token, workspaceId) }
            val id = sessionId ?: profile?.let {
                runCatching { withContext(Dispatchers.IO) { it.api().openFile(workspaceId, requireNotNull(sessionFile)).id } }.getOrNull()
            }
            if (!awaitSwitchable(generation)) return@launch
            if (profile == null || id == null) { fail(couldNotOpen); return@launch }
            android.util.Log.i("PiStudio", "open conversation " + (if (sessionId != null) "live" else "from file"))
            withContext(Dispatchers.IO) { StudioSettings(getApplication()).rememberSession(profile, id) }
            if (!switchStudioAwait(profile) || !awaitFreshAttached(workspaceId)) {
                if (generation == sessionOpenGeneration) fail(couldNotOpen)
                return@launch
            }
            opened = generation == sessionOpenGeneration
        } finally {
            endFreshChat(shown, opened)
        }
    }
}

/** Waits for a switch already under way to finish. False when the owner has asked for something else since. */
private suspend fun PiSessionViewModel.awaitSwitchable(generation: Long): Boolean {
    withTimeoutOrNull(30_000L) {
        while (generation == sessionOpenGeneration && (bootInFlight || engineTransition)) kotlinx.coroutines.delay(20)
    }
    return generation == sessionOpenGeneration && !bootInFlight && !engineTransition
}

/**
 * Opens a brand-new conversation in [workspaceId] in a fresh Mac daemon process, leaving the
 * currently attached process running its turn uninterrupted.
 */
internal fun PiSessionViewModel.openFreshStudioSession(
    workspaceId: String,
    draft: String? = null,
    shown: Long? = null,
) {
    val fresh = shown ?: beginFreshChat(workspaceId) ?: return
    val generation = ++sessionOpenGeneration
    val couldNotOpen = app.pi.i18n.tr("无法新建会话。", "Couldn't start a new session.")
    viewModelScope.launch {
        var opened = false
        try {
            val saved = loadStudioProfile(getApplication())
            val profile = saved?.let { StudioProfile(it.endpoint, it.token, workspaceId) }
            val id = profile?.let {
                runCatching { withContext(Dispatchers.IO) { it.api().open(workspaceId, existing = null, fresh = place == app.pi.di.SessionPlace.Research).id } }.getOrNull()
            }
            if (!awaitSwitchable(generation)) return@launch
            if (profile == null || id == null) { fail(couldNotOpen); return@launch }
            val reservation = PiEngineHost.FreshStudio(profile.endpoint, workspaceId, id)
            host.freshStudioSession = reservation
            try {
                if (!switchStudioAwait(profile) || !awaitFreshAttached(workspaceId) ||
                    studioTransport()?.sessionId != id) {
                    if (generation == sessionOpenGeneration) fail(couldNotOpen)
                    return@launch
                }
            } finally {
                if (host.freshStudioSession === reservation) host.freshStudioSession = null
            }
            if (generation != sessionOpenGeneration) return@launch
            opened = true
            if (draft != null) StudioPendingDraft.text.value = draft
        } finally {
            endFreshChat(fresh, opened)
        }
    }
}

/** Change only the destination of an empty draft. Never transfer a submitted message. */
internal fun PiSessionViewModel.chooseDraftProject(workspace: String) {
    val opening = state.value.fresh
    if (opening != null) {
        if (opening.existing != null || opening.sent.isNotEmpty() || opening.workspaceId == workspace) return
        endFreshChat(opening.id, opened = false)
    } else if (studioTransport()?.workspace == workspace) return
    openFreshStudioSession(workspace)
}

/** [awaitAttached] that gives up as soon as the boot fails, so its error page is not hidden. */
private suspend fun PiSessionViewModel.awaitFreshAttached(workspaceId: String): Boolean =
    withTimeoutOrNull(30_000L) {
        combine(state, host.session) { ui, engine ->
            when {
                ui.boot is Boot.Failed -> false
                ui.engineLive() && ui.meta.sessionId != null &&
                    (engine?.process as? RemoteTailscaleTransport)?.workspace == workspaceId -> true
                else -> null
            }
        }.first { it != null }
    } == true && run {
        // Attaching replaces the rows with the session's history, which would wipe a message sent
        // before it lands. `history` is null from the switch until then, and stays null if the load
        // fails, so do not wait for it for ever.
        withTimeoutOrNull(5_000L) { state.first { it.history != null } }
        true
    }

/**
 * Opens a session row from the drawer. On the computer, asks the daemon which conversations are
 * live first, so the choice never loads a file into a process that holds another conversation.
 */
internal fun PiSessionViewModel.openSessionRow(
    summary: app.pi.session.SessionSummary,
    targetWorkspace: String?,
    isActive: Boolean,
    onOpened: () -> Unit,
) {
    // Its chats open in their own place, wherever the way to them was.
    if (place == app.pi.di.SessionPlace.Coding && app.pi.studio.research.ResearchStore.owns(targetWorkspace)) { app.pi.studio.research.ResearchStore.opening = summary; return }
    // The conversation on screen, with nothing else being opened over it.
    if (isActive && state.value.fresh == null) return onOpened()
    val transport = studioTransport()
    if (transport == null && !engineTransition && !bootInFlight) {
        if (isActive) endFreshChat(state.value.fresh?.id, opened = false) else switchSession(summary)
        return onOpened()
    }
    val file = guestSessionPath(summary.file)
    val shown = beginOpening(targetWorkspace ?: transport?.workspace, summary.displayName, file)
    val generation = ++sessionOpenGeneration
    onOpened()
    viewModelScope.launch {
        // Tapped while another switch is under way: decide once it has settled.
        if (!awaitSwitchable(generation)) return@launch
        val transport = studioTransport()
        if (transport == null) return@launch switchSessionImpl(summary, shown)
        val live = withContext(Dispatchers.IO) { runCatching { transport.api.liveSessions() } }
        if (generation != sessionOpenGeneration) return@launch
        if (live.isFailure) {
            endFreshChat(shown, opened = false)
            fail(app.pi.i18n.tr("无法连接电脑。", "Couldn't reach your computer."))
            return@launch
        }
        // Add the connections this phone holds: an older daemon in the chain cannot list them itself.
        val known = live.getOrNull()?.let { listed -> listed + host.studioConnections().filter { c -> listed.none { it.id == c.id } } }
        val route = app.pi.studio.sessionOpenRoute(transport.workspace, transport.sessionId, targetWorkspace, file, known)
        val warn = { text: String ->
            endFreshChat(shown, opened = false)
            pushNotice(text, app.pi.protocol.Notice.Tone.Warning)
        }
        when (route) {
            app.pi.studio.SessionOpenRoute.AlreadyOpen -> endFreshChat(shown, opened = true)
            app.pi.studio.SessionOpenRoute.InPlace -> {
                // Only an older daemon reaches here with a turn running: reloading would stop it.
                if (known == null && isTurnRunning()) {
                    return@launch warn(app.pi.i18n.tr("Pi 正在工作。请等它结束后再试。", "Pi is still working. Wait for it to finish, then try again."))
                }
                switchSessionImpl(summary, shown)
            }
            is app.pi.studio.SessionOpenRoute.Attach -> { openStudioConversation(route.workspaceId, route.sessionId, file, shown) }
            is app.pi.studio.SessionOpenRoute.OpenFile -> { openStudioConversation(route.workspaceId, null, route.sessionFile, shown) }
            app.pi.studio.SessionOpenRoute.Unavailable ->
                warn(app.pi.i18n.tr("这个文件夹在电脑上已不可用，无法在这里打开该会话。", "This folder is no longer available on your computer, so the session can't be opened here."))
            app.pi.studio.SessionOpenRoute.NeedsNewerDaemon ->
                warn(app.pi.i18n.tr("请先更新电脑上的 Pi Studio，再打开其他项目的会话。", "Update Pi Studio on your computer to open sessions from other projects."))
        }
    }
}
