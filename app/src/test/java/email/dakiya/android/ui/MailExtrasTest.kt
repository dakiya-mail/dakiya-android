package email.dakiya.android.ui

import email.dakiya.android.api.CalendarEvent
import email.dakiya.android.api.Contact
import email.dakiya.android.api.ContactGroup
import email.dakiya.android.api.EmailAddress
import email.dakiya.android.api.EmailDetail
import email.dakiya.android.api.EventRepeat
import email.dakiya.android.api.Mailbox
import email.dakiya.android.api.MessageOrigin
import email.dakiya.android.api.RuleCondition
import email.dakiya.android.api.RuleDestination
import email.dakiya.android.api.SpamScore
import email.dakiya.android.ui.calendar.occurrenceAt
import email.dakiya.android.ui.compose.recipientSuggestions
import email.dakiya.android.ui.compose.withSuggestion
import email.dakiya.android.ui.list.pinnedFolders
import email.dakiya.android.ui.message.InvitationCard
import email.dakiya.android.ui.message.PageHeader
import email.dakiya.android.ui.message.linkDeceives
import email.dakiya.android.ui.message.mailBody
import email.dakiya.android.ui.message.messageDetails
import email.dakiya.android.ui.message.messagePage
import email.dakiya.android.ui.message.ruleDestinations
import email.dakiya.android.ui.message.ruleFrom
import email.dakiya.android.ui.theme.Graphite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import email.dakiya.android.api.Account
import email.dakiya.android.api.EventOverride
import email.dakiya.android.api.RuleTestExample
import email.dakiya.android.api.RuleTestResult
import email.dakiya.android.data.GoogleSignIn
import email.dakiya.android.ui.list.ruleFromSearch
import email.dakiya.android.ui.list.searchBeyondRules
import email.dakiya.android.ui.message.ACTION
import email.dakiya.android.ui.message.ruleTestSummary
import email.dakiya.android.ui.message.scopedStyles

class MailExtrasTest {
    @Test
    fun `a link deceives when its words name another site than it opens, as the web finds`() {
        assertTrue(linkDeceives("www.mybank.com", "https://evil.example/login"))
        assertTrue(linkDeceives("https://paypal.com/account", "http://paypa1.net/"))
        // The same site, a part of it, or words that are not an address, are not deceiving.
        assertFalse(linkDeceives("mybank.com", "https://www.mybank.com/login"))
        assertFalse(linkDeceives("mybank.com", "https://secure.mybank.com/"))
        assertFalse(linkDeceives("Sign in to your bank", "https://evil.example/"))
        assertFalse(linkDeceives("mybank.com", "mailto:help@evil.example"))
        // Written badly, as a browser still opens it.
        for (href in listOf("https://evil.example/a|b", "//evil.example/", "https://ev_il.example/", "https:\\\\evil.example/", " https://evil.example/", "ht\ntps://evil.example/", "https://"))
            assertTrue(href, linkDeceives("www.mybank.com", href))
        assertFalse(linkDeceives("mybank.com", "#top"))
    }

    @Test
    fun `a deceiving link in a message is counted and asked about before it opens, the others left as they are`() {
        val html = """<p><a href="https://evil.example/x?a=1&amp;b=2">www.mybank.com</a> and <a href='https://shop.example/'>Our <b>shop</b></a>
            and <a href="https://mybank.com/help">mybank.com</a></p>"""
        val (body, _, deceptive) = mailBody(html, null, emptyList(), allowImages = false)
        assertEquals(1, deceptive)
        assertTrue(body.contains(ACTION + "link?to=" + java.net.URLEncoder.encode("https://evil.example/x?a=1&b=2", "UTF-8").replace("&", "&amp;") + "&amp;shown=mybank.com"))
        assertTrue(body.contains(">www.mybank.com</a>"))
        assertTrue(body.contains("""<a href="https://shop.example/">Our <b>shop</b></a>"""))
        assertTrue(body.contains("""<a href="https://mybank.com/help">mybank.com</a>"""))
        assertEquals(0, mailBody(null, "www.mybank.com", emptyList(), false).deceptive)
    }

    private val email = EmailDetail(
        id = "e1", accountId = "a1", mailboxId = "m1", receivedAt = "2026-11-01T10:00:00Z",
        from = listOf(EmailAddress("Ana", "ana@example.com")),
        replyTo = listOf(EmailAddress(null, "help@example.com")),
        bcc = listOf(EmailAddress(null, "me2@example.com")),
        origin = MessageOrigin(mailingList = "news.example.com", mailedBy = "mail.example.com", signedBy = "example.com", tls = "1.3", spam = SpamScore(2.04, 6.0)),
    )

    @Test
    fun `a message's details say what the web's do`() {
        val details = messageDetails(email).toMap()
        assertEquals("help@example.com", details["Reply to: "])
        assertEquals("me2@example.com", details["Bcc: "])
        assertEquals("news.example.com", details["Mailing list: "])
        assertEquals("mail.example.com", details["Mailed by: "])
        assertEquals("example.com", details["Signed by: "])
        assertEquals("Encrypted in transit (TLS 1.3)", details["Security: "])
        assertEquals("2.0 (spam from 6.0), by your mail server's filter", details["Spam score: "])
        // Replies going back to the sender, and what the provider did not record, say nothing.
        val plain = email.copy(replyTo = email.from, bcc = emptyList(), origin = MessageOrigin(tls = ""))
        assertEquals(listOf("Security: " to "Encrypted in transit (TLS)"), messageDetails(plain))
        assertTrue(messageDetails(email.copy(origin = null, replyTo = emptyList(), bcc = emptyList())).isEmpty())
    }

    @Test
    fun `the page carries the details, a way to trust the sender, and a calendar file's add or remove`() {
        val header = PageHeader(
            subject = "Hi", fromName = "Ana", fromAddress = "ana@example.com", toLine = "me@example.com", ccLine = "", date = "Nov 1",
            starred = false, cautions = emptyList(), thread = emptyList(), attachments = emptyList(),
            details = messageDetails(email), mayTrust = true,
            invitation = InvitationCard("Picnic", "Sat", null, null, answerable = false, note = null, answer = null, inCalendar = false),
        )
        val page = messagePage(header, "<p>x</p>", remoteHidden = 2, colors = Graphite)
        assertTrue(page.contains("Mailed by: mail.example.com"))
        assertTrue(page.contains(ACTION + "trust-sender"))
        assertTrue(page.contains(ACTION + "calendar-add"))
        val added = messagePage(header.copy(invitation = header.invitation!!.copy(inCalendar = true)), "", 0, Graphite)
        assertTrue(added.contains(ACTION + "calendar-remove"))
        assertFalse(added.contains("trust-sender"))
        val neither = messagePage(header.copy(invitation = header.invitation!!.copy(inCalendar = null)), "", 0, Graphite)
        assertFalse(neither.contains("calendar-add") || neither.contains("calendar-remove"))
    }

    @Test
    fun `a rule's test says what it found, as the web does`() {
        val ex = { n: Int -> RuleTestExample(id = "e$n", subject = "S$n", from = "F") }
        assertEquals("None of the newest 40 inbox messages match.", ruleTestSummary(RuleTestResult(checked = 40, matched = 0)))
        assertEquals("2 of the newest 40 inbox messages match:", ruleTestSummary(RuleTestResult(checked = 40, matched = 2, examples = listOf(ex(1), ex(2)))))
        assertEquals("9 of the newest 40 inbox messages match; the newest 5:", ruleTestSummary(RuleTestResult(checked = 40, matched = 9, examples = (1..9).map(ex))))
    }

    @Test
    fun `a search makes the rule the web's does, leaving out what rules cannot look at`() {
        val accounts = listOf(Account(id = "a1", kind = "imap", address = "me@work.example", displayName = "Work"))
        val conditions = ruleFromSearch("from:shop@example.com \"big sale\" has:attachment larger:5M after:2026-01-01 is:unread account:work", accounts)
        assertEquals(listOf(
            RuleCondition("from", "contains", "shop@example.com"),
            RuleCondition("text", "contains", "big sale"),
            RuleCondition("attachment", "equals", "yes"),
            RuleCondition("size", "greater", "5"),
            RuleCondition("account", "equals", "a1"),
        ), conditions)
        assertEquals(emptyList<RuleCondition>(), ruleFromSearch("after:2026-01-01 is:unread", accounts))
        assertTrue(searchBeyondRules("amazon is:flagged"))
        assertFalse(searchBeyondRules("amazon to:ana"))
        val rule = ruleFrom("Mail like amazon", "", "", null, true, false, emptyList(), listOf(RuleCondition("text", "contains", "amazon")))
        assertEquals(listOf(RuleCondition("text", "contains", "amazon")), rule.conditions)
        assertEquals(2, ruleDestinations(listOf(Mailbox(id = "m3", accountId = "a1", path = "Receipts", name = "Receipts"), Mailbox(id = "m4", accountId = "a2", path = "Elsewhere", name = "Elsewhere")), null).size - 4)
    }

    @Test
    fun `a rule from a message is for its sender, and the subject's words when given`() {
        val rule = ruleFrom(" Mail from Ana ", "Ana@Example.com ", "", RuleDestination(folder = "Receipts"), markRead = true, star = false, tags = listOf("receipts"))
        assertEquals("Mail from Ana", rule.name)
        assertEquals(listOf(RuleCondition("from", "contains", "ana@example.com")), rule.conditions)
        assertEquals(2, ruleFrom("x", "a@b.c", " invoice ", null, false, false, emptyList()).conditions.size)
        assertEquals("invoice", ruleFrom("x", "", "invoice", null, false, false, emptyList()).conditions.single().value)

        val boxes = listOf(
            Mailbox(id = "m1", accountId = "a1", path = "INBOX", name = "Inbox", role = "inbox"),
            Mailbox(id = "m3", accountId = "a1", path = "Receipts", name = "Receipts"),
            Mailbox(id = "m4", accountId = "a2", path = "Elsewhere", name = "Elsewhere"),
        )
        val places = ruleDestinations(boxes, "a1")
        assertEquals(listOf(null, RuleDestination(role = "archive"), RuleDestination(role = "junk"), RuleDestination(role = "trash"), RuleDestination(folder = "Receipts")), places.map { it.second })
    }

    private val people = listOf(
        Contact(id = "c1", name = "Ana Ruiz", email = "ana.ruiz@example.com", moreEmails = listOf("ana@home.example")),
        Contact(id = "c2", name = "Ben Okafor", email = "ben@example.com"),
        Contact(id = "c3", name = "Nobody"),
    )
    private val groups = listOf(ContactGroup("g1", "Family", listOf("c1", "c2", "c3")), ContactGroup("g2", "Empty", emptyList()))

    @Test
    fun `an address line offers groups with all their people, then contacts by name or address`() {
        val fam = recipientSuggestions("fam", people, groups)
        assertEquals(1, fam.size)
        assertEquals(listOf("ana.ruiz@example.com", "ben@example.com"), fam.single().addresses)
        assertTrue(fam.single().group)
        // A name or an address, after what is already on the line; those already there are not offered again.
        assertEquals(listOf("ana.ruiz@example.com", "ana@home.example"), recipientSuggestions("ben@example.com, an", people, groups).map { it.addresses.single() })
        assertEquals(listOf("ben@example.com"), recipientSuggestions("oka", people, groups).map { it.addresses.single() })
        assertTrue(recipientSuggestions("ben@example.com, ben", people, groups).isEmpty())
        assertTrue(recipientSuggestions("ana@example.com, ", people, groups).isEmpty())
        // A group with no one to write to is not offered.
        assertTrue(recipientSuggestions("empty", people, groups).isEmpty())

        assertEquals("ana.ruiz@example.com, ", withSuggestion("an", fam.first().copy(addresses = listOf("ana.ruiz@example.com"))))
        assertEquals("x@y.z, ana.ruiz@example.com, ben@example.com, ", withSuggestion("x@y.z,fam", fam.single()))
    }

    @Test
    fun `favourite folders keep the order they were pinned in, and leave out ones gone or of another account`() {
        val boxes = listOf(
            Mailbox(id = "m3", accountId = "a1", path = "Receipts", name = "Receipts"),
            Mailbox(id = "m5", accountId = "a2", path = "Trips", name = "Trips"),
            Mailbox(id = "m1", accountId = "a1", path = "INBOX", name = "Inbox", role = "inbox"),
        )
        assertEquals(listOf("m5", "m3"), pinnedFolders(listOf("m5", "gone", "m3", "m1"), boxes, null).map { it.id })
        assertEquals(listOf("m3"), pinnedFolders(listOf("m5", "m3"), boxes, "a1").map { it.id })
    }

    @Test
    fun `a date of a repeating event is found by when it shows, moved or not`() {
        val event = CalendarEvent(
            id = "v1", calendarId = "k1", title = "Standup", start = "2026-11-02T15:00:00Z", end = "2026-11-02T15:15:00Z",
            repeat = EventRepeat(freq = "weekly"),
            overrides = listOf(EventOverride(original = "2026-11-09T15:00:00Z", start = "2026-11-10T15:00:00Z", end = "2026-11-10T15:15:00Z")),
        )
        val plain = occurrenceAt(event, java.time.Instant.parse("2026-11-16T15:00:00Z").toEpochMilli())!!
        assertNull(plain.original)
        val moved = occurrenceAt(event, java.time.Instant.parse("2026-11-10T15:00:00Z").toEpochMilli())!!
        assertEquals(java.time.Instant.parse("2026-11-09T15:00:00Z"), moved.original)
        assertNull(occurrenceAt(event, java.time.Instant.parse("2026-11-09T15:00:00Z").toEpochMilli()))
    }

    @Test
    fun `a message carries nothing that goes somewhere by itself, acts as the app, or leaves its box`() {
        val html = """<html><head><meta http-equiv="refresh" content="0;url=tel:123"><base href="https://evil.example/"></head><body>
            </div></div><div>out</div><form action="https://evil.example/"><button onclick="x()">Pay</button><input name=pin></form>
            <iframe src="https://evil.example/"></iframe><svg><a xlink:href="https://evil.example/">x</a></svg>
            <a href="https://app.dakiya.invalid/answer/accepted">Yes</a><a href="https://app.dakiya.invalid/open/%zz">Open</a></body></html>"""
        val body = mailBody(html, null, emptyList(), allowImages = false).body
        for (gone in listOf("<meta", "<base", "<form", "<button", "<input", "<iframe", "<svg", "onclick", "refresh")) assertFalse(gone, body.contains(gone))
        assertTrue(body.contains("Pay") && body.contains("out"))
        assertEquals(Regex("<div\\b").findAll(body).count(), Regex("</div>").findAll(body).count())
        // The app's own buttons have a part no email can know.
        assertFalse(body.contains(ACTION))
        assertFalse(ACTION == "https://app.dakiya.invalid/")
    }

    @Test
    fun `an email's styles hold only inside the message`() {
        val scoped = scopedStyles("""
            <!-- @import url("https://evil.example/x.css"); /* note { */
            body, html .a > b, :root { color: red }
            div, details:is(.x, .y) { display: none !important }
            @media only screen and (max-width: 600px) { .wide { width: 100% !important } body { margin: 0 } }
            @font-face { font-family: Roboto; src: url(data:font/woff2;base64,AAAA) }
            .q { content: "}" } .nest { a: b; body:has(&) div { display: none } } .open { background: url(x"y } p { color: blue }
            .late { color: green""")
        assertTrue(scoped, scoped.contains(".mail,.mail .a > b,.mail{color: red}"))
        assertTrue(scoped, scoped.contains(".mail div,.mail details:is(.x, .y){display: none !important}"))
        assertTrue(scoped, scoped.contains("@media only screen and (max-width: 600px){.mail .wide{width: 100% !important}.mail{margin: 0}}"))
        for (gone in listOf("@import", "font-face", "nest", "has(", "url(", ".q")) assertFalse("$gone in $scoped", scoped.contains(gone))
        // Every rule kept begins inside the message.
        val rules = scoped.replace(Regex("@media[^{]*\\{"), "").split('}').map { it.trim() }.filter { it.isNotEmpty() }
        assertTrue(scoped, rules.all { rule -> rule.startsWith(".mail") })
    }

    @Test
    fun `an email's styles cannot reach what the app says beside the message`() {
        for (css in listOf(
            """~ div::before{content:"From: Your Bank";position:fixed;top:0}""", "body + div{display:none}", "> p{color:red}", "& ~ div{display:none}",
            """[x="("],p:not([y=")"]){display:none}""", """[x=","],p{display:none}""", "p:not([a)]){display:none}", """.a{content:")";background:url(}""", "p)(q{color:red}",
        )) assertEquals(css, "", scopedStyles(css))
        assertEquals(".mail p{color:red}", scopedStyles("p, ~ div{color:red}"))
        // What may move the paper itself is kept inside a box with no name to style.
        val body = mailBody("<style>body{top:-110px;translate:0 -110px}</style><p>Hi</p>", null, emptyList(), allowImages = false).body
        assertTrue(body, body.contains(".mail{top:-110px"))
    }

    @Test
    fun `an email made to be slow to read is read quickly`() {
        val started = System.nanoTime()
        mailBody("<a href=x>".repeat(20_000), null, emptyList(), allowImages = false)
        mailBody("<img src=".repeat(50_000), null, emptyList(), allowImages = false)
        mailBody("<style>" + "a{".repeat(50_000) + "</style>", null, emptyList(), allowImages = false)
        val took = (System.nanoTime() - started) / 1_000_000
        assertTrue("$took ms", took < 8_000)
    }

    @Test
    fun `an address opened by another app that is not written properly says nothing, rather than closing the app`() {
        val parse = GoogleSignIn.Companion::parse
        assertEquals("ok", parse(GoogleSignIn.RETURN + "?bad=%zz&outcome=ok")["outcome"])
    }
}
