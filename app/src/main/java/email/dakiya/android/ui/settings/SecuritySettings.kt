package email.dakiya.android.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import email.dakiya.android.DakiyaApp
import email.dakiya.android.api.AppPassword
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.SecurityEvent
import email.dakiya.android.api.SignInSession
import email.dakiya.android.api.TwoStepStart
import email.dakiya.android.api.User
import email.dakiya.android.data.GoogleSignIn
import email.dakiya.android.i18n.t
import email.dakiya.android.ui.theme.Dk

/** What a security event says, as the web words it. */
private fun eventLabel(kind: String): String = when (kind) {
    "sign_in" -> t("Signed in")
    "sign_in_failed" -> t("Wrong password tried")
    "code_failed" -> t("Right password, wrong two-step code")
    "password_changed" -> t("Password changed")
    "password_reset" -> t("Password replaced by an administrator")
    "two_step_on" -> t("Two-step sign-in turned on")
    "two_step_off" -> t("Two-step sign-in turned off")
    "two_step_reset" -> t("Two-step sign-in turned off by an administrator")
    "signed_out_elsewhere" -> t("Signed out another browser")
    "signed_out_by_admin" -> t("Signed out by an administrator")
    "password_reset_requested" -> t("A password reset link was asked for")
    "password_reset_by_link" -> t("Password changed with a reset link")
    "passkey_added" -> t("Passkey added")
    "passkey_removed" -> t("Passkey removed")
    "browser_trusted" -> t("Browser remembered: it will not be asked for a code for 30 days")
    "app_password_added" -> t("App password made")
    "app_password_removed" -> t("App password removed")
    "agent_added" -> t("AI agent key made")
    "agent_removed" -> t("AI agent key removed")
    "google_linked" -> t("Google account linked for signing in")
    "google_removed" -> t("Google account unlinked")
    else -> kind
}

private val WARNINGS = setOf("sign_in_failed", "code_failed", "password_reset", "two_step_reset", "password_reset_requested", "password_reset_by_link")

private fun copy(context: android.content.Context, text: String) {
    email.dakiya.android.data.copySecret(context, text)
    android.widget.Toast.makeText(context, t("Copied."), android.widget.Toast.LENGTH_SHORT).show()
}

/** Password, two-step sign-in, signing in with Google, app passwords, and where one is signed in. Passkeys are made on the web. */
@Composable
internal fun Security(api: DakiyaApi, start: User) {
    val c = Dk.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf(start) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { runCatching { api.me() }.getOrNull()?.let { user = it } }

    // ---- Password ----
    var changingPassword by remember { mutableStateOf(false) }
    Heading(t("Password"))
    // Someone who signs in with the organisation's directory has no Dakiya password to change.
    if (user.directory) {
        Card { Text(t("You sign in with your organisation's directory, which keeps your password. Change it where you change it for your other work accounts; Dakiya follows at once."), color = Dk.colors.text2, fontSize = 14.sp, modifier = Modifier.padding(16.dp)) }
    } else {
        Card { SettingRow(t("Change password"), t("The password you sign in to Dakiya with. It is separate from the passwords of your mail accounts."), onClick = { changingPassword = true }) }
    }
    if (changingPassword) {
        var current by remember { mutableStateOf("") }
        var next by remember { mutableStateOf("") }
        FormDialog(t("Change password"), canSave = current.isNotEmpty() && next.length >= 8, onDismiss = { changingPassword = false }, onSave = {
            api.changePassword(current, next)
            android.widget.Toast.makeText(context, t("Password changed."), android.widget.Toast.LENGTH_SHORT).show()
        }) {
            OutlinedTextField(current, { current = it }, singleLine = true, label = { Text(t("Current password")) }, visualTransformation = PasswordVisualTransformation())
            OutlinedTextField(next, { next = it }, singleLine = true, label = { Text(t("New password")) }, visualTransformation = PasswordVisualTransformation(), supportingText = { Text(t("At least 8 characters.")) })
        }
    }

    // ---- Two-step sign-in ----
    var setup by remember { mutableStateOf<TwoStepStart?>(null) }
    var recovery by remember { mutableStateOf<List<String>?>(null) }
    var turningOff by remember { mutableStateOf(false) }
    Heading(t("Two-step sign-in"))
    Card {
        if (user.twoStep) SettingRow(t("On"), t("A code from your authenticator app is asked for after your password."), onClick = null) {
            TextButton(onClick = { turningOff = true }) { Text(t("Turn off"), color = c.important) }
        } else SettingRow(t("Off"), t("Ask for a code from an authenticator app as well as your password."), onClick = null) {
            TextButton(onClick = { scope.launch { runCatching { setup = api.twoStepStart() }.onFailure { problem = it.message } } }) { Text(t("Set up"), color = c.text) }
        }
    }
    setup?.let { started ->
        var code by remember { mutableStateOf("") }
        FormDialog(t("Set up two-step sign-in"), saveLabel = t("Turn on"), canSave = code.length >= 6, onDismiss = { setup = null }, onSave = {
            recovery = api.twoStepConfirm(code.trim())
            user = api.me() ?: user
        }) {
            Text(t("Add Dakiya to your authenticator app, then enter the code it shows."), color = c.text2, fontSize = 13.sp)
            TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(started.uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { problem = t("No authenticator app on this phone opens it. Type the key into one instead.") } }) {
                Text(t("Open in authenticator app"), color = c.text)
            }
            Text(t("Or type this key into it:"), color = c.text3, fontSize = 12.sp)
            Text(started.secret.chunked(4).joinToString(" "), color = c.text, fontFamily = FontFamily.Monospace, fontSize = 14.sp)
            TextButton(onClick = { copy(context, started.secret) }) { Text(t("Copy the key"), color = c.text2) }
            OutlinedTextField(code, { code = it.filter(Char::isDigit).take(8) }, singleLine = true, label = { Text(t("Code")) })
        }
    }
    recovery?.let { codes ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {},
            title = { Text(t("Two-step sign-in is on")) },
            text = {
                Column {
                    Text(t("Keep these recovery codes somewhere safe. Each opens your account once if you lose your phone. They are not shown again."), color = c.text2, fontSize = 13.sp)
                    Text(codes.joinToString("\n"), color = c.text, fontFamily = FontFamily.Monospace, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = { TextButton(onClick = { recovery = null }) { Text(t("I have kept them"), color = c.text) } },
            dismissButton = { TextButton(onClick = { copy(context, codes.joinToString("\n")) }) { Text(t("Copy"), color = c.text2) } },
            containerColor = c.panel,
        )
    }
    if (turningOff) {
        var password by remember { mutableStateOf("") }
        FormDialog(t("Turn off two-step sign-in?"), saveLabel = t("Turn off"), canSave = password.isNotEmpty(), onDismiss = { turningOff = false }, onSave = {
            api.twoStepDisable(password)
            user = api.me() ?: user
        }) {
            Text(t("Only your password will be asked for. Enter it to go on."), color = c.text2, fontSize = 13.sp)
            OutlinedTextField(password, { password = it }, singleLine = true, label = { Text(t("Password")) }, visualTransformation = PasswordVisualTransformation())
        }
    }

    // ---- Google ----
    val app = context.applicationContext as DakiyaApp
    var googleOn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { googleOn = api.serverUrl?.let { api.googleOffered(it) } ?: false }
    // Back from Google: finished here, with the secret only this app holds.
    LaunchedEffect(Unit) {
        app.google.returned.collect { back ->
            val said = back?.let { GoogleSignIn.parse(it) } ?: return@collect
            if (said["purpose"] != "link") return@collect
            app.google.returned.value = null
            val ticket = said["ticket"]
            val secret = app.google.secret
            problem = when {
                said["outcome"] == "taken" -> t("That Google account is already linked to another Dakiya user.")
                said["outcome"] != "code" || ticket == null || secret == null -> t("Signing in with Google did not work. Try again, or sign in with your password.")
                else -> runCatching { user = api.googleLinkFinish(ticket, secret) }.exceptionOrNull()?.let { it.message ?: t("That could not be saved.") }
            }
            app.google.done()
        }
    }
    if (googleOn || user.google != null) {
        Heading(t("Sign in with Google"))
        Card {
            val linked = user.google
            if (linked != null) SettingRow(linked.email, t("Signs you in to Dakiya, as your password does."), onClick = null) {
                TextButton(onClick = { scope.launch { runCatching { user = api.googleUnlink() }.onFailure { problem = it.message } } }) { Text(t("Unlink"), color = c.important) }
            } else SettingRow(t("Link a Google account"), t("Then Google can sign you in to Dakiya instead of your password. Two-step sign-in still asks for its code."), onClick = {
                scope.launch {
                    runCatching {
                        val url = api.googleLinkStart(app.google.begin())
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }.onFailure { problem = it.message }
                }
            })
        }
    }

    // ---- App passwords ----
    var passwords by remember { mutableStateOf<List<AppPassword>?>(null) }
    var naming by remember { mutableStateOf(false) }
    var made by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { passwords = runCatching { api.appPasswords() }.getOrNull() }
    Heading(t("App passwords"))
    Card {
        passwords.orEmpty().forEach { p ->
            SettingRow(p.name, p.lastUsedAt?.let { t("Last used {when}", "when" to email.dakiya.android.ui.shortTime(it)) } ?: t("Never used"), onClick = null) {
                IconButton(onClick = { scope.launch { runCatching { api.removeAppPassword(p.id); passwords = api.appPasswords() }.onFailure { problem = it.message } } }) {
                    Icon(Icons.Outlined.Delete, t("Remove {name}", "name" to p.name), tint = c.text2)
                }
            }
            HorizontalDivider(color = c.line)
        }
        SettingRow(t("Make an app password"), t("For a phone's calendar and contacts, or another mail app, in place of your own password."), onClick = { naming = true })
    }
    if (naming) {
        var name by remember { mutableStateOf("") }
        FormDialog(t("Make an app password"), saveLabel = t("Make"), canSave = name.isNotBlank(), onDismiss = { naming = false }, onSave = {
            val result = api.addAppPassword(name.trim())
            passwords = result.appPasswords
            made = result.password
        }) {
            OutlinedTextField(name, { name = it.take(60) }, singleLine = true, label = { Text(t("What it is for")) }, placeholder = { Text(t("iPhone calendar"), color = c.text3) })
        }
    }
    made?.let { password ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {},
            title = { Text(t("Your app password")) },
            text = {
                Column {
                    Text(t("Type it where your sign-in is asked for. It is not shown again."), color = c.text2, fontSize = 13.sp)
                    Text(password, color = c.text, fontFamily = FontFamily.Monospace, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = { TextButton(onClick = { made = null }) { Text(t("Done"), color = c.text) } },
            dismissButton = { TextButton(onClick = { copy(context, password) }) { Text(t("Copy"), color = c.text2) } },
            containerColor = c.panel,
        )
    }

    // ---- Activity ----
    var sessions by remember { mutableStateOf<List<SignInSession>>(emptyList()) }
    var events by remember { mutableStateOf<List<SecurityEvent>>(emptyList()) }
    suspend fun loadActivity() { runCatching { api.activity() }.onSuccess { sessions = it.sessions; events = it.events } }
    LaunchedEffect(Unit) { loadActivity() }
    Heading(t("Signed in"))
    Card {
        sessions.forEachIndexed { i, s ->
            if (i > 0) HorizontalDivider(color = c.line)
            SettingRow(
                (if (s.current) t("This phone") + " · " else "") + deviceName(s.userAgent),
                t("{ip} · last seen {when}", "ip" to s.ip, "when" to email.dakiya.android.ui.shortTime(s.lastSeenAt)), onClick = null,
            ) {
                if (!s.current) TextButton(onClick = { scope.launch { runCatching { api.endSession(s.id) }.onFailure { problem = it.message }; loadActivity() } }) { Text(t("Sign out"), color = c.important) }
            }
        }
        if (sessions.count { !it.current } > 1) {
            HorizontalDivider(color = c.line)
            SettingRow(t("Sign out everywhere else"), null, onClick = { scope.launch { runCatching { api.signOutOthers() }.onFailure { problem = it.message }; loadActivity() } })
        }
    }
    if (events.isNotEmpty()) {
        Heading(t("Recent activity"))
        Card {
            events.take(30).forEachIndexed { i, e ->
                if (i > 0) HorizontalDivider(color = c.line)
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(eventLabel(e.kind), color = if (e.kind in WARNINGS) c.important else c.text, fontSize = 14.sp)
                    Text("${email.dakiya.android.ui.longTime(e.at)} · ${e.ip}", color = c.text3, fontSize = 12.sp)
                }
            }
        }
    }
    Note(t("Passkeys are added and removed on the web."))
    Problem(problem)
}

/** The Dakiya app by its phone's name; a browser as it calls itself. */
internal fun deviceName(userAgent: String): String {
    val app = Regex("^Dakiya-Android(?: \\((.+)\\))?$").find(userAgent) ?: return userAgent.take(60).ifBlank { t("Unknown") }
    return t("Dakiya app on {phone}", "phone" to app.groupValues[1].ifEmpty { "Android" })
}
