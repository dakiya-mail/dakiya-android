package email.dakiya.android.ui

import email.dakiya.android.ui.compose.htmlForSending
import email.dakiya.android.ui.compose.messageHtml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RichFormattingTest {
    @Test
    fun `tables and quotations carry their look when sent, as the web writes them`() {
        val sent = htmlForSending("""<p></p><table><tbody><tr><td>a</td><td style="color: red;">b</td></tr></tbody></table><blockquote>q</blockquote>""")
        assertTrue(sent.startsWith("<p><br></p>"))
        assertTrue(sent.contains("""<table style="border-collapse:collapse;margin:0 0 .6em">"""))
        assertTrue(sent.contains("""<tbody>"""))
        assertTrue(sent.contains("""<td style="border:1px solid #c8c8c8;padding:4px 8px;vertical-align:top;text-align:left">a</td>"""))
        assertTrue(sent.contains("""<td style="border:1px solid #c8c8c8;padding:4px 8px;vertical-align:top;text-align:left;color: red;">b</td>"""))
        assertTrue(sent.contains("""<blockquote style="margin:0 0 0 .8ex;border-left:1px solid currentColor;padding-left:1ex">q</blockquote>"""))
        // Plain writing is sent as it is.
        assertEquals("<p><b>Hi</b> <span style=\"color: rgb(217, 48, 37);\">there</span></p><h2>Next</h2>", htmlForSending("<p><b>Hi</b> <span style=\"color: rgb(217, 48, 37);\">there</span></p><h2>Next</h2>"))
        assertTrue(messageHtml("<table><tr><th>x</th></tr></table>", null, "", newMessage = false).contains("<th style=\"border:1px solid"))
    }
}
