package app.pi.studio.chat

import app.pi.remote.Workspace
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** bridge-handoffs-across-workspaces groups 4 and 5: the Continue flow without Compose or a network. */
class StudioContinueStateTest {
    private val reader = Workspace("repo:reader", "reader", "/Users/me/Code/reader")

    private class FakePorts(var continueSupported: Boolean = true) : ContinuePorts {
        var clock = 1_000L
        val confirmed = mutableListOf<String>()
        val reserved = mutableMapOf<String, String>()
        var dropFirstConfirm = false
        var confirmGate: CompletableDeferred<Unit>? = null
        var openResult = true
        val opened = mutableListOf<Pair<ContinueResult, String>>()
        val prompts = mutableListOf<String>()
        val closedSessions = mutableListOf<String>()
        var changeList = listOf(StudioChange("add-dock", 1, 3, "in-progress"), StudioChange("done", 2, 2, "complete"))
        var previewError: StudioControlFailure? = null

        override suspend fun capabilities() = StudioCapabilities(true, continueSupported)
        override suspend fun projects() = listOf(Workspace("repo:reader", "reader", "/Users/me/Code/reader"))
        override suspend fun changes(workspaceId: String) = changeList
        override suspend fun preview(source: String, workspaceId: String, change: String): ContinuePreview {
            previewError?.let { throw StudioControlException(it) }
            return ContinuePreview("0f8fad5b-d9cb-469f-a165-70867728950e", workspaceId, "/Users/me/Code/reader", change, "main", "abc", "origin/main",
                1, 0, 1, 3, listOf("1.2 Two", "1.3 Three"), "Dock.", listOf(ChangeDocument("tasks", "openspec/changes/$change/tasks.md")),
                listOf("openspec validate $change --strict"), listOf("1 commit(s) on main exist only locally (not on origin/main)"), clock + 600_000)
        }
        override suspend fun confirm(nonce: String): ContinueResult {
            confirmed += nonce
            confirmGate?.await()
            // The Mac keeps one session per nonce: a repeat returns the same one.
            val id = reserved.getOrPut(nonce) { "sess_reserved_${reserved.size + 1}" }
            if (dropFirstConfirm) { dropFirstConfirm = false; throw StudioControlException(StudioControlFailure.Offline) }
            return ContinueResult("repo:reader", "/Users/me/Code/reader", id, "add-dock")
        }
        override suspend fun open(result: ContinueResult, draft: String): Boolean { opened += result to draft; return openResult }
        override fun now() = clock
    }

    private fun flow(ports: FakePorts, source: String? = "sess_code_1", preset: String? = null, change: String? = null) =
        StudioContinueState(source, ports, preset, change)

    // 4.1 selection, back, expiry and busy
    @Test fun selectProjectThenChangeThenBack() = runBlocking {
        val s = flow(FakePorts())
        s.load()
        assertEquals(ContinueStage.Projects, s.stage)
        s.chooseProject(reader)
        assertEquals(ContinueStage.Changes, s.stage)
        assertEquals(listOf("add-dock"), s.changes.map { it.name })
        s.chooseChange("add-dock")
        assertEquals(ContinueStage.Preview, s.stage)
        assertTrue(s.draft()!!.startsWith("# Continue OpenSpec change: add-dock"))
        s.back(); assertEquals(ContinueStage.Changes, s.stage); assertNull(s.preview)
        s.back(); assertEquals(ContinueStage.Projects, s.stage); assertNull(s.project)
    }

    @Test fun anExpiredPreviewIsNotConfirmed() = runBlocking {
        val ports = FakePorts()
        val s = flow(ports, preset = "repo:reader", change = "add-dock")
        s.load()
        assertEquals(ContinueStage.Preview, s.stage)
        ports.clock += 600_001
        s.confirm()
        assertEquals(ContinueStage.Changes, s.stage)
        assertTrue(ports.confirmed.isEmpty())
        assertNotNull(s.error)
    }

    @Test fun aBusyFlowIgnoresInput() = runBlocking {
        val ports = FakePorts().apply { confirmGate = CompletableDeferred() }
        val s = flow(ports, preset = "repo:reader", change = "add-dock")
        s.load()
        val running = async { s.confirm() }
        yield()
        assertTrue(s.busy)
        s.back()
        assertEquals("back is ignored while confirming", ContinueStage.Preview, s.stage)
        ports.confirmGate!!.complete(Unit)
        running.await()
        assertEquals(ContinueStage.Opened, s.stage)
    }

    @Test fun previewFailuresAreWorded() = runBlocking {
        val ports = FakePorts().apply { previewError = StudioControlFailure.Elsewhere }
        val s = flow(ports)
        s.load(); s.chooseProject(reader); s.chooseChange("add-dock")
        assertEquals(ContinueStage.Changes, s.stage)
        assertEquals(handoffMessage(StudioControlFailure.Elsewhere, "add-dock", false, true), s.error)
    }

    // 4.2 any Studio session may continue, and (unify-chat-into-idea-mode) create a new change
    @Test fun continueAndNewChangeAcceptProjectAndScratchSessions() = runBlocking {
        assertTrue(StudioContinueJson.validSession("sess_code_1"))
        assertTrue(StudioContinueJson.validSession("sess_knowledge_1"))
        assertTrue(StudioControlJson.validSourceSession("sess_code_1"))
        assertTrue(StudioControlJson.validSourceSession("sess_knowledge_1"))
        val local = flow(FakePorts(), source = null)
        local.load()
        assertEquals(ContinueStage.Unsupported, local.stage)
    }

    // 4.3 an older Mac: no button that fails, a note to copy instead
    @Test fun anOlderMacGetsTheLimitationAndANote() = runBlocking {
        val caps = StudioContinueJson.capabilities(kotlinx.serialization.json.Json.parseToJsonElement("""{"status":"ok"}""") as kotlinx.serialization.json.JsonObject)
        val s = flow(FakePorts(continueSupported = caps.continueChange), preset = "repo:reader", change = "add-dock")
        s.load()
        assertEquals(ContinueStage.Unsupported, s.stage)
        assertTrue(s.manualNote().contains("/handoff add-dock"))
        assertTrue(s.manualNote().contains("reader"))
    }

    // 4.4 double taps and a lost response give one session
    @Test fun aDoubleTapConfirmsOnce() = runBlocking {
        val ports = FakePorts().apply { confirmGate = CompletableDeferred() }
        val s = flow(ports, preset = "repo:reader", change = "add-dock")
        s.load()
        val first = async { s.confirm() }
        val second = async { s.confirm() }
        yield()
        ports.confirmGate!!.complete(Unit)
        first.await(); second.await()
        assertEquals(1, ports.confirmed.size)
        assertEquals(1, ports.opened.size)
    }

    @Test fun aLostResponseIsRetriedWithTheSameNonce() = runBlocking {
        val ports = FakePorts().apply { dropFirstConfirm = true }
        val s = flow(ports, preset = "repo:reader", change = "add-dock")
        s.load()
        s.confirm()
        assertEquals(ContinueStage.Preview, s.stage)
        assertNotNull(s.error)
        s.confirm()
        assertEquals(ContinueStage.Opened, s.stage)
        assertEquals(2, ports.confirmed.size)
        assertEquals(1, ports.confirmed.toSet().size)
        assertEquals(1, ports.reserved.size)
        assertEquals("sess_reserved_1", ports.opened.single().first.sessionId)
    }

    // 5.1 opening sends no prompt and hands over the reviewed draft
    @Test fun openingLeavesTheDraftUnsent() = runBlocking {
        val ports = FakePorts()
        val s = flow(ports, preset = "repo:reader", change = "add-dock")
        s.load()
        s.note = "Start with the layout."
        val expected = s.draft()
        s.confirm()
        assertEquals(ContinueStage.Opened, s.stage)
        assertEquals(expected, ports.opened.single().second)
        assertTrue(expected!!.contains("## Owner's note (written by the owner)\n\nStart with the layout."))
        assertTrue("nothing was sent", ports.prompts.isEmpty())
    }

    // handoff-board-and-goal: off unless chosen, and still only a draft
    @Test fun theNoteCanBeAGoal() = runBlocking {
        val ports = FakePorts()
        val s = flow(ports, preset = "repo:reader", change = "add-dock")
        s.load()
        val plain = s.draft()!!
        assertTrue(plain.startsWith("# Continue OpenSpec change: add-dock"))
        assertTrue("Use this repository's own Beads board (bd). Create one if it has none" in plain)
        s.goal = true
        s.confirm()
        val sent = ports.opened.single().second
        assertTrue(sent, sent.startsWith("/goal ") && "add-dock" in sent.lineSequence().first())
        assertTrue(sent.endsWith("\n\n" + plain))
        assertTrue("nothing was sent", ports.prompts.isEmpty())
    }

    // 5.2 prepared but not opened
    @Test fun aFailedSwitchIsReportedAsPreparedNotOpened() = runBlocking {
        val ports = FakePorts().apply { openResult = false }
        val s = flow(ports, preset = "repo:reader", change = "add-dock")
        s.load(); s.confirm()
        assertEquals(ContinueStage.NotOpened, s.stage)
        assertTrue(s.error!!.contains("reader"))
        assertNotNull(s.result)
    }

    // 5.3 the source is never closed or forgotten
    @Test fun theSourceSessionIsLeftAlone() = runBlocking {
        val ports = FakePorts()
        val s = flow(ports, source = "sess_code_1", preset = "repo:reader", change = "add-dock")
        s.load(); s.confirm()
        assertTrue(ports.closedSessions.isEmpty())
        assertEquals("sess_code_1", s.source)
    }
}
