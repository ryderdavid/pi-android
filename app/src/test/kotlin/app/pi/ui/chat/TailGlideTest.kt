package app.pi.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The glide of the chat by a new line (openspec calm-streaming-text, D4). */
class TailGlideTest {
    @Test fun `it sets off softly and ends at exactly nothing within half a second or so`() {
        val glide = TailGlide().apply { place(60f) }; var ms = 0; var fastest = 0f; var first = 0f
        while (glide.offsetPx > 0f) {
            val before = glide.offsetPx; glide.step(8f); ms += 8
            assertTrue(glide.offsetPx <= before); fastest = maxOf(fastest, before - glide.offsetPx); if (ms == 8) first = before - glide.offsetPx
            assertTrue("$ms", ms < 900)
        }
        assertTrue("$first of $fastest", first < fastest / 2); assertTrue("$ms", ms > 200)
    }

    @Test fun `a keyboard, a new row and a large jump do not glide`() {
        val glide = TailGlide()
        glide.onPin(60, 180f, 2000, 300, 10); assertEquals(0f, glide.offsetPx) // The first one has nothing to compare with.
        glide.onPin(60, 180f, 1200, 300, 10); assertEquals(0f, glide.offsetPx)
        glide.onPin(60, 180f, 1200, 300, 11); assertEquals(0f, glide.offsetPx)
        glide.onPin(900, 180f, 1200, 300, 11); assertEquals(0f, glide.offsetPx)
    }
}
