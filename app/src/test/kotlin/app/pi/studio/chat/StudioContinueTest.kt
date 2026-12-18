package app.pi.studio.chat

import app.pi.i18n.PiLocale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** bridge-handoffs-across-workspaces group 3: contract, failures and the draft. */
class StudioContinueTest {
    private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject
    private fun resource(name: String) = requireNotNull(javaClass.getResource("/studio/$name")).readText()

    // 3.1 capabilities
    @Test fun capabilitiesFromANewOldAndOddDaemon() {
        assertEquals(StudioCapabilities(true, true), StudioContinueJson.capabilities(json("""{"status":"ok","capabilities":{"handoff":["new_change","continue_change"]}}""")))
        assertEquals(StudioCapabilities(true, false), StudioContinueJson.capabilities(json("""{"status":"ok","sessions":0}""")))
        assertEquals(StudioCapabilities(false, false), StudioContinueJson.capabilities(json("""{"capabilities":{"handoff":"continue_change"}}""")))
    }

    // 3.1 change listing
    @Test fun changesKeepValidNamesAndProgress() {
        val list = StudioContinueJson.changes(json("""{"changes":[
            {"name":"redesign-dock","completedTasks":2,"totalTasks":13,"status":"in-progress"},
            {"name":"done-one","completedTasks":3,"totalTasks":3,"status":"complete"},
            {"name":"../escape","completedTasks":0,"totalTasks":1},
            {"name":"redesign-dock","completedTasks":9,"totalTasks":9},
            "junk"]}"""))
        assertEquals(listOf("redesign-dock", "done-one"), list.map { it.name })
        assertEquals(13, list[0].totalTasks)
        assertTrue(list[0].open); assertFalse(list[1].open)
    }

    // 3.1 preview: valid (with an unknown field), truncated, wrong intent
    @Test fun previewParsesTheDaemonShapeAndIgnoresUnknownFields() {
        val p = StudioContinueJson.preview(json(resource("continue-preview.json")), 0L)
        assertNotNull(p)
        p!!
        assertEquals("repo:pi-android", p.workspaceId)
        assertEquals("redesign-sessions-bottom-dock", p.change)
        assertEquals(1, p.ahead); assertEquals(0, p.completedTasks); assertEquals(3, p.totalTasks)
        assertEquals(4, p.documents.size)
        assertEquals(java.time.Instant.parse("2026-12-18T12:00:00.000Z").toEpochMilli(), p.expiresAtMs)
    }

    @Test fun truncatedOrForeignPreviewsAreRejected() {
        val full = json(resource("continue-preview.json"))
        for (key in listOf("nonce", "workspaceId", "path", "change", "intent")) {
            val cut = JsonObject(full.filterKeys { it != key })
            assertNull("without $key", StudioContinueJson.preview(cut, 0L))
        }
        assertNull(StudioContinueJson.preview(json("""{"nonce":"x","branch":"feat/a","destination":"/a"}"""), 0L))
        val escaping = json(resource("continue-preview.json").replace("openspec/changes/redesign-sessions-bottom-dock/design.md", "../outside.md"))
        assertEquals(3, StudioContinueJson.preview(escaping, 0L)!!.documents.size)
    }

    @Test fun resultIsPreparedNotStarted() {
        val ok = json("""{"intent":"continue_change","prepared":true,"started":false,"workspaceId":"repo:pi-android","cwd":"/a","sessionId":"sess_0f8fad5b","change":"redesign-dock"}""")
        assertEquals("sess_0f8fad5b", StudioContinueJson.result(ok)!!.sessionId)
        assertNull(StudioContinueJson.result(JsonObject(ok + ("started" to Json.parseToJsonElement("true")))))
        assertNull(StudioContinueJson.result(JsonObject(ok + ("sessionId" to Json.parseToJsonElement("\"bad id\"")))))
        assertNull(StudioContinueJson.result(JsonObject(ok - "intent")))
    }

    // 3.2 statuses
    @Test fun eachStatusHasItsOwnFailure() {
        val expected = mapOf(400 to StudioControlFailure.Invalid, 403 to StudioControlFailure.Forbidden, 404 to StudioControlFailure.Missing,
            409 to StudioControlFailure.Conflict, 410 to StudioControlFailure.Elsewhere, 412 to StudioControlFailure.Exists,
            423 to StudioControlFailure.SourceBusy, 429 to StudioControlFailure.TooMany, 503 to StudioControlFailure.Unavailable, 500 to StudioControlFailure.Offline)
        for ((status, failure) in expected) assertEquals("status $status", failure, failureFor(status, continuing = true))
        assertEquals(StudioControlFailure.NoChange, failureFor(422, continuing = true))
        assertEquals(StudioControlFailure.Empty, failureFor(422, continuing = false))
    }

    @Test fun messagesAreDistinctAndNameTheChange() {
        val exists = handoffMessage(StudioControlFailure.Exists, "redesign-dock", creating = false, continuing = false)
        assertTrue(exists.contains("redesign-dock"))
        val continuing = StudioControlFailure.entries.map { handoffMessage(it, "x", creating = false, continuing = true) }
        assertTrue(continuing.all { it.isNotBlank() })
        assertEquals("stale, elsewhere, missing change and tooling read differently", 4,
            listOf(StudioControlFailure.Conflict, StudioControlFailure.Elsewhere, StudioControlFailure.NoChange, StudioControlFailure.Unavailable)
                .map { handoffMessage(it, "x", false, true) }.toSet().size)
        if (!PiLocale.isZh) {
            assertEquals("The change redesign-dock already exists here. Continue it instead.", exists)
            assertTrue(handoffMessage(StudioControlFailure.Elsewhere, "x", false, true).contains("Reopen it first"))
        }
    }

    // 3.3 the draft matches pi-handoff's packet
    @Test fun draftMatchesTheGoldenPacketFromPiHandoff() {
        val p = StudioContinueJson.preview(json(resource("continue-preview.json")), 0L)!!
        assertEquals(resource("continue-packet.golden.md"), StudioContinueJson.draft(p, "Start with the layout."))
    }

    @Test fun draftWithoutNoteOrUpstream() {
        val p = StudioContinueJson.preview(json(resource("continue-preview.json")), 0L)!!.copy(upstream = null, branch = null)
        val text = StudioContinueJson.draft(p, "  ")
        assertFalse(text.contains("Owner's note"))
        assertTrue(text.contains("- Branch: (detached HEAD)\n"))
    }
}
