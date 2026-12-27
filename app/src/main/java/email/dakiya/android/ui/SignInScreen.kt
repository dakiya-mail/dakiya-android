package email.dakiya.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.runtime.key
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.fragment.app.FragmentActivity
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalAutofillManager
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import email.dakiya.android.data.BiometricSignIn
import email.dakiya.android.data.GoogleSignIn
import email.dakiya.android.data.SavedSignIn
import email.dakiya.android.data.SignInForgotten
import email.dakiya.android.api.ApiException
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.User
import email.dakiya.android.ui.theme.Dk
import email.dakiya.android.i18n.t

/**
 * Signing in; or, given who is signed in already ([adding]), signing another person in beside them, on the same
 * server, both staying signed in on the phone.
 */
@Composable
fun SignInScreen(api: DakiyaApi, biometric: BiometricSignIn, google: GoogleSignIn, adding: String? = null, onCancel: () -> Unit = {}, onSignedIn: (User) -> Unit) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current as FragmentActivity
    val autofill = LocalAutofillManager.current
    // No server is built in: the one used before, else the person names theirs.
    // Its address is shown without https://, and with http://, which is not usual.
    var server by rememberSaveable { mutableStateOf(api.serverUrl?.substringAfter("://") ?: "") }
    var scheme by rememberSaveable { mutableStateOf(if (api.serverUrl?.startsWith("http://") == true) "http://" else "https://") }
    var checked by rememberSaveable { mutableStateOf(api.serverUrl?.let { api.checksCertificate(it) } ?: true) }
    var editingServer by rememberSaveable { mutableStateOf(api.serverUrl == null) }
    val add = adding != null
    // One sign-in is kept behind the fingerprint: the first person's, not one added beside them.
    val canFingerprint = remember { !add && biometric.available() }
    // Whose sign-in is kept behind the fingerprint, if anyone's.
    var saved by remember { mutableStateOf(if (canFingerprint) biometric.email else null) }
    var email by rememberSaveable { mutableStateOf(if (add) "" else saved ?: "") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var askCode by rememberSaveable { mutableStateOf(false) }
    var remember by rememberSaveable { mutableStateOf(true) }
    var useFingerprint by rememberSaveable { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // Whether the server offers Google; and, back from Google with two-step sign-in on, the ticket the code goes with.
    var googleOn by remember { mutableStateOf(false) }
    var googleTicket by rememberSaveable { mutableStateOf<String?>(null) }
    // As on the web: making a login, where the server allows it; and a link to choose a new password, where it can send one.
    var signupOn by remember { mutableStateOf(false) }
    var signingUp by rememberSaveable { mutableStateOf(false) }
    var resetOn by remember { mutableStateOf<Boolean?>(null) }
    var forgetting by rememberSaveable { mutableStateOf(false) }

    fun address() = scheme + server.trim().trimEnd('/')

    /** Points the app at the server named, its certificate checked or not as chosen. */
    fun useServer(): String = address().also {
        api.checkCertificate(it, checked)
        api.use(it)
    }

    /** Whether the server takes sign-ins only over https though http was chosen; the address is then put right, before anything secret is sent. */
    suspend fun movedToHttps(address: String): Boolean {
        if (!address.startsWith("http://") || !api.movesToHttps(address)) return false
        scheme = "https://"
        error = t("This server uses https, so its address was changed to that. Sign in again.")
        return true
    }

    fun submit() {
        if (busy || server.isBlank() || email.isBlank() || password.isEmpty()) return
        busy = true
        error = null
        scope.launch {
            try {
                val address = useServer()
                if (movedToHttps(address)) return@launch
                val user = if (signingUp) api.signUp(email.trim(), password) else api.signIn(email.trim(), password, code.trim().takeIf { askCode }, remember, add)
                // A password that worked: the autofill service may offer to save it.
                autofill?.commit()
                // Offered once signed in, so only a password that works is kept.
                if (canFingerprint && useFingerprint && saved != email.trim()) {
                    runCatching { biometric.save(activity, SavedSignIn(address, email.trim(), password)) }
                }
                onSignedIn(user)
            } catch (e: ApiException) {
                if (e.code == "code_required") {
                    askCode = true
                    error = null
                } else {
                    error = e.message
                }
            } catch (e: Exception) {
                error = e.message ?: t("Could not sign in.")
            } finally {
                busy = false
            }
        }
    }

    fun fingerprint() {
        if (busy) return
        error = null
        scope.launch {
            busy = true
            try {
                val kept = biometric.unlock(activity) ?: return@launch
                api.serverUrl = kept.server
                server = kept.server.substringAfter("://")
                scheme = if (kept.server.startsWith("http://")) "http://" else "https://"
                checked = api.checksCertificate(kept.server)
                email = kept.email
                try {
                    onSignedIn(api.signIn(kept.email, kept.password, null, true))
                } catch (e: ApiException) {
                    when {
                        // This phone is no longer trusted for two-step sign-in: the code is asked, the password already given.
                        e.code == "code_required" -> { password = kept.password; askCode = true }
                        e.code == "invalid_login" -> {
                            biometric.forget()
                            saved = null
                            error = t("Your password has changed. Sign in with the new one to use your fingerprint again.")
                        }
                        else -> error = e.message
                    }
                }
            } catch (e: SignInForgotten) {
                saved = null
                error = e.message
            } catch (e: Exception) {
                error = e.message ?: t("Could not sign in.")
            } finally {
                busy = false
            }
        }
    }

    // Asked of the server named, once typing stops.
    LaunchedEffect(server, scheme, checked) {
        googleOn = false
        signupOn = false
        resetOn = null
        if (server.isBlank()) return@LaunchedEffect
        kotlinx.coroutines.delay(500)
        api.checkCertificate(address(), checked)
        val options = api.authOptions(address())
        googleOn = options?.google ?: false
        signupOn = options?.allowSignup ?: false
        resetOn = api.resetAvailable(address())
    }

    /** Opens Google in the browser; it comes back to the app's own address, read below. */
    fun startGoogle() {
        if (busy || server.isBlank()) return
        busy = true
        error = null
        scope.launch {
            try {
                if (movedToHttps(useServer())) return@launch
                val url = api.googleStart(google.begin(), add)
                activity.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
            } catch (e: Exception) {
                error = e.message ?: t("Could not sign in.")
            } finally {
                busy = false
            }
        }
    }

    /** Back from Google: the session for the ticket, with the two-step code when the server asks for one. */
    fun finishGoogle(ticket: String, code: String?) {
        val secret = google.secret
        if (secret == null) {
            googleTicket = null
            error = t("That sign-in with Google has run out. Start again.")
            return
        }
        busy = true
        error = null
        scope.launch {
            try {
                val user = api.googleFinish(ticket, secret, code?.trim(), remember)
                google.done()
                onSignedIn(user)
            } catch (e: ApiException) {
                when (e.code) {
                    "code_required" -> googleTicket = ticket
                    "google_expired", "disabled" -> { google.done(); googleTicket = null; error = e.message }
                    else -> error = e.message
                }
            } catch (e: Exception) {
                error = e.message ?: t("Could not sign in.")
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) {
        google.returned.collect { address ->
            if (address == null) return@collect
            google.returned.value = null
            val back = GoogleSignIn.parse(address)
            val ticket = back["ticket"]
            if (back["outcome"] == "code" && ticket != null) return@collect finishGoogle(ticket, null)
            google.done()
            error = when (back["outcome"]) {
                "unknown" -> t("No Dakiya user has {email} linked to sign in with. Sign in with your password, then link Google under Settings › Security.", "email" to back["email"].orEmpty())
                "disabled" -> t("This user has been disabled. Ask an administrator.")
                "declined" -> t("Google was not given permission, so you are not signed in.")
                else -> t("Signing in with Google did not work. Try again, or sign in with your password.")
            }
        }
    }

    // Kept behind a fingerprint: asked for at once, as other mail apps do; the password form stays beneath.
    LaunchedEffect(Unit) { if (saved != null) fingerprint() }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.bg)
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(72.dp))
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (add) {
                Text(t("Add another account"), fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                Text(t("Sign in with another Dakiya login. You stay signed in as {email}, and can switch between them in Settings.", "email" to adding.orEmpty()), color = c.text3, fontSize = 14.sp)
            } else if (signingUp) {
                Text(t("Create your Dakiya login"), fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                Text(t("This login is for Dakiya itself. You add your mail accounts next."), color = c.text3, fontSize = 14.sp)
            } else {
                Text(t("Dakiya"), fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                Text(t("Mail from all your accounts in one place."), color = c.text3, fontSize = 14.sp)
            }
            Spacer(Modifier.height(8.dp))

            val ticket = googleTicket
            if (ticket != null) {
                Text(t("Signed in with Google. Two-step sign-in is on, so enter the code from your authenticator app as well."), color = c.text2, fontSize = 13.sp)
                CodeField(code, { code = it }) { if (code.isNotBlank() && !busy) finishGoogle(ticket, code) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = remember, onCheckedChange = { remember = it })
                    Text(t("Don't ask for a code on this phone again"), color = c.text2, fontSize = 13.sp)
                }
                error?.let { Text(it, color = c.important, fontSize = 13.sp) }
                Button(
                    onClick = { finishGoogle(ticket, code) },
                    enabled = !busy && code.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = c.primaryBg, contentColor = c.primaryFg),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    if (busy) CircularProgressIndicator(Modifier.height(20.dp), color = c.text2, strokeWidth = 2.dp) else Text(t("Sign in"))
                }
                TextButton(onClick = { google.done(); googleTicket = null; code = ""; error = null }) { Text(t("Cancel"), color = c.text2) }
            } else {
                saved?.takeIf { !signingUp }?.let { who ->
                    Button(
                        onClick = ::fingerprint,
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = c.primaryBg, contentColor = c.primaryFg),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        Icon(Icons.Filled.Fingerprint, null, Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(t("Sign in as {who}", "who" to who), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(t("Or with your password"), color = c.text3, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                }

                if (editingServer) {
                    ServerField(server, scheme, onServer = { typed ->
                        // Another server starts checked, whatever was chosen for the last one.
                        if (typed.trim() != server.trim()) checked = true
                        val said = listOf("https://", "http://").firstOrNull { typed.trim().startsWith(it, ignoreCase = true) }
                        if (said != null) scheme = said
                        server = if (said != null) typed.trim().drop(said.length) else typed
                    }, onScheme = { scheme = it })
                    // One control, words and all, so that a screen reader says what it is for.
                    if (scheme == "https://") Row(
                        Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox) { checked = it }.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Text(t("Verify the server's certificate"), color = c.text2, fontSize = 13.sp)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (scheme == "http://") scheme + server else server, color = c.text2, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        // Another person is added on the same server.
                        if (!add) TextButton(onClick = { editingServer = true }) { Text(t("Change"), color = c.text2) }
                    }
                }
                if (scheme == "http://") Text(t("Anyone on the network can read your password and mail. Use http only to test, on a network you trust."), color = c.important, fontSize = 13.sp)
                else if (!checked) Text(t("The app cannot tell your server from someone pretending to be it, who could take your password. Leave this off only to test a server of your own."), color = c.important, fontSize = 13.sp)
                OutlinedTextField(
                    value = email, onValueChange = { email = it }, label = { Text(t("Email")) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    // Password managers (Google, Bitwarden, 1Password…) fill and save these.
                    modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.Username + ContentType.EmailAddress },
                )
                OutlinedTextField(
                    value = password, onValueChange = { password = it }, label = { Text(if (signingUp) t("Password (at least 10 characters)") else t("Password")) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (askCode) ImeAction.Next else ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { submit() }), modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.Password },
                )
                if (askCode) {
                    CodeField(code, { code = it }) { submit() }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = remember, onCheckedChange = { remember = it })
                        Text(t("Don't ask for a code on this phone again"), color = c.text2, fontSize = 13.sp)
                    }
                }
                if (canFingerprint && saved != email.trim()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = useFingerprint, onCheckedChange = { useFingerprint = it })
                        Text(t("Sign in with my fingerprint next time"), color = c.text2, fontSize = 13.sp)
                    }
                }
                error?.let { Text(it, color = c.important, fontSize = 13.sp) }
                Button(
                    onClick = ::submit,
                    enabled = !busy && server.isNotBlank() && email.isNotBlank() && password.isNotEmpty() && (!askCode || code.isNotBlank()),
                    colors = ButtonDefaults.buttonColors(containerColor = if (saved != null) c.panel else c.primaryBg, contentColor = if (saved != null) c.text else c.primaryFg),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    if (busy) CircularProgressIndicator(Modifier.height(20.dp), color = c.text2, strokeWidth = 2.dp) else Text(if (signingUp) t("Create login") else t("Sign in"))
                }
                if (!add && !signingUp) TextButton(onClick = { forgetting = true }, enabled = !busy) { Text(t("Forgot your password?"), color = c.text2) }
                if (!add && (signupOn || signingUp)) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (signingUp) t("Already have a login?") else t("First time here?"), color = c.text3, fontSize = 13.sp)
                    TextButton(onClick = { signingUp = !signingUp; askCode = false; code = ""; error = null }, enabled = !busy) {
                        Text(if (signingUp) t("Sign in") else t("Create a login"), color = c.text2)
                    }
                }
                if (googleOn && !signingUp) {
                    Button(
                        onClick = ::startGoogle,
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = c.panel, contentColor = c.text),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text(t("Sign in with Google")) }
                }
                if (add) TextButton(onClick = onCancel, enabled = !busy) { Text(t("Cancel"), color = c.text2) }
            }
        }
    }
    if (forgetting) ForgotPasswordDialog(api, ::useServer, resetOn, email.trim()) { forgetting = false }
}

/** The server's address, with https:// or http:// chosen before it; one typed or pasted with either is taken as it says. */
@Composable
private fun ServerField(server: String, scheme: String, onServer: (String) -> Unit, onScheme: (String) -> Unit) {
    val c = Dk.colors
    var choosing by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = server, onValueChange = onServer, label = { Text(t("Server")) }, placeholder = { Text("mail.example.com", color = c.text3) }, singleLine = true,
        leadingIcon = {
            Box {
                TextButton(onClick = { choosing = true }, modifier = Modifier.padding(start = 4.dp)) {
                    Text(scheme, color = if (scheme == "http://") c.important else c.text2, fontSize = 14.sp)
                    Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(18.dp), tint = c.text3)
                }
                DkMenu(choosing, { choosing = false }) {
                    for (each in listOf("https://", "http://")) DkMenuItem(each, onClick = { onScheme(each); choosing = false }, checked = each == scheme)
                }
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth(),
    )
}

/** The code of two-step sign-in, asked for as soon as it shows: digits from the app, or a recovery code, which has letters. */
@Composable
private fun CodeField(code: String, onCode: (String) -> Unit, onGo: () -> Unit) {
    val c = Dk.colors
    var recovery by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(recovery) { runCatching { focus.requestFocus() } }
    Column {
        Text(if (recovery) t("Enter one of the recovery codes you kept when you turned on two-step sign-in.") else t("Two-step sign-in is on. Enter the code from your authenticator app."), color = c.text2, fontSize = 13.sp)
        // A new field for each, as a keyboard already open does not change with its field.
        key(recovery) {
            OutlinedTextField(
                value = code, onValueChange = onCode, label = { Text(if (recovery) t("Recovery code") else t("Code")) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = if (recovery) KeyboardType.Ascii else KeyboardType.Number, autoCorrectEnabled = false, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onGo() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentType = ContentType.SmsOtpCode },
            )
        }
        TextButton(onClick = { recovery = !recovery; onCode("") }) { Text(if (recovery) t("Use the authenticator app") else t("Use a recovery code"), color = c.text2, fontSize = 13.sp) }
    }
}

/**
 * A link to choose a new password, as the web asks for one: sent to the personal address an administrator noted for the
 * sign-in (not its Dakiya mailbox). The answer is the same whether or not the sign-in exists. The link opens the web.
 */
@Composable
private fun ForgotPasswordDialog(api: DakiyaApi, useServer: () -> String, available: Boolean?, start: String, onDone: () -> Unit) {
    val c = Dk.colors
    val scope = rememberCoroutineScope()
    var who by remember { mutableStateOf(start) }
    var busy by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDone, containerColor = c.panel,
        title = { Text(t("Forgot your password?"), fontSize = 18.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    available == false -> Text(t("This server cannot send password links yet. Ask an administrator to set a new password for you."), color = c.text2, fontSize = 14.sp)
                    sent -> Text(t("If that sign-in has a contact address on file, a link to choose a new password is on its way there. It works once, for an hour. No email after a few minutes? Ask an administrator."), color = c.text2, fontSize = 14.sp)
                    else -> {
                        Text(t("A link to choose a new one is sent to the personal address an administrator noted for you, not to your Dakiya mailbox."), color = c.text2, fontSize = 14.sp)
                        OutlinedTextField(who, { who = it }, singleLine = true, label = { Text(t("Email or sign-in name")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
                    }
                }
                problem?.let { Text(it, color = c.important, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            if (available != false && !sent) TextButton(enabled = !busy && who.isNotBlank(), onClick = {
                busy = true
                problem = null
                scope.launch {
                    runCatching {
                        useServer()
                        api.forgotPassword(who.trim())
                    }.onSuccess { sent = true }.onFailure { problem = it.message }
                    busy = false
                }
            }) { Text(if (busy) t("One moment") else t("Send the link"), color = c.text) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(if (available == false || sent) t("Close") else t("Cancel"), color = c.text2) } },
    )
}
