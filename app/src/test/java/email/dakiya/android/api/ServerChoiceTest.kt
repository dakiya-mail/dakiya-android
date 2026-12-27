package email.dakiya.android.api

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** A server reached over http, or with a certificate no authority signed: only ever as the person chose, and only that server. */
class ServerChoiceTest {
    private val servers = mutableListOf<MockWebServer>()
    private val asked = CopyOnWriteArrayList<String>()

    @After
    fun stop() = servers.forEach { it.shutdown() }

    /** A stand-in for Dakiya; with [https], its certificate is its own, and for another name than its address. */
    private fun server(https: Boolean, answer: (RecordedRequest) -> MockResponse): MockWebServer = MockWebServer().also { s ->
        if (https) {
            val own = HeldCertificate.Builder().commonName("test").addSubjectAlternativeName("another.example").build()
            s.useHttps(HandshakeCertificates.Builder().heldCertificate(own).build().sslSocketFactory(), false)
        }
        s.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                asked += "${request.method} ${request.path}"
                return answer(request)
            }
        }
        s.start()
        servers += s
    }

    private fun signedIn(cookie: String) = MockResponse().setHeader("content-type", "application/json").setBody("""{"user":{"id":"u1","email":"me@example.com"}}""").addHeader("Set-Cookie", cookie)

    private suspend fun refused(api: DakiyaApi, words: String) {
        try {
            api.signIn("me@example.com", "secret", null, true)
            fail("It should have been refused.")
        } catch (e: java.io.IOException) {
            assertTrue(e.message, words in e.message!!)
        }
    }

    @Test
    fun `a certificate that cannot be verified is refused, until the check is turned off for that server`() = runBlocking {
        val answer = { _: RecordedRequest -> signedIn("dk_session=s1; Path=/; HttpOnly; Secure; Max-Age=3600") }
        val one = server(https = true, answer)
        val other = server(https = true, answer)
        val address = one.url("/").toString().trimEnd('/')
        val store = MemoryStore()
        val api = DakiyaApi(store).apply { use(address) }
        assertTrue(api.checksCertificate(address))
        refused(api, "certificate could not be verified")
        assertEquals("nothing was sent", 0, asked.size)

        api.checkCertificate(address, false)
        assertEquals("me@example.com", api.signIn("me@example.com", "secret", null, true).email)
        // Kept for the next start of the app.
        assertEquals("me@example.com", DakiyaApi(store).signIn("me@example.com", "secret", null, true).email)

        // Another server, even at the same name, is still checked.
        val before = asked.size
        assertTrue(api.checksCertificate(other.url("/").toString()))
        api.use(other.url("/").toString().trimEnd('/'))
        refused(api, "certificate could not be verified")

        // And the same one, once the check is back on.
        api.use(address)
        api.checkCertificate(address, true)
        refused(api, "certificate could not be verified")
        assertEquals(before, asked.size)
    }

    @Test
    fun `nothing goes over an unchecked connection once the check is back on, however soon`() = runBlocking {
        val address = server(https = true) { signedIn("dk_session=s1; Path=/; HttpOnly; Secure; Max-Age=3600") }.url("/").toString().trimEnd('/')
        val api = DakiyaApi(MemoryStore()).apply { use(address) }
        // Many times: the old connection is dropped in the background, and may or may not be gone yet.
        repeat(50) {
            api.checkCertificate(address, false)
            api.signIn("me@example.com", "secret", null, true)
            val before = asked.size
            api.checkCertificate(address, true)
            refused(api, "certificate could not be verified")
            assertEquals("nothing was sent", before, asked.size)
        }
    }

    @Test
    fun `signs in over http when chosen`() = runBlocking {
        val address = server(https = false) { signedIn("dk_session=s1; Path=/; HttpOnly; Max-Age=3600") }.url("/").toString().trimEnd('/')
        val api = DakiyaApi(MemoryStore()).apply { use(address) }
        assertFalse(api.movesToHttps(address))
        assertEquals("me@example.com", api.signIn("me@example.com", "secret", null, true).email)
        assertTrue(api.hasSession)
    }

    @Test
    fun `a server that keeps sign-ins to https says so over http`() = runBlocking {
        val address = server(https = false) { signedIn("dk_session=s1; Path=/; HttpOnly; Secure; Max-Age=3600") }.url("/").toString().trimEnd('/')
        val api = DakiyaApi(MemoryStore()).apply { use(address) }
        refused(api, "only over https")
        assertFalse(api.hasSession)
    }

    @Test
    fun `a server that sends http on to https is known before a password is sent, and never followed with one`() = runBlocking {
        val address = server(https = false) { MockResponse().setResponseCode(301).setHeader("Location", "https://mail.example.com${it.path}") }.url("/").toString().trimEnd('/')
        val api = DakiyaApi(MemoryStore()).apply { use(address) }
        assertTrue(api.movesToHttps(address))
        assertEquals(listOf("GET /api/auth/options"), asked.toList())
        refused(api, "301")
    }
}
