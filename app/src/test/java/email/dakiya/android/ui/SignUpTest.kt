package email.dakiya.android.ui

import kotlinx.coroutines.runBlocking
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.MemoryStore
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** Making a login, and asking for a link to choose a new password, as the web asks the server. */
class SignUpTest {
    private lateinit var server: MockWebServer
    private val asked = CopyOnWriteArrayList<String>()

    @Before
    fun start() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl!!.encodedPath
                asked += "${request.method} $path ${request.body.readUtf8()}".trim()
                val json = { body: String -> MockResponse().setHeader("content-type", "application/json").setBody(body) }
                return when (path) {
                    "/api/auth/options" -> json("""{"allowSignup":true,"google":false}""")
                    "/api/auth/forgot" -> if (request.method == "GET") json("""{"available":false}""") else json("""{"status":"sent_if_known"}""").setResponseCode(202)
                    "/api/auth/signup" -> json("""{"user":{"id":"u1","email":"new@example.com"}}""").setResponseCode(201).addHeader("set-cookie", "dk_session=abc; Path=/; HttpOnly")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
    }

    @After
    fun stop() { runCatching { server.shutdown() } }

    @Test
    fun `the server is asked what it allows, a login is made, and a link asked for`() = runBlocking {
        val address = server.url("/").toString().trimEnd('/')
        val api = DakiyaApi(MemoryStore()).apply { serverUrl = address }
        assertEquals(true, api.authOptions(address)?.allowSignup)
        assertEquals(false, api.resetAvailable(address))
        assertEquals("new@example.com", api.signUp("new@example.com", "a long password").email)
        assertEquals("""POST /api/auth/signup {"email":"new@example.com","password":"a long password"}""", asked.single { it.startsWith("POST /api/auth/signup") })
        api.forgotPassword("me@example.com")
        assertEquals("""POST /api/auth/forgot {"email":"me@example.com"}""", asked.last())
    }

    @Test
    fun `a server that cannot be asked offers nothing`() = runBlocking {
        val api = DakiyaApi(MemoryStore())
        assertEquals(null, api.authOptions("http://127.0.0.1:9"))
        assertEquals(null, api.resetAvailable("http://127.0.0.1:9"))
    }
}
