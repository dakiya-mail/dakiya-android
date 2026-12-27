package email.dakiya.android.ui.message

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

/** The language summaries are written in and mail is translated into, from the phone's, named as the web names it. */
class AiPanelTest {
    @Test
    fun `the phone's language by its English name`() {
        assertEquals("English", readerLanguage(Locale.CANADA))
        assertEquals("French", readerLanguage(Locale.CANADA_FRENCH))
        assertEquals("Punjabi", readerLanguage(Locale.forLanguageTag("pa-IN")))
        assertEquals("Chinese (Traditional)", readerLanguage(Locale.forLanguageTag("zh-TW")))
        assertEquals("Chinese (Simplified)", readerLanguage(Locale.forLanguageTag("zh-CN")))
        // One Java cannot name falls back to English.
        assertEquals("English", readerLanguage(Locale.forLanguageTag("xx")))
        assertEquals("English", readerLanguage(Locale.ROOT))
    }

    @Test
    fun `every language offered is one the gateway accepts`() {
        LANGUAGES.forEach { assert(Regex("^[\\p{L}\\p{M} ()'-]{2,40}$").matches(it)) { it } }
    }
}
