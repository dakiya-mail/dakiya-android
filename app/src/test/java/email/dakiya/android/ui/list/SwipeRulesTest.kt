package email.dakiya.android.ui.list

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeRulesTest {
    private val slop = 20f

    @Test
    fun `only a clearly sideways move becomes a swipe, slanted and up-down moves stay the list's`() {
        assertNull(SwipeRules.direction(10f, 5f, slop))
        assertEquals(SwipeDirection.Sideways, SwipeRules.direction(30f, 5f, slop))
        assertEquals(SwipeDirection.Sideways, SwipeRules.direction(-45f, 20f, slop))
        // A scroll that drifts sideways, as a thumb does: the list's.
        assertEquals(SwipeDirection.UpDown, SwipeRules.direction(30f, 25f, slop))
        assertEquals(SwipeDirection.UpDown, SwipeRules.direction(5f, 30f, slop))
        // Undecided for long, as a slow slant would be: the list's, never a swipe by default.
        assertEquals(SwipeDirection.UpDown, SwipeRules.direction(61f, 31f, slop))
    }

    @Test
    fun `letting go acts only past half the row, whichever way, however fast`() {
        val width = 1000
        assertNull(SwipeRules.outcome(499f, width))
        assertNull(SwipeRules.outcome(-300f, width))
        assertEquals(SwipeOutcome.Archive, SwipeRules.outcome(500f, width))
        assertEquals(SwipeOutcome.Delete, SwipeRules.outcome(-650f, width))
        assertFalse(SwipeRules.armed(100f, 0))
        assertTrue(SwipeRules.armed(-500f, width))
    }
}
