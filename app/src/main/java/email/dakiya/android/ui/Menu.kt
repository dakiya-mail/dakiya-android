package email.dakiya.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.i18n.t

/**
 * A menu as Dakiya draws its other surfaces: the panel colour of its sheets, their corners, a hairline edge to part it
 * from the page (a menu has no shade behind it, as a sheet has), a little below what opened it.
 * Every menu in the app is one of these, so they look alike.
 */
@Composable
fun DkMenu(expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = Dk.colors
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.widthIn(min = 196.dp),
        offset = DpOffset(0.dp, 2.dp),
        shape = RoundedCornerShape(12.dp),
        containerColor = c.panel,
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, c.line),
        content = content,
    )
}

/**
 * One choice, drawn as the rows of the app's sheets are, a little more compact: its icon, its words, and what it applies to beside them in
 * the quieter colour when that needs saying. [checked] marks the one in use, in a list to choose from.
 */
@Composable
fun DkMenuItem(
    text: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    detail: String? = null,
    checked: Boolean = false,
    enabled: Boolean = true,
) {
    val c = Dk.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (enabled) c.text2 else c.text3, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            // Its own weight, whatever surrounds the menu (one opened from a bar's bold title stays plain).
            Text(text, color = if (enabled) c.text else c.text3, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            detail?.let { Text(it, color = c.text3, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        if (checked) {
            Spacer(Modifier.width(16.dp))
            Icon(Icons.Filled.Check, t("Chosen"), tint = c.text2, modifier = Modifier.size(16.dp))
        }
    }
}

/** A hairline between groups of choices. */
@Composable
fun DkMenuDivider() {
    HorizontalDivider(Modifier.padding(vertical = 3.dp), color = Dk.colors.line)
}
