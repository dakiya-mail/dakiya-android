package email.dakiya.android.ui.settings

import kotlinx.coroutines.runBlocking
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.MemoryStore
import email.dakiya.android.api.MicrosoftStart
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Connecting Microsoft's address books or calendars with a code: the server says "connected" once it is approved (a
 * mailbox's says "done"). The phone waited for "done" alone, asked again after success, and showed the server's
 * "Sign-in not found. Start again." for a connection that had worked.
 */
class MicrosoftWaitTest {
    private lateinit var server: MockWebServer
    /** What the server answers, poll by poll. */
    private val answers = CopyOnWriteArrayList<String>()
    private val polls = CopyOnWriteArrayList<String>()

    @Before
    fun start() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                polls += request.requestUrl!!.encodedPath
                val next = if (answers.isEmpty()) """{"error":"not_found","message":"Sign-in not found. Start again."}""" else answers.removeAt(0)
                return MockResponse().setHeader("content-type", "application/json").setBody(next).setResponseCode(if (next.contains("not_found")) 404 else 200)
            }
        }
        server.start()
    }

    @After
    fun stop() { runCatching { server.shutdown() } }

    private val api get() = DakiyaApi(MemoryStore()).apply { serverUrl = server.url("/").toString() }
    private val started = MicrosoftStart("f1", "ABCD-1234", "https://microsoft.com/devicelogin")

    @Test
    fun `an address book approved is connected, and nothing more is asked`() = runBlocking {
        answers += listOf("""{"status":"pending"}""", """{"status":"connected","source":{"id":"s1"}}""")
        assertEquals(null, waitForMicrosoft(api, "contact", started, pause = 1) { true })
        assertEquals(listOf("/api/contact-sources/microsoft/poll", "/api/contact-sources/microsoft/poll"), polls)
    }

    @Test
    fun `a sign-in refused says why`() = runBlocking {
        answers += """{"status":"failed","message":"The sign-in code expired before it was used. Start again."}"""
        assertEquals("The sign-in code expired before it was used. Start again.", waitForMicrosoft(api, "calendar", started, pause = 1) { true })
    }
}
