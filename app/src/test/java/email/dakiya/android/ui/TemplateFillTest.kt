package email.dakiya.android.ui

import email.dakiya.android.api.ProtectChoice
import email.dakiya.android.api.SendRequest
import email.dakiya.android.ui.compose.fillTemplate
import email.dakiya.android.ui.compose.templateValues
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.LocalDate

class TemplateFillTest {
    @Test
    fun `fills a template's fields from the To line, the contacts and the sender, as the web does`() {
        val contacts = listOf(Triple("ana@shop.example", "Ana Ruiz", "Shop & Co"))
        val values = templateValues("ana@shop.example, ben@example.org", "Alex Morgan", contacts, LocalDate.of(2026, 11, 4))
        assertEquals("Ana", values["first name"])
        assertEquals("Shop & Co", values["company"])
        assertEquals("Alex", values["my first name"])
        // Written in the HTML, a value is escaped; a field with nothing to fill stays as it was.
        assertEquals("<p>Hi Ana, from Shop &amp; Co. {nothing}</p>", fillTemplate("<p>Hi {First name}, from {company}. {nothing}</p>", values, html = true))
        assertEquals("Order for Ana Ruiz", fillTemplate("Order for {name}", values, html = false))
        // A name typed on the To line wins over the contact's.
        assertEquals("Annie", templateValues("\"Annie R\" <ana@shop.example>", null, contacts)["first name"])
        // Nobody on the To line: their fields stay for the writer to fill.
        assertFalse(templateValues("", null, contacts).containsKey("name"))
    }

    @Test
    fun `sends only the options chosen`() {
        val json = Json { explicitNulls = false; encodeDefaults = false }
        val plain = SendRequest(identityId = "i1", to = listOf("a@example.org"), subject = "Hi", text = "Hello")
        assertEquals("""{"identityId":"i1","to":["a@example.org"],"subject":"Hi","text":"Hello"}""", json.encodeToString(SendRequest.serializer(), plain))
        val chosen = plain.copy(bcc = listOf("b@example.org"), important = true, followUpDays = 3, readReceipt = true, protect = ProtectChoice(7, "open sesame"))
        assertEquals(
            """{"identityId":"i1","to":["a@example.org"],"bcc":["b@example.org"],"subject":"Hi","text":"Hello","important":true,"followUpDays":3,"readReceipt":true,"protect":{"days":7,"password":"open sesame"}}""",
            json.encodeToString(SendRequest.serializer(), chosen),
        )
    }
}
