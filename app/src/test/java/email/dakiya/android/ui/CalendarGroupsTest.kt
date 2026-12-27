package email.dakiya.android.ui

import email.dakiya.android.api.Calendar
import email.dakiya.android.api.CalendarSyncedWith
import email.dakiya.android.ui.calendar.calendarGroups
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarGroupsTest {
    @Test
    fun `calendars are grouped as Dakiya's own, then each account by name, then links`() {
        val google = CalendarSyncedWith("g", "Google", "me@gmail.com")
        val icloud = CalendarSyncedWith("i", "iCloud", "me@icloud.com")
        val groups = calendarGroups(listOf(
            Calendar("1", "Personal"),
            Calendar("2", "Birthdays", syncedWith = icloud),
            Calendar("3", "Holidays", subscription = email.dakiya.android.api.CalendarSubscription("https://example.com/holidays.ics")),
            Calendar("4", "Birthdays", syncedWith = google),
            Calendar("5", "Family", syncedWith = google),
        ))
        assertEquals(listOf("Dakiya", "Google", "iCloud", "From links"), groups.map { it.title })
        assertEquals(listOf("4", "5"), groups[1].calendars.map { it.id })
        assertEquals("me@gmail.com", groups[1].subtitle)
        assertEquals(listOf("3"), groups[3].calendars.map { it.id })
    }
}
