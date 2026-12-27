package email.dakiya.android.ui

import email.dakiya.android.api.BusySpan
import email.dakiya.android.ui.calendar.clashes
import email.dakiya.android.ui.calendar.newFields
import email.dakiya.android.ui.contacts.inputOf
import email.dakiya.android.ui.contacts.labelText
import email.dakiya.android.ui.list.SearchFields
import email.dakiya.android.ui.list.buildSearch
import email.dakiya.android.ui.list.readSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import email.dakiya.android.ui.list.describeSearch
import email.dakiya.android.ui.list.searchWithWords
import email.dakiya.android.ui.list.withRecent

class ThirdBatchTest {
    // A Wednesday evening.
    private val now = LocalDateTime.of(2026, 11, 18, 20, 15)

    @Test
    fun `times typed in words are read as the web reads them`() {
        assertEquals(LocalDateTime.of(2026, 11, 19, 9, 0), parseWhen("tomorrow 9am", now))
        assertEquals(now.plusHours(2), parseWhen("in 2 hours", now))
        assertEquals(now.plusMinutes(30), parseWhen("in 30 min", now))
        assertEquals(LocalDateTime.of(2026, 11, 20, 14, 30), parseWhen("friday 14:30", now))
        // "next friday", before Friday, is the one a week after.
        assertEquals(LocalDateTime.of(2026, 11, 27, 8, 0), parseWhen("next friday", now))
        assertEquals(LocalDateTime.of(2026, 11, 23, 8, 0), parseWhen("next week", now))
        assertEquals(LocalDateTime.of(2026, 11, 21, 8, 0), parseWhen("weekend", now))
        // A time alone that has passed today is tomorrow's.
        assertEquals(LocalDateTime.of(2026, 11, 19, 9, 0), parseWhen("9am", now))
        assertEquals(LocalDateTime.of(2026, 11, 18, 21, 0), parseWhen("9pm", now))
        assertEquals(LocalDateTime.of(2026, 11, 19, 18, 0), parseWhen("tomorrow evening", now))
        assertEquals(LocalDateTime.of(2027, 10, 12, 15, 0), parseWhen("oct 12 3pm", now))
        assertEquals(LocalDateTime.of(2026, 12, 12, 8, 0), parseWhen("12 december", now))
        assertEquals(LocalDateTime.of(2026, 12, 10, 8, 0), parseWhen("10/12", now, dayFirst = true))
        assertEquals(LocalDateTime.of(2026, 12, 10, 8, 0), parseWhen("12/10", now, dayFirst = false))
        assertEquals(LocalDateTime.of(2027, 1, 5, 8, 0), parseWhen("2027-01-05", now))
        assertNull(parseWhen("yesterday", now))
        assertNull(parseWhen("2026-11-01", now))
        assertNull(parseWhen("feb 31", now))
        assertNull(parseWhen("13pm", now))
        assertNull(parseWhen("", now))
    }

    @Test
    fun `the search panel writes search words, and reads them back`() {
        val fields = SearchFields(words = "invoice", from = "Ana Ruiz", since = "2026-10-01", until = "2026-10-31", attachment = true, unread = true, folder = "Receipts", sizeOp = "larger", sizeMb = "2")
        val text = buildSearch(fields)
        assertEquals("invoice from:\"Ana Ruiz\" after:2026-10-01 before:2026-11-01 has:attachment is:unread in:Receipts larger:2M", text)
        assertEquals(fields, readSearch(text))
        assertEquals(SearchFields(words = "hello world", flagged = true, tag = "Bills", sizeOp = "smaller", sizeMb = "1.5"), readSearch("hello is:starred label:Bills smaller:1.5mb world"))
        assertEquals("", buildSearch(SearchFields(sizeOp = "larger", sizeMb = "")))
    }

    @Test
    fun `labels stay with their address or number, and say home, work and mobile in words`() {
        val input = inputOf("Ana", listOf("ana@example.com", " ", "ana@work.example"), listOf("+1 555"), "", "", "", "", "", "", listOf("home", "work", "work"), listOf("mobile"))
        assertEquals(listOf("ana@work.example"), input.moreEmails)
        assertEquals(listOf("home", "work"), input.emailLabels)
        assertEquals(listOf("mobile"), input.phoneLabels)
        // Labels all taken off are still sent, so they go on the server too.
        assertEquals(listOf(""), inputOf("Ana", listOf("ana@example.com"), emptyList(), "", "", "", "", "", "", emptyList(), emptyList()).emailLabels)
        assertEquals("Mobile", labelText("cell"))
        assertEquals("Pager", labelText("pager"))
    }

    @Test
    fun `a guest's busy time clashes only when it overlaps the time chosen`() {
        val zone = java.time.ZoneOffset.UTC
        val fields = newFields(LocalDate.of(2026, 11, 20), null, hour = 10).copy(endTime = LocalTime.of(11, 0))
        assertTrue(clashes(listOf(BusySpan("2026-11-20T10:30:00Z", "2026-11-20T12:00:00Z")), fields, zone))
        assertFalse(clashes(listOf(BusySpan("2026-11-20T11:00:00Z", "2026-11-20T12:00:00Z")), fields, zone))
        assertFalse(clashes(listOf(BusySpan("2026-11-20T10:30:00Z", "2026-11-20T12:00:00Z")), fields.copy(allDay = true), zone))
    }

    @Test
    fun `searches made lately are kept newest first, once each, eight at most`() {
        val kept = (1..8).map { "search $it" }
        assertEquals(listOf("invoice") + kept.take(7), withRecent(kept, " invoice "))
        assertEquals(listOf("search 3", "search 1", "search 2"), withRecent(listOf("search 1", "search 2", "Search 3"), "search 3"))
        assertEquals(kept, withRecent(kept, "  "))
    }

    @Test
    fun `words typed join the chips, and operators typed become chips`() {
        val chips = SearchFields(from = "ana", unread = true)
        assertEquals(SearchFields(words = "invoice", from = "ana", unread = true), searchWithWords(chips, "invoice"))
        assertEquals(SearchFields(words = "invoice", from = "ana", unread = true, mentioned = true), searchWithWords(chips, "invoice is:mentioned"))
    }

    @Test
    fun `a search made lately reads as its words and chips`() {
        assertEquals("amazon · From: ana · Unread · Mentions me", describeSearch("amazon from:ana is:unread is:mentioned"))
        val since = java.time.LocalDate.now().minusDays(30).toString()
        assertEquals("invoice · Past month · Attachments", describeSearch("invoice after:$since has:attachment"))
        assertEquals("Sent · Larger than 5 MB", describeSearch("larger:5M in:sent"))
    }
}
