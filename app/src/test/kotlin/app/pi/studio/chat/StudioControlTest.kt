package app.pi.studio.chat

import app.pi.remote.Workspace
import app.pi.ui.genui.GenSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioControlTest {
    private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private val id1 = "hb_" + "0123456789abcdef0123456789ab"
    private val id2 = "hb_" + "fedcba9876543210fedcba987654"

    /** Shape of `GET /api/v1/control/heartbeat` (pi-remote-daemon/src/heartbeat.ts `registerControl`). */
    @Test fun feedKeepsValidCardsAndUnavailableSources() {
        val feed = StudioControlJson.feed(json("""
            {"unavailable":["Calendar","GitHub · owner/reader"],"unread":1,"cards":[
              {"id":"$id1","createdAt":"2026-12-17T09:00:00.000Z","category":"repo","title":"reader · add-library",
               "summary":"Keep reading history offline","workspacePath":"/Users/me/Code/reader",
               "seedContextPath":"$id1.md","priority":"high","status":"unread"},
              {"id":"$id2","createdAt":"2026-12-16T09:00:00+01:00","category":"research","title":"Notes · search",
               "summary":"","workspacePath":"/k","seedContextPath":"$id2.md","priority":"normal","status":"opened"},
              {"id":"not-a-card","title":"bad id","status":"unread"},
              {"id":"hb_aaaaaaaaaaaaaaaaaaaaaaaaaaaa","title":"   ","status":"unread"},
              {"id":"hb_bbbbbbbbbbbbbbbbbbbbbbbbbbbb","title":"gone","status":"dismissed"},
              "junk"
            ]}
        """))
        assertEquals(listOf("Calendar", "GitHub · owner/reader"), feed.unavailable)
        assertEquals(listOf(id1, id2), feed.cards.map { it.id })
        assertEquals(listOf(id1), feed.unread.map { it.id })
        val first = feed.cards[0]
        assertEquals("repo", first.category)
        assertEquals("high", first.priority)
        assertEquals(java.time.Instant.parse("2026-12-17T09:00:00Z").toEpochMilli(), first.createdAtMs)
        assertEquals(java.time.Instant.parse("2026-12-16T08:00:00Z").toEpochMilli(), feed.cards[1].createdAtMs)
    }

    @Test fun feedToleratesMissingFields() {
        val feed = StudioControlJson.feed(json("""{"cards":[{"id":"$id1","title":"T"}]}"""))
        assertEquals(1, feed.cards.size)
        assertTrue(feed.cards[0].unread)
        assertNull(feed.cards[0].createdAtMs)
        assertTrue(feed.unavailable.isEmpty())
        assertTrue(StudioControlJson.feed(json("{}")).cards.isEmpty())
    }

    /** `POST control/heartbeat/<id>` returns `{card, seed}`; seed only when opened. */
    @Test fun seedIsReadFromTheOpenedResponse() {
        assertEquals("Source: /r/proposal.md\n\nbody", StudioControlJson.seed(json("""
            {"card":{"id":"$id1","status":"opened"},"seed":"Source: /r/proposal.md\n\nbody"}
        """)))
        assertNull(StudioControlJson.seed(json("""{"card":{"id":"$id1","status":"dismissed"}}""")))
    }

    /** Shape of `POST control/handoff/preview` (handoff.ts `registerHandoff`). */
    @Test fun previewOfAnExistingRepository() {
        val now = 1_000_000L
        val plan = StudioControlJson.preview(json("""
            {"nonce":"3f2b8c1e-6a4d-4c3e-9b1a-2d5e6f7a8b9c","brief":"## Owner requests and constraints\n\n> Keep reading history offline",
             "head":"4b825dc642cb6eb9a060e54bf8d69288fbee4904","board":"local",
             "destination":"/Users/me/Code/reader/.worktrees/add-library","branch":"feat/add-library"}
        """), "add-library", now)
        assertNotNull(plan!!)
        assertEquals("feat/add-library", plan.branch)
        assertEquals("/Users/me/Code/reader/.worktrees/add-library", plan.destination)
        assertEquals("4b825dc642cb6eb9a060e54bf8d69288fbee4904", plan.head)
        assertEquals("local", plan.board)
        assertEquals(now + StudioControlJson.PREVIEW_LIFETIME_MS, plan.expiresAtMs)
        assertEquals(StudioControlJson.defaultFiles("add-library"), plan.files)
        assertTrue(plan.files.contains("openspec/changes/add-library/specs/add-library/spec.md"))
    }

    @Test fun previewOfANewRepositoryHasNoBaseCommit() {
        val plan = StudioControlJson.preview(json("""
            {"nonce":"3f2b8c1e-6a4d-4c3e-9b1a-2d5e6f7a8b9c","brief":"","head":null,"board":"personal",
             "destination":"/Users/me/Code/notes/.worktrees/first","branch":"feat/first",
             "files":["a.md"],"expiresAt":"2026-12-17T10:00:00Z"}
        """), "first", 0L)!!
        assertNull(plan.head)
        assertEquals("personal", plan.board)
        assertEquals(listOf("a.md"), plan.files)
        assertEquals(java.time.Instant.parse("2026-12-17T10:00:00Z").toEpochMilli(), plan.expiresAtMs)
    }

    @Test fun previewWithoutNonceOrBranchIsRejected() {
        assertNull(StudioControlJson.preview(json("""{"branch":"feat/x","destination":"/d"}"""), "x", 0))
        assertNull(StudioControlJson.preview(json("""{"nonce":"nope","branch":"feat/x","destination":"/d"}"""), "x", 0))
        assertNull(StudioControlJson.preview(json("""{"nonce":"3f2b8c1e-6a4d-4c3e-9b1a-2d5e6f7a8b9c","destination":"/d"}"""), "x", 0))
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
        assertTrue(StudioControlJson.validBriefingId(id1))
        assertFalse(StudioControlJson.validBriefingId("hb_../x"))
    }

    @Test fun suggestedChangeNamesAreKebabCase() {
        assertEquals("add-offline-search", StudioControlJson.suggestChange("Add Offline Search!"))
        assertEquals("add-offline-search", StudioControlJson.suggestChange("add-offline-search"))
        assertEquals("d-viewer", StudioControlJson.suggestChange("3D viewer"))
        assertEquals("", StudioControlJson.suggestChange("!"))
        assertEquals("", StudioControlJson.suggestChange(null))
        assertTrue(StudioControlJson.suggestChange("x".repeat(80)).length <= 48)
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

    @Test fun codeStarterNamesTheChange() {
        val draft = codeStarter("add-offline-search")
        assertTrue(draft.contains("openspec/changes/add-offline-search"))
        assertTrue(draft.contains("handoff.json"))
        assertTrue(draft.contains("tasks.md") || draft.contains("复选框"))
    }
}
