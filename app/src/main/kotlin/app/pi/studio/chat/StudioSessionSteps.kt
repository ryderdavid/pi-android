package app.pi.studio.chat

import android.app.Application
import app.pi.engine.PiEngineSession
import app.pi.remote.RemoteTailscaleTransport
import app.pi.studio.StudioProfile
import app.pi.studio.StudioSettings
import app.pi.ui.Boot
import app.pi.ui.PiSessionViewModel
import app.pi.ui.afterSessionReplaced
import app.pi.ui.call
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

/** The workspace id of Chat on the Mac daemon. */
internal const val CHAT_WORKSPACE = "knowledge"

/** The live Mac transport, or null when the session runs on the phone or is between engines. */
internal fun PiSessionViewModel.studioTransport(): RemoteTailscaleTransport? =
    host.session.value?.process as? RemoteTailscaleTransport

/** True when the attached engine is the Mac's Chat workspace. */
internal fun PiSessionViewModel.inStudioChat(): Boolean = studioTransport()?.workspace == CHAT_WORKSPACE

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
 * Opens a session that belongs to another Mac workspace: attach to [workspaceId] first, then
 * switch to the session's file in that engine. A session never runs in another workspace's engine.
 */
internal fun PiSessionViewModel.openSessionInWorkspace(summary: app.pi.session.SessionSummary, workspaceId: String) {
    // The file's Mac path, read through this engine's library before the switch replaces it.
    val path = guestSessionPath(summary.file)
    if (path == null) {
        fail(app.pi.i18n.tr("找不到会话文件：${summary.file.name}", "Session file not found: ${summary.file.name}"))
        return
    }
    if (isTurnRunning()) {
        pushNotice(
            app.pi.i18n.tr("Pi 正在工作。请等待或停止当前回合后再试。", "Pi is still working. Stop or wait for it to finish, then try again."),
            app.pi.protocol.Notice.Tone.Warning,
        )
        return
    }
    val generation = ++sessionOpenGeneration
    val couldNotOpen = app.pi.i18n.tr("无法在该项目中打开会话。", "Couldn't open the session in that project.")
    viewModelScope.launch {
        val saved = loadStudioProfile(getApplication())
        if (saved == null) { fail(couldNotOpen); return@launch }
        android.util.Log.i("PiStudio", "open session in another workspace")
        if (!switchStudioAwait(StudioProfile(saved.endpoint, saved.token, workspaceId))) {
            if (generation == sessionOpenGeneration) fail(couldNotOpen)
            return@launch
        }
        if (awaitAttached(workspaceId, null, timeoutMs = 30_000L) == null) {
            if (generation == sessionOpenGeneration) fail(couldNotOpen)
            return@launch
        }
        // Let the new session's extensions finish starting before its session is replaced.
        if (!host.lastBootReusedConnection) kotlinx.coroutines.delay(600)
        if (generation != sessionOpenGeneration) return@launch
        call(app.pi.i18n.tr("切换会话", "Switch session")) { api ->
            withInternalSessionTransition {
                val result = api.switchSession(path)
                if (result.cancelled) {
                    pushNotice(app.pi.i18n.tr("扩展取消了切换会话", "An extension cancelled switching sessions"), app.pi.protocol.Notice.Tone.Warning)
                    return@withInternalSessionTransition
                }
                afterSessionReplaced()
                requestNav(app.pi.ui.NavRequest.Chat)
            }
        }
    }
}
