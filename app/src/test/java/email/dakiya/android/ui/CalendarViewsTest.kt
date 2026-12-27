package email.dakiya.android.ui

import email.dakiya.android.api.CalendarEvent
import email.dakiya.android.data.Occurrence
import email.dakiya.android.ui.calendar.CalendarView
import email.dakiya.android.ui.calendar.agendaDays
import email.dakiya.android.ui.calendar.isBanner
import email.dakiya.android.ui.calendar.layoutDay
import email.dakiya.android.ui.calendar.newFields
import email.dakiya.android.ui.calendar.viewSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class CalendarViewsTest {
    private val zone = ZoneId.of("America/Toronto")
    private val day = LocalDate.of(2026, 10, 15)
    private fun at(h: Int, m: Int = 0, d: LocalDate = day): Instant = d.atTime(h, m).atZone(zone).toInstant()
    private fun timed(title: String, from: Instant, to: Instant) =
        Occurrence(CalendarEvent(title, "c", title, from.toString(), to.toString()), from, to, title)
    private fun allDay(title: String, d: LocalDate) = d.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().let { s ->
        val e = d.plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant()
        Occurrence(CalendarEvent(title, "c", title, s.toString(), e.toString(), allDay = true), s, e, title)
    }

    @Test
    fun `overlapping events share the width and the rest keep all of it`() {
        val blocks = layoutDay(listOf(
            timed("a", at(9), at(10)), timed("b", at(9, 30), at(11)), timed("c", at(10, 30), at(11, 30)), timed("d", at(13), at(14)),
        ), day, zone).associateBy { it.occurrence.event.title }
        assertEquals(0 to 2, blocks["a"]!!.column to blocks["a"]!!.columns)
        assertEquals(1 to 2, blocks["b"]!!.column to blocks["b"]!!.columns)
        // c starts after a ends, so it takes a's column back, still within the same group.
        assertEquals(0 to 2, blocks["c"]!!.column to blocks["c"]!!.columns)
        assertEquals(0 to 1, blocks["d"]!!.column to blocks["d"]!!.columns)
        assertEquals(9 * 60, blocks["a"]!!.top)
        assertEquals(60, blocks["a"]!!.height)
    }

    @Test
    fun `short events get room for a title, and only all-day or day-long ones go above the hours`() {
        val short = timed("s", at(8), at(8, 5))
        assertEquals(24, layoutDay(listOf(short), day, zone).single().height)
        assertTrue(isBanner(allDay("b", day), zone))
        assertTrue(isBanner(timed("long", at(9), at(9, d = day.plusDays(1))), zone))
        assertTrue(layoutDay(listOf(allDay("b", day)), day, zone).isEmpty())
        // 10 PM to 2 AM is cut at midnight and carried on at the top of the next day.
        val overnight = timed("n", at(22), at(2, d = day.plusDays(1)))
        assertFalse(isBanner(overnight, zone))
        val first = layoutDay(listOf(overnight), day, zone).single()
        assertEquals(22 * 60 to 120, first.top to first.height)
        val second = layoutDay(listOf(overnight), day.plusDays(1), zone).single()
        assertEquals(0 to 120, second.top to second.height)
    }

    @Test
    fun `the agenda leaves out empty days and puts all-day items first`() {
        val byDay = mapOf(
            day to listOf(timed("late", at(18), at(19)), allDay("birthday", day)),
            day.plusDays(1) to emptyList(),
            day.plusDays(3) to listOf(timed("x", at(9, d = day.plusDays(3)), at(10, d = day.plusDays(3)))),
            day.minusDays(1) to listOf(timed("past", at(9, d = day.minusDays(1)), at(10, d = day.minusDays(1)))),
            // 11:30 PM to 12:30 AM the day before is listed on that day only, not again on this one.
            day.plusDays(5) to listOf(timed("fee", at(23, 30, d = day.plusDays(4)), at(0, 30, d = day.plusDays(5)))),
        )
        val days = agendaDays(byDay, day, day.plusDays(60), zone)
        assertEquals(listOf(day, day.plusDays(3)), days.map { it.first })
        assertEquals(listOf("birthday", "late"), days.first().second.map { it.event.title })
    }

    @Test
    fun `each view loads its own span, and a tapped hour starts the new event`() {
        assertEquals(day to day.plusDays(1), viewSpan(CalendarView.Day, day))
        assertEquals(day to day.plusDays(3), viewSpan(CalendarView.ThreeDay, day))
        assertEquals(day to day.plusDays(60), viewSpan(CalendarView.Agenda, day))
        assertEquals(LocalDate.of(2026, 9, 28) to LocalDate.of(2026, 11, 9), viewSpan(CalendarView.Month, day))
        val now = LocalDateTime.of(2026, 10, 15, 10, 20)
        assertEquals(LocalTime.of(15, 0), newFields(day, null, now, hour = 15).startTime)
        assertEquals(LocalTime.of(22, 0), newFields(day, null, now, hour = 23).startTime)
        assertEquals(LocalTime.of(11, 0), newFields(day, null, now).startTime)
    }
}
