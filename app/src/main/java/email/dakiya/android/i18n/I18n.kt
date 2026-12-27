package email.dakiya.android.i18n

import android.content.Context
import android.icu.text.PluralRules
import org.json.JSONObject
import java.util.Locale

/**
 * The words of the app in the phone's language (or the language chosen for Dakiya in the phone's settings), as the
 * web app does it: each catalogue in assets/i18n maps the English, as written in the code, to its translation, so the
 * code reads as English and anything missing falls back to it. `t("Moved to {folder}", "folder" to name)`, and for
 * counts `tn(n, "{n} message", "{n} messages")`, whose entry holds a form for each plural the language has.
 */
object I18n {
    /** The languages with a catalogue, besides English. */
    val LANGUAGES = setOf("fr", "hi", "pa")

    private var app: Context? = null
    private var loadedFor: String? = null
    // Nothing Android-only is touched in English, so plain JVM tests of the app's logic run without it.
    private var catalogue: JSONObject? = null
    private var plurals: PluralRules? = null

    /** Called once, from the application, so text can be looked up anywhere, notifications included. */
    fun init(context: Context) {
        app = context.applicationContext
    }

    /** The catalogue for the language in use now; loaded again when the phone's language changes. */
    @Synchronized
    internal fun current(): JSONObject? {
        val locale = Locale.getDefault()
        val lang = locale.language
        if (lang == loadedFor) return catalogue
        loadedFor = lang
        if (lang in LANGUAGES) {
            catalogue = runCatching { JSONObject(app!!.assets.open("i18n/$lang.json").bufferedReader().use { it.readText() }) }.getOrNull()
            plurals = runCatching { PluralRules.forLocale(locale) }.getOrNull()
        } else {
            catalogue = null
            plurals = null
        }
        return catalogue
    }

    /** A message with `{names}` in it as a pattern that finds it filled in, and its translation. */
    internal class Form(val pattern: Regex, val names: List<String>, val text: String, val fixed: Int)

    private var formsOf: JSONObject? = null
    private var forms: List<Form> = emptyList()

    /** The catalogue's messages with `{names}` in them, the most fixed words first; none with too few to tell apart. */
    @Synchronized
    internal fun forms(): List<Form> {
        val now = current() ?: return emptyList()
        if (now === formsOf) return forms
        val found = mutableListOf<Form>()
        for (english in now.keys()) {
            val text = now.optString(english, "")
            if (text.isEmpty() || now.optJSONObject(english) != null) continue
            val parts = english.split(Regex("\\{(\\w+)\\}"))
            val names = Regex("\\{(\\w+)\\}").findAll(english).map { it.groupValues[1] }.toList()
            val fixed = parts.sumOf { it.length }
            if (names.isEmpty() || fixed < 16) continue
            val source = parts.mapIndexed { i, part -> Regex.escape(part) + if (i < names.size) "(.+?)" else "" }.joinToString("")
            found += Form(Regex("^$source$", RegexOption.DOT_MATCHES_ALL), names, text, fixed)
        }
        forms = found.sortedByDescending { it.fixed }
        formsOf = now
        return forms
    }

    internal fun pluralForm(n: Number): String {
        current()
        return plurals?.select(n.toDouble()) ?: if (n.toDouble() == 1.0) "one" else "other"
    }
}

private fun fill(text: String, values: Array<out Pair<String, Any?>>): String {
    if (values.isEmpty()) return text
    val map = values.toMap()
    return Regex("\\{(\\w+)\\}").replace(text) { m -> if (m.groupValues[1] in map) map[m.groupValues[1]]?.toString() ?: "" else m.value }
}

/** The text in the phone's language, with `{name}` filled from `values`. */
fun t(english: String, vararg values: Pair<String, Any?>): String {
    val found = I18n.current()?.optString(english, "").orEmpty()
    return fill(found.ifEmpty { english }, values)
}

/** A count's text in the phone's language: `{n}` is the count. */
fun tn(n: Int, one: String, other: String, vararg values: Pair<String, Any?>): String {
    val all = arrayOf("n" to "%,d".format(n), *values)
    val entry = I18n.current()?.optJSONObject(other)
    if (entry != null) {
        val form = entry.optString(I18n.pluralForm(n), "").ifEmpty { entry.optString("other", "") }
        if (form.isNotEmpty()) return fill(form, all)
    }
    return fill(if (n == 1) one else other, all)
}

/**
 * A message from the server in the phone's language: its fixed messages are in the catalogues, and one carrying a name
 * or a number by the form it came in, `{name}` and all. One that comes already filled, as a failure kept on an account
 * is, is found by its form. A `{reason}` is often the server's own words too, and is translated the same way.
 */
fun serverText(message: String, template: String? = null, vars: Map<String, String>? = null): String {
    // A message with names in it is translated as written with them, then filled.
    if (template != null && vars != null) {
        val found = I18n.current()?.optString(template, "").orEmpty()
        return if (found.isEmpty()) tidied(message) else fillSaid(found, withReason(vars))
    }
    I18n.current()?.optString(message, "")?.ifEmpty { null }?.let { return it }
    for (form in I18n.forms()) {
        val found = form.pattern.matchEntire(message) ?: continue
        return fillSaid(form.text, withReason(form.names.mapIndexed { i, name -> name to found.groupValues[i + 1] }.toMap()))
    }
    return tidied(message)
}

/** A value that ends a sentence: with a full stop (the Hindi and Punjabi one too), a question or an exclamation mark. */
private val ENDS_SENTENCE = Regex("[.!?।]$")
private val PLACE_AND_STOP = Regex("\\{(\\w+)\\}([.।])?")
private val DOUBLED_STOP = Regex("(?<!\\.)([.!?।])\\.(?=\\s|$)")

/**
 * Fills a server message. A value that ends its own sentence, as a reason often does ("The service answered 500."),
 * takes the place of the full stop after it rather than doubling it.
 */
private fun fillSaid(text: String, values: Array<out Pair<String, Any?>>): String {
    val map = values.toMap()
    return PLACE_AND_STOP.replace(text) { m ->
        val name = m.groupValues[1]
        if (name !in map) return@replace m.value
        val value = map[name]?.toString() ?: ""
        val stop = m.groupValues[2]
        if (stop.isNotEmpty() && ENDS_SENTENCE.containsMatchIn(value)) value else value + stop
    }
}

/** A message as the server filled it, a doubled full stop made one; an ellipsis ("...") is left as it is. */
internal fun tidied(message: String): String = DOUBLED_STOP.replace(message, "$1")

private fun withReason(vars: Map<String, String>): Array<Pair<String, Any?>> =
    vars.map { (name, value) -> name to if (name == "reason") serverText(value) else value }.toTypedArray()

/** The language to tell the server: the phone's, when Dakiya has it; otherwise English. */
fun reportedLanguage(): String = java.util.Locale.getDefault().language.takeIf { it in I18n.LANGUAGES } ?: "en"
