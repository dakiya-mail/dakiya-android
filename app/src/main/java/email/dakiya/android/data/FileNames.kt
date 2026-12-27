package email.dakiya.android.data

/**
 * A file name a sender chose, made safe to save under on the phone: no folders (/, \, "." or ".."), nothing Android's
 * file systems refuse or that hides in a name (control characters), and no longer than a file system allows.
 */
fun safeFileName(name: String): String {
    val cleaned = name.replace(Regex("[/\\\\:*?\"<>|\\p{Cntrl}]"), "_").trim().trimStart('.')
    val cut = if (cleaned.length <= 120) cleaned else cleaned.substringBeforeLast('.', "").let { stem ->
        val ext = cleaned.substringAfterLast('.', "").take(16)
        if (stem.isEmpty() || ext.isEmpty()) cleaned.take(120) else stem.take(120 - ext.length - 1) + "." + ext
    }
    return cut.ifBlank { "attachment" }
}
