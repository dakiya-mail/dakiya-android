package email.dakiya.android.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.MemoryStore
import email.dakiya.android.api.UnreachableException
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList

/** Messages kept on the phone: opened again with Dakiya out of reach, fetched ahead on Wi-Fi only, gone on signing out. */
class OfflineReadingTest {
    private lateinit var server: MockWebServer
    private lateinit var dir: File
    private val fetched = CopyOnWriteArrayList<String>()

    private fun detail(id: String) =
        """{"email":{"id":"$id","accountId":"a1","mailboxId":"m1","from":[{"address":"x@example.com"}],"subject":"Subject $id","receivedAt":"2026-10-19T08:00:00Z","text":"Body of $id"}}"""

    @Before
    fun start() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        dir = Files.createTempDirectory("messages").toFile()
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val id = request.path!!.removePrefix("/api/emails/")
                fetched += id
                return if (id == "gone") MockResponse().setResponseCode(410).setBody("""{"error":"gone","message":"Removed."}""")
                else MockResponse().setHeader("content-type", "application/json").setBody(detail(id))
            }
        }
        server.start()
    }

    private val stores = CopyOnWriteArrayList<MailStore>()

    @After
    fun stop() {
        stores.forEach { it.close() }
        runCatching { server.shutdown() }
        dir.deleteRecursively()
        Dispatchers.resetMain()
    }

    private fun waitFor(check: () -> Boolean) = runBlocking { withTimeout(5_000) { while (!check()) kotlinx.coroutines.delay(10) } }

    private fun store(wifi: Boolean = true): MailStore {
        val api = DakiyaApi(MemoryStore()).apply { serverUrl = server.url("/").toString() }
        return MailStore(api, MessageCache(dir), fetchAhead = { wifi }).also { stores += it }
    }

    @Test
    fun `a message opened once opens again with Dakiya out of reach, and says so`() = runBlocking {
        assertEquals("Body of e1", store().message("e1").email.text)
        assertFalse(store().offline("e1"))
        server.shutdown()

        // A new start of the app, with nothing in memory and the server gone.
        val later = store()
        val again = later.message("e1")
        assertEquals("Subject e1", again.email.subject)
        assertTrue(later.offline("e1"))
        try {
            later.message("never-opened")
            fail("a message never kept cannot be shown offline")
        } catch (_: UnreachableException) {
        }
    }

    @Test
    fun `the newest are kept ahead on Wi-Fi only, a message removed on the server goes, and signing out forgets them all`() = runBlocking {
        store(wifi = false).keepForOffline(listOf("a", "b"))
        Thread.sleep(200)
        assertTrue(fetched.isEmpty())

        val mail = store()
        mail.keepForOffline(listOf("a", "b", "c"))
        waitFor { MessageCache(dir).let { it.has("a") && it.has("b") && it.has("c") } }

        MessageCache(dir).write("gone", store().message("a").copy())
        assertTrue(MessageCache(dir).has("gone"))
        try {
            store().message("gone")
        } catch (_: Exception) {
        }
        assertFalse(MessageCache(dir).has("gone"))

        mail.clear()
        assertFalse(MessageCache(dir).has("a"))
    }

    @Test
    fun `reading offline turned off keeps nothing`() = runBlocking {
        val api = DakiyaApi(MemoryStore()).apply { serverUrl = server.url("/").toString() }
        val off = MailStore(api, MessageCache(dir), fetchAhead = { false }, keeping = { false }).also { stores += it }
        off.message("e9")
        assertFalse(MessageCache(dir).has("e9"))
    }

    @Test
    fun `the space chosen is kept to, the least recently read going first with their attachments`() = runBlocking {
        // Room for two messages, not for a third with its attachment.
        val small = MessageCache(dir) { 1_400L }
        val message = store().message("m1")
        small.write("m1", message)
        small.keepAttachment("m1", "a/b:c.pdf") { it.writeBytes(ByteArray(1_000)) }
        assertEquals(1_000L, small.attachment("m1", "a/b:c.pdf")!!.length())
        // File times may only count whole seconds.
        Thread.sleep(1_100)
        small.write("m2", message)
        Thread.sleep(1_100)
        small.write("m3", message)
        val (count, bytes) = small.usage()
        assertTrue("$bytes bytes kept", bytes <= 1_400L)
        // The newest stay; m1, read least recently, went with its attachment.
        assertTrue(small.has("m3"))
        assertFalse(small.has("m1"))
        assertFalse(small.attachment("m1", "a/b:c.pdf")!!.exists())
        assertTrue(count >= 1)
        assertTrue(MessageCache(dir) { 10_000L }.nearlyFull().not())
    }
}
