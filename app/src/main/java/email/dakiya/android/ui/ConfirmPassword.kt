package email.dakiya.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.i18n.t

/** Asks for the password when the server wants it again before going on, whichever screen asked. */
@Composable
fun ConfirmPassword(api: DakiyaApi) {
    var answer by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
    DisposableEffect(api) {
        val one = Mutex()
        val ask: suspend () -> Boolean = {
            one.withLock {
                val waiting = CompletableDeferred<Boolean>()
                answer = waiting
                try { waiting.await() } finally { answer = null }
            }
        }
        api.confirmPassword = ask
        onDispose {
            if (api.confirmPassword === ask) api.confirmPassword = null
            answer?.complete(false)
        }
    }
    answer?.let { waiting -> ConfirmPasswordDialog(api::confirm) { waiting.complete(it) } }
}

@Composable
internal fun ConfirmPasswordDialog(confirm: suspend (String) -> Unit, onDone: (Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { onDone(false) },
        title = { Text(t("Enter your password to go on")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(t("It is asked for before a new way to sign in is added, so nobody else can add one."))
                OutlinedTextField(
                    password,
                    { password = it },
                    label = { Text(t("Your password")) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    busy = true
                    problem = null
                    scope.launch {
                        try {
                            confirm(password)
                            onDone(true)
                        } catch (e: java.io.IOException) {
                            problem = e.message
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy && password.isNotEmpty(),
            ) { Text(if (busy) t("Checking") else t("Continue")) }
        },
        dismissButton = { TextButton(onClick = { onDone(false) }) { Text(t("Cancel")) } },
    )
}
