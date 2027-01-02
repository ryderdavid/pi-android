package app.pi.ui.components

import androidx.compose.foundation.lazy.LazyListItemInfo
import org.junit.Assert.assertEquals
import org.junit.Test

/** The dots go as far as the rows that stay in sight (openspec tabs-on-the-page D1). */
class PaperTravelTest {
    private class Row(override val key: Any, override var offset: Int) : LazyListItemInfo { override val index = 0; override val size = 100 }
    private fun rows(vararg at: Pair<String, Int>) = at.map { Row(it.first, it.second) }
    private val travel = PaperTravel()

    @Test fun withTheFinger() {
        assertEquals(0, travel.to(rows("a" to 0, "b" to 100)))
        assertEquals(-30, travel.to(rows("a" to -30, "b" to 70)))
        assertEquals(-130, travel.to(rows("b" to -30, "c" to 70)))
        assertEquals(0, travel.to(rows("a" to 0, "b" to 100)))
    }
    @Test fun whenSomethingComesInAbove() { travel.to(rows("a" to 0, "b" to 100)); assertEquals(100, travel.to(rows("new" to 0, "a" to 100, "b" to 200))) }
    @Test fun whenTheAnswerGrowsUpwards() { travel.to(rows("question" to 0, "answer" to 80)); assertEquals(-45, travel.to(rows("question" to -45, "answer" to 35))) }
    /** As Compose does it when nothing has to be measured again. */
    @Test fun whenTheListMovesTheSameRows() { val same = rows("a" to 0, "b" to 100); travel.to(same); same.forEach { it.offset -= 40 }; assertEquals(-40, travel.to(same)); same.forEach { it.offset -= 5 }; assertEquals(-45, travel.to(same)) }
    @Test fun aFarJumpLeavesThemWhereTheyAre() { travel.to(rows("a" to -20)); assertEquals(0, travel.to(rows("x" to 5))); assertEquals(-10, travel.to(rows("x" to -5))) }
    @Test fun anEmptyListForgetsNothing() { travel.to(rows("a" to 0)); assertEquals(0, travel.to(emptyList())); assertEquals(-12, travel.to(rows("a" to -12))) }
}
