package email.dakiya.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNamesTest {
    @Test
    fun `a sender's file name never leads out of the folder it is saved in`() {
        assertEquals("Reçu été.pdf", safeFileName("Reçu été.pdf"))
        assertEquals("_.._shared_prefs_session.xml", safeFileName("/../shared_prefs/session.xml"))
        assertEquals("attachment", safeFileName(".."))
        assertEquals("attachment", safeFileName("."))
        assertEquals("attachment", safeFileName("   "))
        assertEquals("bashrc", safeFileName(".bashrc"))
        assertEquals("_x", safeFileName("..\\x"))
        assertEquals("a_b_c.txt", safeFileName("a\u0000b\nc.txt"))
        // Too long for a file system: cut, keeping what kind of file it is.
        val long = safeFileName("x".repeat(400) + ".pdf")
        assertEquals(120, long.length)
        assertTrue(long.endsWith(".pdf"))
    }
}
