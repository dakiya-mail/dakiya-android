package email.dakiya.android.api

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.util.concurrent.CopyOnWriteArrayList

/** Kept in memory, standing in for the phone's encrypted store. */
class MemoryStore : SessionStore {
    override var server: String? = null
    override var cookies: List<String> = emptyList()
    override var current: String? = null
    override var unchecked: String? = null
}

/**
 * The app's API client against a stand-in for the gateway over https (the real session cookie is Secure, so plain
 * http would hide cookie bugs). The stand-in answers the way apps/gateway does.
 */
class DakiyaApiTest {
    private lateinit var server: MockWebServer
    private lateinit var trust: HandshakeCertificates
    private val seen = CopyOnWriteArrayList<RecordedRequest>()
    private var routes: (RecordedRequest) -> MockResponse = { MockResponse().setResponseCode(404) }

    private val user = """{"id":"u1","email":"me@example.com","isAdmin":false,"role":{"id":"r","name":"Member"},"permissions":{},"twoStep":true,"passkeys":0,"emailReminders":false,"notify":{"mode":"all"},"mainAccountId":"a1"}"""

    @Before
    fun start() {
        val localhost = InetAddress.getByName("localhost").canonicalHostName
        val cert = HeldCertificate.Builder().addSubjectAlternativeName(localhost).build()
        val serverCerts = HandshakeCertificates.Builder().heldCertificate(cert).build()
        trust = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
        server = MockWebServer()
        server.useHttps(serverCerts.sslSocketFactory(), false)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                seen += request
                return routes(request)
            }
        }
        server.start()
    }

    @After
    fun stop() = server.shutdown()

    private fun api(store: SessionStore = MemoryStore()) = DakiyaApi(store) { sslSocketFactory(trust.sslSocketFactory(), trust.trustManager) }.apply {
        serverUrl = server.url("/").toString()
    }

    private fun json(code: Int, body: String) = MockResponse().setResponseCode(code).setHeader("content-type", "application/json").setBody(body)

    @Test
    fun `signs in with Google, the hash of a secret to start, the ticket and the secret to finish, then the code`() = runBlocking {
        routes = { r ->
            val body = r.body.clone().readUtf8()
            when {
                r.path == "/api/auth/options" -> json(200, """{"allowSignup":false,"google":true}""")
                r.path == "/api/auth/google/start" -> json(200, """{"url":"https://accounts.google.com/o/oauth2/v2/auth?state=signin.x"}""")
                r.path == "/api/auth/google/finish" && "\"code\"" !in body -> json(401, """{"error":"code_required","message":"Enter the code from your authenticator app."}""")
                r.path == "/api/auth/google/finish" -> json(200, """{"user":$user}""").addHeader("Set-Cookie", "dk_session=s1; Path=/; HttpOnly; Secure; SameSite=Lax; Max-Age=3600")
                else -> MockResponse().setResponseCode(404)
            }
        }
        val api = api()
        assertTrue(api.googleOffered(api.serverUrl!!.trimEnd('/')))
        assertEquals("https://accounts.google.com/o/oauth2/v2/auth?state=signin.x", api.googleStart("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"))
        try {
            api.googleFinish("t1", "the-secret", null, true)
            fail("A code was needed.")
        } catch (e: ApiException) {
            assertEquals("code_required", e.code)
        }
        assertEquals("me@example.com", api.googleFinish("t1", "the-secret", "123456", true).email)
        assertTrue(api.hasSession)
        val bodies = seen.filter { it.path!!.startsWith("/api/auth/google/") }.map { it.body.clone().readUtf8() }
        assertEquals("""{"app":"E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"}""", bodies[0])
        assertEquals("""{"ticket":"t1","secret":"the-secret"}""", bodies[1])
        assertEquals("""{"ticket":"t1","secret":"the-secret","code":"123456","remember":true}""", bodies[2])
        // A server that cannot be asked offers nothing.
        assertFalse(api.googleOffered("https://127.0.0.1:1"))
    }

    @Test
    fun `adds and removes S-MIME certificates and sets how an address sends, as the gateway expects`() = runBlocking {
        val overview = """{"certificates":[{"id":"k1","emails":["me@example.com"],"subject":"CN=Me","notAfter":"2027-10-01T00:00:00Z","fingerprint":"AB"}],
            "contacts":[{"email":"ana+news@example.com","notAfter":"2027-01-01T00:00:00Z"}],"identities":[{"id":"i1","address":"Me@example.com","sign":false,"encrypt":true}],"policy":"available"}"""
        routes = { json(200, overview) }
        val api = api()
        val got = api.smime()
        assertTrue(got.ruled("Me@example.com"))
        assertFalse(got.ruled("other@example.com"))
        api.addSmimeCertificate(byteArrayOf(1, 2, 3), "pw")
        api.removeSmimeCertificate("k1")
        api.addSmimeContact("-----BEGIN CERTIFICATE-----\nMII\n-----END CERTIFICATE-----")
        api.removeSmimeContact("ana+news@example.com")
        api.setSmimeDefaults("i1", sign = true, encrypt = false)
        val asked = seen.map { "${it.method} ${it.path} ${it.body.clone().readUtf8()}".trim() }
        assertEquals(
            listOf(
                "GET /api/smime",
                """POST /api/smime/certificates {"p12":"AQID","password":"pw"}""",
                "DELETE /api/smime/certificates/k1",
                """POST /api/smime/contacts {"certificate":"-----BEGIN CERTIFICATE-----\nMII\n-----END CERTIFICATE-----"}""",
                "DELETE /api/smime/contacts/ana%2Bnews%40example.com",
                """PUT /api/smime/identities/i1 {"sign":true,"encrypt":false}""",
            ),
            asked,
        )
    }

    @Test
    fun `holds several sign-ins, each request saying whose it is, and signs out of one or all`() = runBlocking {
        routes = { r ->
            when (r.path) {
                "/api/auth/login" -> json(200, """{"user":$user}""").addHeader("Set-Cookie", "dk_session=a.b; Path=/; HttpOnly; Secure; SameSite=Lax; Max-Age=3600")
                "/api/auth/sign-ins" -> json(200, """{"signIns":[{"id":"u1","email":"me@example.com"},{"id":"u2","email":"admin@example.com","administrative":true}]}""")
                "/api/auth/logout" -> if (r.body.clone().readUtf8().contains("all")) MockResponse().setResponseCode(204).addHeader("Set-Cookie", "dk_session=; Path=/; Max-Age=0")
                    else MockResponse().setResponseCode(204).addHeader("Set-Cookie", "dk_session=b; Path=/; HttpOnly; Secure; SameSite=Lax; Max-Age=3600")
                else -> json(200, """{"accounts":[]}""")
            }
        }
        val store = MemoryStore()
        val api = api(store)
        api.signIn("me@example.com", "pw", null, true, add = true)
        assertTrue(seen.last().body.clone().readUtf8().contains("\"add\":true"))
        assertEquals(listOf("u1", "u2"), api.signIns().map { it.id })
        // Whoever the app shows, unless a request is made as someone else.
        api.current = "u1"
        api.accounts()
        assertEquals("u1", seen.last().getHeader(AS_HEADER))
        asUser("u2") { api.accounts() }
        assertEquals("u2", seen.last().getHeader(AS_HEADER))
        assertEquals("u1", store.current)
        // Signing out of one leaves the other's sign-in on the phone.
        api.signOut()
        assertEquals("u1", seen.last().getHeader(AS_HEADER))
        assertNull(api.current)
        assertTrue(api.hasSession)
        api.signOut(all = true)
        assertEquals("""{"all":true}""", seen.last().body.clone().readUtf8())
        assertFalse(api.hasSession)
    }

    @Test
    fun `mutes, follows, notes, names, merges, answers receipts, unsubscribes and keeps VIPs as the gateway expects`() = runBlocking {
        routes = { r ->
            when {
                r.path == "/api/emails/e1/unsubscribe" -> json(200, """{"done":"email"}""")
                r.path == "/api/vips" -> json(200, """{"vips":["ana@example.com"]}""")
                r.path == "/api/emails/e1/raw" -> MockResponse().setBody("From: ana@example.com\r\n\r\nHi")
                else -> MockResponse().setResponseCode(204)
            }
        }
        val api = api()
        api.mute("e1", true)
        api.follow("e1", true)
        api.setNote("e1", "Call back")
        api.nameThread("e1", "Order")
        api.merge(listOf("e1", "e2"))
        api.separate("e1")
        api.answerReceipt("e1", send = false)
        assertEquals("email", api.unsubscribe("e1"))
        assertEquals(listOf("ana@example.com"), api.addVip("ana@example.com"))
        api.removeVip("ana@example.com")
        assertEquals("From: ana@example.com\r\n\r\nHi", String(api.original("e1")))
        assertEquals(
            listOf(
                """POST /api/emails/e1/mute {"muted":true}""",
                """POST /api/emails/e1/follow {"followed":true}""",
                """PUT /api/emails/e1/note {"note":"Call back"}""",
                """PUT /api/emails/e1/thread-name {"name":"Order"}""",
                """POST /api/emails/merge {"ids":["e1","e2"]}""",
                "DELETE /api/emails/e1/merge",
                """POST /api/emails/e1/receipt {"send":false}""",
                "POST /api/emails/e1/unsubscribe {}",
                """PUT /api/vips {"value":"ana@example.com"}""",
                """DELETE /api/vips {"value":"ana@example.com"}""",
                "GET /api/emails/e1/raw",
            ),
            seen.map { "${it.method} ${it.path} ${it.body.clone().readUtf8()}".trim() },
        )
    }

    @Test
    fun `saves, attaches to, forwards onto and discards drafts as the gateway expects`() = runBlocking {
        routes = { r ->
            when {
                r.method == "PUT" && r.path == "/api/drafts/d1" -> json(200, """{"draft":{"id":"d1","subject":"Plans","text":"Hi","updatedAt":"2026-10-21T10:00:00Z"}}""")
                r.method == "POST" && r.path!!.startsWith("/api/drafts/d1/attachments?") -> json(201, """{"attachment":{"id":"f1","filename":"Reçu été.pdf","mimeType":"application/pdf","size":3}}""")
                r.method == "POST" && r.path == "/api/drafts/d1/attachments/from/e9" -> json(200, """{"attachments":[{"id":"f1","filename":"Reçu été.pdf","size":3},{"id":"f2","filename":"plan.png","size":10}]}""")
                r.method == "DELETE" -> MockResponse().setResponseCode(204)
                else -> MockResponse().setResponseCode(404)
            }
        }
        val api = api()
        val saved = api.saveDraft("d1", DraftInput(identityId = "i1", to = "maya@example.com", subject = "Plans", text = "Hi", inReplyTo = "e1", important = true, smime = SmimeChoice(sign = true, encrypt = false)))
        assertEquals("Plans", saved.subject)
        val put = seen.last { it.method == "PUT" }
        val body = put.body.readUtf8()
        assertTrue(body, body.contains("\"to\":\"maya@example.com\"") && body.contains("\"inReplyTo\":\"e1\"") && body.contains("\"identityId\":\"i1\""))
        // The choices made for the message go with it, so sending later keeps them; those left as they are, do not.
        assertTrue(body, body.contains("\"important\":true") && body.contains("\"smime\":{\"sign\":true,\"encrypt\":false}"))
        assertFalse(body, body.contains("readReceipt") || body.contains("followUpDays"))
        assertEquals("application/json; charset=utf-8", put.getHeader("content-type"))

        // A file goes as the raw body, its name and type in the address, written so that spaces and accents arrive intact.
        val file = api.attachToDraft("d1", "Reçu été.pdf", "application/pdf", byteArrayOf(1, 2, 3))
        assertEquals("f1", file.id)
        val upload = seen.last { it.path!!.startsWith("/api/drafts/d1/attachments?") }
        assertEquals("Reçu été.pdf", upload.requestUrl!!.queryParameter("filename"))
        assertEquals("application/pdf", upload.requestUrl!!.queryParameter("type"))
        assertEquals("application/octet-stream", upload.getHeader("content-type"))
        assertEquals(listOf<Byte>(1, 2, 3), upload.body.readByteArray().toList())

        assertEquals(listOf("f1", "f2"), api.forwardAttachments("d1", "e9").map { it.id })
        api.removeDraftAttachment("d1", "f2")
        api.deleteDraft("d1")
        assertEquals(listOf("DELETE /api/drafts/d1/attachments/f2", "DELETE /api/drafts/d1"), seen.filter { it.method == "DELETE" }.map { "${it.method} ${it.path}" })

        // A file the server turns down says why.
        routes = { json(413, """{"error":"too_large","message":"Attachments on one message can total 25 MB at most."}""") }
        try {
            api.attachToDraft("d1", "big.zip", "application/zip", ByteArray(4))
            fail("a refused file should say why")
        } catch (e: ApiException) {
            assertEquals(413, e.status)
            assertEquals("Attachments on one message can total 25 MB at most.", e.message)
        }
    }

    @Test
    fun `signs in with a two-step code, keeps the session, and is signed in on the next launch`() = runBlocking {
        routes = { r ->
            val body = r.body.readUtf8()
            when {
                r.path == "/api/auth/login" && !body.contains("\"code\"") -> json(401, """{"error":"code_required","message":"Enter the code from your authenticator app."}""")
                r.path == "/api/auth/login" && body.contains("\"code\":\"123456\"") ->
                    json(200, """{"user":$user}""")
                        .addHeader("Set-Cookie", "dk_session=abc; Path=/; HttpOnly; Secure; SameSite=Lax; Max-Age=2592000")
                        .addHeader("Set-Cookie", "dk_trusted=t1; Path=/api/auth/; HttpOnly; Secure; SameSite=Strict; Max-Age=2592000")
                r.path == "/api/auth/me" && r.getHeader("cookie")?.contains("dk_session=abc") == true -> json(200, """{"user":$user}""")
                r.path == "/api/auth/me" -> json(401, """{"error":"unauthorized","message":"Sign in first."}""")
                else -> MockResponse().setResponseCode(404)
            }
        }
        val store = MemoryStore()
        val api = api(store)
        try {
            api.signIn("me@example.com", "pw", null, true)
            fail("a code should be asked for")
        } catch (e: ApiException) {
            assertEquals("code_required", e.code)
        }
        assertFalse(api.hasSession)

        val signedIn = api.signIn("me@example.com", "pw", "123456", true)
        assertEquals("me@example.com", signedIn.email)
        assertEquals("a1", signedIn.mainAccountId)
        assertTrue(api.hasSession)

        // A new launch: the cookies come back from the store, and the trusted mark only goes to /api/auth/.
        val again = api(store)
        assertTrue(again.hasSession)
        assertEquals("u1", again.me()?.id)
        val me = seen.last { it.path == "/api/auth/me" }
        assertTrue(me.getHeader("cookie")!!.contains("dk_session=abc"))
        assertTrue(me.getHeader("cookie")!!.contains("dk_trusted=t1"))
    }

    @Test
    fun `learns the server's Firebase project, signs the phone up, and reads a notification as the gateway sends it`() = runBlocking {
        routes = { r ->
            when {
                r.path == "/api/push" -> json(200, """{"available":true,"publicKey":"k","firebase":{"projectId":"dakiya-test","appId":"1:123:android:abc","apiKey":"AIzaX","senderId":"123"}}""")
                r.path == "/api/push/devices" && r.method == "POST" -> json(201, """{"registered":true}""")
                r.path == "/api/push/devices" && r.method == "DELETE" -> MockResponse().setResponseCode(204)
                r.path == "/api/push/test" -> json(200, """{"phones":1}""")
                r.path == "/api/push/notifications/n1" -> json(200, """{"notification":{"kind":"mail","title":"New mail from Apple","body":"Your receipt","accountId":"a1","accountAddress":"me@example.com","messages":[{"id":"e1","from":{"name":"Apple","address":"no_reply@email.apple.com"},"subject":"Your receipt","preview":"Thanks for your order","receivedAt":"2026-10-18T07:00:00.000Z"}]}}""")
                r.path == "/api/push/pictures/e1" -> MockResponse().setHeader("content-type", "image/png").setBody(okio.Buffer().write(byteArrayOf(-119, 80, 78, 71)))
                else -> MockResponse().setResponseCode(404)
            }
        }
        val api = api()
        assertEquals("123", api.pushInfo().firebase?.senderId)
        api.registerDevice("token-1")
        assertEquals("""{"token":"token-1"}""", seen.last { it.path == "/api/push/devices" }.body.readUtf8())
        api.unregisterDevice("token-1")
        assertEquals("DELETE", seen.last { it.path == "/api/push/devices" }.method)

        // A POST with nothing in it is not called JSON, which the server would refuse as empty.
        api.sendTestNotification()
        assertNull(seen.last { it.path == "/api/push/test" }.getHeader("content-type")?.takeIf { it.contains("json") })

        val shown = api.notification("n1")
        assertEquals("mail", shown.kind)
        assertEquals("me@example.com", shown.accountAddress)
        assertEquals("Apple", shown.messages.single().from.name)
        assertEquals("Thanks for your order", shown.messages.single().preview)
        assertEquals(4, api.notificationPicture("e1")?.size)
        assertNull(api.notificationPicture("e2"))
    }

    @Test
    fun `a refused session reads as signed out, and forgetting it keeps the trusted mark`() = runBlocking {
        routes = { r -> if (r.path == "/api/auth/me") json(401, """{"error":"unauthorized","message":"Sign in first."}""") else MockResponse().setResponseCode(404) }
        val store = MemoryStore()
        val base = server.url("/")
        store.cookies = listOf(
            okhttp3.Cookie.Builder().name("dk_session").value("old").hostOnlyDomain(base.host).path("/").secure().httpOnly().expiresAt(System.currentTimeMillis() + 86_400_000).build().toString(),
            okhttp3.Cookie.Builder().name("dk_trusted").value("t1").hostOnlyDomain(base.host).path("/api/auth/").secure().httpOnly().expiresAt(System.currentTimeMillis() + 86_400_000).build().toString(),
        )
        val api = api(store)
        assertTrue(api.hasSession)
        assertNull(api.me())
        api.forgetSession()
        assertFalse(api.hasSession)
        assertEquals(1, store.cookies.size)
        assertTrue(store.cookies[0].substringAfter('\t').startsWith("dk_trusted=t1"))
        // Kept with the server that set it: another one, after the app starts again, is not sent it.
        val elsewhere = DakiyaApi(store).apply { serverUrl = "https://other.example" }
        assertFalse(elsewhere.hasSession)
        assertEquals(emptyList<Any>(), elsewhere.http.cookieJar.loadForRequest("https://other.example/api/auth/login".toHttpUrl()))
        // An address that is none is refused, and one kept from before does not stop the app opening.
        assertTrue(runCatching { elsewhere.use("https://mail.example.com:99999") }.isFailure)
        assertFalse(DakiyaApi(MemoryStore().apply { server = "https://"; cookies = listOf("dk_session=x") }).hasSession)
        assertTrue(elsewhere.ownAddress("https://other.example/api/x"))
        assertFalse(elsewhere.ownAddress("https://other.example.evil.net/api/x"))
    }

    @Test
    fun `lists, opens and acts on mail the way the gateway expects`() = runBlocking {
        routes = { r ->
            when {
                r.path!!.startsWith("/api/emails?") -> json(200, """{"emails":[{"id":"e1","accountId":"a1","mailboxId":"m1","threadId":"t","from":[{"name":"Ana","address":"ana@example.com"}],"to":[],"subject":"Hi","preview":"Hello","receivedAt":"2026-10-12T10:00:00.000Z","isUnread":true,"isFlagged":false,"hasAttachment":false,"attachmentNames":[],"isImportant":false,"conversation":{"count":2,"ids":["e1","e0"],"senders":["Ana","Bo"]},"somethingNew":1}],"nextBefore":"2026-10-12T10:00:00.000Z"}""")
                r.path == "/api/emails/e1" -> json(200, """{"email":{"id":"e1","accountId":"a1","mailboxId":"m1","from":[{"address":"ana@example.com"}],"to":[{"address":"me@example.com"}],"cc":[],"bcc":[],"replyTo":[],"subject":"Hi","receivedAt":"2026-10-12T10:00:00.000Z","isUnread":true,"isFlagged":false,"html":"<p>x</p>","attachments":[{"index":0,"filename":"a.pdf","mimeType":"application/pdf","size":10,"inline":false}],"cautions":[],"origin":{}},"thread":[],"muted":false,"merged":false,"followed":false}""")
                r.path == "/api/emails/e1/flags" || r.path == "/api/emails/e1/move" -> MockResponse().setResponseCode(204)
                r.path == "/api/send" -> json(202, """{"status":"sent"}""")
                r.path == "/api/emails/gone" -> json(410, """{"error":"gone","message":"This message was removed on the mail server."}""")
                else -> MockResponse().setResponseCode(404)
            }
        }
        val api = api()
        val page = api.emails("mailbox", mailboxId = "m1", before = "2026-10-12T10:00:00.000Z")
        val list = seen.last()
        assertEquals("mailbox", list.requestUrl!!.queryParameter("view"))
        assertEquals("m1", list.requestUrl!!.queryParameter("mailboxId"))
        assertEquals("2026-10-12T10:00:00.000Z", list.requestUrl!!.queryParameter("before"))
        assertEquals("1", list.requestUrl!!.queryParameter("threads"))
        assertEquals(listOf("e1", "e0"), page.emails[0].ids)
        assertEquals("2026-10-12T10:00:00.000Z", page.nextBefore)

        api.emails("inbox", query = "from:ana")
        val search = seen.last().requestUrl!!
        assertEquals("from:ana", search.queryParameter("q"))
        assertEquals("0", search.queryParameter("threads"))
        assertTrue(search.queryParameter("tz")!!.isNotBlank())

        val detail = api.email("e1")
        assertEquals("a.pdf", detail.email.attachments[0].filename)

        api.setFlags("e1", unread = false)
        assertEquals("""{"unread":false}""", seen.last().body.readUtf8())
        api.move("e1", MoveTarget.Archive)
        assertEquals("""{"to":"archive"}""", seen.last().body.readUtf8())
        api.send(SendRequest(identityId = "i1", to = listOf("ana@example.com"), subject = "Re: Hi", text = "Thanks", inReplyTo = "e1"))
        assertEquals("""{"identityId":"i1","to":["ana@example.com"],"subject":"Re: Hi","text":"Thanks","inReplyTo":"e1"}""", seen.last().body.readUtf8())

        try {
            api.email("gone")
            fail("410 should throw")
        } catch (e: ApiException) {
            assertEquals(410, e.status)
            assertEquals("This message was removed on the mail server.", e.message)
        }
    }

    @Test
    fun `live updates arrive as events, and a dropped stream ends the flow`() = runBlocking {
        routes = { r ->
            if (r.path == "/api/events") MockResponse().setHeader("content-type", "text/event-stream")
                .setBody(": connected\n\ndata: {\"type\":\"new_mail\",\"accountId\":\"a1\",\"messages\":[{\"id\":\"e9\",\"from\":\"Ana\",\"subject\":\"Hi\"}]}\n\n: ping\n\ndata: {\"type\":\"calendar\"}\n\n")
            else MockResponse().setResponseCode(404)
        }
        val api = api()
        val all = withTimeout(5_000) { api.events().take(3).toList() }
        // The stream says it is open before anything else.
        assertEquals("open", all[0].type)
        val events = all.drop(1)
        assertEquals("new_mail", events[0].type)
        assertEquals("e9", events[0].messages[0].id)
        assertEquals("calendar", events[1].type)
    }

    @Test
    fun `calendars, events and contacts go to the gateway the way it expects`() = runBlocking {
        routes = { r ->
            when {
                r.path == "/api/calendar/calendars" -> json(200, """{"calendars":[{"id":"c1","name":"Home","color":"#3fb7a0","shared":false,"access":"edit","isDefault":true}]}""")
                r.path!!.startsWith("/api/calendar/events?") -> json(200, """{"events":[{"id":"ev1","calendarId":"c1","title":"Gym","start":"2026-10-19T13:00:00.000Z","end":"2026-10-19T14:00:00.000Z","allDay":false,"location":"","notes":"","repeat":{"freq":"weekly","interval":1,"weekdays":[1,3]},"attendees":[{"email":"bo@example.com","status":"accepted"}]}]}""")
                r.path == "/api/calendar/events" -> json(201, """{"event":{"id":"ev2","calendarId":"c1","title":"New","start":"2026-10-20T13:00:00.000Z","end":"2026-10-20T14:00:00.000Z","allDay":false,"location":"","notes":""}}""")
                r.path == "/api/calendar/events/ev1" && r.method == "PUT" -> json(200, """{"event":{"id":"ev1","calendarId":"c1","title":"Gym","start":"2026-10-19T13:00:00.000Z","end":"2026-10-19T14:00:00.000Z"}}""")
                r.path == "/api/calendar/events/ev1" && r.method == "DELETE" -> MockResponse().setResponseCode(204)
                r.path == "/api/contacts" && r.method == "GET" -> json(200, """{"contacts":[{"id":"p1","name":"Ana","email":"ana@example.com","phone":"","company":"","notes":"","jobTitle":"","address":"","website":"","birthday":"","moreEmails":["a2@example.com"],"morePhones":[],"photoUrl":"/api/contacts/p1/photo?v=1"}],"books":[],"defaultPlace":{}}""")
                r.path == "/api/contacts" && r.method == "POST" -> json(201, """{"contact":{"id":"p2","name":"Bo","email":"bo@example.com"}}""")
                r.path == "/api/contacts/p1" && r.method == "PUT" -> json(200, """{"contact":{"id":"p1","name":"Ana B","email":"ana@example.com"}}""")
                r.path == "/api/contacts/p1" && r.method == "DELETE" -> MockResponse().setResponseCode(204)
                else -> MockResponse().setResponseCode(404)
            }
        }
        val api = api()
        assertEquals("Home", api.calendars().single().name)
        val events = api.events(java.time.Instant.parse("2026-10-01T00:00:00Z"), java.time.Instant.parse("2026-11-01T00:00:00Z"))
        val range = seen.last().requestUrl!!
        assertEquals("2026-10-01T00:00:00Z", range.queryParameter("from"))
        assertEquals(listOf(1, 3), events.single().repeat?.weekdays)
        assertEquals("accepted", events.single().attendees.single().status)

        val input = EventInput(title = "New", start = "2026-10-20T13:00:00Z", end = "2026-10-20T14:00:00Z", allDay = false, calendarId = "c1", reminderMinutes = 10)
        assertEquals("ev2", api.createEvent(input).id)
        // Empty fields are left out; the gateway takes them as empty.
        assertEquals("""{"title":"New","start":"2026-10-20T13:00:00Z","end":"2026-10-20T14:00:00Z","allDay":false,"calendarId":"c1","reminderMinutes":10}""", seen.last().body.readUtf8())
        api.updateEvent("ev1", input.copy(title = "Gym"))
        // No guest list is sent, so the gateway keeps the guests as they are.
        assertTrue(!seen.last().body.readUtf8().contains("attendees"))
        api.deleteEvent("ev1")
        assertEquals("DELETE", seen.last().method)

        val people = api.contacts()
        assertEquals(listOf("ana@example.com", "a2@example.com"), people.single().emails)
        assertEquals("/api/contacts/p1/photo?v=1", people.single().photoUrl)
        assertEquals("p2", api.createContact(ContactInput(name = "Bo", email = "bo@example.com")).id)
        assertEquals("Ana B", api.updateContact("p1", ContactInput(name = "Ana B", email = "ana@example.com")).name)
        api.deleteContact("p1")
        assertEquals("DELETE", seen.last().method)
    }

    @Test
    fun `reconnecting sends the new password, and Microsoft's sign-in is started and checked`() = runBlocking {
        routes = { r ->
            when {
                r.path == "/api/accounts/a1" && r.method == "PATCH" -> json(200, """{"account":{"id":"a1","kind":"imap","address":"me@example.com"}}""")
                r.path == "/api/accounts/microsoft/start" -> json(200, """{"flowId":"f1","userCode":"ABCD-1234","verificationUri":"https://microsoft.com/devicelogin","expiresIn":900,"interval":5}""")
                r.path == "/api/accounts/microsoft/poll" -> json(200, """{"status":"done","accountId":"a2"}""")
                else -> MockResponse().setResponseCode(404)
            }
        }
        val api = api()
        api.reconnect("a1", "new secret")
        assertEquals("""{"password":"new secret"}""", seen.last().body.readUtf8())
        val flow = api.microsoftStart("me@outlook.com", "Me", "#8f8df5")
        assertEquals("ABCD-1234", flow.userCode)
        assertEquals("done", api.microsoftPoll(flow.flowId).status)
        assertEquals("""{"flowId":"f1"}""", seen.last().body.readUtf8())
    }

    @Test
    fun `gives the password again when the server asks for it, and then makes the same request once more`() = runBlocking {
        var confirmed = false
        routes = { r ->
            when (r.path) {
                "/api/auth/confirm" -> MockResponse().setResponseCode(204).also { confirmed = true }
                else -> if (confirmed) json(200, "{}") else json(403, """{"error":"confirm_password","message":"Sign in to continue."}""")
            }
        }
        val api = api()
        // Nobody to ask, or called off: refused as the server said.
        for (ask in listOf<(suspend () -> Boolean)?>(null, { false })) {
            api.confirmPassword = ask
            try { api.raw("POST", "/api/auth/app-passwords", "{}"); fail("should be refused") } catch (e: ApiException) { assertEquals("confirm_password", e.code) }
        }
        api.confirmPassword = { api.confirm("my password"); true }
        assertEquals("{}", api.raw("POST", "/api/auth/app-passwords", """{"name":"Phone"}"""))
        assertEquals(listOf("/api/auth/app-passwords", "/api/auth/confirm", "/api/auth/app-passwords"), seen.takeLast(3).map { it.path })
        assertEquals("""{"password":"my password"}""", seen[seen.size - 2].body.readUtf8())
        assertEquals("""{"name":"Phone"}""", seen.last().body.readUtf8())
        assertTrue(seen.last().getHeader("user-agent")!!.startsWith("Dakiya-Android"))
    }

    @Test
    fun `an unreachable server is told apart from a refusal`() = runBlocking {
        val api = api()
        server.shutdown()
        try {
            api.accounts()
            fail("should not reach")
        } catch (e: UnreachableException) {
            assertEquals("Cannot reach the Dakiya server.", e.message)
        }
    }
}
