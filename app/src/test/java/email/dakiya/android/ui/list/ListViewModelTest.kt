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
import email.dakiya.android.api.MoveTarget
import email.dakiya.android.data.MailStore
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import email.dakiya.android.api.EmailAddress
import email.dakiya.android.api.EmailDetail
import email.dakiya.android.api.EmailDetailResponse
import email.dakiya.android.api.EmailListResponse
import email.dakiya.android.api.EmailSummary
import email.dakiya.android.data.ActionQueue
import email.dakiya.android.data.ListCache
import email.dakiya.android.data.MessageCache

/** Archive and delete with Undo: nothing reaches the server until the Undo bar has gone. */
@OptIn(ExperimentalCoroutinesApi::class)
class ListViewModelTest {
    private lateinit var server: MockWebServer
    private val moves = CopyOnWriteArrayList<String>()
    private val lists = java.util.concurrent.atomic.AtomicInteger()
    private var listDelay = 0L
    private var olderDelay = 0L
    private val requests = CopyOnWriteArrayList<okhttp3.HttpUrl>()
    /** Bodies of the tag changes asked for, and whether the server turns them down. */
    private val tagged = CopyOnWriteArrayList<String>()
    @Volatile private var refuseTags = false
    /** Snoozes and reply-later changes asked for, with their bodies. */
    private val piles = CopyOnWriteArrayList<String>()
    @Volatile private var refusePiles = false
    /** Whether searches, and changes to mail, find Dakiya out of reach. */
    @Volatile private var offline = false

    private fun row(id: String, at: String) =
        """{"id":"$id","accountId":"a1","mailboxId":"m1","from":[{"address":"x@example.com"}],"subject":"S $id","receivedAt":"$at"}"""

    @Before
    fun start() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                offline && (request.requestUrl?.queryParameter("q") != null || request.method != "GET") -> MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.DISCONNECT_AFTER_REQUEST)
                request.requestUrl?.queryParameter("before") != null -> {
                    requests += request.requestUrl!!
                    MockResponse().setHeader("content-type", "application/json").setBodyDelay(olderDelay, java.util.concurrent.TimeUnit.MILLISECONDS)
                        .setBody("""{"emails":[${row("older-account-a1", "2026-10-12T08:00:00Z")}]}""")
                }
                // Like the gateway, a moved message is no longer in the list.
                request.path!!.startsWith("/api/emails?") -> { requests += request.requestUrl!!; lists.incrementAndGet(); MockResponse().setHeader("content-type", "application/json").setBodyDelay(listDelay, java.util.concurrent.TimeUnit.MILLISECONDS)
                    .setBody("""{"emails":[${listOf("e1" to "10", "e2" to "09", "e3" to "08").filter { (id) -> moves.none { it.startsWith("/api/emails/$id/") } }.joinToString(",") { (id, h) -> row(id, "2026-10-13T$h:00:00Z") }}],"nextBefore":"2026-10-13T08:00:00Z"}""") }
                request.path == "/api/emails/bulk" -> {
                    tagged += request.body.readUtf8()
                    if (refuseTags) MockResponse().setResponseCode(502).setHeader("content-type", "application/json").setBody("""{"error":"mail_server_failed","message":"The mail server could not be changed."}""")
                    else MockResponse().setHeader("content-type", "application/json").setBody("""{"done":2,"skipped":0}""")
                }
                request.path == "/api/emails/snooze" || request.path == "/api/emails/later" -> {
                    piles += request.path + " " + request.body.readUtf8()
                    if (refusePiles) MockResponse().setResponseCode(400).setHeader("content-type", "application/json").setBody("""{"error":"bad_request","message":"Choose a time in the future."}""")
                    else MockResponse().setHeader("content-type", "application/json").setBody("""{"done":2}""")
                }
                request.path!!.endsWith("/move") -> { moves += request.path!! + " " + request.body.readUtf8(); MockResponse().setResponseCode(204) }
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()
    }

    /** Everything a test made that runs on: ended before the next test sets its own main dispatcher. */
    private val owners = androidx.lifecycle.ViewModelStore()
    private val stores = CopyOnWriteArrayList<MailStore>()
    private var made = 0

    @After
    fun stop() {
        owners.clear()
        stores.forEach { it.close() }
        runCatching { server.shutdown() }
        Dispatchers.resetMain()
    }

    /** A list as the app makes one, ended with the test. */
    private fun listModel(api: DakiyaApi, mail: MailStore, cache: ListCache? = null): ListViewModel {
        stores += mail
        val factory = object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T = ListViewModel(api, mail, cache) as T
        }
        return androidx.lifecycle.ViewModelProvider(owners, factory)["list-${made++}", ListViewModel::class.java]
    }

    private fun model(): ListViewModel {
        val api = DakiyaApi(MemoryStore()).apply { serverUrl = server.url("/").toString() }
        return listModel(api, MailStore(api))
    }

    private fun waitFor(check: () -> Boolean) = runBlocking { withTimeout(5_000) { while (!check()) kotlinx.coroutines.delay(10) } }

    @Test
    fun `with Dakiya out of reach, mail as last loaded shows with a bar above it, not an error in its place`() {
        val dir = java.nio.file.Files.createTempDirectory("lists").toFile()
        try {
            val cache = ListCache(dir)
            runBlocking { cache.write("view:inbox", EmailListResponse(emails = listOf(kotlinx.serialization.json.Json.decodeFromString(row("kept", "2026-10-13T07:00:00Z"))))) }
            server.shutdown()
            val api = DakiyaApi(MemoryStore()).apply { serverUrl = server.url("/").toString() }
            val vm = listModel(api, MailStore(api), cache)
            vm.show(Place.View("inbox", null))
            waitFor { !vm.state.value.loading && vm.state.value.stale != null }
            assertEquals(listOf("kept"), vm.state.value.emails.map { it.id })
            assertEquals(null, vm.state.value.error)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `chosen rows are snoozed out of the list at once, and the Snoozed list brings them back`() {
        val vm = model()
        vm.show(Place.View("inbox", null))
        waitFor { vm.state.value.emails.size == 3 }
        val (first, second) = vm.state.value.emails
        vm.toggleSelected(first)
        vm.toggleSelected(second)
        vm.snoozeSelected("2026-10-22T15:00:00Z", "Thu, Oct 22, 8:00 AM")
        assertEquals(emptySet<String>(), vm.state.value.selected)
        assertEquals(listOf("e3"), vm.state.value.emails.map { it.id })
        waitFor { piles.size == 1 }
        assertTrue(piles[0], piles[0].startsWith("/api/emails/snooze") && piles[0].contains("\"until\":\"2026-10-22T15:00:00Z\"") && piles[0].contains("\"e1\"") && piles[0].contains("\"e2\""))
        waitFor { vm.state.value.notice != null }
        assertEquals("Snoozed 2 until Thu, Oct 22, 8:00 AM", vm.state.value.notice)

        // Unsnoozing sends no time at all, said as null.
        vm.toggleSelected(vm.state.value.emails.first())
        vm.snoozeSelected(null)
        waitFor { piles.size == 2 }
        assertTrue(piles[1], piles[1].contains("\"until\":null"))
    }

    @Test
    fun `unsnoozed in the Snoozed list they leave it, and a snooze turned down puts the rows back`() {
        val vm = model()
        vm.show(Place.View("snoozed", null))
        waitFor { vm.state.value.emails.size == 3 }
        assertTrue(requests.any { it.queryParameter("view") == "snoozed" })
        vm.toggleSelected(vm.state.value.emails.first())
        vm.snoozeSelected(null)
        assertEquals(listOf("e2", "e3"), vm.state.value.emails.map { it.id })
        waitFor { vm.state.value.notice == "Brought back 1" }

        vm.show(Place.View("inbox", null))
        waitFor { vm.state.value.emails.size == 3 }
        refusePiles = true
        val loads = lists.get()
        vm.toggleSelected(vm.state.value.emails.first())
        vm.snoozeSelected("2026-10-22T15:00:00Z", "Thu, Oct 22, 8:00 AM")
        assertEquals(2, vm.state.value.emails.size)
        waitFor { vm.state.value.notice == "Choose a time in the future." && lists.get() > loads }
        waitFor { vm.state.value.emails.size == 3 }
    }

    @Test
    fun `reply later marks rows at once, and taken off in its own list they leave it`() {
        val vm = model()
        vm.show(Place.View("inbox", null))
        waitFor { vm.state.value.emails.size == 3 }
        val first = vm.state.value.emails.first()
        vm.toggleLater(first)
        assertTrue(vm.state.value.emails.first().replyLater)
        assertEquals(3, vm.state.value.emails.size)
        waitFor { piles.size == 1 }
        assertTrue(piles[0], piles[0].startsWith("/api/emails/later") && piles[0].contains("\"later\":true"))

        vm.show(Place.View("later", null))
        waitFor { vm.state.value.emails.size == 3 }
        vm.toggleLater(vm.state.value.emails.first().copy(replyLater = true))
        assertEquals(2, vm.state.value.emails.size)
        waitFor { piles.size == 2 }
        assertTrue(piles[1], piles[1].contains("\"later\":false"))
        assertTrue(requests.any { it.queryParameter("view") == "later" })
    }

    @Test
    fun `several chosen are moved together, out of the list at once, and choosing ends`() {
        val vm = model()
        vm.show(Place.View("inbox", null))
        waitFor { vm.state.value.emails.size == 3 }
        val (first, second) = vm.state.value.emails
        vm.toggleSelected(first)
        vm.toggleSelected(second)
        assertEquals(setOf(first.id, second.id), vm.state.value.selected)
        vm.toggleSelected(second)
        assertEquals(setOf(first.id), vm.state.value.selected)
        vm.selectAll()
        assertEquals(3, vm.state.value.selected.size)
        vm.clearSelection()
        vm.toggleSelected(first)
        vm.toggleSelected(second)

        vm.moveSelected(MoveTarget.Archive)
        assertEquals(emptySet<String>(), vm.state.value.selected)
        assertEquals(listOf("e3"), vm.state.value.emails.map { it.id })
        waitFor { moves.size == 2 }
        assertTrue(moves.all { it.contains("archive") })
        assertEquals(setOf("e1", "e2"), moves.map { it.removePrefix("/api/emails/").substringBefore('/') }.toSet())
    }

    @Test
    fun `a search with no connection looks through the mail kept on the phone, says so, and its results can be acted on`() {
        val dir = java.nio.file.Files.createTempDirectory("kept").toFile()
        try {
            val kept = MessageCache(java.io.File(dir, "messages").apply { mkdirs() })
            runBlocking {
                kept.write("k1", EmailDetailResponse(EmailDetail(id = "k1", accountId = "a1", mailboxId = "m1",
                    from = listOf(EmailAddress("Maya", "maya@example.com")), subject = "Floor plan", receivedAt = "2026-10-12T10:00:00Z", text = "The invoice is attached")))
            }
            val api = DakiyaApi(MemoryStore()).apply { serverUrl = server.url("/").toString() }
            val vm = listModel(api, MailStore(api, kept = kept, actions = ActionQueue(api, null, owner = { "u1" })))
            offline = true
            vm.show(Place.Inbox, "invoice")
            waitFor { !vm.state.value.loading }
            assertEquals(listOf("k1"), vm.state.value.emails.map { it.id })
            assertEquals(OFFLINE_SEARCH, vm.state.value.stale)
            assertNull(vm.state.value.error)
            // Archived from the results: out of the list at once, and waiting on the phone for Dakiya.
            vm.toggleSelected(vm.state.value.emails.first())
            vm.moveSelected(MoveTarget.Archive)
            assertEquals(emptyList<String>(), vm.state.value.emails.map { it.id })
            waitFor { vm.state.value.notice == WAITING }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `chosen rows are tagged at once and stay chosen, and come back as they were if the server refuses`() {
        val vm = model()
        vm.show(Place.View("inbox", null))
        waitFor { vm.state.value.emails.size == 3 }
        val (first, second) = vm.state.value.emails
        vm.toggleSelected(first)
        vm.toggleSelected(second)

        vm.tagSelected(listOf("work", "receipts"), emptyList())
        assertEquals(listOf(listOf("receipts", "work"), listOf("receipts", "work"), emptyList()), vm.state.value.emails.map { it.tags })
        assertEquals(setOf(first.id, second.id), vm.state.value.selected)
        waitFor { tagged.size == 1 }
        assertTrue(tagged[0].contains("\"ids\":[\"e1\",\"e2\"]"))
        assertTrue(tagged[0].contains("\"add\":[\"work\",\"receipts\"]"))

        // Turned down: said, and the list loaded again shows the mail as the server has it.
        refuseTags = true
        val loads = lists.get()
        vm.tagSelected(emptyList(), listOf("work"))
        waitFor { vm.state.value.notice != null && lists.get() > loads }
        assertEquals("The mail server could not be changed.", vm.state.value.notice)
        waitFor { vm.state.value.emails.all { it.tags.isEmpty() } }
    }

    @Test
    fun `a tag's list asks for that tag, and loads again when its tag is taken off chosen rows`() {
        val vm = model()
        vm.show(Place.Tagged("work"))
        waitFor { vm.state.value.emails.size == 3 }
        assertEquals("tag", requests.last().queryParameter("view"))
        assertEquals("work", requests.last().queryParameter("tag"))
        vm.toggleSelected(vm.state.value.emails.first())
        // Another tag taken off: the rows stay in this list, so nothing is loaded.
        val loads = lists.get()
        vm.tagSelected(emptyList(), listOf("other"))
        waitFor { tagged.size == 1 }
        assertEquals(loads, lists.get())
        vm.tagSelected(emptyList(), listOf("work"))
        waitFor { lists.get() > loads }
    }

    @Test
    fun `account views and search stay scoped and switching to all accounts clears the scope`() {
        val vm = model()
        vm.show(Place.View("inbox", "a1"))
        waitFor { vm.state.value.emails.size == 3 }
        assertEquals("a1", requests.last().queryParameter("accountId"))
        vm.show(Place.View("starred", "a2"), "receipt")
        waitFor { !vm.state.value.loading }
        assertEquals("a2", requests.last().queryParameter("accountId"))
        assertEquals("receipt", requests.last().queryParameter("q"))
        assertEquals("starred", requests.last().queryParameter("view"))
        vm.show(Place.Inbox)
        waitFor { !vm.state.value.loading }
        assertNull(requests.last().queryParameter("accountId"))
        assertNull(requests.last().queryParameter("q"))
    }

    @Test
    fun `account inboxes never reuse another account or combined inbox cache`() {
        val readKeys = CopyOnWriteArrayList<String>()
        val writtenKeys = CopyOnWriteArrayList<String>()
        val cache = object : ListCache(null) {
            override suspend fun read(key: String): EmailListResponse? { readKeys += key; return null }
            override suspend fun write(key: String, page: EmailListResponse) { writtenKeys += key }
        }
        val api = DakiyaApi(MemoryStore()).apply { serverUrl = server.url("/").toString() }
        val vm = listModel(api, MailStore(api), cache)
        for (p in listOf(Place.Inbox, Place.View("inbox", "a1"), Place.View("inbox", "a2"))) {
            vm.show(p)
            waitFor { writtenKeys.size == readKeys.size && !vm.state.value.loading }
        }
        assertEquals(listOf("view:inbox", "view:inbox:a1", "view:inbox:a2"), readKeys)
        assertEquals(readKeys, writtenKeys)
    }

    @Test
    fun `older mail arriving after an account switch never enters the new account list`() {
        val vm = model()
        vm.show(Place.View("inbox", "a1"))
        waitFor { !vm.state.value.loading }
        olderDelay = 400
        vm.loadMore()
        waitFor { requests.any { it.queryParameter("before") != null } }
        vm.show(Place.View("inbox", "a2"))
        waitFor { !vm.state.value.loading }
        Thread.sleep(700)
        assertEquals(listOf("e1", "e2", "e3"), vm.state.value.emails.map { it.id })
        assertEquals(false, vm.state.value.loadingMore)
    }

    @Test
    fun `an undone archive never reaches the server and the row comes back where it was`() {
        val vm = model()
        vm.show(Place.Inbox)
        waitFor { vm.state.value.emails.size == 3 }
        val middle = vm.state.value.emails[1]

        vm.move(middle, MoveTarget.Archive)
        assertEquals(listOf("e1", "e3"), vm.state.value.emails.map { it.id })
        val pending = vm.state.value.pending!!
        assertEquals("Archived", pending.label)

        vm.undo(pending)
        assertEquals(listOf("e1", "e2", "e3"), vm.state.value.emails.map { it.id })
        assertNull(vm.state.value.pending)
        // A late commit of the undone move does nothing.
        vm.commit(pending)
        Thread.sleep(300)
        assertTrue(moves.isEmpty())
    }

    @Test
    fun `a move waiting for its Undo bar is made when the list goes to another folder`() {
        val vm = model()
        vm.show(Place.Inbox)
        waitFor { vm.state.value.emails.size == 3 }
        vm.move(vm.state.value.emails[0], MoveTarget.Trash)
        vm.show(Place.View("inbox", "a2"))
        waitFor { moves.size == 1 }
        assertEquals("/api/emails/e1/move {\"to\":\"trash\"}", moves[0])
    }

    @Test
    fun `a move is sent once its bar goes, and a second swipe sends the first`() {
        val vm = model()
        vm.show(Place.Inbox)
        waitFor { vm.state.value.emails.size == 3 }
        val (first, second) = vm.state.value.emails

        vm.move(first, MoveTarget.Trash)
        vm.move(second, MoveTarget.Archive)
        waitFor { moves.size == 1 }
        assertEquals("/api/emails/e1/move {\"to\":\"trash\"}", moves[0])
        assertEquals("e2", vm.state.value.pending?.row?.id)

        vm.commit(vm.state.value.pending!!)
        waitFor { moves.size == 2 }
        assertEquals("/api/emails/e2/move {\"to\":\"archive\"}", moves[1])
        assertEquals(listOf("e3"), vm.state.value.emails.map { it.id })
    }

    @Test
    fun `changes reported while the list loads are loaded once after it, without cutting it off or showing an error`() {
        val vm = model()
        vm.show(Place.Inbox)
        // The first load finished, not only shown: a reload asked for while it still runs would join it, not follow it.
        waitFor { vm.state.value.emails.size == 3 && vm.loadingDone() }
        lists.set(0)
        listDelay = 300
        vm.reload(quiet = true)
        repeat(4) { vm.reload(quiet = true) }
        waitFor { lists.get() == 2 && vm.loadingDone() }
        Thread.sleep(500)
        assertEquals(2, lists.get())
        assertNull(vm.state.value.error)
        assertNull(vm.state.value.notice)
        assertEquals(3, vm.state.value.emails.size)
    }

    @Test
    fun `the list as last seen shows at once, then the newest replaces it and is kept`() {
        val kept = java.util.concurrent.ConcurrentHashMap<String, EmailListResponse>()
        kept["view:inbox"] = EmailListResponse(emails = listOf(
            EmailSummary(id = "old", accountId = "a1", mailboxId = "m1", receivedAt = "2026-10-12T10:00:00Z", subject = "Kept"),
        ))
        val cache = object : ListCache(null) {
            override suspend fun read(key: String) = kept[key]
            override suspend fun write(key: String, page: EmailListResponse) { kept[key] = page }
        }
        listDelay = 400
        val api = DakiyaApi(MemoryStore()).apply { serverUrl = server.url("/").toString() }
        val vm = listModel(api, MailStore(api), cache)
        vm.show(Place.Inbox)
        // Before the server has answered, the kept list is on screen and nothing spins.
        waitFor { vm.state.value.emails.map { it.id } == listOf("old") }
        assertEquals(false, vm.state.value.loading)
        waitFor { vm.state.value.emails.size == 3 }
        // Kept just after it is shown, not with it.
        waitFor { kept["view:inbox"]!!.emails.size == 3 }
        assertEquals(listOf("e1", "e2", "e3"), kept["view:inbox"]!!.emails.map { it.id })
    }
}
