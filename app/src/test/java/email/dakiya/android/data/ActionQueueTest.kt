package email.dakiya.android.data

import kotlinx.coroutines.runBlocking
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.MemoryStore
import email.dakiya.android.api.MoveTarget
import email.dakiya.android.api.SendRequest
import email.dakiya.android.api.allows
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList

/** Archiving, marking and sending while Dakiya is out of reach: kept on the phone, in order, and made once it can be reached. */
class ActionQueueTest {
    private lateinit var server: MockWebServer
    private lateinit var file: File
    private val made = CopyOnWriteArrayList<String>()
    private val madeAs = CopyOnWriteArrayList<String>()
    private val refusedWhy = CopyOnWriteArrayList<String>()
    private val heldWhy = CopyOnWriteArrayList<String>()
    /** How the stand-in server answers: "up", "down" (the connection drops, as when Dakiya cannot be reached) or "failing". */
    @Volatile private var mode = "up"
    private var woken = 0

    @Before
    fun start() {
        file = File(Files.createTempDirectory("queue").toFile(), "waiting.json")
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (mode == "down") return MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
                if (mode == "failing") return MockResponse().setResponseCode(503)
                val path = request.path!!
                // A person whose sign-in is no longer on the phone.
                if (request.getHeader("x-dakiya-as") == "signed-out") return MockResponse().setResponseCode(401).setBody("""{"error":"not_signed_in","message":"Sign in to continue."}""")
                request.getHeader("x-dakiya-as")?.let { madeAs += it }
                // A message the mail server itself refuses, each time it is asked.
                if (path == "/api/send" && request.body.peek().readUtf8().contains("refuse-me")) return MockResponse().setResponseCode(502).setBody("""{"error":"send_failed","message":"The mail server refused the message: too big"}""")
                if (path.contains("/gone/")) return MockResponse().setResponseCode(404).setBody("""{"error":"not_found","message":"Message not found."}""")
                // A reply whose team conversation changed while it waited.
                if (path == "/api/send" && request.body.peek().readUtf8().contains("\"seen\"")) {
                    made += "${request.method} $path ${request.body.readUtf8()}"
                    return MockResponse().setResponseCode(409).setBody("""{"error":"conversation_changed","message":"Since you started this reply, sam replied.","changes":[{"kind":"reply","at":"2026-10-23T10:01:00Z","who":"sam@acme.example"}],"asOf":"2026-10-23T10:02:00.000001Z"}""")
                }
                made += "${request.method} $path ${request.body.readUtf8()}"
                // A draft saved comes back as the server keeps it.
                if (request.method == "PUT" && path.startsWith("/api/drafts/")) return MockResponse().setBody("""{"draft":{"id":"${path.substringAfterLast('/')}"}}""")
                if (path == "/api/emails/later" || path == "/api/emails/snooze") return MockResponse().setBody("""{"done":1}""")
                if (path == "/api/emails/bulk") return MockResponse().setBody("""{"done":1,"skipped":0}""")
                return MockResponse().setResponseCode(204)
            }
        }
        server.start()
    }

    @After
    fun stop() {
        runCatching { server.shutdown() }
        file.parentFile?.deleteRecursively()
    }

    private fun queue(owner: String? = "u1") = ActionQueue(
        DakiyaApi(MemoryStore()).apply { serverUrl = server.url("/").toString() }, file, owner = { owner },
        wake = { woken += 1 }, refused = { _, why -> refusedWhy += why }, held = { _, why -> heldWhy += why },
    )

    @Test
    fun `tagging waits on the phone while out of reach, and is made in its turn`() = runBlocking {
        mode = "down"
        val q = queue()
        assertFalse(q.tag(listOf("e1", "e2"), add = listOf("work")))
        assertFalse(q.move("e3", MoveTarget.Archive))
        assertFalse(q.tag(listOf("e1"), remove = listOf("work")))
        // Tags are not drafts: each is made, in order, not merged.
        assertEquals(3, q.waiting.value.size)
        mode = "up"
        assertTrue(q.flush())
        assertEquals(3, made.size)
        assertTrue(made[0], made[0].startsWith("POST /api/emails/bulk") && made[0].contains("\"add\":[\"work\"]") && made[0].contains("\"e2\""))
        assertTrue(made[1].startsWith("POST /api/emails/e3/move"))
        assertTrue(made[2].contains("\"remove\":[\"work\"]"))
    }

    @Test
    fun `snoozing and reply later wait on the phone while out of reach, a snoozed message stays out of lists, and both are made in turn`() = runBlocking {
        mode = "down"
        val q = queue()
        assertFalse(q.snooze(listOf("e1"), "2026-10-22T15:00:00Z"))
        assertFalse(q.replyLater(listOf("e2"), true))
        assertFalse(q.snooze(listOf("e3"), null))
        // Snoozed away is gone from lists meanwhile; brought back is not.
        assertEquals(setOf("e1"), q.movedAway())
        mode = "up"
        assertTrue(q.flush())
        assertEquals(3, made.size)
        assertTrue(made[0], made[0].startsWith("POST /api/emails/snooze") && made[0].contains("\"until\":\"2026-10-22T15:00:00Z\""))
        assertTrue(made[1], made[1].startsWith("POST /api/emails/later") && made[1].contains("\"later\":true"))
        assertTrue(made[2], made[2].contains("\"until\":null"))
        assertEquals(emptySet<String>(), q.movedAway())
    }

    @Test
    fun `a message snoozed and brought back while out of reach shows again, and both are made`() = runBlocking {
        mode = "down"
        val q = queue()
        assertFalse(q.snooze(listOf("e1", "e2"), "2026-10-22T15:00:00Z"))
        assertFalse(q.snooze(listOf("e1"), null))
        assertEquals(setOf("e2"), q.movedAway())
        mode = "up"
        assertTrue(q.flush())
        assertEquals(2, made.size)
        assertTrue(made[1], made[1].contains("\"until\":null"))
    }

    @Test
    fun `snoozes and reply later waiting on the phone outlast the app being closed`() = runBlocking {
        mode = "down"
        assertFalse(queue().snooze(listOf("e1"), "2026-10-22T15:00:00Z"))
        assertFalse(queue().replyLater(listOf("e2"), false))
        // Read back from the file, as when the app starts again.
        val again = queue()
        assertEquals(setOf("e1"), again.movedAway())
        mode = "up"
        assertTrue(again.flush())
        assertEquals(2, made.size)
        assertTrue(made[0], made[0].startsWith("POST /api/emails/snooze") && made[0].contains("\"e1\""))
        assertTrue(made[1], made[1].startsWith("POST /api/emails/later") && made[1].contains("\"later\":false"))
        assertFalse(file.exists())
    }

    @Test
    fun `a draft saved again while out of reach is saved once, newest, in its place, and a discard follows it`() = runBlocking {
        mode = "down"
        val q = queue()
        assertFalse(q.saveDraft("d1", email.dakiya.android.api.DraftInput(subject = "Plans", text = "Hi")))
        assertFalse(q.move("e1", MoveTarget.Archive))
        assertFalse(q.saveDraft("d1", email.dakiya.android.api.DraftInput(subject = "Plans", text = "Hi Sam, Friday?")))
        assertFalse(q.saveDraft("d2", email.dakiya.android.api.DraftInput(text = "Another")))
        // The newest of each, the first still before the move it came before.
        assertEquals(listOf("draft d1", "move e1", "draft d2"), q.waiting.value.map {
            when (it) { is WaitingAction.SaveDraft -> "draft ${it.id}"; is WaitingAction.Move -> "move ${it.emailId}"; else -> it.toString() }
        })
        assertEquals("Hi Sam, Friday?", q.waitingDraft("d1")!!.text)
        assertEquals(listOf("d1", "d2"), q.waitingDrafts().map { it.id })
        assertFalse(q.deleteDraft("d2"))

        mode = "up"
        assertTrue(q.flush())
        assertEquals(4, made.size)
        assertTrue(made[0].startsWith("PUT /api/drafts/d1") && made[0].contains("Hi Sam, Friday?"))
        assertTrue(made[1].startsWith("POST /api/emails/e1/move"))
        assertTrue(made[2].startsWith("PUT /api/drafts/d2"))
        assertTrue(made[3].startsWith("DELETE /api/drafts/d2"))
        assertTrue(q.waitingDrafts().isEmpty())
    }

    @Test
    fun `done at once when Dakiya can be reached`() = runBlocking {
        val q = queue()
        assertTrue(q.move("e1", MoveTarget.Archive))
        assertTrue(q.waiting.value.isEmpty())
        assertEquals(1, made.size)
        assertFalse(file.exists())
    }

    @Test
    fun `kept on the phone while out of reach, in order, and made once it can be reached`() = runBlocking {
        mode = "down"
        val q = queue()
        assertFalse(q.move("e1", MoveTarget.Trash))
        assertFalse(q.setFlags("e2", unread = false))
        assertEquals(2, woken)
        assertEquals(setOf("e1"), q.movedAway())

        // The app closed and opened again: still waiting. Reached again, but with something waiting, a new action waits behind it.
        mode = "up"
        val later = queue()
        assertEquals(2, later.waiting.value.size)
        assertFalse(later.send(SendRequest(identityId = "i1", to = listOf("a@example.com"), subject = "Hi", text = "Written offline")))
        assertTrue(made.isEmpty())

        assertTrue(later.flush())
        assertEquals(3, made.size)
        assertTrue(made[0].startsWith("POST /api/emails/e1/move") && made[0].contains("trash"))
        assertTrue(made[1].startsWith("POST /api/emails/e2/flags"))
        assertTrue(made[2].startsWith("POST /api/send") && made[2].contains("Written offline"))
        assertTrue(later.waiting.value.isEmpty())
        assertFalse(file.exists())
    }

    @Test
    fun `a failing server keeps them waiting, a refusal is dropped and told, and another person's are never made`() = runBlocking {
        mode = "down"
        val q = queue()
        q.move("gone", MoveTarget.Archive)
        q.setFlags("e3", flagged = true)
        mode = "failing"
        assertFalse(q.flush())
        assertEquals(2, q.waiting.value.size)

        mode = "up"
        assertTrue(q.flush())
        assertEquals(listOf("Message not found."), refusedWhy)
        assertEquals(1, made.size)

        mode = "down"
        q.move("e4", MoveTarget.Archive)
        mode = "up"
        // The app shows someone else since: made as its own person, still signed in on the phone.
        assertTrue(queue(owner = "u2").flush())
        assertEquals(2, made.size)
        assertEquals("u1", madeAs.last())

        // One whose sign-in has left the phone: dropped, never made as anyone else.
        mode = "down"
        queue(owner = "signed-out").move("e5", MoveTarget.Archive)
        mode = "up"
        assertTrue(queue(owner = "u2").flush())
        assertEquals(2, made.size)
        assertTrue(queue().waiting.value.isEmpty())
    }

    @Test
    fun `a reply sent offline whose team conversation changed meanwhile is kept as a draft and told, not lost`() = runBlocking {
        mode = "down"
        val q = queue()
        val reply = SendRequest(identityId = "i1", to = listOf("customer@shop.example"), subject = "Re: Parcel", text = "On its way.", inReplyTo = "e1", draftId = "d7", seen = "2026-10-23T10:00:00.000001Z")
        assertFalse(q.send(reply))
        mode = "up"
        assertTrue(q.flush())
        assertEquals(listOf("Since you started this reply, sam replied."), heldWhy)
        assertEquals(emptyList<String>(), refusedWhy)
        assertTrue(made[0].startsWith("POST /api/send"))
        // Back in Drafts as it was written, where the writer can look again and send it.
        assertTrue(made[1], made[1].startsWith("PUT /api/drafts/d7") && made[1].contains("On its way.") && made[1].contains("\"inReplyTo\":\"e1\""))
    }

    @Test
    fun `a role allows an area at a level, and not knowing counts as allowed`() {
        val assistant = mapOf("mail" to "edit", "mail_send" to "none")
        assertTrue(allows(assistant, "mail", "view"))
        assertFalse(allows(assistant, "mail_send"))
        assertFalse(allows(assistant, "mail_delete"))
        assertTrue(allows(emptyMap(), "mail_delete"))
    }

    @Test
    fun `a message the mail server refuses goes to its writer's Drafts and does not hold up what is behind it`() = runBlocking {
        mode = "down"
        val q = queue(owner = "u1")
        assertFalse(q.send(SendRequest(identityId = "i1", to = listOf("a@example.com"), subject = "refuse-me", text = "Words")))
        assertFalse(q.move("e1", MoveTarget.Archive))
        mode = "up"
        assertTrue(q.flush())
        assertEquals(listOf("The mail server refused the message: too big"), refusedWhy.toList())
        assertTrue(made[0], made[0].startsWith("PUT /api/drafts/") && made[0].contains("Words"))
        assertTrue(made[1], made[1].startsWith("POST /api/emails/e1/move"))
        assertTrue(madeAs.all { it == "u1" })
        assertEquals(0, q.waiting.value.size)
    }
}
