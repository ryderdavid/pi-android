package app.pi.studio.chat

import app.pi.remote.Workspace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The move block names a project the way Pi does; only available projects are targets (unify-chat-into-idea-mode 7.1). */
class StudioMoveTargetsTest {
    private val targets = StudioMoveTargets(listOf(
        Workspace("knowledge", "Scratch", "/Users/me/Code/Notes/Scratch"),
        Workspace("repo:reader", "reader", "/Users/me/Code/reader"),
        Workspace("repo:pi-android", "pi-android", "/Users/me/Code/pi-android"),
    ))

    @Test fun projectsByName() {
        assertEquals("repo:reader", targets.workspaceFor("reader"))
        assertEquals("repo:reader", targets.workspaceFor(" Reader "))
        assertEquals("repo:pi-android", targets.workspaceFor("repo:pi-android"))
    }

    @Test fun scratchAndUnknownAreNotTargets() {
        assertNull(targets.workspaceFor("Scratch"))
        assertNull(targets.workspaceFor("knowledge"))
        assertNull(targets.workspaceFor("missing"))
        assertEquals(listOf("reader", "pi-android"), targets.all.map { it.name })
    }
}
