package email.dakiya.android.data

import org.junit.Assert.assertNull
import email.dakiya.android.api.Mailbox
import org.junit.Assert.assertEquals
import org.junit.Test
import email.dakiya.android.api.Account
import email.dakiya.android.ui.list.Place
import email.dakiya.android.ui.list.emptyTargets

class FoldersTest {
    private fun box(path: String, role: String? = null, account: String = "a", delimiter: String = "/") =
        Mailbox(id = "$account:$path", accountId = account, path = path, name = path.substringAfterLast(delimiter), role = role, delimiter = delimiter)

    @Test
    fun `folders deleted into Trash are left out, as Outlook leaves them in Deleted Items`() {
        val boxes = listOf(
            box("Inbox", "inbox"), box("Deleted Items", "trash"), box("Deleted Items/Old project"), box("Deleted Items/Old project/2019"),
            box("Projects"), box("Projects/2026"), box("Sent Items", "sent"),
            // Another account's folder of the same name is not in this account's Trash.
            box("Deleted Items/Old project", account = "b"),
        )
        val shown = menuFolders(boxes, "a")
        assertEquals(listOf("Inbox", "Sent Items", "Deleted Items", "Projects", "2026"), shown.map { it.label })
        assertEquals(listOf(0, 0, 0, 0, 1), shown.map { it.depth })
    }

    @Test
    fun `Gmail's Starred and Important copies are left out, its labels kept`() {
        val boxes = listOf(
            box("INBOX", "inbox"), box("[Gmail]/All Mail", "all"), box("[Gmail]/Starred"), box("[Gmail]/Important"),
            box("[Google Mail]/Important"), box("AliExpress"), box("Important"), box("Work/Starred"),
        )
        assertEquals(listOf("INBOX", "All Mail", "AliExpress", "Important", "Starred"), menuFolders(boxes, "a").map { it.label })
    }

    @Test
    fun `a server that keeps every folder inside INBOX shows them at the top level`() {
        val boxes = listOf(box("INBOX", "inbox", delimiter = "."), box("INBOX.Trash", "trash", delimiter = "."), box("INBOX.Receipts", delimiter = "."), box("INBOX.Trash.Gone", delimiter = "."))
        val shown = menuFolders(boxes, "a")
        assertEquals(listOf("INBOX" to 0, "Trash" to 0, "Receipts" to 0), shown.map { it.label to it.depth })
    }

    @Test
    fun `Trash or Spam is emptied in the accounts one fully manages, of the place shown`() {
        val accounts = listOf(Account(id = "a1", kind = "imap", address = "me@example.com"), Account(id = "a2", kind = "imap", address = "team@example.com", access = "read"), Account(id = "a3", kind = "imap", address = "me@gmail.com"))
        val boxes = listOf(
            Mailbox("t1", "a1", "Trash", "Trash", role = "trash"), Mailbox("t2", "a2", "Trash", "Trash", role = "trash"), Mailbox("t3", "a3", "[Gmail]/Bin", "Bin", role = "trash"),
            Mailbox("j1", "a1", "Junk", "Junk", role = "junk"), Mailbox("x1", "a1", "Projects", "Projects"),
        )
        val all = emptyTargets(Place.View("trash"), boxes, accounts)
        assertEquals(listOf("t1", "t3"), all?.second?.map { it.id })
        assertEquals(listOf("t3"), emptyTargets(Place.View("trash", "a3"), boxes, accounts)?.second?.map { it.id })
        assertEquals(listOf("j1"), emptyTargets(Place.Folder("j1", "a1"), boxes, accounts)?.second?.map { it.id })
        assertNull(emptyTargets(Place.Folder("x1", "a1"), boxes, accounts))
        assertNull(emptyTargets(Place.View("inbox"), boxes, accounts))
        assertNull(emptyTargets(Place.View("trash", "a2"), boxes, accounts))
    }
}
