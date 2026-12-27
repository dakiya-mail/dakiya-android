package email.dakiya.android.data

import email.dakiya.android.api.Mailbox
import email.dakiya.android.i18n.t

/** Folders a server always has, in the order the menu lists them. */
private val ROLE_ORDER = listOf("inbox", "drafts", "sent", "archive", "junk", "trash", "all")

/** One folder as the menu shows it: its own name and how deep it sits. */
data class FolderEntry(val mailbox: Mailbox, val label: String, val depth: Int)

/** The path without the "INBOX/" some servers keep every folder inside: that prefix is noise to the reader. */
private fun visiblePath(mailbox: Mailbox): List<String> {
    val parts = if (mailbox.delimiter.isEmpty()) listOf(mailbox.path) else mailbox.path.split(mailbox.delimiter)
    return if (parts.size > 1 && parts[0].equals("INBOX", ignoreCase = true)) parts.drop(1) else parts
}

/**
 * Whether a folder is inside its account's Trash. Outlook and some other servers delete a folder by moving it into
 * Deleted Items, where it waits with its mail until that is emptied; to the reader it is gone. As the web does.
 */
fun inTrash(mailbox: Mailbox, mailboxes: List<Mailbox>): Boolean =
    mailbox.role == null && mailboxes.any { bin ->
        bin.role == "trash" && bin.accountId == mailbox.accountId && mailbox.path.startsWith(bin.path + bin.delimiter)
    }

/**
 * Gmail's Starred and Important "folders": every starred or important message again, already in the Flagged view and
 * the inbox. Left out of the menu, as the web starts them out hidden.
 */
fun isGmailCopy(mailbox: Mailbox): Boolean {
    if (mailbox.role != null || mailbox.delimiter.isEmpty()) return false
    val parts = mailbox.path.split(mailbox.delimiter)
    return parts.size == 2 && parts[0].lowercase() in setOf("[gmail]", "[google mail]") && parts[1].lowercase() in setOf("starred", "important")
}

/** An account's folders for the menu: its main ones first, then its own by name, leaving out deleted ones and Gmail's copies. */
fun menuFolders(mailboxes: List<Mailbox>, accountId: String): List<FolderEntry> =
    mailboxes
        .filter { it.accountId == accountId && !inTrash(it, mailboxes) && !isGmailCopy(it) }
        .sortedWith(compareBy<Mailbox>({ ROLE_ORDER.indexOf(it.role).let { i -> if (i < 0) 99 else i } }, { visiblePath(it).joinToString("/").lowercase() }))
        .map { box ->
            val parts = visiblePath(box)
            // Main folders sit at the top level whatever their path, so Inbox's own subfolders do not look like Inbox's.
            FolderEntry(box, parts.lastOrNull()?.ifBlank { null } ?: box.name, if (box.role != null) 0 else parts.size - 1)
        }
