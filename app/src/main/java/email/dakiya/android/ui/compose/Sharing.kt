package email.dakiya.android.ui.compose

import android.content.Intent
import android.net.Uri

/**
 * A message to start, from another app: an email address tapped (mailto:), or something shared to Dakiya from
 * Android's Share sheet (text, a link, files, pictures). Compose opens with it filled in.
 */
data class ComposeStart(
    val to: String = "",
    val cc: String = "",
    val bcc: String = "",
    val subject: String = "",
    val body: String = "",
    val files: List<Uri> = emptyList(),
) {
    companion object {
        /** A mailto: address (RFC 6068): its recipients, and subject, body, cc and bcc from its query. */
        fun fromMailto(address: String): ComposeStart? {
            if (!address.startsWith("mailto:", ignoreCase = true)) return null
            val rest = address.substring(7)
            val path = rest.substringBefore('?')
            val fields = rest.substringAfter('?', "").split('&').filter { it.isNotEmpty() }.associate { part ->
                decode(part.substringBefore('=')).lowercase() to decode(part.substringAfter('=', ""))
            }
            val to = (listOf(decode(path)) + listOfNotNull(fields["to"])).flatMap { it.split(',') }.map { it.trim() }.filter { it.isNotEmpty() }
            return ComposeStart(
                to = to.joinToString(", "),
                cc = fields["cc"].orEmpty(),
                bcc = fields["bcc"].orEmpty(),
                subject = fields["subject"].orEmpty(),
                body = fields["body"].orEmpty(),
            )
        }

        /**
         * Only files another app hands over through its own content provider. A file: path, or an address of Dakiya's
         * own provider, would have Dakiya read its own private files (the sign-in, mail kept on the phone) on another
         * app's word and attach them, ready to go. A user's number before the name ("0@") is Android's, and names the same one.
         */
        fun shareable(uri: Uri, ownPackage: String): Boolean =
            uri.scheme.equals("content", ignoreCase = true) &&
                uri.authority.orEmpty().substringAfterLast('@').let { it.isNotEmpty() && it != ownPackage && !it.startsWith("$ownPackage.") }

        /** What an intent from another app asks to write: a tapped address, or something shared. Null for anything else. */
        @Suppress("DEPRECATION")
        fun from(intent: Intent, ownPackage: String): ComposeStart? {
            val address = intent.data?.toString()
            return when (intent.action) {
                Intent.ACTION_SENDTO, Intent.ACTION_VIEW -> address?.let(::fromMailto)
                Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> {
                    val files = if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
                        intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                    } else {
                        listOfNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
                    }
                    val start = address?.let(::fromMailto) ?: ComposeStart()
                    start.copy(
                        to = listOf(start.to, intent.getStringArrayExtra(Intent.EXTRA_EMAIL).orEmpty().joinToString(", ")).filter { it.isNotBlank() }.joinToString(", "),
                        cc = listOf(start.cc, intent.getStringArrayExtra(Intent.EXTRA_CC).orEmpty().joinToString(", ")).filter { it.isNotBlank() }.joinToString(", "),
                        subject = intent.getStringExtra(Intent.EXTRA_SUBJECT) ?: start.subject,
                        body = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() ?: start.body,
                        files = files.filter { shareable(it, ownPackage) },
                    )
                }
                else -> null
            }
        }

        private fun decode(text: String): String = runCatching { java.net.URLDecoder.decode(text.replace("+", "%2B"), "UTF-8") }.getOrDefault(text)
    }
}

/** Up to [limit] bytes, however much more the stream would give (Android before 13 has no readNBytes). */
fun java.io.InputStream.readAtMost(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (out.size() < limit) {
        val n = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (n < 0) break
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}
