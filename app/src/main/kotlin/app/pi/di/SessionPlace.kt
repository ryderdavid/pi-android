package app.pi.di

import app.pi.studio.SCRATCH_WORKSPACE

/**
 * The parts of the app that have a session of their own (openspec add-research-tab D1). [pinned]: it always works in this
 * workspace of the Mac, and never on the phone.
 */
enum class SessionPlace(val pinned: String?) {
    Coding(null),
    Research(SCRATCH_WORKSPACE),
}
