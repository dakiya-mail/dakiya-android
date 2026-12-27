package email.dakiya.android.data

import kotlinx.coroutines.runBlocking
import email.dakiya.android.api.AttachmentInfo
import email.dakiya.android.api.EmailAddress
import email.dakiya.android.api.EmailDetail
import email.dakiya.android.api.EmailDetailResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

/** Searching the mail kept on the phone, as the search box does when Dakiya cannot be reached. */
class OfflineSearchTest {
    private fun message(id: String, subject: String, from: String, text: String? = null, html: String? = null, at: String = "2026-10-20T10:00:00Z", unread: Boolean = false, flagged: Boolean = false, tags: List<String> = emptyList(), files: List<String> = emptyList(), account: String = "a1") =
        EmailDetailResponse(EmailDetail(
            id = id, accountId = account, mailboxId = "m1", from = listOf(EmailAddress(from.substringBefore('<').trim(), from.substringAfter('<').removeSuffix(">"))),
            to = listOf(EmailAddress("Me", "me@example.com")), subject = subject, receivedAt = at, isUnread = unread, isFlagged = flagged,
            text = text, html = html, tags = tags, attachments = files.mapIndexed { i, f -> AttachmentInfo(i, f, "application/pdf", 10) },
        ))

    @Test
    fun `reads words, phrases and the fields the search box knows`() {
        val q = parseOfflineQuery("""invoice "floor plan" from:maya subject:"wiring quote" to:me tag:"To Do" label:work has:attachment is:unread is:starred""")
        assertEquals(listOf("invoice", "floor plan"), q.words)
        assertEquals(listOf("maya"), q.from)
        assertEquals(listOf("me"), q.to)
        assertEquals(listOf("wiring quote"), q.subject)
        assertEquals(listOf("to do", "work"), q.tags)
        assertTrue(q.attachment)
        assertEquals(true, q.unread)
        assertTrue(q.flagged)
        assertEquals(false, parseOfflineQuery("is:read").unread)
        assertTrue(parseOfflineQuery("is:mentioned").mentioned)
        assertTrue(!parseOfflineQuery("is:mentioned").isEmpty)
        assertTrue(parseOfflineQuery("   ").isEmpty)
    }

    @Test
    fun `matches on text, people, subject, files, tags and marks`() {
        val entry = searchEntry(message("e1", "Wiring quote", "Maya Chen <maya@shop.example>", html = "<style>p{}</style><p>The <b>floor plan</b> &amp; invoice</p>", unread = true, tags = listOf("to_do"), files = listOf("plan.pdf")))
        val find = { text: String -> parseOfflineQuery(text).matches(entry) { it.replace(' ', '_') } }
        assertTrue(find("\"floor plan\" invoice"))
        assertTrue(find("from:maya subject:wiring"))
        assertTrue(find("plan.pdf has:attachment"))
        assertTrue(find("tag:\"to do\" is:unread"))
        assertFalse(find("is:read"))
        assertFalse(find("is:flagged"))
        assertFalse(find("from:sam"))
        // Words from a style sheet are not words of the message.
        assertFalse(find("p{}"))
    }

    @Test
    fun `searches what is kept, newest first, within an account, including messages kept before entries were made`() = runBlocking {
        val dir = Files.createTempDirectory("kept").toFile()
        try {
            val kept = MessageCache(java.io.File(dir, "messages").apply { mkdirs() })
            kept.write("e1", message("e1", "Lunch on Friday", "Maya <maya@example.com>", text = "See you at the cafe", at = "2026-10-18T10:00:00Z"))
            kept.write("e2", message("e2", "Friday plans", "Sam <sam@example.com>", text = "Lunch?", at = "2026-10-19T10:00:00Z"))
            kept.write("e3", message("e3", "Lunch", "Ana <ana@example.com>", text = "Lunch", account = "a2"))
            // A message kept before entries were made: found all the same, and given its entry.
            java.io.File(dir, "messages").listFiles { f -> f.name.endsWith(".idx") }!!.first { it.readText().contains("\"e1\"") }.delete()

            assertEquals(listOf("e3", "e2", "e1"), kept.search(parseOfflineQuery("lunch")).map { it.id })
            assertEquals(listOf("e2", "e1"), kept.search(parseOfflineQuery("lunch"), accountId = "a1").map { it.id })
            assertEquals(listOf("e1"), kept.search(parseOfflineQuery("from:maya")).map { it.id })
            assertEquals(3, java.io.File(dir, "messages").listFiles { f -> f.name.endsWith(".idx") }!!.size)
            // Gone from the phone, gone from the search.
            kept.remove("e2")
            assertEquals(listOf("e3", "e1"), kept.search(parseOfflineQuery("lunch")).map { it.id })
            assertEquals(emptyList<Any>(), kept.search(parseOfflineQuery("")))
        } finally {
            dir.deleteRecursively()
        }
    }
}
