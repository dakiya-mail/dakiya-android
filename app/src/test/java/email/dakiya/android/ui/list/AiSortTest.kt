package email.dakiya.android.ui.list

import email.dakiya.android.api.AiSortSuggestion
import org.junit.Assert.assertEquals
import org.junit.Test

/** What filing AI's suggestions does: the tags (less those left off), then the moves, for the messages ticked. */
class AiSortTest {
    @Test
    fun `tags the ticked messages by the same set at once, moves them by folder, and leaves off what was unticked`() {
        val suggestions = listOf(
            AiSortSuggestion("e1", mailboxId = "travel", tags = listOf("trips", "receipts")),
            AiSortSuggestion("e2", tags = listOf("receipts")),
            AiSortSuggestion("e3", mailboxId = "travel"),
            AiSortSuggestion("e4", mailboxId = "work", tags = listOf("receipts")),
        )
        // e4 is not ticked; Trips is left off e1. A conversation row stands for all its messages.
        val (tags, moves) = sortPlan(suggestions, setOf("e1", "e2", "e3"), mapOf("e1" to setOf("trips"))) { id -> if (id == "e1") listOf("e1", "e1b") else listOf(id) }
        assertEquals(mapOf(listOf("receipts") to listOf("e1", "e1b", "e2")), tags)
        assertEquals(mapOf("travel" to listOf("e1", "e1b", "e3")), moves)
    }
}
