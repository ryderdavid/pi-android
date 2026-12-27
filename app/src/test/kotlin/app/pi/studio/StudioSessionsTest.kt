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

    @Test fun anAssistantThatCannotStartIsNotAConnectionProblem() {
        val said = app.pi.engine.EngineFailureClassify.studioConnection(app.pi.remote.StudioHttpException(503, reason = "its conversation is gone"))
        assertTrue(said.explanation, "its conversation is gone" in said.explanation && "Tailscale" !in said.explanation)
        assertTrue("Tailscale" in app.pi.engine.EngineFailureClassify.studioConnection(app.pi.remote.StudioHttpException(503)).explanation)
    }

    @Test fun mapRemoteNamesWithoutTouchingTheLocalStore() {
        val privateRoot = File(System.getProperty("java.io.tmpdir"), "studio-session-refs")
        val studio = SessionLibrary(File(privateRoot, "a"), "/studio/agent", null, { null })
        val another = SessionLibrary(File(privateRoot, "b"), "/studio/agent", null, { null })
        val path = "/studio/agent/sessions/workspace/example.jsonl"
        val ref = requireNotNull(studio.hostFileOf(path))
        assertEquals(path, studio.guestPathOf(ref))
        assertNull(another.guestPathOf(ref))
        assertNull(studio.hostFileOf("/root/.pi/agent/sessions/ubuntu.jsonl"))
        assertNull(studio.hostFileOf("/studio/agent/sessions/../credentials"))
        assertNull(studio.readCache(SessionListQuery()))
        assertFalse(ref.exists())
    }

    @Test fun chatSessionsInKnowledgeSessionsStayListed() {
        val privateRoot = File(System.getProperty("java.io.tmpdir"), "studio-session-refs")
        val studio = SessionLibrary(File(privateRoot, "c"), "/studio/agent", null, { null }, listOf("knowledge-sessions"))
        val chat = "/studio/agent/knowledge-sessions/2026-12-17T23-10-39-197Z_a.jsonl"
        val code = "/studio/agent/sessions/2026-12-18T01-41-33-462Z_b.jsonl"
        for (path in listOf(chat, code)) assertEquals(path, studio.guestPathOf(requireNotNull(studio.hostFileOf(path)) { path }))
        assertNotEquals("the two folders never collapse into one", studio.hostFileOf(chat)?.parentFile, studio.hostFileOf(code)?.parentFile)
        assertNull(studio.hostFileOf("/studio/agent/knowledge-sessions/../auth.json"))
        assertNull(studio.hostFileOf("/studio/agent/knowledge-sessionsX/a.jsonl"))
        assertNull(studio.hostFileOf("/studio/agent/auth.json"))
        val without = SessionLibrary(File(privateRoot, "d"), "/studio/agent", null, { null })
        assertNull("only listed folders map", without.hostFileOf(chat))
    }

    @Test fun anUnknownAgentDirectoryFailsInsteadOfEmptyingTheList() {
        val studio = SessionLibrary(File("unused"), SessionLibrary.UNKNOWN_AGENT_DIR, null, { null })
        val failure = runCatching { kotlinx.coroutines.runBlocking { studio.list(SessionListQuery(), refresh = true) } }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
    }
}
