package email.dakiya.android.ui.settings

import email.dakiya.android.ui.compose.readAtMost
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.SmimeOverview
import email.dakiya.android.i18n.t
import email.dakiya.android.ui.longTime
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.ui.theme.dkSwitchColors

/** Larger than any certificate file; the server takes no more either. */
private const val MAX_FILE = 1_000_000

/**
 * Settings › S/MIME, as on the web: one's own certificates (from a .p12 file), how each address sends, and the
 * certificates of others to encrypt to. Shown only to people whose role allows S/MIME.
 */
@Composable
internal fun SmimeSettings(api: DakiyaApi) {
    val c = Dk.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<SmimeOverview?>(null) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    // A .p12 file chosen, waiting for its password.
    var p12 by remember { mutableStateOf<ByteArray?>(null) }
    var password by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { runCatching { data = api.smime() }.onFailure { problem = it.message } }

    fun change(work: suspend () -> SmimeOverview, after: () -> Unit = {}) {
        if (busy) return
        busy = true
        problem = null
        scope.launch {
            try {
                data = work()
                after()
            } catch (e: Exception) {
                problem = e.message ?: t("Could not save.")
            } finally {
                busy = false
            }
        }
    }

    /** A chosen file's bytes, or null with the problem said, when it cannot be read or is too large. */
    suspend fun bytesOf(uri: android.net.Uri): ByteArray? = withContext(Dispatchers.IO) {
        runCatching { context.contentResolver.openInputStream(uri)?.use { it.readAtMost(MAX_FILE + 1) } }.getOrNull()
    }.also { bytes ->
        problem = when {
            bytes == null -> t("A file could not be read.")
            bytes.size > MAX_FILE -> t("That file is too large to be a certificate.")
            else -> null
        }
    }?.takeIf { it.size <= MAX_FILE }

    val chooseP12 = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { bytesOf(uri)?.let { p12 = it; password = "" } }
    }
    val chooseCertificate = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val bytes = bytesOf(uri) ?: return@launch
            val text = bytes.toString(Charsets.UTF_8)
            change({ api.addSmimeContact(if ("BEGIN CERTIFICATE" in text) text else java.util.Base64.getEncoder().encodeToString(bytes)) })
        }
    }

    Text(
        t("S/MIME signs mail so its recipients can tell it is from you and unchanged, and encrypts it so only they can read it. It needs a certificate from an authority, which you give here as a .p12 file."),
        color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp),
    )
    Text(
        t("Your private key is kept on this Dakiya server, sealed with its secret, so that mail can be opened on any of your devices. Whoever runs the server, with its secret, could use it."),
        color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp),
    )

    Label(t("Your certificates"))
    Card {
        data?.certificates?.forEach { cert ->
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(cert.emails.joinToString(", "), color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t("Until {when} · {subject}", "when" to longTime(cert.notAfter), "subject" to cert.subject), color = c.text3, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (cert.revoked) Text(t("Revoked"), color = c.important, fontSize = 12.sp)
                    // Its key is kept in a browser: mail to it opens there, and mail from it is signed there.
                    if (cert.inBrowser) Text(t("Key in a browser"), color = c.text3, fontSize = 12.sp)
                }
                IconButton(onClick = { change({ api.removeSmimeCertificate(cert.id) }) }, enabled = !busy) {
                    Icon(Icons.Outlined.Delete, t("Remove {name}", "name" to cert.emails.firstOrNull().orEmpty()), tint = c.text2)
                }
            }
            HorizontalDivider(color = c.line)
        }
        if (data?.certificates?.isEmpty() == true) {
            Text(t("None yet."), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
            HorizontalDivider(color = c.line)
        }
        Text(
            t("Choose a .p12 file"), color = c.text, fontSize = 15.sp,
            modifier = Modifier.fillMaxWidth().clickable(enabled = !busy) { chooseP12.launch(arrayOf("application/x-pkcs12", "application/pkcs12", "application/octet-stream", "*/*")) }.padding(16.dp),
        )
    }

    data?.takeIf { it.identities.isNotEmpty() }?.let { overview ->
        Label(t("How each address sends"))
        Card {
            overview.identities.forEachIndexed { i, identity ->
                if (i > 0) HorizontalDivider(color = c.line)
                // An administrator's rule signs everything from an address with a certificate.
                val ruled = overview.ruled(identity.address)
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(identity.address, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t("Sign"), color = c.text2, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = identity.sign || ruled, enabled = !ruled && !busy, colors = dkSwitchColors(),
                            onCheckedChange = { on -> change({ api.setSmimeDefaults(identity.id, on, identity.encrypt) }) },
                        )
                        Spacer(Modifier.width(20.dp))
                        Text(t("Encrypt"), color = c.text2, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = identity.encrypt, enabled = !busy, colors = dkSwitchColors(),
                            onCheckedChange = { on -> change({ api.setSmimeDefaults(identity.id, identity.sign, on) }) },
                        )
                    }
                }
            }
        }
        val note = when (overview.policy) {
            "available" -> t("Your administrator asks that mail be signed: every address with a certificate signs what it sends.")
            "required" -> t("Your administrator requires signed mail: an address without a certificate of yours cannot send.")
            else -> null
        }
        note?.let { Text(it, color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
        Text(
            t("Each message can still be changed in its More menu. Encrypting needs a certificate for every recipient; without one, the message is not sent."),
            color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
        )
    }

    Label(t("Certificates of others"))
    Card {
        data?.contacts?.forEach { other ->
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(other.email, color = c.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t("Until {when}", "when" to longTime(other.notAfter)), color = c.text3, fontSize = 12.sp)
                    if (other.revoked) Text(t("Revoked"), color = c.important, fontSize = 12.sp)
                }
                IconButton(onClick = { change({ api.removeSmimeContact(other.email) }) }, enabled = !busy) {
                    Icon(Icons.Outlined.Delete, t("Remove {name}", "name" to other.email), tint = c.text2)
                }
            }
            HorizontalDivider(color = c.line)
        }
        Column(Modifier.fillMaxWidth().clickable(enabled = !busy) { chooseCertificate.launch(arrayOf("application/pkix-cert", "application/x-x509-ca-cert", "application/x-pem-file", "*/*")) }.padding(16.dp)) {
            Text(t("Add a certificate"), color = c.text, fontSize = 15.sp)
            Text(t("Learned from the signed mail people send you, or added from a certificate file (.cer, .crt or .pem)."), color = c.text3, fontSize = 12.sp)
        }
    }
    problem?.let { Text(it, color = c.important, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }

    p12?.let { file ->
        AlertDialog(
            onDismissRequest = { if (!busy) p12 = null },
            title = { Text(t("Add a certificate")) },
            text = {
                OutlinedTextField(
                    value = password, onValueChange = { password = it }, singleLine = true, label = { Text(t("Its password")) },
                    visualTransformation = PasswordVisualTransformation(),
                )
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = { change({ api.addSmimeCertificate(file, password) }) { p12 = null; password = "" } }) {
                    Text(if (busy) t("Adding") else t("Add"), color = c.text)
                }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { p12 = null }) { Text(t("Cancel"), color = c.text2) } },
            containerColor = c.panel,
        )
    }
}

/** A smaller heading, for a part of a section. */
@Composable
private fun Label(text: String) {
    Text(text, color = Dk.colors.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
}

