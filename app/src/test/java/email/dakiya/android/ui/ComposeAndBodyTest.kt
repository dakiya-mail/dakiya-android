package email.dakiya.android.ui

import email.dakiya.android.ui.compose.mentionsAttachment
import email.dakiya.android.api.AttachmentInfo
import email.dakiya.android.api.EmailAddress
import email.dakiya.android.api.EmailDetail
import email.dakiya.android.ui.compose.parseAddresses
import email.dakiya.android.ui.compose.quoted
import email.dakiya.android.ui.compose.cleanQuote
import email.dakiya.android.ui.compose.responseSubject
import email.dakiya.android.ui.compose.splitQuote
import email.dakiya.android.ui.compose.changedSince
import email.dakiya.android.ui.compose.fileSize
import email.dakiya.android.ui.compose.messageText
import email.dakiya.android.ui.compose.messageHtml
import email.dakiya.android.ui.compose.placedPictures
import email.dakiya.android.ui.compose.textToHtml
import email.dakiya.android.ui.compose.needsSave
import email.dakiya.android.ui.compose.attachmentFits
import email.dakiya.android.api.DraftInput
import email.dakiya.android.ui.message.ReplyMode
import email.dakiya.android.ui.message.PageHeader
import email.dakiya.android.ui.message.ThreadLine
import email.dakiya.android.ui.message.mailBody
import email.dakiya.android.ui.message.unescapeAttribute
import email.dakiya.android.ui.message.messagePage
import email.dakiya.android.ui.theme.Graphite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.ui.graphics.toArgb
import email.dakiya.android.ui.message.ACTION

class ComposeAndBodyTest {
    @Test
    fun `a message is saved as a draft only once something is written beyond how it started`() {
        val reply = DraftInput(identityId = null, to = "maya@example.com", subject = "Re: Lunch", text = "\n\nOn Monday, Maya wrote:\n> Lunch?", inReplyTo = "e1")
        // The sending address settling as accounts load is not writing anything.
        assertFalse(changedSince(reply, reply.copy(identityId = "i1")))
        assertTrue(changedSince(reply, reply.copy(text = "Yes!" + reply.text)))
        assertTrue(changedSince(reply, reply.copy(subject = "Re: Lunch on Friday")))
        // Not ready yet: anything counts.
        assertTrue(changedSince(null, DraftInput()))
    }

    @Test
    fun `a message is sent as what was written, then the signature on a new one, then the quote`() {
        val quote = "\n\nOn Monday, Maya wrote:\n> Lunch?"
        assertEquals("Hi Sam\n\n-- \nAlex", messageText("Hi Sam", "Alex", "", newMessage = true))
        // A reply or forward carries no signature; its quote follows what was written.
        assertEquals("Yes!$quote", messageText("Yes!", "Alex", quote, newMessage = false))
        // A quote left out is not sent; no signature, or a blank one, adds nothing.
        assertEquals("Yes!", messageText("Yes!", "Alex", "", newMessage = false))
        assertEquals("Hi", messageText("Hi", "  ", "", newMessage = true))
        assertEquals("Hi", messageText("Hi", null, "", newMessage = true))
        // A forward written as a new message would still put the signature above what is forwarded.
        assertEquals("FYI\n\n-- \nAlex$quote", messageText("FYI", "Alex", quote, newMessage = true))
    }

    @Test
    fun `a formatted message carries what was written, the signature on a new one, and the quote as its text`() {
        assertEquals("<p><b>Hi</b> Sam</p><p>-- <br>Alex<br>Lisbon</p>", messageHtml("<p><b>Hi</b> Sam</p>", "Alex\nLisbon", "", newMessage = true))
        // A reply: no signature; the quote, made safe, keeps its lines.
        assertEquals("<p>Yes</p><div style=\"white-space:pre-wrap\">On Monday, Maya &lt;maya@example.com&gt; wrote:\n&gt; Lunch?</div>",
            messageHtml("<p>Yes</p>", "Alex", "\n\nOn Monday, Maya <maya@example.com> wrote:\n> Lunch?", newMessage = false))
    }

    @Test
    fun `plain text becomes paragraphs, made safe, with its lines kept`() {
        assertEquals("<p>Hi &lt;Sam&gt;,</p><p>Line one<br>line two</p>", textToHtml("Hi <Sam>,\n\nLine one\nline two\n"))
        assertEquals("", textToHtml("  "))
    }

    @Test
    fun `pictures placed in the text are known by their draft address`() {
        val html = "<p>Look</p><img src=\"/api/drafts/d1/attachments/a1\"><img src=\"/api/drafts/d2/attachments/a3\">"
        assertEquals(setOf("a1"), placedPictures(html, "d1", listOf("a1", "a2", "a3")))
    }

    @Test
    fun `a draft is saved once written in, after each change, and never for a message opened and left`() {
        val start = DraftInput(to = "maya@example.com", subject = "Re: Lunch", text = "\n\n> Lunch?", inReplyTo = "e1")
        // Opened and left as it was (its address settling as accounts load): nothing is saved.
        assertFalse(needsSave(start, start.copy(identityId = "i1"), null, savedOnce = false, hasFiles = false))
        // Written in: saved; then not again until it changes.
        val written = start.copy(text = "Yes!" + start.text)
        assertTrue(needsSave(start, written, null, savedOnce = false, hasFiles = false))
        assertFalse(needsSave(start, written, written, savedOnce = true, hasFiles = false))
        // A draft saved before is kept in step even when put back as it started.
        assertTrue(needsSave(start, start, written, savedOnce = true, hasFiles = false))
        // A file attached makes it worth keeping, written in or not.
        assertTrue(needsSave(start, start.copy(identityId = "i1"), null, savedOnce = false, hasFiles = true))
    }

    @Test
    fun `files fit within 25 MB in all`() {
        val mb = 1024L * 1024
        assertTrue(attachmentFits(0, 25 * mb))
        assertFalse(attachmentFits(0, 25 * mb + 1))
        assertTrue(attachmentFits(20 * mb, 5 * mb))
        assertFalse(attachmentFits(20 * mb, 5 * mb + 1))
        // A size the phone does not say is checked once the file is read.
        assertTrue(attachmentFits(24 * mb, -1))
    }

    @Test
    fun `file sizes read as people read them`() {
        assertEquals("900 B", fileSize(900))
        assertEquals("840 KB", fileSize(840 * 1024))
        assertEquals("3.2 MB", fileSize((3.2 * 1024 * 1024).toLong()))
    }

    @Test
    fun `AI writes only what the person wrote, above the quoted original`() {
        val quote = "\n\nOn Monday, Maya wrote:\n> Lunch?"
        assertEquals("Yes please" to quote, splitQuote("Yes please$quote", quote))
        // Edited into the quote, or with none, the whole body is the person's.
        assertEquals("Yes\n> Lunch? maybe" to "", splitQuote("Yes\n> Lunch? maybe", quote))
        assertEquals("Hello" to "", splitQuote("Hello", null))
        assertEquals(quote to "", splitQuote(quote, ""))
    }

    @Test
    fun `addresses are read however they are typed`() {
        assertEquals(
            listOf("ana@example.com", "bo@example.org", "cy@example.net"),
            parseAddresses("Ana <Ana@Example.com>, bo@example.org; \"Cy\" <cy@example.net>, ana@example.com, not-an-address"),
        )
        assertEquals(emptyList<String>(), parseAddresses(" , ;"))
    }

    @Test
    fun `answers say Re or Fwd once`() {
        assertEquals("Re: Lunch", responseSubject("Lunch", ReplyMode.Reply))
        assertEquals("RE: Lunch", responseSubject("RE: Lunch", ReplyMode.ReplyAll))
        assertEquals("Fwd: Re: Lunch", responseSubject("Re: Lunch", ReplyMode.Forward))
    }

    @Test
    fun `inline pictures come from the message, web pictures stay hidden until allowed and then go through Dakiya`() {
        val logo = AttachmentInfo(index = 0, filename = "logo.png", mimeType = "image/png", size = 3, inline = true, contentId = "logo1", dataUrl = "data:image/png;base64,AAA")
        val html = """<img src="cid:logo1"><img src='https://tracker.example/p.gif?u=1'><img src=//cdn.example/x.png><img src="cid:missing">"""

        val (hidden, remote) = mailBody(html, null, listOf(logo), allowImages = false)
        assertEquals(2, remote)
        assertTrue(hidden.contains("""src="data:image/png;base64,AAA""""))
        assertFalse(hidden.contains("tracker.example"))
        assertFalse(hidden.contains("cid:"))

        val (shown, _) = mailBody(html, null, listOf(logo), allowImages = true)
        assertTrue(shown.contains("https://pictures.dakiya.invalid/?u=https%3A%2F%2Ftracker.example%2Fp.gif%3Fu%3D1"))
    }

    @Test
    fun `a picture's address is read as a browser reads it, with its ampersands as ampersands`() {
        // As Home Depot writes its product pictures.
        val html = """<img src="https://images.homedepot.ca/productimages/p_1001386807.jpg?product-images=xs&amp;${'$'}cartThumb${'$'}"><img src="https://x.example/a?b=1&#38;c=2">"""
        val (shown, _) = mailBody(html, null, emptyList(), allowImages = true)
        assertTrue(shown, shown.contains("p_1001386807.jpg%3Fproduct-images%3Dxs%26%24cartThumb%24"))
        assertTrue(shown.contains("a%3Fb%3D1%26c%3D2"))
        assertFalse(shown.contains("amp%3B"))
        assertEquals("a<b>\"c\" & 'd' é", unescapeAttribute("a&lt;b&gt;&quot;c&quot; &amp; &apos;d&apos; &#xe9;"))
    }

    @Test
    fun `a picture is loaded from one address through Dakiya, or hidden, never drawn broken`() {
        val html = """<img src="https://a.example/star.png" srcset="https://a.example/star@2x.png 2x"><img src="cid:gone"><img src="ftp://odd.example/x.png">"""
        val (body, remote) = mailBody(html, null, emptyList(), allowImages = true)
        assertEquals(1, remote)
        assertFalse(body.contains("srcset"))
        assertTrue(body.contains("https://pictures.dakiya.invalid/?u=https%3A%2F%2Fa.example%2Fstar.png"))
        // The missing inline picture and the one at an address the page refuses are hidden.
        assertEquals(2, Regex("data-hidden").findAll(body).count())
    }

    @Test
    fun `plain text is shown as text, never as markup`() {
        val (body, remote) = mailBody(null, "<b>not bold</b> & more", emptyList(), allowImages = false)
        assertEquals(0, remote)
        assertTrue(body.contains("&lt;b&gt;not bold&lt;/b&gt; &amp; more"))
    }

    private val header = PageHeader(
        subject = "Hi <there>", fromName = "Ana", fromAddress = "ana@example.com", toLine = "me@example.com", ccLine = "", date = "Oct 13",
        starred = false, cautions = emptyList(), thread = listOf(ThreadLine("e/0", "Bo", "Earlier", true, "Oct 12")),
        attachments = listOf(AttachmentInfo(index = 2, filename = "a.pdf", mimeType = "application/pdf", size = 2048)),
    )

    @Test
    fun `the message page loads nothing but its own pictures, and carries the app's buttons as links`() {
        val locked = messagePage(header, "<p>x</p>", remoteHidden = 3, colors = Graphite)
        assertTrue(locked.contains("default-src 'none'; img-src data: ;"))
        assertTrue(locked.contains("Hi &lt;there&gt;"))
        assertTrue(locked.contains(ACTION + "show-images"))
        assertTrue(locked.contains(ACTION + "open/e%2F0"))
        assertTrue(locked.contains(ACTION + "attachment/2"))
        // The earlier message is a row above the open one: its sender and the start of what it says.
        assertTrue(locked.indexOf(">Bo<") in 0 until locked.indexOf(">Ana"))
        assertTrue(locked.contains(">Earlier<"))

        val open = messagePage(header, "<p>x</p>", remoteHidden = 3, colors = Graphite, zoom = 0.5f, allowImages = true)
        assertTrue(open.contains("img-src data: https://pictures.dakiya.invalid;"))
        assertFalse(open.contains("show-images"))
        assertTrue(open.contains("zoom:0.5!important"))
    }

    @Test
    fun `everyone a message is from or to is a link to their card, their names kept as text`() {
        val people = header.copy(
            to = listOf(EmailAddress("Me <b>", "me@example.com")),
            cc = listOf(EmailAddress(null, "cc+1@example.com")),
            ccLine = "cc+1@example.com",
        )
        val page = messagePage(people, "<p>x</p>", remoteHidden = 0, colors = Graphite)
        assertTrue(page.contains(ACTION + "person/ana%40example.com"))
        assertTrue(page.contains(ACTION + "person/me%40example.com"))
        assertTrue(page.contains(ACTION + "person/cc%2B1%40example.com"))
        assertTrue(page.contains("Me &lt;b&gt; &lt;me@example.com&gt;"))
        assertFalse(page.contains("<b>"))
        // Without the lists, the lines are shown as before, as words.
        assertTrue(messagePage(header, "<p>x</p>", remoteHidden = 0, colors = Graphite).contains("me@example.com</p>"))
    }

    @Test
    fun `the sender's picture in a message has only the backing it needs, and initials keep their grey`() {
        val grey = "background:#%06X!important".format(Graphite.selected.toArgb() and 0xFFFFFF)
        // The sender's own picture, without the conversation's other rows (which always have initials).
        val header = header.copy(thread = emptyList())
        // A colourful logo on nothing: no grey disc behind it.
        val colour = messagePage(header.copy(logo = "data:image/png;base64,AAA"), "<p>x</p>", remoteHidden = 0, colors = Graphite)
        assertTrue(colour.contains("background:transparent!important;color:"))
        assertFalse(colour.contains("$grey;color:"))
        // A black logo on the dark theme: the light backing it was given.
        val black = messagePage(header.copy(logo = "data:image/png;base64,AAA", logoBacking = "#E4E4E1"), "<p>x</p>", remoteHidden = 0, colors = Graphite)
        assertTrue(black.contains("background:#E4E4E1!important;color:"))
        // No picture: initials on the quiet grey.
        assertTrue(messagePage(header, "<p>x</p>", remoteHidden = 0, colors = Graphite).contains("$grey;color:"))
    }

    @Test
    fun `a quoted original has no picture stand-ins or invisible characters`() {
        // As HTML made text gives a newsletter: a stand-in for each picture, zero-width spaces, a soft hyphen.
        assertEquals("Comment était votre livraison?\n\nTerrible\n\nBonne", cleanQuote("Comment était votre livraison?\n\uFFFC\n\uFFFC \nTerrible\u200B\n\uFFFC\nBon\u00ADne\u00A0"))
        val email = EmailDetail(id = "e", accountId = "a", mailboxId = "m", from = listOf(EmailAddress("Intelcom", "no-reply@example.com")), receivedAt = "2026-10-12T10:00:00Z",
            text = "Tracking\n\uFFFC\n\uFFFC\n\uFFFC\nDone")
        assertTrue(quoted(email, ReplyMode.Reply).endsWith("> Tracking\n> \n> Done"))
    }

    @Test
    fun `a quoted original has no runs of empty lines`() {
        val email = EmailDetail(id = "e", accountId = "a", mailboxId = "m", from = listOf(EmailAddress("Ana", "ana@example.com")), receivedAt = "2026-10-12T10:00:00Z",
            text = "\n\n  \nHello   \n\n\n\n\nBye\n\n")
        val quote = quoted(email, ReplyMode.Reply)
        assertTrue(quote.endsWith("> Hello\n> \n> Bye"))
        assertFalse(quote.contains("> \n> \n"))
    }

    @Test
    fun `words saying a file is attached are noticed, but not in what is quoted`() {
        assertTrue(mentionsAttachment("Please find the report attached."))
        assertTrue(mentionsAttachment("See the attachment for details"))
        assertTrue(mentionsAttachment("Anbei die Rechnung."))
        assertTrue(mentionsAttachment("Enclosed is my CV"))
        assertFalse(mentionsAttachment("Thanks, see you tomorrow"))
        assertFalse(mentionsAttachment("Thanks!\n\nOn Mon, 5 Oct 2026, Ana wrote:\n> I attached the file"))
        assertFalse(mentionsAttachment("Got it.\n> the attached file"))
    }
}
