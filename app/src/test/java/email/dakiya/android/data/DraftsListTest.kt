package email.dakiya.android.data

import kotlinx.coroutines.runBlocking
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.DraftInput
import email.dakiya.android.api.MemoryStore
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

/** The drafts list: those on the server, with what waits on the phone laid over them while Dakiya is out of reach. */
class DraftsListTest {
    private lateinit var server: MockWebServer
    /** Whether saving and discarding reach the server; the list is always served, as last loaded. */
    @Volatile private var changesReach = false

    @Before
    fun start() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.method == "GET" && request.path == "/api/drafts" -> MockResponse().setHeader("content-type", "application/json").setBody(
                    """{"drafts":[{"id":"d1","subject":"Plans","text":"Old words","updatedAt":"2026-10-20T10:00:00Z"},""" +
                        """{"id":"d2","subject":"Lunch","text":"Friday?","updatedAt":"2026-10-20T09:00:00Z","attachments":[{"id":"f1","filename":"menu.pdf","size":2048}]}]}""",
                )
                !changesReach -> MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
                // As the gateway answers: a saved draft comes back as it is kept.
                request.method == "PUT" -> MockResponse().setHeader("content-type", "application/json").setBody("""{"draft":{"id":"${request.path!!.substringAfterLast('/')}"}}""")
                else -> MockResponse().setResponseCode(204)
            }
        }
        server.start()
    }

    @After
    fun stop() {
        runCatching { server.shutdown() }
    }

    @Test
    fun `a draft saved offline shows its newest words, a new one is listed, and one discarded offline is gone`() = runBlocking {
        val api = DakiyaApi(MemoryStore()).apply { serverUrl = server.url("/").toString() }
        val mail = MailStore(api, actions = ActionQueue(api, null, owner = { "u1" }))
        try {
            mail.refreshDrafts()
            assertEquals(listOf("d1", "d2"), mail.drafts.value.map { it.id })

            // Out of reach: saved twice, a new one written, and one discarded. All of it waits on the phone.
            assertFalse(mail.actions.saveDraft("d2", DraftInput(subject = "Lunch", text = "Friday at one?")))
            assertFalse(mail.actions.saveDraft("d2", DraftInput(subject = "Lunch", text = "Friday at noon?")))
            assertFalse(mail.actions.saveDraft("d3", DraftInput(subject = "New", text = "Hello")))
            assertFalse(mail.actions.deleteDraft("d1"))
            mail.refreshDrafts()

            val shown = mail.drafts.value
            assertEquals(setOf("d2", "d3"), shown.map { it.id }.toSet())
            val lunch = shown.first { it.id == "d2" }
            assertEquals("Friday at noon?", lunch.text)
            // Its files are those the server has: they cannot be added offline.
            assertEquals(listOf("menu.pdf"), lunch.attachments.map { it.filename })

            // Reached again: made on the server, in order, and nothing waits.
            changesReach = true
            org.junit.Assert.assertTrue(mail.actions.flush())
            assertEquals(emptyList<WaitingAction>(), mail.actions.waiting.value)
        } finally {
            mail.close()
        }
    }
}
