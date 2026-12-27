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

/** Pictures for whole domains, as the web sets and takes them away. */
class DomainPicturesTest {
    private lateinit var server: MockWebServer
    private val asked = CopyOnWriteArrayList<String>()

    @Before
    fun start() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                asked += "${request.method} ${request.requestUrl!!.encodedPath} ${request.body.readUtf8()}".trim()
                return MockResponse().setHeader("content-type", "application/json").setBody(
                    if (request.method == "GET") """{"domains":[{"domain":"netflix.com","url":"/api/sender-pictures/domains/netflix.com/picture?v=1"}]}""" else """{"ok":true}""",
                )
            }
        }
        server.start()
    }

    @After
    fun stop() { runCatching { server.shutdown() } }

    @Test
    fun `a domain's picture is listed, set and taken away`() = runBlocking {
        val api = DakiyaApi(MemoryStore()).apply { serverUrl = server.url("/").toString() }
        assertEquals(listOf("netflix.com"), api.domainPictures().map { it.domain })
        api.setDomainPicture("shop.example", "data:image/png;base64,iVBORw0KGgo=")
        assertEquals("""PUT /api/sender-pictures/domains/shop.example {"photo":"data:image/png;base64,iVBORw0KGgo="}""", asked[1])
        api.removeDomainPicture("shop.example")
        assertEquals("DELETE /api/sender-pictures/domains/shop.example", asked[2])
    }
}
