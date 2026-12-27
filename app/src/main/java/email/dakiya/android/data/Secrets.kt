package email.dakiya.android.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle

/** Copies a password, key or code: Android 13 and later does not show it on screen as it is copied. */
fun copySecret(context: Context, text: String) {
    val clip = ClipData.newPlainText("Dakiya", text)
    // ClipDescription.EXTRA_IS_SENSITIVE, by its value: older phones do not have the name, and pass it over.
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
}
