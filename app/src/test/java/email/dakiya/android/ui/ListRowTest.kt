package email.dakiya.android.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListRowTest {
    @Test
    fun saysHowFullAMailboxIs() {
        val gb = 1024L * 1024 * 1024
        assertEquals("2.1 GB of 15 GB used", storageText((2.14 * gb).toLong(), 15 * gb))
        assertEquals("640 MB used", storageText(640L * 1024 * 1024, null))
        assertEquals("3.5 MB of 1024 GB used", storageText((3.5 * 1024 * 1024).toLong(), 1024 * gb))
    }

    @Test
    fun previewsLoseTheLinesNewslettersDraw() {
        assertEquals("Please Attend", cleanPreview("Please Attend ______________________________"))
        assertEquals("", cleanPreview("_________________________________________"))
        assertEquals("Hello there", cleanPreview("----- Hello   there ====="))
        assertEquals("Order #12 - shipped", cleanPreview("Order #12 - shipped"))
    }

    @Test
    fun everyoneKeepsTheirOwnHue() {
        assertEquals(nameHue("maya@example.com"), nameHue("Maya@Example.com"), 0f)
        assertTrue(nameHue("a@example.com") in 0f..359f)
        assertTrue(nameHue("a@example.com") != nameHue("b@example.com"))
    }

    @Test
    fun daysAreHeadedAsTheWebHeadsThem() {
        val today = java.time.LocalDate.of(2026, 11, 17)
        // Noon where the phone is, so the day is the same whatever its zone.
        fun on(day: java.time.LocalDate) = day.atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toString()
        assertEquals("Today", dayLabel(on(today), today))
        assertEquals("Yesterday", dayLabel(on(today.minusDays(1)), today))
        val weekday = today.minusDays(3).dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, java.util.Locale.getDefault())
        assertEquals(weekday.replaceFirstChar { it.titlecase(java.util.Locale.getDefault()) }, dayLabel(on(today.minusDays(3)), today))
        assertTrue(dayLabel(on(today.minusDays(20)), today).isNotEmpty() && !dayLabel(on(today.minusDays(20)), today).contains("2026"))
        assertTrue(dayLabel(on(java.time.LocalDate.of(2025, 12, 30)), today).contains("2025"))
        assertEquals("", dayLabel("not a date", today))
    }
}
