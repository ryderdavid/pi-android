package app.pi.ui.screens

/**
 * What the conversation header calls a session, and when a rename deserves a notice.
 *
 * Names come from Pi's `setSessionName` (the user, or the `pi-session-naming` package on the
 * Mac). Until there is one, the header shows the first prompt instead of a generic label, and
 * the generic label is left to the caller for a session with no prompt yet.
 */
internal object SessionTitles {
    /** The session name, else the first prompt on one line, else null. */
    fun header(name: String?, firstPrompt: String?): String? =
        name?.trim()?.takeIf { it.isNotEmpty() }
            ?: firstPrompt?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * The new name when a session-info event renames a session that already had a name, else
     * null. A first name needs no notice (the header changing says enough), and the app's own
     * rename sets the name before its event arrives, so it never reaches here as a change.
     */
    fun renamedTo(previous: String?, next: String?): String? {
        val before = previous?.trim().orEmpty()
        val after = next?.trim().orEmpty()
        return after.takeIf { before.isNotEmpty() && it.isNotEmpty() && it != before }
    }
}
