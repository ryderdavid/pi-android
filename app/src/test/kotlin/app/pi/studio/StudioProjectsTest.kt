package app.pi.studio

import app.pi.remote.Workspace
import java.io.IOException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StudioProjectsTest {
    private fun app(id: String) = listOf(Workspace(id, "app", "/code/app"))

    @Test fun aLostRequestIsMadeAgainAndTheKnownListStays() = runBlocking {
        var asked = 0
        StudioProjects.read("mac") { if (++asked == 1) throw IOException("lost") else app("repo:one") }
        assertEquals(2, asked)
        assertEquals("repo:one", StudioProjects.of("mac")?.workspaceFor("/code/app"))
        assertNull(StudioProjects.of("another mac"))

        // Without a connection it goes on asking, and what is known can be used.
        assertNull(withTimeoutOrNull(200) { StudioProjects.read("mac") { throw IOException("offline") } })
        assertEquals("repo:one", StudioProjects.of("mac")?.workspaceFor("/code/app"))
        StudioProjects.read("mac") { app("repo:two") }
        assertEquals("repo:two", StudioProjects.of("mac")?.workspaceFor("/code/app"))
    }
}
