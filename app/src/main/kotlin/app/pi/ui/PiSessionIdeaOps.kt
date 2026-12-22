package app.pi.ui

/**
 * Idea mode (openspec unify-chat-into-idea-mode D1). The host owns the state: `/idea on|off` goes through
 * the prompt path, where pi runs an extension command in its own process, even mid-turn, and adds no
 * message (`agent-session.js` prompt → `_tryExecuteExtensionCommand`). So nothing is echoed into the
 * transcript; the new state arrives as the `idea` status ([app.pi.host.ExtUiState.ideaMode]).
 */
internal fun PiSessionViewModel.setIdeaMode(on: Boolean) {
    if (holdForFreshChat { setIdeaMode(on) }) return
    val engine = session ?: return
    engine.fire("session.prompt", app.pi.host.sendArgs(if (on) "/idea on" else "/idea off", emptyList()))
}
