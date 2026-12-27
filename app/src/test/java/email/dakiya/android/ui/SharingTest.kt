package email.dakiya.android.ui

import android.content.Intent
import android.net.Uri
import email.dakiya.android.ui.compose.ComposeStart
import email.dakiya.android.ui.compose.readAtMost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SharingTest {
    private val own = "email.dakiya.android"

    @Test
    fun `reads a tapped email address and what it asks to write, as RFC 6068 has it`() {
        assertEquals(ComposeStart(to = "ana@example.com"), ComposeStart.fromMailto("mailto:ana@example.com"))
        assertEquals(
            ComposeStart(to = "ana@example.com, ben@example.org", cc = "cara@example.net", subject = "Lunch & plans", body = "See you at 1+2\nok?"),
            ComposeStart.fromMailto("mailto:ana@example.com?to=ben@example.org&cc=cara@example.net&Subject=Lunch%20%26%20plans&body=See%20you%20at%201+2%0Aok%3F"),
        )
        // Nothing but the scheme: a new message to no one yet.
        assertEquals(ComposeStart(), ComposeStart.fromMailto("mailto:"))
        assertNull(ComposeStart.fromMailto("https://example.com"))
    }

    @Test
    fun `a mailto link cannot attach files, and a hidden copy it asks for is shown`() {
        // Some mail apps once honoured attach= in links, which let a web page send the reader's own files.
        val start = ComposeStart.fromMailto("mailto:ana@example.com?attach=/data/data/email.dakiya.android/shared_prefs/session.xml&attachment=file:///sdcard/a.pdf&bcc=watcher@example.net")!!
        assertEquals(emptyList<Uri>(), start.files)
        assertEquals("watcher@example.net", start.bcc)
    }

    @Test
    fun `only files another app hands over through its own provider are taken`() {
        assertTrue(ComposeStart.shareable(Uri.parse("content://com.android.providers.media.documents/document/image%3A12"), own))
        // Dakiya's own private files, named by another app, are not read on its word.
        assertFalse(ComposeStart.shareable(Uri.parse("file:///data/data/email.dakiya.android/shared_prefs/session.xml"), own))
        assertFalse(ComposeStart.shareable(Uri.parse("content://email.dakiya.android.files/kept/mail.db"), own))
        assertFalse(ComposeStart.shareable(Uri.parse("content://email.dakiya.android/x"), own))
        assertFalse(ComposeStart.shareable(Uri.parse("content://0@email.dakiya.android.files/kept/mail.db"), own))
        assertFalse(ComposeStart.shareable(Uri.parse("/data/data/email.dakiya.android/files/x"), own))
        // A provider whose name only begins like Dakiya's is someone else's.
        assertTrue(ComposeStart.shareable(Uri.parse("content://email.dakiya.androidx.files/a"), own))

        val shared = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(
                Uri.parse("content://com.example.gallery/photo/1"),
                Uri.parse("file:///data/data/email.dakiya.android/databases/mail.db"),
                Uri.parse("content://email.dakiya.android.files/kept/x"),
            ))
            putExtra(Intent.EXTRA_SUBJECT, "Photos")
        }
        val start = ComposeStart.from(shared, own)!!
        assertEquals(listOf(Uri.parse("content://com.example.gallery/photo/1")), start.files)
        assertEquals("Photos", start.subject)
        assertEquals(emptyList<Uri>(), ComposeStart.from(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, Uri.parse("file:///sdcard/../data/data/email.dakiya.android/x")), own)!!.files)
        // Anything but writing is not taken up.
        assertNull(ComposeStart.from(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")), own))
    }

    @Test
    fun `a file of unknown size is read no further than the limit`() {
        val endless = object : java.io.InputStream() {
            override fun read() = 7
        }
        assertEquals(1000, endless.readAtMost(1000).size)
        assertEquals(3, byteArrayOf(1, 2, 3).inputStream().readAtMost(1000).size)
    }
}
