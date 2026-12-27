package email.dakiya.android.api

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import email.dakiya.android.i18n.t

/**
 * What the app keeps between launches: the server it signs in to, and the cookies the server set (the session, and
 * the "this device is trusted" mark that spares a two-step code). Cookies are encrypted with a key that never leaves
 * the phone's keystore, so a copy of the app's files is not a copy of the sign-in.
 */
interface SessionStore {
    var server: String?
    var cookies: List<String>
    /** Which of the sign-ins the phone holds the app shows; null leaves it to the server. */
    var current: String?
    /** The server (host:port) whose certificate the person chose not to have checked; null, as it starts, for none. */
    var unchecked: String?
}

class Store(context: Context) : SessionStore {
    private val prefs = context.getSharedPreferences("dakiya", Context.MODE_PRIVATE)

    override var server: String?
        get() = prefs.getString(SERVER, null)
        set(value) = prefs.edit().putString(SERVER, value).apply()

    /** The cookies, as the lines OkHttp writes them; empty when signed out. */
    override var cookies: List<String>
        get() = prefs.getString(COOKIES, null)?.let { sealed -> runCatching { open(sealed) }.getOrNull() }?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
        set(value) = prefs.edit().putString(COOKIES, if (value.isEmpty()) null else seal(value.joinToString("\n"))).apply()

    override var current: String?
        get() = prefs.getString(CURRENT, null)
        set(value) = prefs.edit().putString(CURRENT, value).apply()

    override var unchecked: String?
        get() = prefs.getString(UNCHECKED, null)
        set(value) = prefs.edit().putString(UNCHECKED, value).apply()

    private fun key(): SecretKey {
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keys.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private fun seal(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.iv + cipher.doFinal(plain.toByteArray())
        return Base64.encodeToString(sealed, Base64.NO_WRAP)
    }

    private fun open(sealed: String): String {
        val bytes = Base64.decode(sealed, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12)) }
        return String(cipher.doFinal(bytes, 12, bytes.size - 12))
    }

    private companion object {
        const val SERVER = "server"
        const val COOKIES = "cookies"
        const val CURRENT = "current"
        const val UNCHECKED = "unchecked"
        const val ALIAS = "dakiya-cookies"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
