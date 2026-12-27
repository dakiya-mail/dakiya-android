package email.dakiya.android.data

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.coroutines.resume
import email.dakiya.android.i18n.t

/** What signing in again needs: kept only encrypted, with a key the phone releases for a fingerprint or face. */
@Serializable
data class SavedSignIn(val server: String, val email: String, val password: String)

/** The fingerprint no longer opens what was kept: one was added or removed in Android's settings. */
class SignInForgotten : Exception(t("A fingerprint was added or removed on this phone, so Dakiya forgot your sign-in. Sign in with your password to turn it on again."))

/**
 * Signing in with a fingerprint (or the phone's strong face unlock): the email and password are encrypted with a
 * key in the phone's keystore that only opens after a successful scan, and is gone if fingerprints change. Kept
 * when signing out, as that is when it is wanted; forgotten from Settings or when the password stops working.
 */
class BiometricSignIn(private val context: Context) {
    private val prefs = context.getSharedPreferences("biometric-sign-in", Context.MODE_PRIVATE)

    /** Whether this phone has a fingerprint (or strong face unlock) set up. */
    fun available() = BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    /** Whether it has the sensor but no fingerprint added yet, which Android's settings can do. */
    fun notSetUp() = BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED

    /** Whose sign-in is kept, shown without a scan; null when none is. */
    val email: String? get() = prefs.getString(EMAIL, null)?.takeIf { prefs.contains(SEALED) }

    fun forget() {
        prefs.edit().clear().apply()
        runCatching { KeyStore.getInstance(KEYSTORE).apply { load(null) }.deleteEntry(ALIAS) }
    }

    /** Asks for a fingerprint and keeps the sign-in behind it. False when the person cancelled. */
    suspend fun save(activity: FragmentActivity, saved: SavedSignIn): Boolean {
        forget()
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, newKey()) }
        val unlocked = prompt(activity, cipher, t("Sign in with your fingerprint"), t("Confirm, so Dakiya can sign you in this way next time")) ?: return false
        val sealed = unlocked.doFinal(Json.encodeToString(SavedSignIn.serializer(), saved).toByteArray())
        prefs.edit()
            .putString(EMAIL, saved.email)
            .putString(IV, Base64.encodeToString(unlocked.iv, Base64.NO_WRAP))
            .putString(SEALED, Base64.encodeToString(sealed, Base64.NO_WRAP))
            .apply()
        return true
    }

    /** Asks for a fingerprint and gives back the sign-in kept behind it; null when cancelled. */
    suspend fun unlock(activity: FragmentActivity): SavedSignIn? {
        val iv = Base64.decode(prefs.getString(IV, null) ?: return null, Base64.NO_WRAP)
        val sealed = Base64.decode(prefs.getString(SEALED, null) ?: return null, Base64.NO_WRAP)
        val cipher = try {
            val key = KeyStore.getInstance(KEYSTORE).apply { load(null) }.getKey(ALIAS, null) as? SecretKey ?: throw SignInForgotten()
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv)) }
        } catch (_: KeyPermanentlyInvalidatedException) {
            forget()
            throw SignInForgotten()
        } catch (e: SignInForgotten) {
            forget()
            throw e
        }
        val unlocked = prompt(activity, cipher, t("Sign in to Dakiya"), email ?: "") ?: return null
        return Json.decodeFromString(SavedSignIn.serializer(), String(unlocked.doFinal(sealed)))
    }

    private fun newKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(true)
                // A fingerprint added later does not open it: that would let whoever added one in.
                .setInvalidatedByBiometricEnrollment(true)
                .apply { if (Build.VERSION.SDK_INT >= 30) setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG) }
                .build(),
        )
        return generator.generateKey()
    }

    /** The system's fingerprint sheet, unlocking the cipher; null when the person cancels or it fails. */
    private suspend fun prompt(activity: FragmentActivity, cipher: Cipher, title: String, subtitle: String): Cipher? = suspendCancellableCoroutine { done ->
        val prompt = BiometricPrompt(
            activity, ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (done.isActive) done.resume(result.cryptoObject?.cipher)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (done.isActive) done.resume(null)
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButtonText(t("Use password"))
                .setAllowedAuthenticators(BIOMETRIC_STRONG)
                .build(),
            BiometricPrompt.CryptoObject(cipher),
        )
        done.invokeOnCancellation { prompt.cancelAuthentication() }
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "dakiya-biometric-sign-in"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val EMAIL = "email"
        const val IV = "iv"
        const val SEALED = "sealed"
    }
}
