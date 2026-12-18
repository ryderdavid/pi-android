package app.pi.studio.chat

import android.app.Application
import app.pi.engine.PiEngineSession
import app.pi.remote.RemoteTailscaleTransport
import app.pi.studio.StudioProfile
import app.pi.studio.StudioSettings
import app.pi.ui.Boot
import app.pi.ui.PiSessionViewModel
import app.pi.ui.switchStudio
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
