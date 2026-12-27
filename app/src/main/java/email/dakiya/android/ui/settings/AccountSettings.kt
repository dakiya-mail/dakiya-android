package email.dakiya.android.ui.settings

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import email.dakiya.android.api.Account
import email.dakiya.android.api.AccountChange
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.DiscoverResponse
import email.dakiya.android.api.MicrosoftStart
import email.dakiya.android.api.NewAccount
import email.dakiya.android.api.ServerSettings
import email.dakiya.android.data.MailStore
import email.dakiya.android.i18n.t
import email.dakiya.android.i18n.serverText
import email.dakiya.android.ui.theme.Dk

/** The marker colours an account may have, as the web offers them. */
val ACCOUNT_COLORS = listOf(
    "#8f8df5", "#e8894a", "#d58fd0", "#3fb7a0", "#6fb1ff", "#e5604d", "#d9a938", "#58b368",
    "#4bb4d1", "#b07fe8", "#e57fa3", "#a8b545", "#6f8df7", "#b98a6a", "#8c98a8", "#c9ccd2",
)

private fun colorOf(hex: String) = androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(hex))

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColorChoice(value: String, onChange: (String) -> Unit) {
    val c = Dk.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (hex in ACCOUNT_COLORS) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(colorOf(hex))
                    .then(if (hex.equals(value, ignoreCase = true)) Modifier.border(3.dp, c.text, CircleShape) else Modifier)
                    .clickable { onChange(hex) }.then(Modifier.semantics(mergeDescendants = true) { contentDescription = email.dakiya.android.ui.colourName(hex); role = Role.Button; selected = hex.equals(value, ignoreCase = true) }),
            )
        }
    }
}

/**
 * Connects another mailbox: the address is looked up first. Microsoft's are approved on Microsoft's page with a code;
 * others are added with their password (an app password for Gmail and Yahoo), the servers found filled in to change.
 */
@Composable
internal fun AddAccountDialog(api: DakiyaApi, mail: MailStore, taken: Int, onDone: () -> Unit) {
    val c = Dk.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var address by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(ACCOUNT_COLORS[taken % ACCOUNT_COLORS.size]) }
    var found by remember { mutableStateOf<DiscoverResponse?>(null) }
    var password by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var imapHost by remember { mutableStateOf("") }
    var imapPort by remember { mutableStateOf("993") }
    var imapSecurity by remember { mutableStateOf("tls") }
    var smtpHost by remember { mutableStateOf("") }
    var smtpPort by remember { mutableStateOf("465") }
    var smtpSecurity by remember { mutableStateOf("tls") }
    var showServers by remember { mutableStateOf(false) }
    var microsoft by remember { mutableStateOf<MicrosoftStart?>(null) }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    fun lookUp() {
        busy = true
        problem = null
        scope.launch {
            try {
                val d = api.discover(address.trim())
                found = d
                d.imap?.let { imapHost = it.host; imapPort = it.port.toString(); imapSecurity = it.security }
                d.smtp?.let { smtpHost = it.host; smtpPort = it.port.toString(); smtpSecurity = it.security }
                // Settings guessed, not known: shown, to be checked.
                showServers = d.source == "guess"
                if (d.kind == "microsoft") {
                    val started = api.microsoftStart(address.trim(), name.trim().ifEmpty { address.trim() }, color)
                    microsoft = started
                    while (true) {
                        delay(started.interval.coerceAtLeast(2) * 1000L)
                        val result = api.microsoftPoll(started.flowId)
                        if (result.status == "done") { mail.refresh(); done = true; break }
                        if (result.status == "failed") { problem = result.message ?: t("Microsoft did not let Dakiya in."); break }
                    }
                }
            } catch (e: Exception) {
                problem = e.message ?: t("Could not look up that address.")
            } finally {
                busy = false
            }
        }
    }

    fun add() {
        val d = found ?: return
        busy = true
        problem = null
        scope.launch {
            try {
                api.addAccount(
                    NewAccount(
                        kind = d.kind, address = address.trim(), displayName = name.trim().ifEmpty { address.trim() }, color = color,
                        username = username.trim().ifEmpty { null }, password = password,
                        imap = ServerSettings(imapHost.trim(), imapPort.toIntOrNull() ?: 993, imapSecurity),
                        smtp = ServerSettings(smtpHost.trim(), smtpPort.toIntOrNull() ?: 465, smtpSecurity),
                    ),
                )
                mail.refresh()
                done = true
            } catch (e: Exception) {
                problem = e.message ?: t("Could not connect.")
            } finally {
                busy = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy || microsoft != null) onDone() },
        containerColor = c.panel,
        title = { Text(t("Add a mail account")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val d = found
                when {
                    done -> Text(t("Connected. Its mail syncs in a moment."), color = c.text2)
                    microsoft != null -> {
                        val f = microsoft!!
                        Text(t("Open Microsoft's page, enter this code, and approve Dakiya. This window carries on by itself."), color = c.text2, fontSize = 14.sp)
                        Text(f.userCode, color = c.text, fontSize = 26.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = {
                            (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("code", f.userCode))
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(f.verificationUri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }) { Text(t("Copy code and open Microsoft"), color = c.text) }
                    }
                    d == null -> {
                        Field(t("Email address"), address, { address = it.trim().take(300) })
                        Field(t("Name"), name, { name = it.take(200) }, hint = t("Shown to recipients beside the address."))
                        Text(t("Colour"), color = c.text2, fontSize = 13.sp)
                        ColorChoice(color) { color = it }
                    }
                    !d.supported -> Text(
                        d.note?.let { serverText(it) } ?: t("This account cannot be added with a password here. Add it on the web."),
                        color = c.text2, fontSize = 14.sp,
                    )
                    else -> {
                        Text(address.trim(), color = c.text, fontSize = 15.sp)
                        d.note?.let { Text(serverText(it), color = c.text3, fontSize = 12.sp) }
                        // Signing in with Yahoo or Google, where this server is set up for it: no app password needed.
                        d.signIn?.takeIf { it == "yahoo" || it == "google" }?.let { provider ->
                            val app = context.applicationContext as email.dakiya.android.DakiyaApp
                            androidx.compose.material3.Button(
                                onClick = {
                                    busy = true
                                    problem = null
                                    scope.launch {
                                        try {
                                            val url = api.mailboxSignInStart(provider, address.trim(), name.trim(), color, app.google.begin())
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                            onDone()
                                        } catch (e: Exception) {
                                            problem = e.message ?: t("Could not connect.")
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                                enabled = !busy,
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = c.primaryBg, contentColor = c.primaryFg),
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(if (provider == "yahoo") t("Sign in with Yahoo") else t("Sign in with Google")) }
                            Text(t("Or with an app password:"), color = c.text3, fontSize = 12.sp)
                        }
                        when (d.provider) {
                            "gmail" -> Text(t("Gmail needs an app password: make one in your Google account under Security, 2-Step Verification, App passwords."), color = c.text3, fontSize = 12.sp)
                            "yahoo" -> Text(t("Yahoo needs an app password: make one in your Yahoo account under Account security."), color = c.text3, fontSize = 12.sp)
                            "icloud" -> Text(t("iCloud needs an app-specific password: make one at account.apple.com under Sign-In and Security."), color = c.text3, fontSize = 12.sp)
                        }
                        OutlinedTextField(
                            password, { password = it }, singleLine = true, label = { Text(t("Password")) }, modifier = Modifier.fillMaxWidth(),
                            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        )
                        Text(
                            if (showServers) t("Hide server settings") else t("Server settings"), color = c.text2, fontSize = 13.sp,
                            modifier = Modifier.clickable { showServers = !showServers },
                        )
                        if (showServers) {
                            Field(t("Login name"), username, { username = it.trim().take(300) }, hint = t("Empty: the email address."))
                            ServerFields(t("Incoming (IMAP)"), imapHost, { imapHost = it }, imapPort, { imapPort = it }, imapSecurity, { imapSecurity = it })
                            ServerFields(t("Outgoing (SMTP)"), smtpHost, { smtpHost = it }, smtpPort, { smtpPort = it }, smtpSecurity, { smtpSecurity = it })
                        }
                    }
                }
                Problem(problem)
            }
        },
        confirmButton = {
            val d = found
            when {
                done -> TextButton(onClick = onDone) { Text(t("Done"), color = c.text) }
                microsoft != null -> {}
                d == null -> TextButton(enabled = !busy && "@" in address, onClick = ::lookUp) { Text(if (busy) t("One moment") else t("Next"), color = c.text) }
                d.supported -> TextButton(enabled = !busy && password.isNotEmpty() && imapHost.isNotBlank() && smtpHost.isNotBlank(), onClick = ::add) { Text(if (busy) t("Connecting") else t("Connect"), color = c.text) }
                else -> TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(api.url("/"))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    onDone()
                }) { Text(t("Open the web"), color = c.text) }
            }
        },
        dismissButton = { if (!done) TextButton(onClick = onDone) { Text(t("Cancel"), color = c.text2) } },
    )
}

@Composable
private fun ServerFields(label: String, host: String, onHost: (String) -> Unit, port: String, onPort: (String) -> Unit, security: String, onSecurity: (String) -> Unit) {
    val c = Dk.colors
    Text(label, color = c.text2, fontSize = 13.sp)
    Field(t("Server"), host, { onHost(it.trim().take(300)) })
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(port, { onPort(it.filter(Char::isDigit).take(5)) }, singleLine = true, label = { Text(t("Port")) }, modifier = Modifier.size(width = 96.dp, height = 64.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        for ((value, name) in listOf("tls" to "SSL/TLS", "starttls" to "STARTTLS", "none" to t("None"))) {
            Text(name, color = if (security == value) c.text else c.text3, fontWeight = if (security == value) FontWeight.SemiBold else null, fontSize = 13.sp, modifier = Modifier.clickable {
                // The usual port for this way, when the port was the usual one for the way before.
                val usual = listOf("993" to "143", "465" to "587").find { port == it.first || port == it.second }
                if (usual != null && value != "none") onPort(if (value == "tls") usual.first else usual.second)
                onSecurity(value)
            })
        }
    }
}

/** An account's name and colour; and disconnecting it, after asking. Only for accounts one connected oneself. */
@Composable
internal fun EditAccountDialog(api: DakiyaApi, mail: MailStore, account: Account, onDone: () -> Unit) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(account.displayName) }
    var color by remember { mutableStateOf(account.color.ifBlank { ACCOUNT_COLORS[0] }) }
    var removing by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    if (removing) {
        AlertDialog(
            onDismissRequest = { removing = false },
            containerColor = c.panel,
            title = { Text(t("Remove {address}?", "address" to account.address)) },
            text = { Text(t("Dakiya stops syncing it and forgets what it kept of it. The mail stays on its own server, untouched."), color = c.text2) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        runCatching { api.removeAccount(account.id); mail.refresh() }.onSuccess { onDone() }.onFailure { problem = it.message; removing = false }
                    }
                }) { Text(t("Remove"), color = c.important) }
            },
            dismissButton = { TextButton(onClick = { removing = false }) { Text(t("Cancel"), color = c.text2) } },
        )
        return
    }
    FormDialog(account.address, onDismiss = onDone, onSave = {
        api.updateAccount(account.id, AccountChange(displayName = name.trim(), color = color))
        mail.refresh()
    }) {
        Field(t("Name"), name, { name = it.take(200) }, hint = t("Shown to recipients beside the address."))
        Text(t("Colour"), color = c.text2, fontSize = 13.sp)
        ColorChoice(color) { color = it }
        TextButton(onClick = { removing = true }) { Text(t("Remove this account"), color = c.important) }
        Problem(problem)
    }
}
