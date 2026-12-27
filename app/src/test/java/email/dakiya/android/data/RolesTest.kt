package email.dakiya.android.data

import androidx.test.core.app.ApplicationProvider
import email.dakiya.android.DakiyaApp
import email.dakiya.android.api.User
import email.dakiya.android.api.allows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RolesTest {
    @Test
    fun `each sign-in on the phone keeps its own role, so a notification offers what its person may do`() {
        val app = ApplicationProvider.getApplicationContext<DakiyaApp>()
        val owner = User(id = "u1", email = "owner@example.com", permissions = mapOf("mail" to "edit", "mail_send" to "edit", "mail_delete" to "edit"))
        val assistant = User(id = "u2", email = "assistant@example.com", permissions = mapOf("mail" to "edit", "mail_send" to "none", "mail_delete" to "none"))

        // The assistant's sign-in was shown, then the owner's: the owner's is the one on screen.
        app.rememberPermissions(assistant)
        app.rememberPermissions(owner)
        assertTrue(allows(app.permissionsOf("u1"), "mail_send"))
        // Mail for the assistant still offers no Reply or Delete.
        assertFalse(allows(app.permissionsOf("u2"), "mail_send"))
        assertFalse(allows(app.permissionsOf("u2"), "mail_delete"))

        // Told anew in the background (the role changed): kept for that person, the one on screen unchanged.
        app.keepRole(assistant.copy(permissions = assistant.permissions + ("mail_send" to "edit")))
        assertTrue(allows(app.permissionsOf("u2"), "mail_send"))
        assertEquals(owner.permissions, app.permissions.value)

        // Someone not heard of yet: nothing known, so all is offered and the server decides.
        assertEquals(emptyMap<String, String>(), app.permissionsOf("u3"))
    }
}
