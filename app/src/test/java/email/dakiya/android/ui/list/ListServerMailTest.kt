package email.dakiya.android.ui.list

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.MemoryStore
import email.dakiya.android.data.MailStore
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** Mail beyond what Dakiya has loaded, as on the web: older messages of a folder, and a search the mail servers make. */
@OptIn(ExperimentalCoroutinesApi::class)
class ListServerMailTest {
    private lateinit var server: MockWebServer
    /** Bodies of the requests to load older mail and to search the servers, by path. */
    private val asked = CopyOnWriteArrayList<Pair<String, String>>()
    /** Whether the folder's older message has been brought in from the mail server. */
    @Volatile private var olderLoaded = false
    @Volatile private var olderFails = false

    private fun row(id: String, at: String) =
        """{"id":"$id","accountId":"a1","mailboxId":"m1","from":[{"address":"x@example.com"}],"subject":"S $id","receivedAt":"$at"}"""

    /** A request body's field, as sent. */
    private fun field(body: String, name: String): String? =
        (kotlinx.serialization.json.Json.parseToJsonElement(body) as kotlinx.serialization.json.JsonObject)[name]?.let { (it as kotlinx.serialization.json.JsonPrimitive).content }

    private fun json(body: String) = MockResponse().setHeader("content-type", "application/json").setBody(body)

    @Before
    fun start() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val url = request.requestUrl!!
                return when {
                    url.encodedPath == "/api/emails" && url.queryParameter("q") != null ->
                        json("""{"emails":[${row("hit", "2026-11-20T10:00:00Z")}]}""")
                    // A folder whose mail server holds more than is loaded: said at the end of its list, until it is brought in.
                    url.encodedPath == "/api/emails" ->
                        if (olderLoaded) json("""{"emails":[${row("new", "2026-11-20T10:00:00Z")},${row("old", "2025-01-02T10:00:00Z")}]}""")
                        else json("""{"emails":[${row("new", "2026-11-20T10:00:00Z")}],"olderOnServer":true}""")
                    url.encodedPath == "/api/emails/older" -> {
                        asked += url.encodedPath to request.body.readUtf8()
                        if (olderFails) json("""{"error":"mail_server_failed","message":"The mail server could not be read: timed out"}""").setResponseCode(502)
                        else { olderLoaded = true; json("""{"loaded":1,"more":false}""") }
                    }
                    url.encodedPath == "/api/emails/search-server" -> {
                        asked += url.encodedPath to request.body.readUtf8()
                        json("""{"emails":[${row("hit", "2026-11-20T10:00:00Z")},${row("deep", "2024-03-01T10:00:00Z")},${row("deeper", "2025-06-01T10:00:00Z")}],"folders":4,"problems":[{"address":"b@example.com","reason":"timed out"}]}""")
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
    }

    private val owners = androidx.lifecycle.ViewModelStore()
    private val stores = CopyOnWriteArrayList<MailStore>()

    @After
    fun stop() {
        owners.clear()
        stores.forEach { it.close() }
        runCatching { server.shutdown() }
        Dispatchers.resetMain()
    }

    private fun model(): ListViewModel {
        val api = DakiyaApi(MemoryStore()).apply { serverUrl = server.url("/").toString() }
        val mail = MailStore(api).also { stores += it }
        val factory = object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T = ListViewModel(api, mail) as T
        }
        return androidx.lifecycle.ViewModelProvider(owners, factory)["list", ListViewModel::class.java]
    }

    private fun waitFor(check: () -> Boolean) = runBlocking { withTimeout(5_000) { while (!check()) kotlinx.coroutines.delay(10) } }

    @Test
    fun `the end of a folder offers its older mail on the mail server, and loading it puts it at the foot of the list`() {
        val vm = model()
        vm.show(Place.Folder("m1", "a1"))
        waitFor { !vm.state.value.loading }
        assertTrue(vm.state.value.olderOnServer)

        vm.loadOlder()
        waitFor { !vm.state.value.loadingOlder }
        val body = (asked.single { it.first == "/api/emails/older" }.second)
        assertEquals("mailbox", field(body, "view"))
        assertEquals("m1", field(body, "mailboxId"))
        assertEquals("a1", field(body, "accountId"))
        assertEquals(listOf("new", "old"), vm.state.value.emails.map { it.id })
        // Nothing more on the server: no more offered.
        assertFalse(vm.state.value.olderOnServer)
        assertEquals("Loaded 1 older message.", vm.state.value.notice)
    }

    @Test
    fun `older mail that cannot be read says why, and the list stays as it was`() {
        olderFails = true
        val vm = model()
        vm.show(Place.View("inbox"))
        waitFor { !vm.state.value.loading }
        vm.loadOlder()
        waitFor { !vm.state.value.loadingOlder }
        assertEquals("inbox", field(asked.single().second, "view"))
        assertEquals("The mail server could not be read: timed out", vm.state.value.olderError)
        assertEquals(listOf("new"), vm.state.value.emails.map { it.id })
        assertTrue(vm.state.value.olderOnServer)
    }

    @Test
    fun `a search has the mail servers look further, adding what they find by date and saying what they could not search`() {
        val vm = model()
        vm.show(Place.View("inbox", accountId = "a1"), "invoice")
        waitFor { !vm.state.value.loading }
        assertNull(vm.state.value.serverFound)
        // A search does not offer the folder's older mail.
        vm.loadOlder()
        assertTrue(asked.isEmpty())

        vm.searchServers()
        waitFor { vm.state.value.serverFound != null }
        val body = (asked.single().second)
        assertEquals("invoice", field(body, "q"))
        assertEquals("a1", field(body, "accountId"))
        assertTrue(!field(body, "tz").isNullOrEmpty())
        // The one already listed is not counted again; the others follow it, newest first.
        assertEquals(listOf("hit", "deeper", "deep"), vm.state.value.emails.map { it.id })
        assertEquals(2, vm.state.value.serverFound!!.more)
        assertEquals("b@example.com", vm.state.value.serverFound!!.problems.single().address)

        // New mail reloads the list: what the servers found stays in it.
        vm.reload(quiet = true)
        waitFor { vm.state.value.emails.size == 3 }
        assertEquals(listOf("hit", "deeper", "deep"), vm.state.value.emails.map { it.id })

        // Another search starts without it.
        vm.show(Place.View("inbox", accountId = "a1"), "receipt")
        waitFor { !vm.state.value.loading }
        assertEquals(listOf("hit"), vm.state.value.emails.map { it.id })
        assertNull(vm.state.value.serverFound)
    }
}
