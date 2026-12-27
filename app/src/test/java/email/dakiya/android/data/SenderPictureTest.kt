package email.dakiya.android.data

import email.dakiya.android.api.SenderPictures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import email.dakiya.android.api.PictureSource
import email.dakiya.android.api.SenderLogo

class SenderPictureTest {
    @Test
    fun `the picture chosen first on the web wins, the other fills in, and logos only while they are on`() {
        val contactFirst = SenderPictures(brandLogos = true, order = "contact")
        val logoFirst = SenderPictures(brandLogos = true, order = "logo")
        val noLogos = SenderPictures(brandLogos = false, order = "logo")
        assertEquals("photo", senderPicture(contactFirst, "photo", "logo"))
        assertEquals("logo", senderPicture(contactFirst, null, "logo"))
        assertEquals("logo", senderPicture(logoFirst, "photo", "logo"))
        assertEquals("photo", senderPicture(logoFirst, "photo", null))
        assertEquals("photo", senderPicture(noLogos, "photo", "logo"))
        assertNull(senderPicture(noLogos, null, "logo"))
        // An older server that does not say: logos on, contact photo first.
        assertEquals("photo", senderPicture(SenderPictures(), "photo", "logo"))
    }

    @Test
    fun `every picture of a sender comes in the order chosen, Brandfetch's too, to try in turn`() {
        val logos = listOf(SenderLogo("brandfetch", "bf"), SenderLogo("website", "icon"), SenderLogo("bimi", "bimi"))
        val sources = listOf("brandfetch", "contact", "bimi", "website", "gravatar").map { PictureSource(it, it != "gravatar") }
        val choice = SenderPictures(sources = sources)
        assertEquals(listOf("bf", "photo", "bimi", "icon"), senderPictures(choice, "photo", "bf", logos))
        assertEquals(listOf("bf", "bimi", "icon"), senderPictures(choice, null, "bf", logos))
        // Where one only can be shown, Brandfetch's is passed over, as it may be missing.
        assertEquals("photo", senderPicture(choice, "photo", "bf", logos))
        // An older server that does not say: as before.
        assertEquals(listOf("photo"), senderPictures(SenderPictures(), "photo", "logo"))
    }
}
