package email.dakiya.android.push

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import email.dakiya.android.DakiyaApp
import email.dakiya.android.api.FirebaseClient
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import email.dakiya.android.api.asUser

/**
 * Notifications while the app is closed, through Firebase. The Firebase project is the server's, given by
 * /api/push, so the app carries no google-services.json and works with any Dakiya. It is kept on the phone,
 * because Firebase must be started before a message that wakes the app can be handled.
 */
object Push {
    private const val PREFS = "push"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun saved(context: Context): FirebaseClient? {
        val p = prefs(context)
        return FirebaseClient(
            projectId = p.getString("projectId", null) ?: return null,
            appId = p.getString("appId", null) ?: return null,
            apiKey = p.getString("apiKey", null) ?: return null,
            senderId = p.getString("senderId", null) ?: return null,
        )
    }

    /** Starts Firebase with the project the server last gave, as the app starts. */
    fun start(context: Context) {
        saved(context)?.let { runCatching { startFirebase(context, it) } }
    }

    /** Whether Firebase runs with this project; a different one replaces it. */
    private fun startFirebase(context: Context, client: FirebaseClient) {
        val options = FirebaseOptions.Builder()
            .setProjectId(client.projectId)
            .setApplicationId(client.appId)
            .setApiKey(client.apiKey)
            .setGcmSenderId(client.senderId)
            .build()
        val running = FirebaseApp.getApps(context).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
        if (running?.options == options) return
        running?.delete()
        FirebaseApp.initializeApp(context, options)
    }

    /**
     * Signs this phone up for notifications with the server it is signed in to: asks for its Firebase project, starts
     * Firebase with it, and gives the server this phone's token. Quietly does nothing where the server has none.
     */
    suspend fun register(app: DakiyaApp) {
        val client = runCatching { app.api.pushInfo() }.getOrNull()?.let { it.firebase ?: return forget(app) } ?: return
        ready.value = true
        prefs(app).edit()
            .putString("projectId", client.projectId).putString("appId", client.appId)
            .putString("apiKey", client.apiKey).putString("senderId", client.senderId)
            .apply()
        runCatching {
            startFirebase(app, client)
            val token = FirebaseMessaging.getInstance().token.await()
            registerEveryone(app, token)
            prefs(app).edit().putString("token", token).apply()
        }
    }

    /** Gives the server this phone's token for each person signed in on it, so each is told of their own mail. */
    private suspend fun registerEveryone(app: DakiyaApp, token: String) {
        val people = runCatching { app.api.signIns() }.getOrNull().orEmpty().map { it.id }
        if (people.isEmpty()) return app.api.registerDevice(token)
        for (id in people) runCatching { asUser(id) { app.api.registerDevice(token) } }
    }

    /** A new token from Firebase, given to the server while signed in. */
    suspend fun tokenChanged(app: DakiyaApp, token: String) {
        if (!app.api.hasSession) return
        runCatching { registerEveryone(app, token) }.onSuccess { prefs(app).edit().putString("token", token).apply() }
    }

    /**
     * Before signing out of the person the app shows: the server stops sending here for them. With [everyone], for
     * all signed in on the phone, and Firebase forgets the token.
     */
    suspend fun unregister(app: DakiyaApp, everyone: Boolean = true) {
        val token = prefs(app).getString("token", null) ?: return
        if (!everyone) {
            runCatching { app.api.unregisterDevice(token) }
            return
        }
        val people = runCatching { app.api.signIns() }.getOrNull().orEmpty().map { it.id }
        if (people.isEmpty()) runCatching { app.api.unregisterDevice(token) }
        for (id in people) runCatching { asUser(id) { app.api.unregisterDevice(token) } }
        runCatching { FirebaseMessaging.getInstance().deleteToken().await() }
        prefs(app).edit().remove("token").apply()
    }

    /** Whether the server this phone is signed in to sends notifications to phones, as last asked. */
    fun available(context: Context) = saved(context) != null

    /** Becomes true once the server has given its Firebase project, so the app can ask to show notifications then. */
    val ready = MutableStateFlow(false)

    private suspend fun forget(app: DakiyaApp) {
        if (prefs(app).getString("token", null) != null) runCatching { FirebaseMessaging.getInstance().deleteToken().await() }
        prefs(app).edit().clear().apply()
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { done ->
    addOnCompleteListener { task ->
        val error = task.exception
        if (error != null) done.resumeWithException(error) else done.resume(task.result)
    }
}
