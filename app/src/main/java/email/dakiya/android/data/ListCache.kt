package email.dakiya.android.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import email.dakiya.android.api.EmailListResponse
import java.io.File
import java.security.MessageDigest

/**
 * The first page of each list as last loaded, kept on the phone so the app opens to mail at once and refreshes it
 * quietly, instead of a spinner. Only the newest page; it is replaced on every load.
 */
open class ListCache(private val dir: File?) {
    constructor(context: Context) : this(File(context.filesDir, "lists").apply { mkdirs() })

    private val json = Json { ignoreUnknownKeys = true }

    private fun file(key: String): File? {
        val name = MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
        return dir?.let { File(it, "$name.json") }
    }

    open suspend fun read(key: String): EmailListResponse? = withContext(Dispatchers.IO) {
        runCatching { file(key)?.takeIf { it.exists() }?.readText()?.let { json.decodeFromString<EmailListResponse>(it) } }.getOrNull()
    }

    open suspend fun write(key: String, page: EmailListResponse) {
        withContext(Dispatchers.IO) {
            runCatching {
                val target = file(key) ?: return@runCatching
                val temp = File(target.path + ".tmp")
                temp.writeText(json.encodeToString(EmailListResponse.serializer(), page))
                temp.renameTo(target)
            }
        }
    }

    /** Signing out forgets every list. */
    fun clear() {
        dir?.listFiles()?.forEach { it.delete() }
    }
}
