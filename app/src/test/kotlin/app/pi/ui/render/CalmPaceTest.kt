package app.pi.ui.render

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pace of a reply that is being written (openspec calm-streaming-text). */
class CalmPaceTest {
    private val prose = (1..60).joinToString(" ") { "The Moon is the same size all night, and photo $it proves it to you." }

    private class Run(val endMs: Double, val lastArrivalMs: Double, val maxBehind: Double, val maxJump: Int, val topSpeed: Double, val earlySpeed: Double, val roughest: Double)

    /** [perSecond] letters a second in uneven clumps, on a screen with 60 frames a second. */
    private fun run(text: String, perSecond: Int): Run {
        val random = Random(7); val pace = CalmPace()
        var got = 0; var next = 100.0; var now = 1.0; var last = 0.0
        var behind = 0.0; var jump = 0; var top = 0.0; var early = 0.0; var rough = 0.0
        while (!pace.finished) {
            while (got < text.length && next <= now) {
                val clump = random.nextInt(3, 50); got = minOf(text.length, got + clump); last = next
                next += clump * 1000.0 / perSecond * random.nextDouble(0.35, 1.65)
            }
            val before = pace.front; val laid = pace.laidOut; val speed = pace.speed
            pace.offer(text.take(got), writing = got < text.length)
            pace.step(now)
            assertTrue("never back", pace.front >= before && pace.laidOut >= laid)
            assertTrue("laid out before it is seen", pace.laidOut >= pace.front || pace.front == before)
            behind = maxOf(behind, pace.behindMs); jump = maxOf(jump, pace.front - before); top = maxOf(top, pace.speed)
            if (now < 1000) early = maxOf(early, pace.speed)
            if (pace.front < got) rough = maxOf(rough, abs(pace.speed - speed))
            now += 1000 / 60.0
            assertTrue("ends", now < 200_000)
        }
        assertEquals(text.length, pace.front); assertEquals(text.length, pace.laidOut)
        return Run(now, last, behind, jump, top, early, rough)
    }

    @Test fun `a usual model stays under the calm pace`() = run(prose, 150).let {
        assertTrue("${it.topSpeed}", it.topSpeed <= 215); assertTrue("${it.maxJump}", it.maxJump <= 5)
        assertTrue("${it.maxBehind}", it.maxBehind <= 1100); assertTrue("${it.endMs - it.lastArrivalMs}", it.endMs - it.lastArrivalMs <= 1400)
    }

    @Test fun `a fast model starts calm, then the pace rises gently to its own`() = run(prose, 450).let {
        assertTrue("${it.earlySpeed}", it.earlySpeed <= 260); assertTrue("${it.topSpeed}", it.topSpeed >= 400)
        assertTrue("${it.maxBehind}", it.maxBehind <= 1300); assertTrue("${it.roughest}", it.roughest <= 25)
        assertTrue("${it.endMs - it.lastArrivalMs}", it.endMs - it.lastArrivalMs <= 1600)
    }

    @Test fun `a slow model keeps moving`() { assertTrue(run(prose.take(900), 50).maxBehind <= 1500) }

    @Test fun `Chinese text does not wait for a space`() { assertTrue(run("月亮整夜都是一样大的，拍一张照片就能证明。".repeat(30), 80).maxBehind <= 1100) }

    @Test fun `only whole words are laid out while more is coming`() {
        val pace = CalmPace(); pace.offer("The Moon is unbeliev", true)
        var now = 1.0; while (now < 200) { pace.step(now); now += 16; assertTrue(pace.laidOut == 0 || pace.text[pace.laidOut - 1] == ' ') }
    }

    @Test fun `the source of a card is passed over`() {
        val card = "```pi-ui\n{\"type\":\"comparison\"," + "\"x\":\"1\",".repeat(400) + "}\n```\n"
        val pace = CalmPace(); pace.offer(card + "Take the first train.", false)
        pace.step(1.0); pace.step(17.0)
        assertTrue("${pace.front}", pace.front >= card.length)
        assertTrue(pace.laidOut >= card.length)
    }

    @Test fun `the address of a link takes no time and its text is laid out whole`() {
        val text = "See [the long report](https://example.com/" + "a".repeat(300) + ") for more."
        val pace = CalmPace(); pace.offer(text, true); var now = 1.0
        while (now < 700) { pace.step(now); now += 16; assertFalse("${pace.laidOut}", pace.laidOut in 6 until text.indexOf(')') + 1) }
        assertTrue(pace.front > text.indexOf(')'))
    }

    @Test fun `rewritten text and a long absence show everything`() {
        val pace = CalmPace(); pace.offer(prose, true); pace.step(1.0); pace.offer("Something else.", true)
        assertEquals("Something else.".length, pace.front)
        val caughtUp = CalmPace(); caughtUp.offer(prose, true); caughtUp.step(1.0); assertEquals(prose.length, caughtUp.front)
        val away = CalmPace(); away.offer(prose.take(900), true); away.step(1.0); away.step(5000.0)
        assertEquals(900, away.front)
    }

    @Test fun `what was there is shown and only the rest flows in`() {
        val pace = CalmPace(prose, prose.length); assertEquals(1f, pace.alphaAt(3)); assertEquals(prose.length, pace.front)
        pace.offer("$prose And more comes now.", true); pace.step(1.0)
        assertEquals(1f, pace.alphaAt(prose.length - 1)); assertEquals(0f, pace.alphaAt(prose.length + 20))
    }

    @Test fun `letters fade in one after the other`() {
        val pace = CalmPace(); pace.offer(prose.take(900), true); var now = 1.0
        while (now < 700) { pace.step(now); now += 16 }
        val alphas = (0 until pace.front).map(pace::alphaAt)
        assertEquals(alphas.sortedDescending(), alphas); assertTrue(alphas.count { it > 0f && it < 1f } >= 10)
    }

    @Test fun `an emoji is not cut in half`() {
        val pace = CalmPace(); pace.offer("👩‍🚀".repeat(20), false); var now = 1.0
        while (!pace.finished) { pace.step(now); now += 16; assertEquals(0, pace.laidOut % "👩‍🚀".length) }
    }

    @Test fun `open marks are closed`() {
        assertEquals("Near **the horizon**", closeOpenMarks("Near **the horizon "))
        assertEquals("Run `npm test`", closeOpenMarks("Run `npm test"))
        assertEquals("All **done** now", closeOpenMarks("All **done** now"))
        assertEquals("2 ** ", closeOpenMarks("2 ** "))
    }

    @Test fun `each letter finds its place in the source`() {
        val source = "Is **the same** [size](https://a.b/c) all night"
        val shown = "Is the same size all night"
        val places = placesInSource(shown, source)
        shown.forEachIndexed { i, c -> assertEquals(c, source[places[i]]) }
        assertEquals(source.lastIndex, places.last())
    }
}
