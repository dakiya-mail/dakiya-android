package email.dakiya.android.push

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import email.dakiya.android.DakiyaApp
import email.dakiya.android.api.MoveTarget
import email.dakiya.android.api.SendRequest
import email.dakiya.android.ui.compose.quoted
import email.dakiya.android.ui.compose.responseSubject
import email.dakiya.android.ui.message.ReplyMode
import email.dakiya.android.i18n.t
import email.dakiya.android.api.asUser

/** Archive, Delete, Mark read and Reply, done from a mail notification without opening the app. */
class NotificationActions : BroadcastReceiver() {
    companion object {
        const val ARCHIVE = "email.dakiya.android.ARCHIVE"
        const val DELETE = "email.dakiya.android.DELETE"
        const val MARK_READ = "email.dakiya.android.MARK_READ"
        const val REPLY = "email.dakiya.android.REPLY"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as DakiyaApp
        val emailId = intent.getStringExtra(Notifier.EXTRA_EMAIL) ?: return
        val accountId = intent.getStringExtra(Notifier.EXTRA_ACCOUNT)
        // Made as the person the notification was for, whoever the app shows.
        val user = intent.getStringExtra(Notifier.EXTRA_USER)
        val replyText = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(Notifier.REPLY_TEXT)?.toString()?.trim()
        // Gone at once, so it feels done; put back as a problem if the server says no.
        Notifier.cancelMail(app, emailId, accountId)
        val pending = goAsync()
        val work = scope.launch {
            try {
                run {
                    asUser(user) { when (intent.action) {
                        // Out of reach (away from where Dakiya is served), these wait on the phone and are made once it can be reached.
                        ARCHIVE -> app.mail.actions.move(emailId, MoveTarget.Archive)
                        DELETE -> app.mail.actions.move(emailId, MoveTarget.Trash)
                        MARK_READ -> app.mail.actions.setFlags(emailId, unread = false)
                        REPLY -> if (!replyText.isNullOrEmpty()) reply(app, emailId, replyText)
                    } }
                }
            } catch (e: Exception) {
                val what = when (intent.action) { REPLY -> t("Your reply was not sent"); ARCHIVE -> t("The message was not archived"); DELETE -> t("The message was not deleted"); else -> t("The message was not marked read") }
                Notifier.failed(app, what, e.message ?: t("Dakiya could not be reached."))
            }
        }
        // Android gives a receiver about ten seconds. Finding that Dakiya cannot be reached can take longer: the work goes
        // on past that, to be kept on the phone and made later, rather than stopped and lost.
        scope.launch {
            withTimeoutOrNull(9_000) { work.join() }
            pending.finish()
        }
    }

    /** A reply as the app writes one: to whoever the message asks replies go to, from the address it came to, with the quote. */
    private suspend fun reply(app: DakiyaApp, emailId: String, text: String) {
        // The message as kept on the phone serves when Dakiya cannot be reached; so do the addresses last loaded.
        val email = app.mail.message(emailId).email
        val identities = runCatching { app.api.identities() }.getOrNull() ?: app.mail.identities.value
        val toAddresses = (email.to + email.cc).map { it.address.lowercase() }.toSet()
        val from = identities.firstOrNull { it.accountId == email.accountId && it.address.lowercase() in toAddresses }
            ?: identities.firstOrNull { it.accountId == email.accountId && it.isDefault }
            ?: identities.firstOrNull { it.accountId == email.accountId }
            ?: error(t("There is no address to reply from in this account."))
        app.mail.actions.send(
            SendRequest(
                identityId = from.id,
                to = email.replyTo.ifEmpty { email.from }.map { it.address },
                subject = responseSubject(email.subject, ReplyMode.Reply),
                text = text + quoted(email, ReplyMode.Reply),
                inReplyTo = emailId,
            ),
        )
        app.mail.actions.setFlags(emailId, unread = false)
    }
}
