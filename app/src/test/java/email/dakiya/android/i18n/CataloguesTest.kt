package email.dakiya.android.i18n

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Every text the app shows through t() and tn() has its French, Hindi and Punjabi in assets/i18n, keeps its
 * {placeholders}, as the web app's catalogues are checked. The server's messages are ServerWordsTest's.
 */
@RunWith(RobolectricTestRunner::class)
class CataloguesTest {
    private fun placeholders(s: String) = Regex("\\{(\\w+)\\}").findAll(s).map { it.groupValues[1] }.sorted().toList()

    @Test
    fun `each catalogue translates every text of the app`() {
        val (keys, plurals) = Texts.app()
        for (lang in I18n.LANGUAGES) {
            val catalogue = JSONObject(File("src/main/assets/i18n/$lang.json").readText())
            val names = catalogue.keys().asSequence().toSet()
            assertEquals("$lang: missing", emptyList<String>(), (keys - names).sorted())
            val wrong = names.filter { english ->
                val entry = catalogue.get(english)
                if (english in plurals) {
                    val forms = entry as? JSONObject ?: return@filter true
                    val either = placeholders(english) + placeholders(plurals[english]!!)
                    placeholders(forms.getString("other")) != placeholders(english) ||
                        forms.keys().asSequence().any { f -> placeholders(forms.getString(f)).any { it !in either } }
                } else entry !is String || placeholders(entry) != placeholders(english)
            }
            assertEquals("$lang: placeholders or forms wrong", emptyList<String>(), wrong)
        }
    }
}
