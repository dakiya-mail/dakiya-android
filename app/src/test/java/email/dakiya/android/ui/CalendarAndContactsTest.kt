package email.dakiya.android.ui

import email.dakiya.android.ui.calendar.meetingLink
import email.dakiya.android.ui.calendar.searchEvents
import email.dakiya.android.ui.contacts.ContactScope
import email.dakiya.android.api.CalendarEvent
import email.dakiya.android.api.Contact
import email.dakiya.android.api.EventRepeat
import email.dakiya.android.ui.calendar.EventFields
import email.dakiya.android.ui.calendar.RepeatChoice
import email.dakiya.android.ui.calendar.choiceOf
import email.dakiya.android.ui.calendar.fieldsOf
import email.dakiya.android.ui.calendar.inputOf
import email.dakiya.android.ui.calendar.monthGrid
import email.dakiya.android.ui.calendar.reminderLabel
import email.dakiya.android.ui.calendar.repeatLabel
import email.dakiya.android.ui.contacts.contactGroups
import email.dakiya.android.ui.contacts.letterOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import email.dakiya.android.api.ContactBook
import email.dakiya.android.api.ContactGroup

class CalendarAndContactsTest {
    private val zone = ZoneId.of("America/Toronto")

    @Test
    fun `a month is six weeks from the Monday on or before its first day, as the web lays it out`() {
        val grid = monthGrid(YearMonth.of(2026, 10))
        assertEquals(42, grid.size)
        assertEquals(LocalDate.of(2026, 9, 28), grid.first())
        assertEquals(DayOfWeek.MONDAY, grid.first().dayOfWeek)
        assertTrue(LocalDate.of(2026, 10, 31) in grid)
    }

    @Test
    fun `an all-day event is whole days in UTC ending the day after, a timed one is the phone's clock`() {
        val allDay = inputOf(EventFields(title = " Trip ", allDay = true, startDate = LocalDate.of(2026, 10, 20), endDate = LocalDate.of(2026, 10, 22)), zone = zone).getOrThrow()
        assertEquals("Trip", allDay.title)
        assertEquals("2026-10-20T00:00:00Z", allDay.start)
        assertEquals("2026-10-23T00:00:00Z", allDay.end)
        val timed = inputOf(EventFields(title = "Call", startDate = LocalDate.of(2026, 10, 20), startTime = LocalTime.of(9, 30), endTime = LocalTime.of(10, 0)), zone = zone).getOrThrow()
        assertEquals("2026-10-20T13:30:00Z", timed.start)
        assertEquals("2026-10-20T14:00:00Z", timed.end)
        assertTrue(inputOf(EventFields(title = "", startDate = LocalDate.of(2026, 10, 20)), zone = zone).isFailure)
        assertTrue(inputOf(EventFields(title = "Back", startDate = LocalDate.of(2026, 10, 20), startTime = LocalTime.of(11, 0), endTime = LocalTime.of(10, 0)), zone = zone).isFailure)
    }

    @Test
    fun `an event read into the form and saved again comes out as it was`() {
        val event = CalendarEvent(id = "e", calendarId = "c", title = "Rent", start = "2026-11-01T00:00:00Z", end = "2026-11-02T00:00:00Z", allDay = true, repeat = EventRepeat("monthly", 1), reminderMinutes = 900)
        val fields = fieldsOf(event, zone)
        assertEquals(LocalDate.of(2026, 11, 1), fields.startDate)
        assertEquals(LocalDate.of(2026, 11, 1), fields.endDate)
        assertEquals(RepeatChoice.Monthly, fields.repeat)
        val again = inputOf(fields, event.repeat, zone).getOrThrow()
        assertEquals(event.start, again.start)
        assertEquals(event.end, again.end)
        assertEquals(EventRepeat("monthly", 1), again.repeat)
        assertEquals(900, again.reminderMinutes)
    }

    @Test
    fun `a pattern the form cannot show is kept as it was`() {
        val odd = EventRepeat("weekly", 1, weekdays = listOf(1, 3, 5), count = 10)
        assertEquals(RepeatChoice.Keep, choiceOf(odd))
        val fields = EventFields(title = "Gym", startDate = LocalDate.of(2026, 10, 19), repeat = RepeatChoice.Keep)
        assertEquals(odd, inputOf(fields, odd, zone).getOrThrow().repeat)
        assertNull(inputOf(fields.copy(repeat = RepeatChoice.None), odd, zone).getOrThrow().repeat)
        assertEquals("Every week on Mon, Wed, Fri, 10 times", repeatLabel(odd))
        assertEquals("Every 2 weeks", repeatLabel(EventRepeat("weekly", 2)))
        assertEquals("The day before, at 9:00", reminderLabel(900, allDay = true))
        assertEquals("3 hours before", reminderLabel(180, allDay = false))
    }

    @Test
    fun `contacts are filed by letter, accents off, others under #, and found by name, address, company or number`() {
        val people = listOf(
            Contact(id = "1", name = "Émile Zola", email = "emile@example.com"),
            Contact(id = "2", name = "ana", email = "ana@example.com", phone = "+1 (514) 555-0101"),
            Contact(id = "3", name = "", email = "zed@example.com", company = "Acme"),
            Contact(id = "4", name = "7-Eleven", email = "store@example.com"),
            Contact(id = "5", name = "Bo", email = "bo@work.example"),
        )
        assertEquals("E", letterOf(people[0]))
        assertEquals("#", letterOf(people[3]))
        assertEquals(listOf("A", "B", "E", "Z", "#"), contactGroups(people, "").map { it.first })
        assertEquals(listOf("3"), contactGroups(people, "acme").flatMap { it.second }.map { it.id })
        assertEquals(listOf("2"), contactGroups(people, "5550101").flatMap { it.second }.map { it.id })
        assertEquals(listOf("5"), contactGroups(people, "work.example").flatMap { it.second }.map { it.id })
    }

    @Test
    fun `contacts on show are everyone, one's own, a shared book's or a group's, and a scope gone falls back to everyone`() {
        val people = listOf(Contact(id = "c1", name = "Ana", email = "ana@example.com"), Contact(id = "c2", name = "Ben", email = "ben@example.com", bookId = "b1"), Contact(id = "c3", name = "Cy", email = "cy@example.com"))
        val groups = listOf(ContactGroup("g1", "Family", listOf("c2", "c3")))
        val books = listOf(ContactBook("b1", "Directory"))
        assertEquals(listOf("c1", "c2", "c3"), ContactScope.filter(ContactScope.ALL, people, groups).map { it.id })
        assertEquals(listOf("c1", "c3"), ContactScope.filter(ContactScope.MINE, people, groups).map { it.id })
        assertEquals(listOf("c2"), ContactScope.filter(ContactScope.book("b1"), people, groups).map { it.id })
        assertEquals(listOf("c2", "c3"), ContactScope.filter(ContactScope.group("g1"), people, groups).map { it.id })
        assertEquals(ContactScope.ALL, ContactScope.valid(ContactScope.group("gone"), books, groups))
        assertEquals(ContactScope.ALL, ContactScope.valid(ContactScope.book("gone"), books, groups))
        assertEquals(ContactScope.group("g1"), ContactScope.valid(ContactScope.group("g1"), books, groups))
    }

    @Test
    fun `a search finds every date of the events whose title, place or notes hold the words, soonest first`() {
        val events = listOf(
            CalendarEvent(id = "e1", calendarId = "k", title = "Dentist", start = "2026-11-10T15:00:00Z", end = "2026-11-10T16:00:00Z"),
            CalendarEvent(id = "e2", calendarId = "k", title = "Lunch", start = "2026-11-02T17:00:00Z", end = "2026-11-02T18:00:00Z", location = "The dentist's café"),
            CalendarEvent(id = "e3", calendarId = "k", title = "Gym", start = "2026-11-01T12:00:00Z", end = "2026-11-01T13:00:00Z", repeat = EventRepeat(freq = "weekly", interval = 1)),
        )
        val from = java.time.Instant.parse("2026-11-01T00:00:00Z")
        val to = java.time.Instant.parse("2026-12-01T00:00:00Z")
        assertEquals(listOf("e2", "e1"), searchEvents(events, " DENTIST ", from, to, zone).map { it.event.id })
        assertEquals(5, searchEvents(events, "gym", from, to, zone).size)
        assertTrue(searchEvents(events, "  ", from, to, zone).isEmpty())
    }

    @Test
    fun `a video call's link is found in an event's place or notes`() {
        val base = CalendarEvent(id = "e", calendarId = "k", title = "Call", start = "2026-11-10T15:00:00Z", end = "2026-11-10T16:00:00Z")
        assertEquals("https://meet.google.com/abc-defg-hij", meetingLink(base.copy(notes = "Join: https://meet.google.com/abc-defg-hij.\nAgenda")))
        assertEquals("https://us02web.zoom.us/j/123?pwd=x", meetingLink(base.copy(location = "https://us02web.zoom.us/j/123?pwd=x")))
        assertNull(meetingLink(base.copy(notes = "https://example.com/meet")))
    }
}
