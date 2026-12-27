package email.dakiya.android.ui.contacts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import email.dakiya.android.api.Contact
import email.dakiya.android.api.ContactBook
import email.dakiya.android.api.ContactGroup
import email.dakiya.android.i18n.t
import email.dakiya.android.ui.theme.Dk

/**
 * Which contacts are on show, as the web's address book switcher and group list have it: everyone, one's own, a
 * shared address book, or a group. Kept as a key: "*" for everyone, "" for one's own, "b:" a book, "g:" a group.
 */
object ContactScope {
    const val ALL = "*"
    const val MINE = ""
    fun book(id: String) = "b:$id"
    fun group(id: String) = "g:$id"
    fun bookOf(key: String) = key.removePrefix("b:").takeIf { key.startsWith("b:") }
    fun groupOf(key: String) = key.removePrefix("g:").takeIf { key.startsWith("g:") }

    /** The contacts a scope holds: a group's people from whichever books they are in. */
    fun filter(key: String, contacts: List<Contact>, groups: List<ContactGroup>): List<Contact> {
        groupOf(key)?.let { id -> val ids = groups.firstOrNull { it.id == id }?.contactIds.orEmpty().toSet(); return contacts.filter { it.id in ids } }
        bookOf(key)?.let { id -> return contacts.filter { it.bookId == id } }
        return if (key == MINE) contacts.filter { it.bookId == null } else contacts
    }

    /** A scope that is no longer there (a group deleted, a book taken away) falls back to everyone. */
    fun valid(key: String, books: List<ContactBook>, groups: List<ContactGroup>): String = when {
        groupOf(key) != null -> if (groups.any { it.id == groupOf(key) }) key else ALL
        bookOf(key) != null -> if (books.any { it.id == bookOf(key) }) key else ALL
        else -> key
    }
}

/** Contacts' rows in the side menu: everyone, one's own and each shared address book, then the groups. */
object Menus {
    fun androidx.compose.foundation.lazy.LazyListScope.contacts(
        current: String, contacts: List<Contact>, books: List<ContactBook>, groups: List<ContactGroup>,
        onPick: (String) -> Unit, onNewGroup: (() -> Unit)?,
    ) {
        item("all-contacts") { MenuRow(t("All contacts"), Icons.Outlined.People, current == ContactScope.ALL, contacts.size) { onPick(ContactScope.ALL) } }
        // Without shared books, one's own contacts are everyone: no second row says the same.
        if (books.isNotEmpty()) {
            item("my-contacts") { MenuRow(t("My contacts"), Icons.Outlined.Person, current == ContactScope.MINE, contacts.count { it.bookId == null }) { onPick(ContactScope.MINE) } }
            for (book in books) item("book-${book.id}") {
                MenuRow(book.name, Icons.Outlined.Contacts, current == ContactScope.book(book.id), contacts.count { it.bookId == book.id }, if (book.access == "edit") null else t("view only")) {
                    onPick(ContactScope.book(book.id))
                }
            }
        }
        item("groups-heading") {
            Text(t("Groups"), color = Dk.colors.text3, fontSize = 12.sp, modifier = Modifier.padding(start = 10.dp, top = 16.dp, bottom = 6.dp))
        }
        for (group in groups) item("group-${group.id}") {
            val ids = group.contactIds.toSet()
            MenuRow(group.name, Icons.Outlined.Groups, current == ContactScope.group(group.id), contacts.count { it.id in ids }) { onPick(ContactScope.group(group.id)) }
        }
        if (groups.isEmpty()) item("groups-none") {
            Text(t("None yet. A group lets you write to several people at once."), color = Dk.colors.text3, fontSize = 12.sp, modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 4.dp))
        }
        if (onNewGroup != null) item("new-group") { MenuRow(t("New group"), Icons.Outlined.Add, false, null, onClick = onNewGroup) }
    }

    @androidx.compose.runtime.Composable
    private fun MenuRow(label: String, icon: ImageVector, active: Boolean, count: Int?, note: String? = null, onClick: () -> Unit) {
        val c = Dk.colors
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).background(if (active) c.selected else Color.Transparent)
                .clickable(onClick = onClick).semantics { selected = active }.padding(start = 10.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = if (active) c.text else c.text3, modifier = Modifier.size(18.dp))
            Text(
                label, color = if (active) c.text else c.text2, fontSize = 14.sp, fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 11.dp),
            )
            note?.let { Text(it, color = c.text3, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp)) }
            count?.let { Text("%,d".format(it), color = if (active) c.text else c.text3, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp)) }
        }
    }
}
