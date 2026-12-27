package email.dakiya.android.ui.contacts

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import email.dakiya.android.api.ContactImportResult
import email.dakiya.android.api.ContactPlace
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.MemoryStore
import email.dakiya.android.data.ContactsStore
import email.dakiya.android.data.MailStore
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** Contacts in and out as vCard files, and where new ones go, as the web sends them. */
@OptIn(ExperimentalCoroutinesApi::class)
class ContactFilesTest {
    private lateinit var server: MockWebServer
    /** Method, path with its query, and body of each request but the contacts' list. */
    private val asked = CopyOnWriteArrayList<Triple<String, String, String>>()
    @Volatile private var listed = 0
    private lateinit var mail: MailStore

    private fun json(body: String) = MockResponse().setHeader("content-type", "application/json").setBody(body)

    @Before
    fun start() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val url = request.requestUrl!!
                if (url.encodedPath == "/api/contacts") {
                    listed++
                    return json("""{"contacts":[],"books":[{"id":"b1","name":"Suppliers","access":"edit"}],"defaultPlace":{}}""")
                }
                asked += Triple(request.method!!, url.encodedPath + (url.encodedQuery?.let { "?$it" } ?: ""), request.body.readUtf8())
                return when (url.encodedPath) {
                    "/api/contacts/import" -> json("""{"added":2,"skipped":1}""")
                    "/api/contacts/export" -> MockResponse().setHeader("content-type", "text/vcard").setBody("BEGIN:VCARD\r\nEND:VCARD\r\n")
                    "/api/contacts/default" -> json("""{"defaultPlace":{"bookId":"b1"}}""")
                    else -> json("""[]""")
                }
            }
        }
        server.start()
    }

    @After
    fun stop() {
        if (::mail.isInitialized) mail.close()
        runCatching { server.shutdown() }
        Dispatchers.resetMain()
    }

    private fun store(): ContactsStore {
        val api = DakiyaApi(MemoryStore()).apply { serverUrl = server.url("/").toString() }
        mail = MailStore(api)
        return ContactsStore(api, mail)
    }

    private fun field(body: String, name: String): String? =
        (kotlinx.serialization.json.Json.parseToJsonElement(body) as kotlinx.serialization.json.JsonObject)[name]?.let { (it as kotlinx.serialization.json.JsonPrimitive).content }

    @Test
    fun `a file is imported into one's own contacts or a shared book, and the list fetched again`() = runBlocking {
        val store = store()
        val result = store.importFile("BEGIN:VCARD\r\nEND:VCARD\r\n", "b1")
        val (method, path, body) = asked.single { it.second == "/api/contacts/import" }
        assertEquals("POST", method)
        assertEquals("b1", field(body, "bookId"))
        assertEquals("BEGIN:VCARD\r\nEND:VCARD\r\n", field(body, "vcard"))
        assertEquals(ContactImportResult(2, 1), result)
        assertEquals(1, listed)
        // Into one's own: no book named.
        store.importFile("BEGIN:VCARD\r\nEND:VCARD\r\n")
        assertEquals(null, field(asked.last { it.second == "/api/contacts/import" }.third, "bookId"))
    }

    @Test
    fun `one's own contacts, or a shared book's, are saved as a file`() = runBlocking {
        val store = store()
        assertEquals("BEGIN:VCARD\r\nEND:VCARD\r\n", String(store.api.exportContacts()))
        assertEquals("GET /api/contacts/export", asked.last().let { "${it.first} ${it.second}" })
        store.api.exportContacts("b1")
        assertEquals("GET /api/contacts/export?bookId=b1", asked.last().let { "${it.first} ${it.second}" })
    }

    @Test
    fun `where new contacts go is chosen, Dakiya only naming nothing`() = runBlocking {
        val store = store()
        store.chooseDefault(ContactPlace(bookId = "b1"))
        assertEquals("PUT /api/contacts/default b1", asked.last().let { "${it.first} ${it.second} ${field(it.third, "bookId")}" })
        assertEquals(ContactPlace(bookId = "b1"), store.defaultPlace.value)
        store.chooseDefault(ContactPlace())
        assertEquals("{}", asked.last().third)
    }

    @Test
    fun `an import says what it did in words`() {
        assertEquals("No contacts with an email address were found in that file.", contactsImportSaid(ContactImportResult()))
        assertEquals("1 contact added.", contactsImportSaid(ContactImportResult(added = 1)))
        assertEquals("2 contacts added, 1 already in your contacts.", contactsImportSaid(ContactImportResult(2, 1)))
    }
}
