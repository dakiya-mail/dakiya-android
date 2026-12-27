package email.dakiya.android.i18n

import androidx.test.core.app.ApplicationProvider
import kotlinx.serialization.json.Json
import email.dakiya.android.api.ApiErrorBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ServerTextTest {
    private val before = Locale.getDefault()

    @After
    fun restore() = Locale.setDefault(before)

    @Test
    fun `a server message with a name in it is translated as written, then filled`() {
        I18n.init(ApplicationProvider.getApplicationContext())
        Locale.setDefault(Locale.FRENCH)
        val body = """{"error":"exists","message":"You already have a tag called Work.","template":"You already have a tag called {name}.","vars":{"name":"Work"}}"""
        val error = Json { ignoreUnknownKeys = true }.decodeFromString<ApiErrorBody>(body)
        assertEquals("Vous avez déjà une étiquette nommée Work.", error.shown())
        // A fixed message, as before; and one whose form is not in the catalogue, as the server filled it.
        assertEquals("Vous pouvez avoir 30 calendriers au maximum.", ApiErrorBody(message = "You can have 30 calendars at most.").shown())
        assertEquals("Mot refus. Si ce compte utilise la connexion en deux étapes (2FA), il lui faut peut-être un mot de passe d’application au lieu du mot de passe habituel.", ApiErrorBody(message = "Mot refus", passwordRefused = true).shown())
        assertEquals("Something new: x", ApiErrorBody(message = "Something new: x", template = "Something new: {a}", vars = mapOf("a" to "x")).shown())
        // In English, the message as it came.
        Locale.setDefault(Locale.ENGLISH)
        assertEquals("You already have a tag called Work.", error.shown())
    }

    @Test
    fun `a message that came filled in, as a stored failure does, is found by its form`() {
        I18n.init(ApplicationProvider.getApplicationContext())
        Locale.setDefault(Locale.FRENCH)
        assertEquals("Le serveur du calendrier a répondu 503.", serverText("The calendar's server answered 503."))
        // A reason that is the server's own words is translated too; one from elsewhere stays as it came.
        assertEquals(
            "Votre réponse n’a pas pu être envoyée : Le serveur de courriel a refusé le message : 550 mailbox full",
            serverText("Your answer could not be sent: The mail server refused the message: 550 mailbox full"),
        )
        // Nothing is made of a message the catalogue does not have.
        assertEquals("Something else entirely.", serverText("Something else entirely."))
        Locale.setDefault(Locale.ENGLISH)
        assertEquals("The calendar's server answered 503.", serverText("The calendar's server answered 503."))
    }

    @Test
    fun `a reason that ends its own sentence takes the place of the full stop after it`() {
        I18n.init(ApplicationProvider.getApplicationContext())
        val template = "AI help is not working right now: {reason}."
        fun shown(reason: String) = ApiErrorBody(message = "AI help is not working right now: $reason.", template = template, vars = mapOf("reason" to reason)).shown()
        Locale.setDefault(Locale.FRENCH)
        assertEquals("L’aide IA ne fonctionne pas pour le moment : Le service a répondu 500.", shown("The service answered 500."))
        // A reason from elsewhere, untranslated, the same; one without its own full stop keeps the message's.
        assertEquals("L’aide IA ne fonctionne pas pour le moment : API key not valid. Please pass a valid API key.", shown("API key not valid. Please pass a valid API key."))
        assertEquals("L’aide IA ne fonctionne pas pour le moment : invalid x-api-key.", shown("invalid x-api-key"))
        // Found by its form when it came filled in.
        assertEquals(shown("The service answered 500."), serverText("AI help is not working right now: The service answered 500.."))
        // The Hindi full stop, the same.
        Locale.setDefault(Locale.forLanguageTag("hi"))
        assertEquals("AI सहायता अभी काम नहीं कर रही: सेवा ने 500 उत्तर दिया।", shown("The service answered 500."))
        assertEquals("AI सहायता अभी काम नहीं कर रही: invalid x-api-key।", shown("invalid x-api-key"))
        // In English, as the server filled it, once; an ellipsis stays.
        Locale.setDefault(Locale.ENGLISH)
        assertEquals("AI help is not working right now: The service answered 500.", shown("The service answered 500."))
        assertEquals("AI help is not working right now: Is it there?", shown("Is it there?"))
        assertEquals("Still waiting...", serverText("Still waiting..."))
        assertEquals("Mailcow could not be reached: fetch failed. Try again.", serverText("Mailcow could not be reached: fetch failed.. Try again."))
    }
}
