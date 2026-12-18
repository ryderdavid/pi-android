package app.pi.studio

import app.pi.session.SessionLibrary
import app.pi.session.SessionListQuery
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class StudioSessionsTest {
    @Test fun offlineStudioNeverRepairsOrResetsALocalRuntime() {
        val failure = app.pi.engine.EngineFailureClassify.studioConnection()
        assertFalse(failure.rebuildOffered)
        assertNull(failure.secondaryAction)
        assertEquals(app.pi.engine.RetryMode.Plain, failure.retryMode(false))
        assertEquals(app.pi.engine.RetryMode.Plain, failure.retryMode(true))
    }

    @Test fun mapRemoteNamesWithoutTouchingTheLocalStore() {
        val privateRoot = File(System.getProperty("java.io.tmpdir"), "studio-session-refs")
        val studio = SessionLibrary(File(privateRoot, "a"), "/studio/agent", null, { null }, true)
        val another = SessionLibrary(File(privateRoot, "b"), "/studio/agent", null, { null }, true)
        val path = "/studio/agent/sessions/workspace/example.jsonl"
        val ref = requireNotNull(studio.hostFileOf(path))
        assertEquals(path, studio.guestPathOf(ref))
        assertNull(another.guestPathOf(ref))
        assertNull(studio.hostFileOf("/root/.pi/agent/sessions/ubuntu.jsonl"))
        assertNull(studio.hostFileOf("/studio/agent/sessions/../credentials"))
        assertNull(studio.readCache(SessionListQuery()))
        assertFalse(ref.exists())
    }
}
