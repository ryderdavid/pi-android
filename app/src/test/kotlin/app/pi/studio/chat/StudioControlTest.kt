package app.pi.studio.chat

import app.pi.remote.Workspace
import app.pi.ui.genui.GenSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioControlTest {
    private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private val complete = """
        {"nonce":"3f2b8c1e-6a4d-4c3e-9b1a-2d5e6f7a8b9c","planning":"complete","diagnostics":[],
         "corrections":[{"field":"repo","from":"/Users/me/Code/reader","to":"reader","accept":false},
                        {"field":"change","from":"add-library-for-reading","to":"add-library","accept":true}],
         "artifacts":[{"path":"openspec/changes/add-library/proposal.md","body":"# Library"},
                      {"path":"openspec/changes/add-library/tasks.md","body":"- [ ] 1.1 Index"}],
         "files":["ignored"],"brief":"ignored",
         "head":"4b825dc642cb6eb9a060e54bf8d69288fbee4904","board":"local",
         "destination":"/Users/me/Code/reader/.worktrees/add-library","branch":"feat/add-library"}"""

    /** Shape of `POST control/handoff/preview` (handoff.ts `registerHandoff`). */
    @Test fun completePreviewCarriesFilesAndCorrections() {
        val now = 1_000_000L
        val plan = StudioControlJson.preview(json(complete), now)!!
        assertEquals("3f2b8c1e-6a4d-4c3e-9b1a-2d5e6f7a8b9c", plan.nonce)
        assertEquals("feat/add-library", plan.branch)
        assertEquals("/Users/me/Code/reader/.worktrees/add-library", plan.destination)
        assertEquals("4b825dc642cb6eb9a060e54bf8d69288fbee4904", plan.head)
        assertEquals("local", plan.board)
        assertFalse("a Mac that does not say so creates none", plan.createsBoard)
        assertTrue(StudioControlJson.preview(json(complete.replace("\"board\":\"local\"", "\"board\":\"local\",\"createsBoard\":true")), now)!!.createsBoard)
        assertEquals(now + StudioControlJson.PREVIEW_LIFETIME_MS, plan.expiresAtMs)
        assertEquals(HandoffArtifact("openspec/changes/add-library/proposal.md", "# Library"), plan.artifacts.first())
        assertEquals(listOf(HandoffCorrection("repo", "/Users/me/Code/reader", "reader", false),
            HandoffCorrection("change", "add-library-for-reading", "add-library", true)), plan.corrections)
    }

    @Test fun blockedPreviewHasProblemsAndNothingToConfirm() {
        val plan = StudioControlJson.preview(json("""
            {"nonce":null,"planning":"blocked","corrections":[],"artifacts":[],"head":null,"board":"personal",
             "diagnostics":[{"code":"missing","field":"requirements[0].when"},{"code":"too_long","field":"title","limit":200}],
             "destination":"/Users/me/Code/notes/.worktrees/first","branch":"feat/first"}
        """), 0L)!!
        assertNull(plan.nonce)
        assertNull(plan.head)
        assertEquals(listOf(HandoffDiagnostic("missing", "requirements[0].when"), HandoffDiagnostic("too_long", "title", 200)), plan.diagnostics)
    }

    @Test fun previewsThatHideSomethingAreRejected() {
        val full = json(complete)
        for (key in listOf("nonce", "planning", "artifacts", "branch", "destination"))
            assertNull("without $key", StudioControlJson.preview(JsonObject(full.filterKeys { it != key }), 0))
        assertNull(StudioControlJson.preview(json(complete.replace("3f2b8c1e-", "")), 0))
        assertNull("an unreadable correction", StudioControlJson.preview(json(complete.replace(""""accept":true""", """"accept":"yes"""")), 0))
        assertNull("blocked without a reason", StudioControlJson.preview(json(complete.replace("complete\"", "blocked\"")), 0))
        // A blocked preview can never be confirmed, whatever it carries.
        val odd = complete.replace("complete\"", "blocked\"").replace(""""diagnostics":[]""", """"diagnostics":[{"code":"missing","field":"why"}]""")
        assertNull(StudioControlJson.preview(json(odd), 0)!!.nonce)
    }

    /** Shape of `POST control/handoff`. */
    @Test fun resultCarriesTheNewWorkspace() {
        val result = StudioControlJson.result(json("""
            {"workspaceId":"worktree:reader:add-library","cwd":"/Users/me/Code/reader/.worktrees/add-library",
             "branch":"feat/add-library","epic":"reader-a1b","review":"reader-a1b.1","implementation":"reader-a1b.2",
             "sessionId":"sess_worktree_x","started":false}
        """))!!
        assertEquals("worktree:reader:add-library", result.workspaceId)
        assertEquals("feat/add-library", result.branch)
        assertEquals("reader-a1b", result.epic)
        assertEquals("sess_worktree_x", result.sessionId)
        assertEquals("silence is not readiness", 1, result.problems!!.size)
        fun problems(readiness: String) =
            StudioControlJson.result(json("""{"workspaceId":"worktree:reader:add-library","readiness":$readiness}"""))!!.problems
        assertNull(problems("""{"state":"ready","diagnostics":[]}"""))
        assertEquals(listOf("No scenario"), problems("""{"state":"blocked","diagnostics":["No scenario"]}"""))
        assertEquals(1, problems("""{"state":"blocked","diagnostics":[]}""")!!.size)
        assertNull(StudioControlJson.result(json("""{"cwd":"/x"}""")))
        assertNull(StudioControlJson.result(json("""{"workspaceId":"../etc"}""")))
    }

    @Test fun namesFollowTheDaemonSchemas() {
        assertTrue(StudioControlJson.validChange("add-offline-search"))
        assertFalse(StudioControlJson.validChange("a"))
        assertFalse(StudioControlJson.validChange("Add-search"))
        assertFalse(StudioControlJson.validChange("1-search"))
        assertFalse(StudioControlJson.validChange("a".repeat(49)))
        assertTrue(StudioControlJson.validRepo("pi-android"))
        assertTrue(StudioControlJson.validRepo("My.Repo_2"))
        assertFalse(StudioControlJson.validRepo("../x"))
        assertFalse(StudioControlJson.validRepo("a..b"))
        assertFalse(StudioControlJson.validRepo("x.git"))
        assertFalse(StudioControlJson.validRepo(".hidden"))
        assertTrue(StudioControlJson.validSourceSession("sess_knowledge_abc-1"))
        assertTrue(StudioControlJson.validSourceSession("sess_1f2e"))
        assertFalse(StudioControlJson.validSourceSession("sess_../x"))
        assertFalse(StudioControlJson.validSourceSession("knowledge"))
    }

    @Test fun onlyPlainRepositoriesAreOffered() {
        val repos = StudioControlJson.repositories(listOf(
            Workspace("knowledge", "Knowledge", "/k"),
            Workspace("repo:reader", "reader", "/c/reader"),
            Workspace("repo:Alpha", "Alpha", "/c/Alpha"),
            Workspace("worktree:reader:add-library", "reader / add-library", "/c/reader/.worktrees/add-library"),
        ))
        assertEquals(listOf("Alpha", "reader"), repos.map { it.name })
    }

    @Test fun onlyClosedPiUiFencesAreRead() {
        val text = """
            Here it is.

            ```pi-ui
            {"type":"sources","items":[]}
            ```

            ```kotlin
            val x = 1
            ```

            ````pi-ui
            {"type":"steps","items":[]}
            ```
            still inside
            ````

            ```pi-ui
            {"type":"sources"
        """.trimIndent()
        val fences = StudioSourceScan.closedGenFences(text)
        assertEquals(2, fences.size)
        assertEquals("""{"type":"sources","items":[]}""", fences[0])
        assertTrue(fences[1].contains("still inside"))
    }

    @Test fun sourcesAreDedupedByRefAndRenumberedOnlyWhenNumbersClash() {
        val a = GenSource(1, "Search ideas.md", "notes", "Reading list/Search ideas.md", null)
        val b = GenSource(2, "sqlite.org", "web", "https://sqlite.org/fts5.html", "FTS5")
        val again = GenSource(3, "Search ideas", "notes", "Reading list/Search ideas.md ", "later")
        val clash = GenSource(1, "tantivy", "web", "https://github.com/quickwit-oss/tantivy", null)
        val merged = StudioSourceScan.dedupe(listOf(a, b, again))
        assertEquals(listOf(a, b), merged)
        assertEquals(listOf(1, 2), StudioSourceScan.renumberIfClashing(merged).map { it.n })
        assertEquals(listOf(1, 2, 3), StudioSourceScan.renumberIfClashing(merged + clash).map { it.n })
    }

    @Test fun onlyHttpsRefsOpenAsLinks() {
        fun src(ref: String) = GenSource(1, "t", "web", ref, null)
        assertEquals("https://sqlite.org/fts5.html", webUrl(src("https://sqlite.org/fts5.html")))
        assertNull(webUrl(src("http://sqlite.org")))
        assertNull(webUrl(src("obsidian://open?vault=x")))
        assertNull(webUrl(src("javascript:alert(1)")))
        assertNull(webUrl(src("Reading list/Search ideas.md")))
        assertNull(webUrl(src("https://")))
    }
}
