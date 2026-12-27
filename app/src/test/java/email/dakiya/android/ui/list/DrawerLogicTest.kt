package email.dakiya.android.ui.list

import email.dakiya.android.api.Mailbox
import org.junit.Assert.*
import org.junit.Test
import email.dakiya.android.api.Draft
import email.dakiya.android.api.Identity

class DrawerLogicTest {
    private fun box(path: String, role: String? = null, account: String = "a") = Mailbox(id = "$account:$path", accountId = account, path = path, name = path.substringAfterLast('/'), role = role)

    @Test
    fun `drafts are listed for the account they are from, and one with no address yet for every account`() {
        val ids = listOf(Identity("i1", "a", "me@a.example"), Identity("i2", "b", "me@b.example"))
        fun draft(id: String, from: String?) = Draft(id = id, identityId = from)
        val drafts = listOf(draft("d1", "i1"), draft("d2", "i2"), draft("d3", null), draft("d4", "gone"))
        assertEquals(listOf("d1", "d2", "d3", "d4"), draftsOf(drafts, null, ids).map { it.id })
        assertEquals(listOf("d1", "d3", "d4"), draftsOf(drafts, "a", ids).map { it.id })
        assertEquals(listOf("d2", "d3", "d4"), draftsOf(drafts, "b", ids).map { it.id })
    }

    @Test
    fun `only the selected account is shown and children expand independently`() {
        val boxes = listOf(box("Inbox", "inbox"), box("Projects"), box("Projects/2026"), box("Projects/2026/Receipts"), box("Notes"), box("Notes/Ideas"), box("Projects", account = "b"))
        val roots = drawerFolders(boxes, "a", emptySet())
        assertEquals(listOf("Inbox", "Notes", "Projects"), roots.map { it.entry.label })
        assertTrue(roots.last().hasChildren)
        val expanded = drawerFolders(boxes, "a", setOf("a:Projects", "a:Projects/2026"))
        assertEquals(listOf("Inbox", "Notes", "Projects", "2026", "Receipts"), expanded.map { it.entry.label })
        assertEquals(listOf(0, 0, 0, 1, 2), expanded.map { it.entry.depth })
        assertEquals(setOf("a:Projects", "a:Projects/2026"), folderAncestors(boxes, "a:Projects/2026/Receipts"))
    }

    @Test
    fun `inbox prefixes and missing parent folders do not hide custom folders and Trash children stay hidden`() {
        val boxes = listOf(box("INBOX", "inbox"), box("INBOX/Work"), box("INBOX/Work/Team"), box("INBOX/Missing/Visible"), box("Trash", "trash"), box("Trash/Deleted"))
        val shown = drawerFolders(boxes, "a", emptySet())
        assertEquals(setOf("INBOX", "Trash", "Visible", "Work"), shown.map { it.entry.label }.toSet())
        assertTrue(shown.all { it.entry.depth == 0 })
        assertEquals(listOf("Work", "Team"), drawerFolders(boxes, "a", setOf("a:INBOX/Work")).filter { it.entry.label in setOf("Work", "Team") }.map { it.entry.label })
    }
}
