package app.pi.host

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Idea mode reaches the composer through the `idea` extension status (unify-chat-into-idea-mode 5.1, 5.5). */
class ExtUiIdeaTest {
    private fun status(key: String, text: String?) = buildJsonObject {
        put("key", key)
        if (text == null) put("text", kotlinx.serialization.json.JsonNull) else put("text", text)
    }

    @Test fun noStatusMeansNoIdeaMode() {
        val reducer = ExtUiReducer()
        assertNull(reducer.state.ideaMode)
        reducer.apply("ui.status", status("other", "x"))
        assertNull(reducer.state.ideaMode)
    }

    @Test fun statusDrivesIdeaModeAndIsHiddenFromTheStrip() {
        val reducer = ExtUiReducer()
        reducer.apply("ui.status", status("git", "main"))
        reducer.apply("ui.status", status("idea", "off"))
        assertEquals(false, reducer.state.ideaMode)
        reducer.apply("ui.status", status("idea", "on"))
        assertEquals(true, reducer.state.ideaMode)
        assertEquals(listOf("git"), reducer.state.visibleStatuses.map { it.key })
        assertEquals(listOf("git", "idea"), reducer.state.statuses.map { it.key })
        // A session replacement clears it until the new session publishes again.
        reducer.apply("ui.reset", buildJsonObject {})
        assertNull(reducer.state.ideaMode)
    }

    @Test fun snapshotRestoresStatusesAfterAResync() {
        val reducer = ExtUiReducer()
        val restored = reducer.restoreStatuses(Json.parseToJsonElement("""{"idea":"on","git":"main","empty":""}"""))
        assertTrue(restored != null)
        assertEquals(true, reducer.state.ideaMode)
        assertEquals(listOf("idea", "git"), reducer.state.statuses.map { it.key })
        assertNull("same statuses change nothing", reducer.restoreStatuses(Json.parseToJsonElement("""{"idea":"on","git":"main"}""")))
        assertNull("an older host sends no statuses", reducer.restoreStatuses(null))
        assertNull(reducer.restoreStatuses(JsonPrimitive("x")))
        reducer.restoreStatuses(Json.parseToJsonElement("""{"idea":"off"}"""))
        assertFalse(reducer.state.ideaMode!!)
    }
}
