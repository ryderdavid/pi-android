package app.pi.studio.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardModelTest {
    private val manifest = """{"version":1,"title":"Tide app","fidelity":"recreation","revision":3,"revisions":[1,2,3],
      "directions":[{"id":"a","name":"Almanac"},{"id":"b","name":"Harbour"}],
      "tweaks":[{"id":"s","label":"Spacing","var":"--space","min":10,"max":28,"unit":"px"},{"id":"bad","var":"space","min":1,"max":2},{"id":"flat","var":"--x","min":2,"max":2}],
      "screens":[
        {"direction":"a","id":"home","title":"Home","device":"phone","width":412,"height":915,"png":"3/a-home.png","preview":"3/a-home.jpg","elements":"3/a-home.json","html":"3/a-home.html","values":{"--space":"18px"}},
        {"direction":"b","id":"home","title":"Home","width":412,"height":915,"png":"../../../secret.png","html":"3/b-home.png","error":"did not finish"},
        {"direction":"ghost","id":"home","width":412,"height":915},
        {"direction":"a","id":"huge","width":99999,"height":915}]}"""

    private fun screen(id: String, w: Int, h: Int) = BoardScreen("a", id, id, "", w, h, null, null, null, null, emptyMap(), null)

    @Test fun `reads a manifest and drops what makes no sense`() {
        val b = BoardFormat.board(manifest)!!
        assertEquals("Tide app", b.title)
        assertTrue(b.recreation)
        assertEquals(listOf("a/home", "b/home"), b.screens.map { it.key })
        assertEquals(listOf("--space"), b.tweaks.map { it.cssVar })
        assertEquals("3/a-home.jpg", b.screens[0].preview)
        assertNull("a path that leaves the renders is not used", b.screens[1].image)
        assertNull(b.screens[1].page)
        assertEquals("did not finish", b.screens[1].error)
        assertEquals(18f, tweakValue(b.tweaks[0], b.screens[0].values["--space"]))
        assertNull(tweakValue(b.tweaks[0], "1.2rem"))
    }

    @Test fun `anything else is not a board`() {
        for (bad in listOf("", "[]", "{", """{"title":"x"}""", """{"title":"x","revision":1,"directions":[],"screens":[]}""")) assertNull(bad, BoardFormat.board(bad))
        assertEquals(emptyList<BoardElement>(), BoardFormat.elements("nope"))
    }

    @Test fun `only a board folder is a board path`() {
        assertEquals("design/boards/tide-app", BoardFormat.boardPath("./design/boards/tide-app/"))
        for (bad in listOf("design/boards/", "design/boards/../x", "/etc", "design/boards/a/b", "design/boards/A")) assertNull(bad, BoardFormat.boardPath(bad))
    }

    @Test fun `a tap picks the smallest part, never the page itself`() {
        val s = screen("home", 400, 800)
        val all = listOf(
            BoardElement("page", "page", null, 0f, 0f, 400f, 800f), BoardElement("card", "card", null, 20f, 100f, 360f, 200f),
            BoardElement("save", "Save", "Save", 40f, 140f, 100f, 48f),
        )
        assertEquals("save", elementAt(all, s, 60f, 150f)?.id)
        assertEquals("card", elementAt(all, s, 300f, 250f)?.id)
        assertNull(elementAt(all, s, 200f, 600f))
        assertEquals("card", elementAt(all, s, 200f, 310f, slop = 20f)?.id)
    }

    @Test fun `the board wraps to suit the view and fits inside it`() {
        val screens = listOf(screen("phone", 412, 915), screen("fold", 756, 838), screen("watch", 225, 225), screen("desk", 1440, 900))
        val tall = boardLayout(screens, Size(1000f, 2000f))
        val wide = boardLayout(screens, Size(2000f, 700f))
        assertTrue(tall.size.height > wide.size.height && wide.size.width > tall.size.width)
        for (l in listOf(tall, wide)) {
            val r = l.frames.values.toList()
            assertEquals(4, r.size)
            for (i in r.indices) for (j in 0 until i) assertTrue("screens never overlap", !r[i].overlaps(r[j]))
        }
        val clear = Rect(20f, 100f, 980f, 1700f)
        val seen = BoardCamera.fit(Rect(Offset.Zero, tall.size), clear, 3f).toView(Rect(Offset.Zero, tall.size))
        assertTrue(seen.left >= 19.9f && seen.right <= 980.1f && seen.top >= 99.9f && seen.bottom <= 1700.1f)
    }

    @Test fun `zoom keeps the point under the fingers and the board stays reachable`() {
        val c = BoardCamera(0.5f, Offset(30f, 40f))
        val at = Offset(300f, 500f)
        val z = c.transformed(at, Offset.Zero, 2f, 0.1f..6f)
        assertEquals(c.toBoard(at).x, z.toBoard(at).x, 0.01f)
        assertEquals(c.toBoard(at).y, z.toBoard(at).y, 0.01f)
        assertEquals(6f, c.transformed(at, Offset.Zero, 100f, 0.1f..6f).scale)
        val clear = Rect(0f, 0f, 400f, 800f)
        val lost = BoardCamera(1f, Offset(-9000f, 9000f)).kept(Size(1000f, 1000f), clear, 60f).toView(Rect(0f, 0f, 1000f, 1000f))
        assertEquals(60f, lost.right, 0.01f)
        assertEquals(740f, lost.top, 0.01f)
    }

    @Test fun `feedback becomes one message that names every part`() {
        var notes = emptyList<BoardNote>()
        notes = BoardFeedback.add(notes, BoardNote(BoardNote.Kind.Comment, "b", "today", "until", "14:25", "Say how long\nthat is"))
        notes = BoardFeedback.add(notes, BoardNote(BoardNote.Kind.Comment, "b", "week", value = "Too heavy"))
        notes = BoardFeedback.add(notes, BoardNote(BoardNote.Kind.Text, "b", "today", "alarm", "Warn me", "Warn me at 14:00", "Warn \"me\""))
        notes = BoardFeedback.add(notes, BoardNote(BoardNote.Kind.Tweak, "a", target = "--figure", label = "Main figure", value = "84px", before = "76px"))
        notes = BoardFeedback.add(notes, BoardNote(BoardNote.Kind.Tweak, "a", target = "--figure", label = "Main figure", value = "92px", before = "84px"))
        assertEquals(4, notes.size)
        assertEquals(
            """
            Design board feedback
            Board: design/boards/tide-app, revision 3
            1. b/today #until ("14:25"): Say how long
               that is
            2. b/week: Too heavy
            3. b/today #alarm: change the text "Warn 'me'" to "Warn me at 14:00"
            4. a: set --figure to 92px (was 76px)
            """.trimIndent(),
            BoardFeedback.message("design/boards/tide-app", 3, notes),
        )
        assertEquals(notes, BoardFeedback.decode(BoardFeedback.encode(notes)))
        assertEquals(emptyList<BoardNote>(), BoardFeedback.decode("broken"))
        assertNotNull(BoardFeedback.decode(null))
    }

    @Test fun `css numbers are short`() {
        assertEquals("18", cssNumber(18f)); assertEquals("1.25", cssNumber(1.25f)); assertEquals("0.1", cssNumber(0.1f))
    }
}
