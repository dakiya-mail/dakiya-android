package email.dakiya.android.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import email.dakiya.android.DakiyaApp

/** Where Firebase wakes the app: the message holds only an id, and what to show is fetched from Dakiya. */
class MessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        val app = application as DakiyaApp
        // Messages read or moved since, here or in another mail app: their notifications go. Only ids came.
        if (message.data["kind"] == "clear") {
            message.data["emails"].orEmpty().split(',').filter { it.isNotBlank() }.forEach { Notifier.cancelMail(app, it) }
            email.dakiya.android.widget.InboxWidget.refresh(app)
            return
        }
        val id = message.data["notification"] ?: return
        // Already off the main thread; Android allows a high-priority message about ten seconds.
        runBlocking { withTimeoutOrNull(9_000) { Notifier.fetchAndShow(app, id, message.data["kind"], message.data["user"]) } }
        if (message.data["kind"] == "mail") email.dakiya.android.widget.InboxWidget.refresh(app)
    }

    override fun onNewToken(token: String) {
        runBlocking { withTimeoutOrNull(9_000) { Push.tokenChanged(application as DakiyaApp, token) } }
    }
}
