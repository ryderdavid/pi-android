package app.pi.studio

import app.pi.remote.LiveSession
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

    private val a = "/m/sessions/a.jsonl"
    private val b = "/m/sessions/b.jsonl"
    private val c = "/m/sessions/c.jsonl"

    @Test fun onThePhoneEverythingSwitchesInPlace() {
        assertEquals(SessionOpenRoute.InPlace, sessionOpenRoute(null, null, null, null, null))
    }

    @Test fun aLiveConversationIsAttachedNeverReloaded() {
        val live = listOf(LiveSession("s1", "repo:pi-android", a, running = true), LiveSession("s2", "repo:other", b, running = true))
        assertEquals(SessionOpenRoute.Attach("s2", "repo:other"), sessionOpenRoute("repo:pi-android", "s1", "repo:other", b, live))
        assertEquals(SessionOpenRoute.AlreadyOpen, sessionOpenRoute("repo:pi-android", "s1", "repo:pi-android", a, live))
    }

    @Test fun aBusyProcessIsNeverGivenAnotherConversation() {
        val busy = listOf(LiveSession("s1", "repo:pi-android", a, running = true))
        assertEquals(SessionOpenRoute.OpenFile("repo:pi-android", c), sessionOpenRoute("repo:pi-android", "s1", "repo:pi-android", c, busy))
        val idle = listOf(LiveSession("s1", "repo:pi-android", a, running = false))
        assertEquals(SessionOpenRoute.InPlace, sessionOpenRoute("repo:pi-android", "s1", "repo:pi-android", c, idle))
        assertEquals(SessionOpenRoute.OpenFile("repo:other", c), sessionOpenRoute("repo:pi-android", "s1", "repo:other", c, idle))
    }

    @Test fun unavailableFoldersAndOlderDaemons() {
        assertEquals(SessionOpenRoute.Unavailable, sessionOpenRoute("repo:pi-android", "s1", null, a, emptyList()))
        assertEquals(SessionOpenRoute.Unavailable, sessionOpenRoute("repo:pi-android", "s1", "repo:other", null, emptyList()))
        assertEquals(SessionOpenRoute.InPlace, sessionOpenRoute("repo:pi-android", "s1", "repo:pi-android", a, null))
        assertEquals(SessionOpenRoute.NeedsNewerDaemon, sessionOpenRoute("repo:pi-android", "s1", "repo:other", a, null))
    }

    @Test fun localListsSendTheSameRequestAsBefore() {
        val local = SessionLibrary(File("/data/pi/agent"), "/root/.pi/agent", null, { null })
        val args = local.listArgs(SessionListQuery(), refresh = false)
        assertEquals(setOf("scope", "sortMode", "nameFilter", "query", "refresh", "groupByCwd"), args.keys)
        assertEquals(JsonPrimitive("all"), args["scope"])
        assertEquals(JsonPrimitive("threaded"), args["sortMode"])
        assertEquals(JsonPrimitive("all"), args["nameFilter"])
        assertEquals(JsonPrimitive(true), args["groupByCwd"])
    }

    @Test fun studioListsHonourTheQueryScope() {
        val studio = SessionLibrary(File("unused"), "/studio/agent", null, { null }, listOf("knowledge-sessions"))
        assertEquals(JsonPrimitive("all"), studio.listArgs(SessionListQuery(), refresh = true)["scope"])
        assertEquals(JsonPrimitive("current"), studio.listArgs(SessionListQuery(scope = SessionScope.Current), refresh = false)["scope"])
    }
}
