package email.dakiya.android.ui.message

import email.dakiya.android.api.TeamChange
import email.dakiya.android.api.TeamPerson
import email.dakiya.android.api.TeamPresence
import org.junit.Assert.assertEquals
import org.junit.Test

/** What a team conversation says of the others in it, as the web says it. */
class TeamRowTest {
    @Test
    fun `names people by the start of their address, and the reader as you`() {
        val sam = TeamPerson("s", "sam@acme.example")
        assertEquals("sam", teammate(sam, me = "m"))
        assertEquals("you", teammate(sam, me = "s"))
        assertEquals("someone", teammate(null, me = "m"))
    }

    @Test
    fun `says who else is replying or looking at it, as the web does`() {
        val rita = TeamPresence("r", "rita@acme.example", "viewing")
        assertEquals(
            "sam is replying · maya and rita are looking at it",
            describePresence(listOf(TeamPresence("s", "sam@acme.example", "replying"), TeamPresence("m", "maya@acme.example", "viewing"), rita)),
        )
        assertEquals("rita is looking at it", describePresence(listOf(rita)))
    }

    @Test
    fun `says what came in while a reply was written`() {
        assertEquals("customer@shop.example wrote again", describeTeamChange(TeamChange("message", "t", "customer@shop.example")))
        assertEquals("sam replied", describeTeamChange(TeamChange("reply", "t", "sam@acme.example")))
    }
}
