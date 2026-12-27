package email.dakiya.android.data

import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import email.dakiya.android.i18n.t

/**
 * Locking the app: a fingerprint or face, or the phone's own screen lock, asked for before Dakiya shows anything,
 * when it opens and when it comes back after a minute away. It hides what is on screen; the sign-in itself is kept.
 */
object AppLock {
    /** How long Dakiya may be out of sight before it is locked again. */
    const val AWAY_MS = 60_000L

    /** Since Android 11, the phone's PIN, pattern or password may stand in for a fingerprint; before, a fingerprint only. */
    private val ways = if (Build.VERSION.SDK_INT >= 30) BIOMETRIC_WEAK or DEVICE_CREDENTIAL else BIOMETRIC_WEAK

    fun available(context: Context) = BiometricManager.from(context).canAuthenticate(ways) == BiometricManager.BIOMETRIC_SUCCESS

    /** Asks; [done] is told whether it was answered. */
    fun ask(activity: FragmentActivity, done: (Boolean) -> Unit) {
        val prompt = BiometricPrompt(
            activity, ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = done(true)
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = done(false)
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(t("Unlock Dakiya"))
            .setAllowedAuthenticators(ways)
            .apply { if (Build.VERSION.SDK_INT < 30) setNegativeButtonText(t("Cancel")) }
            .build()
        prompt.authenticate(info)
    }
}
