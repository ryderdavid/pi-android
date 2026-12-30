package app.pi.studio.builds

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildRulesTest {
    private fun parse(json: String, ahead: Long = 0) = BuildRules.parse(Json.parseToJsonElement(json).jsonObject, ahead)

    @Test fun `reads the line and skips what it does not know`() {
        val line = parse("""{"items":[],"builds":[
            {"id":"b-1","project":"app","branch":"a","commit":"aaaaaaaaaaaa","state":"building","title":"Following another copy","chat":{"id":"c1","sessionFile":"/s/x_c1.jsonl","workspaceId":"repo:app"},"startedAt":5000,"lacks":[],"asked":false},
            {"id":"b-2","project":"app","branch":"b","commit":"bbbbbbbbbbbb","state":"ready","title":null,"chat":{"id":"c2","sessionFile":"/s/x_c2.jsonl","workspaceId":"repo:app"},"startedAt":null,
             "lacks":[{"id":"b-1","title":"Following another copy","branch":"a","commit":"aaaaaaaaaaaa","shipped":false},{"id":null,"title":null,"branch":null,"commit":"cccccccccccc","shipped":true}],"asked":true},
            {"id":"b-3","project":"app","branch":null,"commit":"dddddddddddd","state":"working","title":null,"chat":null,"startedAt":null,"lacks":[],"asked":false},
            {"id":"b-4","project":"app","state":"installing"},{"id":"b-5"}]}""", ahead = 1000)
        assertEquals(listOf("b-1", "b-2", "b-3"), line.map { it.id })
        assertEquals(4000L, line[0].startedAt)
        assertEquals(listOf("Following another copy", "b", "dddddddd"), line.map { it.name })
        assertEquals(listOf(MissingBuild("Following another copy", false), MissingBuild("cccccccc", true)), line[1].lacks)
        assertTrue(line[1].asked && line[1].askable)
        assertNull(line[2].chat)
        assertFalse(line[2].askable)
    }

    @Test fun `a Mac from before the line sends none`() = assertEquals(emptyList<Build>(), parse("""{"items":[]}"""))

    @Test fun `reads ready work, and a sent build that is merging`() {
        val json = """{"builds":[{"id":"b-1","project":"app","branch":"a","commit":"a","state":"working","chat":null,"lacks":[],"merging":true}],"ready":[
            {"id":"r-1","project":"app","branch":"x","commit":"cccccccccccc","title":"Files","commits":2,"chat":{"id":"c","sessionFile":"/s/x_c.jsonl","workspaceId":"repo:app"}},
            {"id":"r-2","project":"app","branch":"y","commit":"d","commits":0,"chat":null},{"id":"r-3"}]}"""
        assertTrue(parse(json).single().merging)
        assertEquals(listOf(ReadyWork("r-1", "app", "Files", 2, BuildChat("c", "/s/x_c.jsonl", "repo:app")), ReadyWork("r-2", "app", "y", 0, null)), BuildRules.parseReady(Json.parseToJsonElement(json).jsonObject))
    }

    @Test fun `reads the last build and what is unfinished`() {
        fun read(json: String) = BuildRules.parseProjects(Json.parseToJsonElement(json).jsonObject, 1000)
        assertEquals(
            listOf(BuildProject("app", "121", 4000, listOf(
                UnfinishedWork("Live card", 1, 0, BuildChat("c", "/s/x_c.jsonl", "worktree:app:x")), UnfinishedWork("feat/y", 0, 4, null)))),
            read("""{"projects":[{"project":"app","last":{"label":"121","at":5000},"unfinished":[
                {"branch":"x","commit":"a","title":"Live card","commits":1,"files":0,"chat":{"id":"c","sessionFile":"/s/x_c.jsonl","workspaceId":"worktree:app:x"}},
                {"branch":"feat/y","commit":"b","title":null,"commits":0,"files":4,"chat":null}]},{"project":"old","last":null}]}"""),
        )
        assertEquals(emptyList<BuildProject>(), read("""{"builds":[],"ready":[]}"""))
    }

    @Test fun `reads why a branch is not on main, and leaves out what it does not know`() {
        fun why(json: String) = BuildRules.parseProjects(Json.parseToJsonElement("""{"projects":[{"project":"app","last":{"label":"1","at":1},"unfinished":[{"branch":"x","commit":"a","commits":1,"files":0,"chat":null$json}]}]}""").jsonObject, 0).single().unfinished.single().why
        assertEquals(BranchWhy(BranchWhy.Kind.Waits, "the rollout", listOf("pse-a02.4")), why(""","why":{"kind":"waits","text":"the rollout","issues":["pse-a02.4"]}"""))
        assertTrue(why(""","why":{"kind":"none","text":"","issues":[]}""")!!.open)
        assertFalse(why(""","why":{"kind":"owner","text":"Which?","issues":[]}""")!!.open)
        assertEquals(null, why(""","why":{"kind":"later","text":"x"}"""))
        assertEquals(null, why(""))
    }

    @Test fun `a chat whose folder is gone cannot be asked`() {
        val line = parse("""{"builds":[{"id":"b-1","project":"app","branch":"a","commit":"a","state":"ready","chat":{"id":"c","sessionFile":"/s/x_c.jsonl","workspaceId":null},"lacks":[{"branch":"b","commit":"b","shipped":false}]}]}""")
        assertFalse(line.single().askable)
    }
}
