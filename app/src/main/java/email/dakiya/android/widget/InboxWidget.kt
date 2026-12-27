package email.dakiya.android.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import email.dakiya.android.DakiyaApp
import email.dakiya.android.MainActivity
import email.dakiya.android.R
import email.dakiya.android.api.EmailSummary
import email.dakiya.android.i18n.t
import email.dakiya.android.push.Notifier
import email.dakiya.android.ui.shortTime

/**
 * The inbox on the home screen: unread mail of every account, newest first.
 * A message opens in Dakiya; the title opens Dakiya; the pen writes a new message. Fetched with the app's own
 * sign-in when Android asks (about every half hour) and whenever the app has news; nothing shows while signed out.
 */
class InboxWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, views(context, id))
        manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list)
    }

    companion object {
        /** Asks every inbox widget to fetch its mail again: after new mail, or the app going to the background. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, InboxWidget::class.java))
            if (ids.isEmpty()) return
            for (id in ids) manager.updateAppWidget(id, views(context, id))
            manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list)
        }

        /** With Dakiya locked, its mail is not shown on the home screen, where anyone holding the phone sees it. */
        fun locked(app: DakiyaApp) = app.prefs.value.value.appLock

        private fun views(context: Context, id: Int): RemoteViews {
            val app = context.applicationContext as DakiyaApp
            val views = RemoteViews(context.packageName, R.layout.widget_inbox)
            views.setTextViewText(R.id.widget_title, t("Inbox"))
            views.setTextViewText(
                R.id.widget_empty,
                when {
                    !app.api.hasSession -> t("Sign in to Dakiya to see your mail here.")
                    locked(app) -> t("Dakiya is locked. Open it to see your mail.")
                    else -> t("No unread mail.")
                },
            )
            // The rows come from the service below; each one carries its message's id.
            val list = Intent(context, InboxWidgetService::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            list.data = Uri.parse(list.toUri(Intent.URI_INTENT_SCHEME))
            views.setRemoteAdapter(R.id.widget_list, list)
            views.setEmptyView(R.id.widget_list, R.id.widget_empty)
            val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            views.setOnClickPendingIntent(R.id.widget_title, open)
            val write = PendingIntent.getActivity(
                context, 2, Intent(context, MainActivity::class.java).setAction(Intent.ACTION_SENDTO).setData(Uri.parse("mailto:")),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.widget_write, write)
            // A row's tap fills in its message; the rest is this template.
            val row = PendingIntent.getActivity(
                context, 3, Intent(context, MainActivity::class.java).setAction(Notifier.OPEN_EMAIL),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setPendingIntentTemplate(R.id.widget_list, row)
            return views
        }
    }
}

class InboxWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = InboxRows(applicationContext)
}

/** The widget's rows: fetched on Android's binder thread, where waiting is allowed. */
private class InboxRows(private val context: Context) : RemoteViewsService.RemoteViewsFactory {
    private var rows: List<EmailSummary> = emptyList()

    override fun onCreate() {}

    override fun onDataSetChanged() {
        val app = context.applicationContext as DakiyaApp
        if (!app.api.hasSession || InboxWidget.locked(app)) { rows = emptyList(); return }
        rows = runBlocking {
            withTimeoutOrNull(15_000) { runCatching { app.api.emails("inbox").emails.filter { it.isUnread }.take(25) }.getOrNull() }
        } ?: rows
    }

    override fun onDestroy() {}

    override fun getCount() = rows.size

    override fun getViewAt(position: Int): RemoteViews {
        val email = rows.getOrNull(position) ?: return loadingView()
        val views = RemoteViews(context.packageName, R.layout.widget_row)
        val from = email.from.firstOrNull()
        views.setTextViewText(R.id.widget_from, from?.name?.takeIf { it.isNotBlank() } ?: from?.address ?: t("Unknown sender"))
        views.setTextViewText(R.id.widget_subject, email.subject.ifBlank { t("(no subject)") })
        views.setTextViewText(R.id.widget_when, shortTime(email.receivedAt))
        views.setOnClickFillInIntent(R.id.widget_row, Intent().putExtra(Notifier.EXTRA_EMAIL, email.id))
        return views
    }

    override fun getLoadingView(): RemoteViews = loadingView()

    private fun loadingView() = RemoteViews(context.packageName, R.layout.widget_row)

    override fun getViewTypeCount() = 1

    override fun getItemId(position: Int) = rows.getOrNull(position)?.id?.hashCode()?.toLong() ?: position.toLong()

    override fun hasStableIds() = true
}
