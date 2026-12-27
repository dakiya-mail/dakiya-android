package email.dakiya.android.ui.settings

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

/** What mailcow holds back, read, let through and deleted as the web does it. */
class QuarantineTest {
    private lateinit var server: MockWebServer
    private val asked = CopyOnWriteArrayList<String>()

    @Before
    fun start() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                asked += "${request.method} ${request.requestUrl!!.encodedPath}"
                return when (request.method) {
                    "GET" -> MockResponse().setHeader("content-type", "application/json")
                        .setBody("""{"items":[{"id":"q 1","accountId":"a1","subject":"Prize","sender":"s@x.example","recipient":"you@example.com","score":9.5,"virus":false,"at":"2026-11-29T10:00:00Z"}]}""")
                    else -> MockResponse().setResponseCode(204)
                }
            }
        }
        server.start()
    }

    @After
    fun stop() { runCatching { server.shutdown() } }

    @Test
    fun `held mail is read, let through and deleted`() = runBlocking {
        val api = DakiyaApi(MemoryStore()).apply { serverUrl = server.url("/").toString() }
        val item = api.quarantine().single()
        assertEquals(9.5, item.score)
        api.releaseQuarantined(item.id)
        api.deleteQuarantined(item.id)
        assertEquals(listOf("GET /api/mailcow/quarantine", "POST /api/mailcow/quarantine/q%201/release", "DELETE /api/mailcow/quarantine/q%201"), asked)
    }
}
