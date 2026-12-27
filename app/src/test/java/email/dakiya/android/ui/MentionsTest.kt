package email.dakiya.android.ui

import email.dakiya.android.ui.compose.htmlForSending
import email.dakiya.android.ui.compose.mentionTyped
import email.dakiya.android.ui.compose.withMentioned
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import email.dakiya.android.ui.message.mailBody

/** Mentioning someone with @ while writing (the same cases as apps/web/src/lib/lib.test.ts). */
class MentionsTest {
    @Test
    fun findsANameBeingMentionedButNotAnAddressBeingWritten() {
        assertEquals("pri", mentionTyped("Hello @pri"))
        assertEquals("", mentionTyped("@"))
        assertEquals("Ana", mentionTyped("ask (@Ana"))
        assertEquals("प्रिया", mentionTyped("नमस्ते @प्रिया"))
        assertEquals("o'brien", mentionTyped("@o'brien"))
        // After a mention already written, the space the editor leaves is a non-breaking one.
        assertEquals("ana", mentionTyped(" @ana"))
        assertNull(mentionTyped("write to me@pri"))
        assertNull(mentionTyped("@pri "))
        assertNull(mentionTyped("@pri\n"))
        assertNull(mentionTyped("@priya sharma"))
        assertNull(mentionTyped("no at here"))
    }

    @Test
    fun addsSomeoneMentionedToToUnlessTheyAreAlreadyARecipient() {
        assertEquals("priya@example.org, ", withMentioned("", "priya@example.org"))
        assertEquals("ana@example.com, priya@example.org, ", withMentioned("ana@example.com, ", "priya@example.org"))
        assertEquals("ana@example.com, priya@example.org, ", withMentioned("ana@example.com;", "priya@example.org"))
        assertEquals("ana@example.com, Priya <Priya@Example.org>", withMentioned("ana@example.com, Priya <Priya@Example.org>", "priya@example.org"))
        assertEquals("ana@example.com", withMentioned("ana@example.com", "priya@example.org", "", "priya@example.org"))
    }

    @Test
    fun sendsAMentionAsAPlainLink() {
        assertEquals(
            "<p>Hello <a href=\"mailto:priya@example.org\" data-mention=\"\">@Priya Sharma</a> can you check?</p>",
            htmlForSending("<p>Hello <a href=\"mailto:priya@example.org\" data-mention=\"\" contenteditable=\"false\">@Priya Sharma</a> can you check?</p>"),
        )
    }

    @Test
    fun picksOutTheReadersOwnMentionsInAMessage() {
        val html = "<p><a href=\"mailto:Me@X.org\" data-mention=\"\">@Me</a> <a href=\"mailto:me@x.org\">me@x.org</a> " +
            "<a id=\"OWAAM1\" href=\"mailto:me%40x.org\">Alex</a> <a href=\"mailto:ana@x.org\">@Ana</a></p>"
        val body = mailBody(html, null, emptyList(), false, listOf("me@x.org")).body
        val links = Regex("<a [^>]*>([^<]*)</a>").findAll(body).map { it.groupValues[1] to it.value.contains("data-dk-me") }.toList()
        assertEquals(listOf("@Me" to true, "me@x.org" to false, "Alex" to true, "@Ana" to false), links)
        assertEquals(false, mailBody(html, null, emptyList(), false).body.contains("data-dk-me"))
    }
}
