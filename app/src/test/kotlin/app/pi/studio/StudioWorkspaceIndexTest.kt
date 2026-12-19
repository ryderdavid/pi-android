package app.pi.studio

import app.pi.remote.Workspace
import app.pi.session.SessionLibrary
import app.pi.session.SessionListQuery
import app.pi.session.SessionScope
import app.pi.studio.chat.CHAT_WORKSPACE
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class StudioWorkspaceIndexTest {
    private val index = StudioWorkspaceIndex(
        listOf(
            Workspace(CHAT_WORKSPACE, "Knowledge", "/Users/r/.pi/knowledge"),
            Workspace("repo:pi-android", "pi-android", "/Users/r/Code/pi-android"),
            Workspace("repo:thought-catalog", "thought-catalog", "/Users/r/Code/thought-catalog/"),
            Workspace("worktree:pi-android:dock", "pi-android / dock", "/Users/r/Code/pi-android/.worktrees/dock"),
        ),
    )

    @Test fun exactFolderMatches() {
        assertEquals("repo:pi-android", index.workspaceFor("/Users/r/Code/pi-android", chatEngine = false))
        assertEquals("worktree:pi-android:dock", index.workspaceFor("/Users/r/Code/pi-android/.worktrees/dock", chatEngine = false))
    }

    @Test fun trailingSlashesDoNotMatter() {
        assertEquals("repo:thought-catalog", index.workspaceFor("/Users/r/Code/thought-catalog", chatEngine = false))
        assertEquals("repo:pi-android", index.workspaceFor("/Users/r/Code/pi-android/", chatEngine = false))
    }

    @Test fun subFoldersAndUnknownFoldersAreUnavailable() {
        assertNull(index.workspaceFor("/Users/r/Code/pi-android/app", chatEngine = false))
        assertNull(index.workspaceFor("/Users/r/Code/old-experiment", chatEngine = false))
    }

    @Test fun everyChatEngineRowIsChat() {
        assertEquals(CHAT_WORKSPACE, index.workspaceFor("/Users/r/Code/HomeAgentic/PiChat", chatEngine = true))
        assertEquals(CHAT_WORKSPACE, index.workspaceFor("/Users/r/.pi/knowledge", chatEngine = true))
    }

    @Test fun namesComeFromTheDaemon() {
        assertEquals("pi-android / dock", index.nameFor("/Users/r/Code/pi-android/.worktrees/dock/"))
        assertNull(index.nameFor("/Users/r/Code/old-experiment"))
    }

    @Test fun routing() {
        assertEquals(SessionOpenRoute.InPlace, sessionOpenRoute(null, null))
        assertEquals(SessionOpenRoute.InPlace, sessionOpenRoute("repo:pi-android", "repo:pi-android"))
        assertEquals(SessionOpenRoute.SwitchWorkspace("repo:thought-catalog"), sessionOpenRoute("repo:pi-android", "repo:thought-catalog"))
        assertEquals(SessionOpenRoute.Unavailable, sessionOpenRoute("repo:pi-android", null))
    }

    @Test fun studioListsHonourTheQueryScope() {
        val studio = SessionLibrary(File("unused"), "/studio/agent", null, { null }, listOf("knowledge-sessions"))
        assertEquals(JsonPrimitive("all"), studio.listArgs(SessionListQuery(), refresh = true)["scope"])
        assertEquals(JsonPrimitive("current"), studio.listArgs(SessionListQuery(scope = SessionScope.Current), refresh = false)["scope"])
    }
}
