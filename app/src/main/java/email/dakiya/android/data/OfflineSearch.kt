package email.dakiya.android.data

import kotlinx.serialization.Serializable
import email.dakiya.android.api.EmailDetailResponse
import email.dakiya.android.api.EmailSummary

/**
 * Searching the mail kept on the phone, for when Dakiya cannot be reached. Each kept message has a small entry beside
 * it: its row as a list shows it, and the words it can be found by. The search reads only those.
 */

/** How much of a message's text is kept for finding it: enough for what people search for, not whole newsletters. */
private const val TEXT_KEPT = 8_000

/** A kept message as a search sees it: the row to show, and its words in lower case. */
@Serializable
data class SearchEntry(
    val summary: EmailSummary,
    val subject: String,
    val from: String,
    val to: String,
    /** The text, attachment names and preview. */
    val words: String,
)

/** A search as typed: words and quoted phrases, and the fields the server's search box also knows. */
data class OfflineQuery(
    val words: List<String> = emptyList(),
    val from: List<String> = emptyList(),
    val to: List<String> = emptyList(),
    val subject: List<String> = emptyList(),
    /** Tags by name (or keyword), as tag: and label: give them. */
    val tags: List<String> = emptyList(),
    val attachment: Boolean = false,
    val unread: Boolean? = null,
    val flagged: Boolean = false,
    val mentioned: Boolean = false,
)

/** Reads search text as the search box takes it: from:, to:, subject:, tag:/label:, has:attachment, is:unread/read/starred/flagged/mentioned, "phrases" and words. */
fun parseOfflineQuery(text: String): OfflineQuery {
    var q = OfflineQuery()
    for (token in Regex("(?:[a-zA-Z]+:)?\"[^\"]*\"|\\S+").findAll(text).map { it.value }) {
        val field = Regex("^(from|to|subject|tag|label|has|is):(.*)$", RegexOption.IGNORE_CASE).find(token)
        val value = (field?.groupValues?.get(2) ?: token).trim('"').trim().lowercase()
        if (value.isEmpty()) continue
        q = when (field?.groupValues?.get(1)?.lowercase()) {
            "from" -> q.copy(from = q.from + value)
            "to" -> q.copy(to = q.to + value)
            "subject" -> q.copy(subject = q.subject + value)
            "tag", "label" -> q.copy(tags = q.tags + value)
            "has" -> if (value.startsWith("attachment")) q.copy(attachment = true) else q.copy(words = q.words + token.lowercase())
            "is" -> when (value) {
                "unread" -> q.copy(unread = true)
                "read" -> q.copy(unread = false)
                "starred", "flagged" -> q.copy(flagged = true)
                "mentioned", "mentions", "mention" -> q.copy(mentioned = true)
                else -> q.copy(words = q.words + token.lowercase())
            }
            else -> q.copy(words = q.words + value)
        }
    }
    return q
}

/** Readable text from HTML, roughly: what a search needs, not what a reader sees. */
private fun roughText(html: String): String =
    html.replace(Regex("(?is)<(style|script|head)[^>]*>.*?</\\1>"), " ").replace(Regex("<[^>]+>"), " ")
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")

/** The entry a kept message is found by. */
fun searchEntry(message: EmailDetailResponse): SearchEntry {
    val e = message.email
    val text = (e.text?.takeIf { it.isNotBlank() } ?: e.html?.let(::roughText) ?: "").replace(Regex("\\s+"), " ").trim()
    val people = { list: List<email.dakiya.android.api.EmailAddress> -> list.joinToString(" ") { "${it.name.orEmpty()} ${it.address}" }.lowercase() }
    val row = message.thread.firstOrNull { it.id == e.id }
        ?: EmailSummary(
            id = e.id, accountId = e.accountId, mailboxId = e.mailboxId, from = e.from, to = e.to, subject = e.subject,
            preview = text.take(200), receivedAt = e.receivedAt, isUnread = e.isUnread, isFlagged = e.isFlagged,
            hasAttachment = e.attachments.any { !it.inline }, tags = e.tags,
        )
    return SearchEntry(
        summary = row.copy(conversation = null),
        subject = e.subject.lowercase(),
        from = people(e.from),
        to = people(e.to + e.cc),
        words = (text.take(TEXT_KEPT) + " " + e.attachments.joinToString(" ") { it.filename } + " " + row.preview).lowercase(),
    )
}

/** Whether a kept message matches. [tagKeyword] turns a tag's name into the keyword on the mail. */
fun OfflineQuery.matches(entry: SearchEntry, tagKeyword: (String) -> String): Boolean {
    val all = "${entry.subject} ${entry.from} ${entry.to} ${entry.words}"
    val row = entry.summary
    return words.all { it in all } &&
        from.all { it in entry.from } &&
        to.all { it in entry.to } &&
        subject.all { it in entry.subject } &&
        tags.all { tagKeyword(it) in row.tags } &&
        (!attachment || row.hasAttachment) &&
        (unread == null || row.isUnread == unread) &&
        (!flagged || row.isFlagged) &&
        (!mentioned || row.mentionsMe)
}

/** Whether the search asks for anything at all. */
val OfflineQuery.isEmpty: Boolean get() = words.isEmpty() && from.isEmpty() && to.isEmpty() && subject.isEmpty() && tags.isEmpty() && !attachment && unread == null && !flagged && !mentioned
