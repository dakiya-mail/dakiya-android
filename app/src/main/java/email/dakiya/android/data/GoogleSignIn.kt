package email.dakiya.android.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Signing in with Google from the app. Google is opened in the phone's browser; the server sends the browser back to
 * the app's own address (email.dakiya.android:/google) with a ticket, and the app finishes with the ticket and a secret
 * it made at the start, of which the server was given only the hash. So a ticket that reaches another app on the
 * phone, or another phone, opens nothing. The secret is kept while the browser is open, as Android may close the app
 * meanwhile.
 */
class GoogleSignIn(context: Context) {
    private val kept = context.getSharedPreferences("google-sign-in", Context.MODE_PRIVATE)

    /** The address the browser came back to, until the sign-in screen reads it. */
    val returned = MutableStateFlow<String?>(null)

    /** A new secret for a sign-in about to start; the hash of it, for the server. */
    fun begin(): String {
        val secret = ByteArray(32).also { SecureRandom().nextBytes(it) }.let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        kept.edit().putString(SECRET, secret).putLong(AT, System.currentTimeMillis()).apply()
        return keyOf(secret)
    }

    /** The secret of the sign-in under way, while it is fresh (the server keeps its side ten minutes). */
    val secret: String?
        get() = kept.getString(SECRET, null)?.takeIf { System.currentTimeMillis() - kept.getLong(AT, 0) < 15 * 60_000 }

    fun done() = kept.edit().clear().apply()

    companion object {
        private const val SECRET = "secret"
        private const val AT = "at"
        /** What the browser comes back to: the app's own address. */
        const val RETURN = "email.dakiya.android:/google"
        /** Where other sign-ins begun in the app (mailboxes, address books, calendars) come back to. */
        const val OTHER_RETURN = "email.dakiya.android:/return"

        /** Whether an address opened in the app is a sign-in coming back to it. */
        fun isReturn(address: String) = address.startsWith(RETURN) || address.startsWith(OTHER_RETURN)

        /** The hash the server is given: SHA-256, base64url without padding, as PKCE's S256. */
        fun keyOf(secret: String): String =
            Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(secret.toByteArray()))

        /** What the browser came back with: the outcome, the ticket when it worked, the Google address when no one has it. */
        fun parse(address: String): Map<String, String> {
            val query = address.substringAfter('?', "")
            if (!isReturn(address) || query.isEmpty()) return emptyMap()
            return query.split('&').mapNotNull { part ->
                val name = part.substringBefore('=')
                val value = part.substringAfter('=', "")
                // Any app can open this address: one not written properly says nothing.
                if (name.isEmpty()) null else runCatching { java.net.URLDecoder.decode(name, "UTF-8") to java.net.URLDecoder.decode(value, "UTF-8") }.getOrNull()
            }.toMap()
        }
    }
}
