package email.dakiya.android.ui.calendar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import email.dakiya.android.api.CalendarChange
import email.dakiya.android.api.CalendarImportResult
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.MemoryStore
import email.dakiya.android.data.CalendarStore
import email.dakiya.android.data.MailStore
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** A calendar changed on the phone, as on the web: what is sent for each, and what is said after. */
@OptIn(ExperimentalCoroutinesApi::class)
class CalendarEditTest {
    private lateinit var server: MockWebServer
    /** Method, path and body of each request that changes something. */
    private val asked = CopyOnWriteArrayList<Triple<String, String, String>>()
    private lateinit var mail: MailStore

    private fun json(body: String) = MockResponse().setHeader("content-type", "application/json").setBody(body)

    @Before
    fun start() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl!!.encodedPath
                if (request.method != "GET") asked += Triple(request.method!!, path, request.body.readUtf8())
                return when {
                    path == "/api/calendar/calendars" -> json("""{"calendars":[{"id":"k1","name":"Personal","isDefault":true},{"id":"k2","name":"Bills"}]}""")
                    path == "/api/calendar/calendars/k2" && request.method == "PUT" -> json("""{"calendar":{"id":"k2","name":"Paid"}}""")
                    path == "/api/calendar/calendars/k2" && request.method == "DELETE" -> MockResponse().setResponseCode(204)
                    path == "/api/calendar/default" -> json("""{"calendars":[]}""")
                    path == "/api/calendar/import" -> json("""{"added":3,"updated":1,"simplified":1}""")
                    path == "/api/calendar/calendars/k3/refresh" ->
                        json("""{"error":"unreadable_link","message":"The link could not be read."}""").setResponseCode(502)
                    path == "/api/calendar/calendars/k2/export" -> MockResponse().setHeader("content-type", "text/calendar").setBody("BEGIN:VCALENDAR\r\nEND:VCALENDAR\r\n")
                    else -> MockResponse().setResponseCode(404)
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

    private fun store(): CalendarStore {
        val api = DakiyaApi(MemoryStore()).apply { serverUrl = server.url("/").toString() }
        mail = MailStore(api)
        return CalendarStore(api, mail)
    }

    private fun field(body: String, name: String): String? =
        (kotlinx.serialization.json.Json.parseToJsonElement(body) as kotlinx.serialization.json.JsonObject)[name]?.let { (it as kotlinx.serialization.json.JsonPrimitive).content }

    @Test
    fun `each change is sent as the web sends it`() = runBlocking {
        val store = store()
        store.changeCalendar("k2", CalendarChange("Paid", "#58b368"))
        val (method, path, body) = asked.removeAt(0)
        assertEquals("PUT /api/calendar/calendars/k2", "$method $path")
        assertEquals("Paid", field(body, "name"))
        assertEquals("#58b368", field(body, "color"))
        // Only a calendar from a link is fetched every so often.
        assertEquals(null, field(body, "refreshMinutes"))
        assertEquals(2, store.calendars.value.size)

        store.makeDefault("k2")
        asked.removeAt(0).let { assertEquals("PUT /api/calendar/default k2", "${it.first} ${it.second} ${field(it.third, "calendarId")}") }

        val result = store.importInto("k2", "BEGIN:VCALENDAR\r\nEND:VCALENDAR\r\n")
        asked.removeAt(0).let {
            assertEquals("POST /api/calendar/import", "${it.first} ${it.second}")
            assertEquals("k2", field(it.third, "calendarId"))
            assertTrue(field(it.third, "ics")!!.startsWith("BEGIN:VCALENDAR"))
        }
        assertEquals("3 events added, 1 brought up to date. 1 repeat in a way Dakiya cannot show exactly, and were given a simpler pattern.", importSaid(result))

        assertEquals("BEGIN:VCALENDAR\r\nEND:VCALENDAR\r\n", String(store.api.exportCalendar("k2")))

        store.deleteCalendar("k2")
        assertEquals("DELETE /api/calendar/calendars/k2", asked.removeAt(0).let { "${it.first} ${it.second}" })
    }

    @Test
    fun `a link that cannot be read says why`() = runBlocking {
        val store = store()
        val problem = runCatching { store.refreshCalendar("k3") }.exceptionOrNull()
        assertEquals("The link could not be read.", problem?.message)
        // The list is fetched again all the same, to show how the fetch went.
        assertEquals(2, store.calendars.value.size)
    }

    @Test
    fun `an import says what it did in words`() {
        assertEquals("No events were found in that file.", importSaid(CalendarImportResult()))
        assertEquals("1 event added.", importSaid(CalendarImportResult(added = 1)))
        assertEquals("0 events added, 4 brought up to date.", importSaid(CalendarImportResult(updated = 4)))
    }
}
