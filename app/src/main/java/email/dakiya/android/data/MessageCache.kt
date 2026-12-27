package email.dakiya.android.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import email.dakiya.android.api.EmailDetailResponse
import java.io.File
import java.security.MessageDigest

/**
 * Messages kept on the phone, so they can be read without a connection: each one opened, the newest of a list
 * fetched ahead, and the days of every inbox chosen under Settings, Reading offline, with their attachments when
 * chosen. A message's content never changes, so a kept copy stays right; once they take more than the space
 * chosen ([maxBytes]), the least recently read go first, attachments with them.
 */
open class MessageCache(private val dir: File?, private val maxBytes: () -> Long = { DEFAULT_BYTES }) {
    constructor(context: Context, maxBytes: () -> Long) : this(File(context.filesDir, "messages").apply { mkdirs() }, maxBytes)

    private val json = Json { ignoreUnknownKeys = true }

    /** Attachments sit beside the messages, one folder per message. */
    private val filesDir: File? = dir?.let { File(it.parentFile, "message-files") }

    private fun name(id: String) = MessageDigest.getInstance("SHA-256").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)

    private fun file(id: String): File? = dir?.let { File(it, "${name(id)}.json") }

    /** Beside each message, what it is found by when searching offline (see OfflineSearch.kt). */
    private fun entryFile(id: String): File? = dir?.let { File(it, "${name(id)}.idx") }
    private fun entryOf(message: File) = File(message.path.removeSuffix(".json") + ".idx")

    fun has(id: String): Boolean = file(id)?.exists() == true

    /** Where an attachment of a kept message is kept, whether or not it is there yet. */
    fun attachment(emailId: String, filename: String): File? {
        val safe = safeFileName(filename)
        return filesDir?.let { File(File(it, name(emailId)), safe) }
    }

    open suspend fun read(id: String): EmailDetailResponse? = withContext(Dispatchers.IO) {
        runCatching {
            val f = file(id)?.takeIf { it.exists() } ?: return@runCatching null
            // Read now: the oldest-read go first when room is needed.
            f.setLastModified(System.currentTimeMillis())
            json.decodeFromString<EmailDetailResponse>(f.readText())
        }.getOrNull()
    }

    open suspend fun write(id: String, message: EmailDetailResponse) {
        withContext(Dispatchers.IO) {
            runCatching {
                val target = file(id) ?: return@runCatching
                val text = json.encodeToString(EmailDetailResponse.serializer(), message)
                // One huge message is not worth pushing out a hundred others.
                if (text.length > MAX_ONE) return@runCatching
                val temp = File(target.path + ".tmp")
                temp.writeText(text)
                temp.renameTo(target)
                entryFile(id)?.writeText(json.encodeToString(SearchEntry.serializer(), searchEntry(message)))
                trim()
            }
        }
    }

    /** Keeps an attachment's bytes, then makes room if they took too much. */
    suspend fun keepAttachment(emailId: String, filename: String, write: (File) -> Unit) {
        withContext(Dispatchers.IO) {
            val target = attachment(emailId, filename) ?: return@withContext
            target.parentFile?.mkdirs()
            val temp = File(target.path + ".tmp")
            runCatching { write(temp); temp.renameTo(target) }.onFailure { temp.delete() }
            trim()
        }
    }

    open suspend fun remove(id: String) {
        withContext(Dispatchers.IO) {
            file(id)?.delete()
            entryFile(id)?.delete()
            filesDir?.let { File(it, name(id)).deleteRecursively() }
        }
    }

    /** How many messages are kept and how much space they and their attachments take. */
    suspend fun usage(): Pair<Int, Long> = withContext(Dispatchers.IO) {
        val messages = dir?.listFiles { f -> f.name.endsWith(".json") } ?: emptyArray()
        messages.size to (messages.sumOf { it.length() } + (filesDir?.walkBottomUp()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L))
    }

    /** Whether nearly all the space chosen is taken, so fetching more would only push out what was just kept. */
    suspend fun nearlyFull(): Boolean = usage().second > maxBytes() * 95 / 100

    private fun trim() {
        val messages = dir?.listFiles { f -> f.name.endsWith(".json") }?.sortedByDescending { it.lastModified() } ?: return
        val limit = maxBytes()
        var bytes = 0L
        for (f in messages) {
            val files = filesDir?.let { File(it, f.name.removeSuffix(".json")) }
            bytes += f.length() + (files?.walkBottomUp()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L)
            if (bytes > limit) {
                f.delete()
                entryOf(f).delete()
                files?.deleteRecursively()
            }
        }
    }

    /**
     * The kept messages a search matches, newest first, at most [limit], within one account when [accountId] is given.
     * Only the small entries are read; a message kept before entries were made gets one now, once.
     */
    open suspend fun search(query: OfflineQuery, accountId: String? = null, limit: Int = 200, tagKeyword: (String) -> String = { it }): List<email.dakiya.android.api.EmailSummary> =
        withContext(Dispatchers.IO) {
            if (query.isEmpty) return@withContext emptyList()
            val messages = dir?.listFiles { f -> f.name.endsWith(".json") } ?: return@withContext emptyList()
            messages.mapNotNull { message ->
                runCatching {
                    val entryFile = entryOf(message)
                    val entry = if (entryFile.exists()) json.decodeFromString(SearchEntry.serializer(), entryFile.readText())
                    else searchEntry(json.decodeFromString<EmailDetailResponse>(message.readText())).also { entryFile.writeText(json.encodeToString(SearchEntry.serializer(), it)) }
                    entry.takeIf { (accountId == null || it.summary.accountId == accountId) && query.matches(it, tagKeyword) }?.summary
                }.getOrNull()
            }.sortedByDescending { it.receivedAt }.take(limit)
        }

    /** Signing out, or Clear in Settings, forgets every message and attachment. */
    fun clear() {
        dir?.listFiles()?.forEach { it.delete() }
        filesDir?.deleteRecursively()
    }

    companion object {
        const val DEFAULT_BYTES = 250L * 1024 * 1024
        private const val MAX_ONE = 3 * 1024 * 1024
    }
}
