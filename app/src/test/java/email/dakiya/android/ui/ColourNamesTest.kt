package email.dakiya.android.ui

import email.dakiya.android.api.TAG_COLORS
import email.dakiya.android.ui.compose.HIGHLIGHTS
import email.dakiya.android.ui.compose.TEXT_COLOURS
import email.dakiya.android.ui.settings.ACCOUNT_COLORS
import org.junit.Assert.assertEquals
import org.junit.Test

/** Each swatch is said to TalkBack by a name of its own, as on the web. */
class ColourNamesTest {
    @Test
    fun `names every colour offered, each apart from the others beside it`() {
        for ((palette, colours) in mapOf("tags" to TAG_COLORS, "accounts" to ACCOUNT_COLORS, "text" to TEXT_COLOURS, "highlight" to HIGHLIGHTS)) {
            val names = colours.map(::colourName)
            assertEquals(palette, emptyList<String>(), names.filter { it.startsWith("Colour ") })
            assertEquals(palette, colours.size, names.toSet().size)
        }
    }

    @Test
    fun `says any other colour by its code`() {
        assertEquals("Colour #123456", colourName("#123456"))
        assertEquals("Red", colourName("#E5604D"))
    }
}
