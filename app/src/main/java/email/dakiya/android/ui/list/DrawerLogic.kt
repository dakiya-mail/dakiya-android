package email.dakiya.android.ui.list

import email.dakiya.android.api.Mailbox
import email.dakiya.android.data.FolderEntry
import email.dakiya.android.data.menuFolders

val Place.accountId: String?
    get() = when (this) {
        is Place.View -> accountId
        is Place.Folder -> accountId
        is Place.Tagged -> accountId
    }

/**
 * The drafts listed for one account, by the address each is from; all of them with every account shown. A draft not
 * yet given an address (or one no longer there) shows with every account, so it is never lost from sight.
 */
fun draftsOf(drafts: List<email.dakiya.android.api.Draft>, accountId: String?, identities: List<email.dakiya.android.api.Identity>): List<email.dakiya.android.api.Draft> =
    if (accountId == null) drafts
    else drafts.filter { d -> identities.firstOrNull { it.id == d.identityId }?.accountId.let { it == null || it == accountId } }

data class DrawerFolder(val entry: FolderEntry, val hasChildren: Boolean)

/** Walk the actual folder tree, keeping descendants hidden until their parent is expanded. */
fun drawerFolders(mailboxes: List<Mailbox>, accountId: String, expanded: Set<String>): List<DrawerFolder> {
    val entries = menuFolders(mailboxes, accountId)
    // Inbox's prefix is already omitted by menuFolders; it is not a visible parent of custom folders.
    fun path(entry: FolderEntry) = entry.mailbox.path.let { p ->
        val delimiter = entry.mailbox.delimiter
        val parts = if (delimiter.isEmpty()) listOf(p) else p.split(delimiter)
        if (parts.size > 1 && parts.first().equals("INBOX", true)) parts.drop(1) else parts
    }
    val paths = entries.associate { it.mailbox.id to path(it) }
    val children = entries.groupBy { entry ->
        val parts = paths.getValue(entry.mailbox.id)
        entries.filter { parent ->
            val prefix = paths.getValue(parent.mailbox.id)
            prefix.size < parts.size && parts.take(prefix.size) == prefix
        }.maxByOrNull { paths.getValue(it.mailbox.id).size }?.mailbox?.id
    }
    return buildList {
        fun visit(parent: String?, depth: Int) {
            val siblings = children[parent].orEmpty().let { list ->
                if (parent != null) list else list.sortedBy { when (it.mailbox.role) { "junk" -> 2; "trash" -> 3; null -> 1; else -> 0 } }
            }
            for (entry in siblings) {
                val hasChildren = !children[entry.mailbox.id].isNullOrEmpty()
                add(DrawerFolder(entry.copy(depth = depth), hasChildren))
                if (entry.mailbox.id in expanded) visit(entry.mailbox.id, depth + 1)
            }
        }
        visit(null, 0)
    }
}

/** Expand the selected folder's parents when the drawer is opened. */
fun folderAncestors(mailboxes: List<Mailbox>, mailboxId: String): Set<String> {
    val box = mailboxes.firstOrNull { it.id == mailboxId } ?: return emptySet()
    if (box.delimiter.isEmpty()) return emptySet()
    return mailboxes.filter { it.accountId == box.accountId && box.path.startsWith(it.path + box.delimiter) }.mapTo(mutableSetOf()) { it.id }
}
