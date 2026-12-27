package email.dakiya.android

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.Store
import email.dakiya.android.data.CalendarStore
import email.dakiya.android.data.ContactsStore
import email.dakiya.android.data.ListCache
import email.dakiya.android.data.MailStore
import email.dakiya.android.data.MessageCache
import email.dakiya.android.data.OfflineSync
import email.dakiya.android.data.ActionQueue
import email.dakiya.android.data.ActionSync
import email.dakiya.android.data.Prefs
import email.dakiya.android.data.BiometricSignIn
import email.dakiya.android.push.Notifier
import email.dakiya.android.push.Push
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

class DakiyaApp : Application() {
    lateinit var api: DakiyaApi
        private set
    lateinit var mail: MailStore
        private set
    lateinit var prefs: Prefs
        private set
    lateinit var contacts: ContactsStore
        private set
    lateinit var calendar: CalendarStore
        private set
    lateinit var lists: ListCache
        private set

    private val permissionsFormat = MapSerializer(String.serializer(), String.serializer())

    /**
     * What the signed-in person's role allows, as last told by the server: kept on the phone, so a notification shown
     * with the app closed offers only what they may do (no Reply where they may not send).
     */
    val permissions: MutableStateFlow<Map<String, String>> by lazy {
        val kept = getSharedPreferences("role", MODE_PRIVATE).getString("permissions", null)
        MutableStateFlow(kept?.let { runCatching { kotlinx.serialization.json.Json.decodeFromString(permissionsFormat, it) }.getOrNull() } ?: emptyMap())
    }

    /** Keeps who is signed in and what the server says their role allows; nothing when it did not say (opened offline). */
    fun rememberPermissions(user: email.dakiya.android.api.User) {
        if (user.id.isEmpty()) return
        permissions.value = user.permissions
        getSharedPreferences("role", MODE_PRIVATE).edit()
            .putString("user", user.id)
            .putString("permissions", kotlinx.serialization.json.Json.encodeToString(permissionsFormat, user.permissions))
            .apply()
        keepRole(user)
    }

    /**
     * Keeps what one of the phone's sign-ins may do, by who it is: a notification for mail of another sign-in than
     * the one shown offers what that person's role allows.
     */
    fun keepRole(user: email.dakiya.android.api.User) {
        if (user.id.isEmpty()) return
        getSharedPreferences("role", MODE_PRIVATE).edit()
            .putString("permissions:${user.id}", kotlinx.serialization.json.Json.encodeToString(permissionsFormat, user.permissions))
            .apply()
        if (user.id == signedInAs()) permissions.value = user.permissions
    }

    /** What a sign-in's role allows, as last told; nothing known (all offered, the server still refuses) for one not heard of yet. */
    fun permissionsOf(userId: String?): Map<String, String> {
        if (userId.isNullOrEmpty() || userId == signedInAs()) return permissions.value
        val kept = getSharedPreferences("role", MODE_PRIVATE).getString("permissions:$userId", null) ?: return emptyMap()
        return runCatching { kotlinx.serialization.json.Json.decodeFromString(permissionsFormat, kept) }.getOrNull() ?: emptyMap()
    }

    /** Who was last signed in, as the server said; null before anyone was. */
    fun signedInAs(): String? = getSharedPreferences("role", MODE_PRIVATE).getString("user", null)

    /**
     * What is left about of the person shown, beside what the stores keep: files they opened, what they searched for and,
     * once [signedOut], what their notifications say.
     */
    fun forgetTraces(signedOut: Boolean) {
        java.io.File(cacheDir, "attachments").deleteRecursively()
        prefs.update { it.copy(recentSearches = emptyList()) }
        if (signedOut) androidx.core.app.NotificationManagerCompat.from(this).cancelAll()
    }

    /** The sign-in kept behind a fingerprint, for signing in again. */
    val biometric by lazy { BiometricSignIn(this) }

    /** Signing in with Google in the phone's browser, and what it came back with. */
    val google by lazy { email.dakiya.android.data.GoogleSignIn(this) }

    /** Where a tapped notification asks the app to go: a message's id, or "calendar". */
    val opening = MutableSharedFlow<String>(replay = 1)

    /** A message another app asked to write (a tapped address, something shared), until Compose opens with it. */
    val composing = kotlinx.coroutines.flow.MutableStateFlow<email.dakiya.android.ui.compose.ComposeStart?>(null)

    /** A tapped notification of another person signed in on the phone: whom to show, then where to go. */
    val switching = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, String>?>(null)

    override fun onCreate() {
        super.onCreate()
        email.dakiya.android.data.Crashes.watch(this)
        email.dakiya.android.i18n.I18n.init(this)
        api = DakiyaApi(Store(this))
        prefs = Prefs(this)
        // Mail kept for reading offline, within the space and on the connections chosen under Settings.
        mail = MailStore(
            api,
            MessageCache(this) { prefs.value.value.offlineMb * 1024L * 1024 },
            fetchAhead = { OfflineSync.mayFetch(this, prefs.value.value) },
            keeping = { prefs.value.value.offlineDays > 0 },
            // Archiving, deleting, marking and sending while out of reach wait on the phone until Dakiya can be reached.
            actions = ActionQueue(
                api, java.io.File(filesDir, "waiting-actions.json"), owner = ::signedInAs,
                wake = { ActionSync.wake(this) },
                refused = { action, why -> email.dakiya.android.push.Notifier.refused(this, action, why) },
                held = { action, why -> email.dakiya.android.push.Notifier.held(this, action.request.subject, why) },
            ),
        )
        contacts = ContactsStore(api, mail)
        calendar = CalendarStore(api, mail)
        lists = ListCache(this)
        // Before anything else: Firebase may have started the app to show a notification.
        Notifier.createChannels(this)
        Push.start(this)
        // Live updates while the app is on screen; notifications through Firebase while it is not.
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) { if (api.hasSession) mail.startListening() }
            override fun onStop(owner: LifecycleOwner) = mail.stopListening()
        })
    }
}
