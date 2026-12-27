package email.dakiya.android.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

/** The times offered for snoozing and for sending later, worked out from now as the web works them out. */
class LaterTest {
    private fun of(choices: List<WhenChoice>) = choices.associate { it.label to it.at }

    @Test
    fun `snoozing on a Wednesday morning offers the evening, tomorrow, the weekend and next week`() {
        val wednesday = of(snoozeChoices(LocalDateTime.of(2026, 10, 21, 10, 15, 30)))
        assertEquals(listOf("In three hours", "This evening", "Tomorrow morning", "This weekend", "Next week"), wednesday.keys.toList())
        assertEquals(LocalDateTime.of(2026, 10, 21, 13, 15), wednesday["In three hours"])
        assertEquals(LocalDateTime.of(2026, 10, 21, 18, 0), wednesday["This evening"])
        assertEquals(LocalDateTime.of(2026, 10, 22, 8, 0), wednesday["Tomorrow morning"])
        assertEquals(LocalDateTime.of(2026, 10, 24, 9, 0), wednesday["This weekend"])
        assertEquals(LocalDateTime.of(2026, 10, 26, 8, 0), wednesday["Next week"])
    }

    @Test
    fun `late in the day there is no evening, and on a Saturday the weekend is next week's`() {
        val saturdayEvening = of(snoozeChoices(LocalDateTime.of(2026, 10, 24, 19, 0)))
        assertEquals(null, saturdayEvening["This evening"])
        assertEquals(LocalDateTime.of(2026, 10, 31, 9, 0), saturdayEvening["This weekend"])
        assertEquals(LocalDateTime.of(2026, 10, 26, 8, 0), saturdayEvening["Next week"])
    }

    @Test
    fun `sending later on a Monday offers next Monday, not today`() {
        val monday = of(sendLaterChoices(LocalDateTime.of(2026, 10, 26, 9, 0)))
        assertEquals(listOf("In one hour", "This evening", "Tomorrow morning", "Tomorrow afternoon", "Monday morning"), monday.keys.toList())
        assertEquals(LocalDateTime.of(2026, 10, 26, 10, 0), monday["In one hour"])
        assertEquals(LocalDateTime.of(2026, 10, 27, 13, 0), monday["Tomorrow afternoon"])
        assertEquals(LocalDateTime.of(2026, 11, 2, 8, 0), monday["Monday morning"])
    }
}
