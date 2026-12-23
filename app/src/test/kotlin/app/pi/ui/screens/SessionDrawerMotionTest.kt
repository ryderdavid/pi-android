package app.pi.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionDrawerMotionTest {
    private fun intent(along: Float, across: Float, contested: Boolean = false) =
        drawerSwipeIntent(along, across, slopPx = 20f, contested = contested)

    @Test fun `sideways swipes are claimed at the slop, thumb arcs included`() {
        assertEquals(DrawerSwipeIntent.Wait, intent(15f, 10f))
        assertEquals(DrawerSwipeIntent.Claim, intent(21f, 0f))
        assertEquals(DrawerSwipeIntent.Claim, intent(60f, -45f))
    }

    @Test fun `scrolling and the wrong direction are left alone`() {
        assertEquals(DrawerSwipeIntent.Reject, intent(10f, 25f))
        assertEquals(DrawerSwipeIntent.Reject, intent(-21f, 0f))
    }

    @Test fun `a swipe a list already took has to be clearly sideways`() {
        assertEquals(DrawerSwipeIntent.Wait, intent(60f, 45f, contested = true))
        assertEquals(DrawerSwipeIntent.Claim, intent(60f, 30f, contested = true))
    }

    private fun completes(travel: Float, velocity: Float, width: Float = 1080f) =
        drawerSwipeCompletes(travel, velocity, width, flickPx = 900f, distancePx = 216f)

    @Test fun `a flick decides by its direction`() {
        assertTrue(completes(travel = 30f, velocity = 1200f))
        assertFalse(completes(travel = 800f, velocity = -1200f))
    }

    @Test fun `a slow pull needs a short distance, less on a narrow drawer`() {
        assertFalse(completes(travel = 200f, velocity = 0f))
        assertTrue(completes(travel = 220f, velocity = 0f))
        assertTrue(completes(travel = 110f, velocity = 0f, width = 400f))
    }
}
