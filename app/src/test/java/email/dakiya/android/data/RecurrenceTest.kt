package email.dakiya.android.data

import email.dakiya.android.api.CalendarEvent
import email.dakiya.android.api.EventOverride
import email.dakiya.android.api.EventRepeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** The web's own cases (apps/web/src/lib/lib.test.ts, "repeating events"), so both put an event on the same dates. */
class RecurrenceTest {
    private val zone = ZoneId.of("America/Toronto")

    /** Month counted from 0, as the web's tests write it. */
    private fun local(m: Int, d: Int, h: Int = 0, min: Int = 0, year: Int = 2026): Instant =
        // Like JavaScript's Date, a month or day past the end rolls over into the next.
        LocalDate.of(year, 1, 1).plusMonths(m.toLong()).plusDays((d - 1).toLong()).atTime(h, min).atZone(zone).toInstant()

    private fun make(start: Instant, end: Instant, repeat: EventRepeat? = null, skipped: List<String> = emptyList(), overrides: List<EventOverride> = emptyList()) =
        CalendarEvent(id = "e", calendarId = "c", title = "T", start = start.toString(), end = end.toString(), repeat = repeat, skipped = skipped, overrides = overrides)

    private fun allDay(startIso: String, days: Long, repeat: EventRepeat? = null) =
        CalendarEvent(id = "a", calendarId = "c", title = "A", start = startIso, end = Instant.parse(startIso).plusSeconds(days * 86_400).toString(), allDay = true, repeat = repeat)

    private fun dates(list: List<Occurrence>) = list.map {
        val t = LocalDateTime.ofInstant(it.start, zone)
        "${t.monthValue}/${t.dayOfMonth} ${t.hour}:${t.minute.toString().padStart(2, '0')}"
    }

    private fun days(list: List<Occurrence>) = list.map { it.start.toString().substring(0, 10) }

    private fun occ(e: CalendarEvent, from: Instant, to: Instant) = occurrences(e, from, to, zone)

    @Test
    fun `shows an event that does not repeat once, only when the span reaches it`() {
        val once = make(local(9, 8, 14), local(9, 8, 15))
        assertEquals(1, occ(once, local(9, 1), local(10, 1)).size)
        assertEquals(0, occ(once, local(9, 9), local(10, 1)).size)
    }

    @Test
    fun `repeats weekly at the same time on the clock, across a change of the clocks`() {
        val weekly = make(local(9, 19, 9), local(9, 19, 10), EventRepeat("weekly", 1))
        assertEquals(listOf("10/19 9:00", "10/26 9:00", "11/2 9:00", "11/9 9:00"), dates(occ(weekly, local(9, 1), local(10, 15))))
        val fortnightly = make(local(9, 19, 9), local(9, 19, 10), EventRepeat("weekly", 2))
        assertEquals(listOf("10/19 9:00", "11/2 9:00", "11/16 9:00"), dates(occ(fortnightly, local(9, 1), local(10, 20))))
    }

    @Test
    fun `repeats on several days of the week, and every other week on them`() {
        val mwf = make(local(9, 19, 9), local(9, 19, 10), EventRepeat("weekly", 1, weekdays = listOf(1, 3, 5)))
        assertEquals(listOf("10/19 9:00", "10/21 9:00", "10/23 9:00", "10/26 9:00", "10/28 9:00", "10/30 9:00"), dates(occ(mwf, local(9, 19), local(9, 31))))
        val alternate = make(local(9, 20, 9), local(9, 20, 10), EventRepeat("weekly", 2, weekdays = listOf(2, 4)))
        assertEquals(listOf("10/20 9:00", "10/22 9:00", "11/3 9:00", "11/5 9:00"), dates(occ(alternate, local(9, 19), local(10, 8))))
        val four = make(local(9, 19, 9), local(9, 19, 10), EventRepeat("weekly", 1, weekdays = listOf(1, 3, 5), count = 4))
        assertEquals(listOf("10/19 9:00", "10/21 9:00", "10/23 9:00", "10/26 9:00"), dates(occ(four, local(9, 1), local(11, 30))))
    }

    @Test
    fun `repeats on a weekday's place in the month, the second Tuesday and the last Friday`() {
        val second = make(local(9, 13, 18), local(9, 13, 19), EventRepeat("monthly", 1, weekOfMonth = 2))
        assertEquals(listOf("10/13 18:00", "11/10 18:00", "12/8 18:00", "1/12 18:00"), dates(occ(second, local(9, 1), local(12, 31))))
        val last = make(local(9, 30, 16), local(9, 30, 17), EventRepeat("monthly", 1, weekOfMonth = -1))
        assertEquals(listOf("10/30 16:00", "11/27 16:00", "12/25 16:00", "1/29 16:00"), dates(occ(last, local(9, 1), local(12, 31))))
    }

    @Test
    fun `shows a date changed by itself in place of the one it replaces`() {
        val weekly = make(local(9, 19, 9), local(9, 19, 10), EventRepeat("weekly", 1),
            overrides = listOf(EventOverride(original = local(9, 26, 9).toString(), start = local(9, 27, 14).toString(), end = local(9, 27, 15).toString(), title = "Moved")))
        val found = occ(weekly, local(9, 19), local(10, 3))
        assertEquals(listOf("10/19 9:00", "10/27 14:00", "11/2 9:00"), dates(found))
        assertEquals(local(9, 26, 9), found[1].original)
        assertEquals("Moved", found[1].event.title)
        assertEquals("T", found[1].source?.title)
    }

    @Test
    fun `repeats monthly on the same date, skipping months too short to have it`() {
        val rent = allDay("2026-10-01T00:00:00Z", 1, EventRepeat("monthly", 1))
        assertEquals(listOf("2026-10-01", "2026-11-01", "2026-12-01", "2027-01-01"), days(occ(rent, Instant.parse("2026-09-30T00:00:00Z"), Instant.parse("2027-01-02T00:00:00Z"))))
        val lastDay = allDay("2026-10-31T00:00:00Z", 1, EventRepeat("monthly", 1))
        assertEquals(listOf("2026-10-31", "2026-12-31", "2027-01-31"), days(occ(lastDay, Instant.parse("2026-10-01T00:00:00Z"), Instant.parse("2027-02-01T00:00:00Z"))))
    }

    @Test
    fun `stops at its end date or after its number of times, and leaves out dates removed by hand`() {
        val until = make(local(9, 5, 8), local(9, 5, 9), EventRepeat("daily", 1, until = local(9, 7, 23, 59).toString()))
        assertEquals(listOf("10/5 8:00", "10/6 8:00", "10/7 8:00"), dates(occ(until, local(9, 1), local(10, 1))))
        val counted = make(local(9, 5, 8), local(9, 5, 9), EventRepeat("daily", 2, count = 3))
        assertEquals(listOf("10/5 8:00", "10/7 8:00", "10/9 8:00"), dates(occ(counted, local(9, 1), local(10, 1))))
        val skipped = make(local(9, 5, 8), local(9, 5, 9), EventRepeat("daily", 2, count = 3), skipped = listOf(local(9, 7, 8).toString()))
        assertEquals(listOf("10/5 8:00", "10/9 8:00"), dates(occ(skipped, local(9, 1), local(10, 1))))
    }

    @Test
    fun `finds the right dates of a daily event that began years ago, and repeats yearly`() {
        val old = make(local(0, 1, 7, year = 2015), local(0, 1, 7, 30, year = 2015), EventRepeat("daily", 1))
        assertEquals(listOf("10/8 7:00", "10/9 7:00"), dates(occ(old, local(9, 8), local(9, 10))))
        val everyThird = make(local(0, 1, 7, year = 2020), local(0, 1, 8, year = 2020), EventRepeat("daily", 3))
        val found = occ(everyThird, local(9, 1), local(9, 15))
        assertTrue(found.size > 3)
        val first = LocalDate.of(2020, 1, 1)
        assertTrue(found.all { java.time.temporal.ChronoUnit.DAYS.between(first, LocalDateTime.ofInstant(it.start, zone).toLocalDate()) % 3 == 0L })
        val birthday = allDay("2020-10-12T00:00:00Z", 1, EventRepeat("yearly", 1))
        assertEquals(listOf("2026-10-12"), days(occ(birthday, Instant.parse("2026-10-01T00:00:00Z"), Instant.parse("2026-11-01T00:00:00Z"))))
    }

    @Test
    fun `an all-day event covers its own days, a timed one ending at midnight stays on its day`() {
        val twoDays = allDay("2026-10-06T00:00:00Z", 2)
        val o = occ(twoDays, Instant.parse("2026-10-01T00:00:00Z"), Instant.parse("2026-10-31T00:00:00Z")).single()
        assertEquals(LocalDate.of(2026, 10, 6)..LocalDate.of(2026, 10, 7), daysOf(o, zone))
        val toMidnight = make(local(9, 8, 22), local(9, 9, 0))
        val m = occ(toMidnight, local(9, 1), local(10, 1)).single()
        assertEquals(LocalDate.of(2026, 10, 8)..LocalDate.of(2026, 10, 8), daysOf(m, zone))
    }
}
