package app.pi.studio.chat

import app.pi.i18n.PiLocale
import app.pi.remote.Workspace
import app.pi.ui.genui.GenBlock
import app.pi.ui.genui.GenParse
import app.pi.ui.genui.briefFingerprint
import app.pi.ui.genui.parseGenBlock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Test
import java.io.File

/** openspec fix-openspec-brief-handoff: the rules shared with the Mac, and what the owner is told. */
class StudioHandoffBriefTest {
    /** The Mac's own fixtures, so the two sides cannot drift apart. */
    private fun fixture(name: String): JsonObject {
        val relative = "pi-remote-daemon/test/fixtures/$name"
        val file = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, relative) }.first { it.isFile }
        return Json.parseToJsonElement(file.readText()).jsonObject
    }
    private val contract = fixture("handoff-contract.json")
    private fun JsonElement.text(key: String) = jsonObject[key]?.jsonPrimitive?.contentOrNull
    private fun JsonElement.texts(key: String) = jsonObject.getValue(key).jsonArray.map { it.jsonPrimitive.content }

    @Test fun changeNamesFollowTheContract() {
        val names = contract.getValue("changeNames")
        names.texts("valid").forEach { assertTrue(it, StudioControlJson.validChange(it)) }
        names.texts("invalid").forEach { assertFalse(it, StudioControlJson.validChange(it)) }
    }

    @Test fun suggestionsAreCutAtAWord() {
        contract.getValue("suggestions").jsonArray.forEach {
            assertEquals(it.text("from"), it.text("to"), StudioControlJson.suggestChange(it.text("from")))
        }
    }

    @Test fun repositoriesResolveOnlyToOfferedProjects() {
        val repositories = contract.getValue("repositories").jsonObject
        val offered = repositories.getValue("offered").jsonArray.map {
            Workspace("repo:" + it.text("name"), it.text("name")!!, it.text("path")!!, it.texts("aliases"))
        }
        repositories.getValue("cases").jsonArray.forEach {
            assertEquals("“${it.text("from")}”", it.text("to"), resolveRepository(it.text("from"), offered)?.name)
        }
    }

    @Test fun fingerprintsMatchTheMac() {
        contract.getValue("fingerprints").jsonArray.forEach {
            assertEquals(it.text("sha256"), briefFingerprint(it.text("body")!!))
        }
    }

    @Test fun aBriefKnowsWhichCardItIs() {
        val original = fixture("handoff-briefs.json").getValue("original")
        fun brief(body: String) = (parseGenBlock(body, closed = true) as GenParse.Ok).block as GenBlock.Brief
        val card = brief(original.toString())
        assertEquals(briefFingerprint(original.toString()), card.fingerprint)
        // Requirements are not drawn, yet a card that differs only there is another card.
        val other = brief(original.toString().replace("no request is sent", "a request is sent"))
        assertNotEquals(card, other)
        assertEquals(49, card.change!!.length)
        assertEquals("enable-editorial-visuals-with-shared-spend", StudioHandoffState(card).change)
    }

    @Test fun everyProblemNamesItsField() = english {
        fun text(code: String, field: String, limit: Int? = null) = handoffDiagnosticText(HandoffDiagnostic(code, field, limit))
        assertEquals("Requirement 2, expected result (then): missing.", text("missing", "requirements[1].then"))
        assertEquals("Requirement 3: has the wrong form.", text("wrong_type", "requirements[2]"))
        assertEquals("Tasks 4: must be one line of plain text without angle brackets.", text("unsafe_text", "tasks[3]"))
        assertEquals("Title: too long, at most 200 characters.", text("too_long", "title", 200))
        assertEquals("Why: missing.", text("empty", "why"))
        assertEquals("Requirement 1, name: repeats an earlier requirement.", text("duplicate", "requirements[0].name"))
        for (code in listOf("not_found", "superseded", "malformed", "too_large", "missing", "empty", "too_long", "too_many",
            "wrong_type", "unsafe_text", "duplicate", "invalid_name", "from_a_newer_mac")) {
            assertTrue(code, text(code, "future[0].field").isNotBlank())
        }
    }

    @Test fun theRewriteRequestNamesTheProblemsAndKeepsTheName() = english {
        val problems = listOf(HandoffDiagnostic("missing", "requirements[0].when"), HandoffDiagnostic("missing", "tasks"))
        val draft = briefRewriteDraft("Offline history", "add-offline-history", problems)
        assertTrue(draft, draft.startsWith("Write the build brief “Offline history” again as one complete brief block, still named add-offline-history."))
        assertTrue(draft, "- Requirement 1, acceptance condition (when): missing.\n- Tasks: missing.\n" in draft)
        assertTrue(draft, "Ask me for anything that is missing" in draft)
        // A name the Mac refuses is not asked for again.
        assertFalse("still named" in briefRewriteDraft("X", "a".repeat(49), problems))
        assertFalse(briefRewriteDraft(null, null, problems).contains("  "))
        assertTrue(canAskForRewrite(problems))
        assertFalse("the newer card is already there", canAskForRewrite(listOf(HandoffDiagnostic("superseded", "brief"))))
    }

    @Test fun startersMatchWhatOpenSpecSaid() = english {
        val ready = codeStarter("add-offline-search")
        assertTrue("openspec/changes/add-offline-search" in ready && "handoff.json" in ready && "tasks.md" in ready)
        assertTrue("Resolve the Beads review before implementing" in ready)
        assertTrue("this repository’s own Beads board (bd); create one if it has none" in ready)
        val goal = asGoal("add-offline-search", ready)
        assertTrue(goal, goal.startsWith("/goal The OpenSpec change add-offline-search is finished: "))
        assertTrue(goal.endsWith("\n\n" + ready))
        val repair = codeRepairStarter("add-offline-search", listOf("library/spec.md: No scenario"))
        assertTrue("- library/spec.md: No scenario" in repair)
        assertTrue("Do not implement anything yet." in repair)
    }

    @Test fun capabilityIsReadFromTheMac() {
        fun health(text: String) = StudioContinueJson.capabilities(Json.parseToJsonElement(text).jsonObject).brief
        assertTrue(health("""{"capabilities":{"handoff":["new_change"],"brief":1}}"""))
        assertFalse(health("""{"capabilities":{"handoff":["new_change","continue_change"]}}"""))
        assertFalse(health("""{"status":"ok"}"""))
    }

    private fun english(block: () -> Unit) {
        assumeFalse(PiLocale.isZh)
        block()
    }
}
