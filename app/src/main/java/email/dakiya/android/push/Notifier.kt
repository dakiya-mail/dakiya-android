package email.dakiya.android.push

import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import email.dakiya.android.DakiyaApp
import email.dakiya.android.MainActivity
import email.dakiya.android.R
import email.dakiya.android.api.ApiException
import email.dakiya.android.api.allows
import email.dakiya.android.api.PhoneMailItem
import email.dakiya.android.api.PhoneNotification
import email.dakiya.android.ui.initials
import java.time.Instant
import email.dakiya.android.i18n.t

/**
 * Shows what the server sent: new mail (one notification per message with its sender's picture, grouped per
 * account), calendar reminders, and problems. Each kind has its own Android channel, mail one per account, so sound
 * and vibration are set for each in Android's settings.
 */
object Notifier {
    const val OPEN_EMAIL = "email.dakiya.android.OPEN_EMAIL"
    const val OPEN_CALENDAR = "email.dakiya.android.OPEN_CALENDAR"
    const val EXTRA_EMAIL = "email"
    const val EXTRA_ACCOUNT = "account"
    /** Whose notification it is, of the sign-ins on the phone. */
    const val EXTRA_USER = "user"
    const val REPLY_TEXT = "reply"

    private const val REMINDERS = "reminders"
    private const val PROBLEMS = "problems"
    private const val MAIL_GROUP = "mail"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannelGroup(NotificationChannelGroup(MAIL_GROUP, t("New mail")))
        manager.createNotificationChannel(NotificationChannel(REMINDERS, t("Calendar reminders"), NotificationManager.IMPORTANCE_HIGH))
        // The team workflow's channel, from before it was set aside (2026-10-27): gone from the phone's settings too.
        manager.deleteNotificationChannel("team")
        manager.createNotificationChannel(
            NotificationChannel(PROBLEMS, t("Problems"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = t("A password a mail server stopped taking, a scheduled message that could not go")
            },
        )
    }

    /** Each account's mail its own channel, named by its address, so one can be quiet and another ring. */
    private fun mailChannel(context: Context, accountId: String, address: String): String {
        val id = "mail-$accountId"
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(id, address.ifBlank { t("Mail") }, NotificationManager.IMPORTANCE_HIGH).apply { group = MAIL_GROUP },
        )
        return id
    }

    fun mailId(emailId: String) = "mail:$emailId".hashCode()
    private fun summaryId(accountId: String) = "summary:$accountId".hashCode()
    private fun groupOf(accountId: String) = "mail-$accountId"

    /**
     * Fetches what a notification says from Dakiya and shows it. Google only brought the id and its kind, so when
     * Dakiya cannot be reached (away from where it is served) new mail is still told, without what it is; and a
     * sign-in the server no longer takes is told rather than nothing showing.
     */
    suspend fun fetchAndShow(app: DakiyaApp, id: String, kind: String?, user: String? = null) {
        if (!app.api.hasSession) return signInAgain(app)
        // Fetched as the person it is for, whoever the app shows.
        val notification = try {
            email.dakiya.android.api.asUser(user) { app.api.notification(id) }.copy(user = user)
        } catch (e: ApiException) {
            // Someone else's, whose sign-in has left the phone, while others stay: nothing to say.
            if (e.status == 401 && (user == null || user == app.api.current || !app.api.hasSession)) signInAgain(app)
            return
        } catch (_: Exception) {
            if (kind == "mail") unreachable(app)
            return
        }
        show(app, notification)
    }

    private fun signInAgain(app: DakiyaApp) = post(
        app, "sign-in".hashCode(),
        simple(app, PROBLEMS, PhoneNotification(kind = "problem", title = t("Sign in to Dakiya again"), body = t("Dakiya has something to show you, but this phone is no longer signed in.")), openApp(app)),
    )

    private fun unreachable(app: DakiyaApp) {
        val channel = "mail-unreached"
        app.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channel, t("New mail Dakiya could not load"), NotificationManager.IMPORTANCE_HIGH).apply { group = MAIL_GROUP },
        )
        post(
            app, "unreached".hashCode(),
            simple(app, channel, PhoneNotification(kind = "mail", title = t("New mail"), body = t("Dakiya could not be reached to show it. Open Dakiya where it can be.")), openApp(app))
                .setCategory(NotificationCompat.CATEGORY_EMAIL),
        )
    }

    suspend fun show(app: DakiyaApp, n: PhoneNotification) {
        if (!NotificationManagerCompat.from(app).areNotificationsEnabled()) return
        when (n.kind) {
            "mail" -> showMail(app, n)
            "reminder" -> post(app, "reminder:${n.eventId}".hashCode(), simple(app, REMINDERS, n, openCalendar(app, n.user)).setCategory(NotificationCompat.CATEGORY_REMINDER))
            else -> post(app, "${n.kind}:${n.title}".hashCode(), simple(app, PROBLEMS, n, openApp(app)).setCategory(NotificationCompat.CATEGORY_ERROR))
        }
    }

    private fun simple(context: Context, channel: String, n: PhoneNotification, open: PendingIntent) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(n.title)
            .setContentText(n.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(n.body))
            .setContentIntent(open)
            .setAutoCancel(true)

    private suspend fun showMail(app: DakiyaApp, n: PhoneNotification) {
        val accountId = n.accountId ?: return
        val address = n.accountAddress.orEmpty()
        val channel = mailChannel(app, accountId, address)
        // The buttons are those of the person the mail is for, asked now (a role may have changed), else as last told.
        runCatching { email.dakiya.android.api.asUser(n.user) { app.api.me() } }.getOrNull()?.let { app.keepRole(it) }
        val permissions = app.permissionsOf(n.user)
        // Oldest first, so the newest is on top.
        for (message in n.messages.reversed()) {
            val picture = email.dakiya.android.api.asUser(n.user) { app.api.notificationPicture(message.id) }?.let { circle(it) } ?: initialsPicture(message.from.name ?: message.from.address)
            post(app, mailId(message.id), mailNotification(app, channel, accountId, address, message, picture, n.user, permissions))
        }
        updateSummary(app, accountId, address, channel)
    }

    private fun mailNotification(context: Context, channel: String, accountId: String, address: String, m: PhoneMailItem, picture: Bitmap?, user: String?, permissions: Map<String, String>): NotificationCompat.Builder {
        val sender = m.from.name?.takeIf { it.isNotBlank() } ?: m.from.address
        val subject = m.subject.ifBlank { t("(no subject)") }
        // With the screen locked and private notifications hidden, Android shows this instead.
        val public = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(t("New mail"))
            .setContentText(address)
            .build()
        val reply = RemoteInput.Builder(REPLY_TEXT).setLabel(t("Reply to {sender}", "sender" to sender)).build()
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notify)
            .setLargeIcon(picture)
            .setContentTitle(sender)
            .setContentText(subject)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (m.preview.isBlank()) subject else "$subject\n${m.preview}"))
            .setSubText(address)
            .setWhen(runCatching { Instant.parse(m.receivedAt).toEpochMilli() }.getOrDefault(System.currentTimeMillis()))
            .setShowWhen(true)
            .setCategory(NotificationCompat.CATEGORY_EMAIL)
            .setGroup(groupOf(accountId))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setAutoCancel(true)
            .setContentIntent(openEmail(context, m.id, user))
            // With the phone locked, these ask for it to be unlocked first (Android 12 and later).
            .addAction(NotificationCompat.Action.Builder(0, t("Archive"), action(context, NotificationActions.ARCHIVE, m.id, accountId, user)).setAuthenticationRequired(true).build())
            .apply { if (allows(permissions, "mail_delete")) addAction(NotificationCompat.Action.Builder(0, t("Delete"), action(context, NotificationActions.DELETE, m.id, accountId, user)).setAuthenticationRequired(true).build()) }
            .apply {
                if (allows(permissions, "mail_send")) {
                    addAction(
                        NotificationCompat.Action.Builder(0, t("Reply"), action(context, NotificationActions.REPLY, m.id, accountId, user, mutable = true))
                            .addRemoteInput(reply)
                            .setAllowGeneratedReplies(true)
                            .setAuthenticationRequired(true)
                            .build(),
                    )
                }
            }
            .addAction(NotificationCompat.Action.Builder(0, t("Mark read"), action(context, NotificationActions.MARK_READ, m.id, accountId, user)).build())
    }

    /** The summary over an account's mail notifications: Android folds them under it once there are several. */
    private fun updateSummary(context: Context, accountId: String, address: String, channel: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val group = groupOf(accountId)
        val shown = manager.activeNotifications.filter { it.notification.group == group && it.id != summaryId(accountId) }
        if (shown.isEmpty()) return manager.cancel(summaryId(accountId))
        val lines = NotificationCompat.InboxStyle().setSummaryText(address)
        shown.sortedByDescending { it.notification.`when` }.take(6).forEach { s ->
            val extras = s.notification.extras
            lines.addLine("${extras.getCharSequence(NotificationCompat.EXTRA_TITLE)}  ${extras.getCharSequence(NotificationCompat.EXTRA_TEXT)}")
        }
        val title = email.dakiya.android.i18n.tn(shown.size, "{n} new message", "{n} new messages")
        post(
            context, summaryId(accountId),
            NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(title)
                .setContentText(address)
                .setStyle(lines.setBigContentTitle(title))
                .setGroup(group)
                .setGroupSummary(true)
                // The messages under it have sounded already.
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setContentIntent(openApp(context)),
        )
    }

    /** Takes a message's notification away: read, archived or opened, here or from the notification. */
    fun cancelMail(context: Context, emailId: String, accountId: String? = null) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val id = mailId(emailId)
        val account = accountId ?: manager.activeNotifications.firstOrNull { it.id == id }?.notification?.group?.removePrefix("mail-")
        manager.cancel(id)
        if (account == null) return
        val left = manager.activeNotifications.count { it.notification.group == groupOf(account) && it.id != summaryId(account) }
        if (left == 0) manager.cancel(summaryId(account))
    }

    private fun post(context: Context, id: Int, builder: NotificationCompat.Builder) {
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (_: SecurityException) {
            // Notifications not allowed: nothing to show.
        }
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openCalendar(context: Context, user: String?): PendingIntent = PendingIntent.getActivity(
        context, 1,
        Intent(context, MainActivity::class.java).setAction(OPEN_CALENDAR).putExtra(EXTRA_USER, user).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openEmail(context: Context, emailId: String, user: String?): PendingIntent = PendingIntent.getActivity(
        context, mailId(emailId),
        Intent(context, MainActivity::class.java).setAction(OPEN_EMAIL).putExtra(EXTRA_EMAIL, emailId).putExtra(EXTRA_USER, user)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(context: Context, what: String, emailId: String, accountId: String, user: String?, mutable: Boolean = false): PendingIntent = PendingIntent.getBroadcast(
        context, "$what:$emailId".hashCode(),
        Intent(context, NotificationActions::class.java).setAction(what).putExtra(EXTRA_EMAIL, emailId).putExtra(EXTRA_ACCOUNT, accountId).putExtra(EXTRA_USER, user),
        // A reply's text is added to the intent by Android, so that one has to stay changeable.
        (if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE) or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /**
     * Something done while out of reach that the server refused once it could be reached: a message gone meanwhile,
     * say. A message that could not be sent keeps its words here, so they are not lost.
     */
    fun refused(context: Context, action: email.dakiya.android.data.WaitingAction, why: String) {
        val (title, body) = when (action) {
            is email.dakiya.android.data.WaitingAction.Send ->
                t("\"{subject}\" could not be sent", "subject" to action.request.subject.ifBlank { t("(no subject)") }) to t("{why}\n\nWhat you wrote:\n{text}", "why" to why, "text" to action.request.text)
            is email.dakiya.android.data.WaitingAction.Move -> t("A message could not be moved") to t("Done while offline, refused once Dakiya could be reached: {why}", "why" to why)
            is email.dakiya.android.data.WaitingAction.Flags -> t("A message could not be marked") to t("Done while offline, refused once Dakiya could be reached: {why}", "why" to why)
            // A draft keeps its words here too, should the server not take it.
            is email.dakiya.android.data.WaitingAction.SaveDraft ->
                t("A draft could not be saved") to "$why\n\n${action.input.subject.ifBlank { "(no subject)" }}\n${action.input.text}"
            is email.dakiya.android.data.WaitingAction.DeleteDraft -> t("A draft could not be discarded") to t("Done while offline, refused once Dakiya could be reached: {why}", "why" to why)
            is email.dakiya.android.data.WaitingAction.Tag -> t("Messages could not be tagged") to t("Done while offline, refused once Dakiya could be reached: {why}", "why" to why)
            is email.dakiya.android.data.WaitingAction.Snooze -> (if (action.until == null) t("Messages could not be brought back") else t("Messages could not be snoozed")) to t("Done while offline, refused once Dakiya could be reached: {why}", "why" to why)
            is email.dakiya.android.data.WaitingAction.Later -> t("The reply-later pile could not be changed") to t("Done while offline, refused once Dakiya could be reached: {why}", "why" to why)
        }
        post(context, (title + body).hashCode(), simple(context, PROBLEMS, PhoneNotification(kind = "problem", title = title, body = body), openApp(context)))
    }

    /** A reply sent offline, held back because its conversation changed meanwhile; it waits in Drafts. */
    fun held(context: Context, subject: String, why: String) {
        val title = t("\"{subject}\" was held back", "subject" to subject.ifBlank { t("(no subject)") })
        val body = t("{why} It is in Drafts: look at the conversation, then send it again.", "why" to why)
        post(context, (title + body).hashCode(), simple(context, PROBLEMS, PhoneNotification(kind = "problem", title = title, body = body), openApp(context)))
    }

    /** A notification of something that went wrong doing what was asked from a notification. */
    fun failed(context: Context, title: String, reason: String) =
        post(context, title.hashCode(), simple(context, PROBLEMS, PhoneNotification(kind = "problem", title = title, body = reason), openApp(context)))

    private const val PICTURE = 128

    /** A picture cut to a circle, as Android shows senders in notifications. */
    private fun circle(bytes: ByteArray): Bitmap? {
        val source = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val side = minOf(source.width, source.height)
        val square = Bitmap.createScaledBitmap(Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side), PICTURE, PICTURE, true)
        val out = Bitmap.createBitmap(PICTURE, PICTURE, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        Canvas(out).drawCircle(PICTURE / 2f, PICTURE / 2f, PICTURE / 2f, paint)
        return out
    }

    /** The sender's initials on a quiet grey, as the mail list shows a sender without a picture. */
    private fun initialsPicture(name: String): Bitmap {
        val out = Bitmap.createBitmap(PICTURE, PICTURE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawCircle(PICTURE / 2f, PICTURE / 2f, PICTURE / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF5B5E66.toInt() })
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF2F2F3.toInt(); textSize = PICTURE * 0.38f; textAlign = Paint.Align.CENTER }
        canvas.drawText(initials(name), PICTURE / 2f, PICTURE / 2f - (text.descent() + text.ascent()) / 2, text)
        return out
    }
}
