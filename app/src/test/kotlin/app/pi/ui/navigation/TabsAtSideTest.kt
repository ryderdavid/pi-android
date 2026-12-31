package app.pi.ui.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabsAtSideTest {
    @Test fun `only unfolded, wider than high, and with two panes left`() {
        assertTrue("unfolded", tabsAtSide(870, 657, 657))
        assertFalse("held upright", tabsAtSide(657, 870, 657))
        assertFalse("folded", tabsAtSide(445, 1038, 445))
        assertFalse("folded, turned", tabsAtSide(1038, 445, 445))
        assertFalse("one pane would be left", tabsAtSide(660, 610, 610))
    }
}
