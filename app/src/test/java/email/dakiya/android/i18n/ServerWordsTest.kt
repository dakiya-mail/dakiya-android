package email.dakiya.android.i18n

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Every message the server can send has its French, Hindi and Punjabi here, and nothing is kept that neither the app
 * nor the server says any more. Left out without the server's code; the check "Works with the server" fails if it is.
 */
@RunWith(RobolectricTestRunner::class)
class ServerWordsTest {
    @Test
    fun `each catalogue translates every message of the server, and keeps nothing else`() {
        assumeTrue("The server's code is not at ${Texts.server}", Texts.server.isDirectory)
        val server = Texts.server()
        // Read wrongly, the comparison would pass for nothing: there are hundreds.
        assertTrue("only ${server.size} messages found", server.size > 300)
        val shown = Texts.app().first + server
        for (lang in I18n.LANGUAGES) {
            val names = JSONObject(File("src/main/assets/i18n/$lang.json").readText()).keys().asSequence().toSet()
            assertEquals("$lang: missing", emptyList<String>(), (server - names).sorted())
            assertEquals("$lang: no longer shown", emptyList<String>(), (names - shown).sorted())
        }
    }
}
