package email.dakiya.android.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pictures with see-through parts get a backing their artwork shows on, decided as the web decides. */
class PictureBackingTest {
    /** `n` pixels, `ink` of them in one opaque colour and the rest [rest] (see-through by default). */
    private fun pixels(n: Int, ink: Int, rgb: Int, rest: Int = 0) = IntArray(n) { if (it < ink) (0xFF shl 24) or rgb else rest }

    @Test
    fun `near-black artwork is backed with light, near-white with dark, and colour with nothing`() {
        assertEquals(Backing.Light, backingFromPixels(pixels(100, 40, 0x0A0A0A)))
        assertEquals(Backing.Dark, backingFromPixels(pixels(100, 40, 0xFAFAFA)))
        // A saturated red, and Google Play's colours, show on either theme.
        assertEquals(Backing.Colour, backingFromPixels(pixels(100, 40, 0xC81414)))
        val play = pixels(10, 10, 0x78BEFA) + pixels(10, 10, 0x78DC82) + pixels(10, 10, 0xF0C850) + pixels(10, 10, 0xDC5046) + IntArray(40)
        assertEquals(Backing.Colour, backingFromPixels(play))
    }

    @Test
    fun `a backing shows only where the artwork would vanish`() {
        val dark = email.dakiya.android.ui.theme.Graphite
        val light = email.dakiya.android.ui.theme.Paper
        assertEquals(dark.pictureLight, backingColor(Backing.Light, dark))
        assertEquals(androidx.compose.ui.graphics.Color.Transparent, backingColor(Backing.Light, light))
        assertEquals(light.pictureDark, backingColor(Backing.Dark, light))
        assertEquals(androidx.compose.ui.graphics.Color.Transparent, backingColor(Backing.Dark, dark))
        assertEquals(androidx.compose.ui.graphics.Color.Transparent, backingColor(Backing.Colour, dark))
        assertEquals(dark.selected, backingColor(null, dark))
    }

    @Test
    fun `a picture with no see-through parts is left as it is`() {
        assertNull(backingFromPixels(pixels(100, 100, 0x0A0A0A)))
        assertNull(backingFromPixels(pixels(100, 98, 0x0A0A0A)))
        assertNull(backingFromPixels(IntArray(0)))
        assertNull(backingFromPixels(pixels(100, 0, 0)))
    }
}
