package email.dakiya.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleSignInTest {
    @Test
    fun `gives the server the hash of its secret as PKCE does`() {
        // RFC 7636, appendix B: the same verifier gives the same challenge.
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", GoogleSignIn.keyOf("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
    }

    @Test
    fun `reads what the browser came back with, and nothing from another address`() {
        assertEquals(mapOf("outcome" to "code", "ticket" to "abc-123_x"), GoogleSignIn.parse("email.dakiya.android:/google?outcome=code&ticket=abc-123_x"))
        assertEquals(mapOf("outcome" to "unknown", "email" to "ana@gmail.com"), GoogleSignIn.parse("email.dakiya.android:/google?outcome=unknown&email=ana%40gmail.com"))
        assertTrue(GoogleSignIn.parse("https://example.com/google?outcome=code&ticket=x").isEmpty())
        assertTrue(GoogleSignIn.parse("email.dakiya.android:/google").isEmpty())
    }
}
