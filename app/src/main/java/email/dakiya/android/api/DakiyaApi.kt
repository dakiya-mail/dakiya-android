package email.dakiya.android.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import email.dakiya.android.i18n.t

/** A refusal from the gateway, with its code (`code_required`, `invalid_code`, `not_found`, ...) and its message. */
class ApiException(val status: Int, val code: String, message: String, /** What the server said, as it said it. */ val body: String = "") : IOException(message) {
    /** What came into a team conversation since the writer looked, when that is why a reply was stopped. */
    fun collision(): CollisionError? =
        if (code == "conversation_changed") runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<CollisionError>(body) }.getOrNull() else null
}

/** No answer at all: no connection, or the server is down. */
/** The header that says which of the phone's sign-ins a request is for, as the web app sends it. */
const val AS_HEADER = "x-dakiya-as"

/** Which phone this is, so that one that was lost can be told from the others in the list of sign-ins and signed out. */
private val AGENT = (android.os.Build.MODEL ?: "").filter { it in ' '..'~' && it != '(' && it != ')' }.trim().take(60).let { if (it.isEmpty()) "Dakiya-Android" else "Dakiya-Android ($it)" }

/** Requests made inside [asUser] go as this person, whoever the app shows. */
class AsUser(val id: String) : kotlin.coroutines.AbstractCoroutineContextElement(Key) {
    companion object Key : kotlin.coroutines.CoroutineContext.Key<AsUser>
}

/**
 * Makes the requests in [block] as [id], one of the sign-ins the phone holds: a notification's, or an action that
 * waited offline, whoever the app shows meanwhile. Null or empty leaves them to whoever it shows.
 */
suspend fun <T> asUser(id: String?, block: suspend () -> T): T =
    if (id.isNullOrEmpty()) block() else withContext(AsUser(id)) { block() }

class UnreachableException(cause: Throwable) : IOException(
    if (cause is javax.net.ssl.SSLHandshakeException || cause is javax.net.ssl.SSLPeerUnverifiedException) t("The server's certificate could not be verified. If this is your own test server, you can turn the check off under its address.")
    else t("Cannot reach the Dakiya server."),
    cause,
)

/**
 * The gateway's HTTP API, signed in with the same session cookie the web app uses. One instance for the app; it is
 * pointed at a server by [serverUrl] and keeps its cookies in [store].
 */
class DakiyaApi(private val store: SessionStore, configure: OkHttpClient.Builder.() -> Unit = {}) {
    val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = false }
    /** Writes every field, nulls included, for a request that replaces what it names. */
    private val fullJson = Json { ignoreUnknownKeys = true; explicitNulls = true; encodeDefaults = true }

    /** The server's address, such as https://mail.example.com, without a trailing slash. Null until one is given. */
    var serverUrl: String? = store.server
        set(value) {
            field = value?.trimEnd('/')
            store.server = field
        }

    /**
     * Which of the sign-ins the phone holds the app shows: the server keeps up to four in the one cookie, as a
     * browser's, and each request says whose it is. Null until chosen, when the server takes the first.
     */
    var current: String?
        get() = store.current
        set(value) { store.current = value }

    private val jar = object : CookieJar {
        private val kept = mutableListOf<Cookie>()
        private var loaded = false

        @Synchronized
        private fun all(): MutableList<Cookie> {
            if (!loaded) {
                loaded = true
                // Each with the server that set it, so it only ever goes back there; ones kept before that was written
                // down are the current server's.
                kept += store.cookies.mapNotNull { line ->
                    val from = if ('\t' in line) "https://${line.substringBefore('\t')}/".toHttpUrlOrNull() else serverUrl?.toHttpUrlOrNull()
                    from?.let { Cookie.parse(it, line.substringAfter('\t')) }
                }
            }
            kept.removeAll { it.expiresAt < System.currentTimeMillis() }
            return kept
        }

        @Synchronized
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val list = all()
            for (cookie in cookies) {
                list.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
                if (cookie.expiresAt > System.currentTimeMillis()) list += cookie
            }
            // Only cookies meant to outlast the app are written down; the session one has an expiry from the server.
            store.cookies = list.filter { it.persistent }.map { "${it.domain}\t$it" }
        }

        @Synchronized
        override fun loadForRequest(url: HttpUrl): List<Cookie> = all().filter { it.matches(url) }

        @Synchronized
        fun clear() {
            kept.clear()
            loaded = true
            store.cookies = emptyList()
        }

        /** Forgets the sign-in at [host], keeping the trusted-device mark. */
        @Synchronized
        fun forget(host: String) {
            val list = all()
            list.removeAll { it.domain == host && (it.name == "dk_session" || !it.persistent) }
            store.cookies = list.filter { it.persistent }.map { "${it.domain}\t$it" }
        }

        @Synchronized
        fun session(): Boolean = serverUrl?.toHttpUrlOrNull()?.host.let { host -> all().any { it.name == "dk_session" && it.domain == host } }
    }

    private val usual = OkHttpClient().hostnameVerifier

    private val sockets = ServerSockets { host, port -> store.unchecked == "$host:$port" }

    val http: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(jar)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .sslSocketFactory(sockets, phoneTrust)
        .hostnameVerifier { host, session -> store.unchecked?.substringBeforeLast(':') == host || usual.verify(host, session) }
        // From http to https or back is the person's to choose, on the sign-in screen: a password never follows by itself.
        .followSslRedirects(false)
        .addInterceptor { chain ->
            val asked = chain.request()
            val request = asked.newBuilder().header("accept", "application/json").header("user-agent", AGENT)
            // Pictures, files and live updates too: whoever the app shows, unless the request said otherwise.
            if (asked.header(AS_HEADER) == null) current?.let { request.header(AS_HEADER, it) }
            val ready = request.build()
            // An old unchecked connection is dropped before anything is sent, and a new one made, checked.
            repeat(5) { try { return@addInterceptor chain.proceed(ready) } catch (_: MadeUnchecked) { } }
            chain.proceed(ready)
        }
        // Once a server's check is back on, no connection made without it carries anything, whether or not it has been dropped yet.
        .addNetworkInterceptor { chain ->
            val url = chain.request().url
            val socket = chain.connection()?.socket()
            if (socket != null && store.unchecked != "${url.host}:${url.port}" && sockets.madeUnchecked(socket)) {
                runCatching { socket.close() }
                throw MadeUnchecked(url.host)
            }
            chain.proceed(chain.request())
        }
        .apply(configure)
        .build()

    /** The live-update stream stays open: no read timeout. */
    private val streaming = http.newBuilder().readTimeout(0, TimeUnit.SECONDS).build()

    val hasSession: Boolean get() = jar.session()

    /** Signs in to [address] from here on, if it is an address at all. */
    fun use(address: String) {
        requireNotNull(address.toHttpUrlOrNull()) { t("Cannot reach the Dakiya server.") }
        if (address != serverUrl) serverUrl = address
    }

    /** Whether the certificate of the server at [address] is checked: always, unless the person turned it off for that very server. */
    fun checksCertificate(address: String): Boolean = place(address).let { it == null || store.unchecked != it }

    /** Turns the check of one server's certificate on or off. Only one server at a time can be without it. */
    fun checkCertificate(address: String, on: Boolean) {
        val now = if (on) null else place(address)
        if (now == store.unchecked) return
        store.unchecked = now
        // Connections made under the other choice are dropped; one not dropped yet is refused as it is taken up (see http).
        // Away from the screen's thread: Android closes an app that says goodbye over the network from there.
        kotlin.concurrent.thread { runCatching { http.connectionPool.evictAll() } }
    }

    private fun place(address: String): String? = address.toHttpUrlOrNull()?.takeIf { it.isHttps }?.let { "${it.host}:${it.port}" }

    /** Whether the server at this http address sends people on to https: asked before a password would go over http. */
    suspend fun movesToHttps(address: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(Request.Builder().url("$address/api/auth/options").build()).await().use { r ->
                r.isRedirect && r.header("location").orEmpty().startsWith("https://", ignoreCase = true)
            }
        }.getOrDefault(false)
    }

    /** The person signed in, once sure the sign-in lasts: a server set up for https marks it never to go over http. */
    private fun lasting(user: User): User {
        val own = serverUrl?.toHttpUrlOrNull()
        if (own != null && !own.isHttps && jar.session() && jar.loadForRequest(own).none { it.name == "dk_session" }) {
            jar.forget(own.host)
            throw ApiException(400, "https_only", t("This server keeps people signed in only over https. Choose https:// instead."))
        }
        return user
    }

    /** Whether [address] is on the server signed in to: the same scheme, host and port, not only one that begins alike. */
    fun ownAddress(address: String): Boolean {
        val own = serverUrl?.toHttpUrlOrNull() ?: return false
        return address.toHttpUrlOrNull()?.let { it.scheme == own.scheme && it.host == own.host && it.port == own.port } == true
    }

    fun url(path: String): String = (serverUrl ?: error(t("No server chosen."))) + path

    private val jsonType = "application/json".toMediaType()

    /** Asks for the password, on screen: true once the server took it. Set by the app while it shows. */
    @Volatile var confirmPassword: (suspend () -> Boolean)? = null

    /** Gives the password again, as the server asks before a new way to sign in is added. */
    suspend fun confirm(password: String) { send("POST", "/api/auth/confirm", json.encodeToString(PasswordOnly.serializer(), PasswordOnly(password))) }

    suspend fun raw(method: String, path: String, body: String? = null): String =
        try {
            send(method, path, body)
        } catch (e: ApiException) {
            if (e.code != "confirm_password" || confirmPassword?.invoke() != true) throw e
            send(method, path, body)
        }

    private suspend fun send(method: String, path: String, body: String? = null): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url(path))
            .apply { coroutineContext[AsUser]?.let { header(AS_HEADER, it.id) } }
            // A POST with nothing to say still needs a body, but not one called JSON: the server refuses empty JSON.
            .method(method, body?.toRequestBody(jsonType) ?: if (method == "GET" || method == "DELETE") null else "".toRequestBody(null))
            .build()
        val response = try {
            http.newCall(request).await()
        } catch (e: IOException) {
            // Called off by the app (a newer load took its place, the screen closed): not a lost connection.
            if (!coroutineContext.isActive) throw kotlinx.coroutines.CancellationException(t("Called off"), e)
            throw UnreachableException(e)
        }
        response.use {
            val text = it.body?.string().orEmpty()
            if (!it.isSuccessful) {
                val error = runCatching { json.decodeFromString<ApiErrorBody>(text) }.getOrNull()
                throw ApiException(it.code, error?.error ?: "error", error?.shown() ?: t("The server answered {code}.", "code" to it.code), text)
            }
            text
        }
    }

    suspend inline fun <reified T> get(path: String): T = json.decodeFromString(raw("GET", path))
    suspend inline fun <reified B, reified T> post(path: String, body: B): T = json.decodeFromString(raw("POST", path, json.encodeToString(kotlinx.serialization.serializer<B>(), body)))
    suspend inline fun <reified B> postEmpty(path: String, body: B) {
        raw("POST", path, json.encodeToString(kotlinx.serialization.serializer<B>(), body))
    }

    // ---- Signing in ----

    /** Signs in, beside whoever else is signed in on the phone; [add] marks it as added from the account list. */
    suspend fun signIn(email: String, password: String, code: String?, remember: Boolean, add: Boolean = false): User =
        post<LoginRequest, UserResponse>("/api/auth/login", LoginRequest(email, password, code?.takeIf { it.isNotBlank() }, if (code.isNullOrBlank()) null else remember, add.takeIf { it })).user.let(::lasting)

    /** Everyone signed in on this phone, in the order they were added. */
    suspend fun signIns(): List<SignIn> = get<SignInsResponse>("/api/auth/sign-ins").signIns

    /** Whether [server] offers signing in with Google; false when it cannot be asked. */
    suspend fun googleOffered(server: String): Boolean = authOptions(server)?.google ?: false

    /** What [server]'s sign-in offers (Google, making a login); null when it cannot be asked. */
    suspend fun authOptions(server: String): AuthOptions? = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(Request.Builder().url("$server/api/auth/options").build()).await().use { r ->
                if (r.isSuccessful) json.decodeFromString<AuthOptions>(r.body?.string().orEmpty()) else null
            }
        }.getOrNull()
    }

    /** Whether [server] can send a link to choose a new password; null when it cannot be asked. */
    suspend fun resetAvailable(server: String): Boolean? = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(Request.Builder().url("$server/api/auth/forgot").build()).await().use { r ->
                if (r.isSuccessful) json.decodeFromString<ResetAvailable>(r.body?.string().orEmpty()).available else null
            }
        }.getOrNull()
    }

    /** Asks for a link to choose a new password, sent to the sign-in's contact address if it has one; the answer is the same either way. */
    suspend fun forgotPassword(email: String) {
        raw("POST", "/api/auth/forgot", json.encodeToString(EmailOnly.serializer(), EmailOnly(email)))
    }

    /** Makes a Dakiya login and signs in with it, beside whoever else is signed in on the phone. */
    suspend fun signUp(email: String, password: String): User = post<SignUpRequest, UserResponse>("/api/auth/signup", SignUpRequest(email, password)).user.let(::lasting)

    /** Where to send the browser to sign in with Google; [key] is the hash of the secret this app keeps meanwhile. */
    suspend fun googleStart(key: String, add: Boolean = false): String = post<GoogleStart, GoogleStarted>("/api/auth/google/start", GoogleStart(key, add.takeIf { it })).url

    /** After Google: the session, for the ticket it gave and the secret; ApiException code_required asks for the two-step code. */
    suspend fun googleFinish(ticket: String, secret: String, code: String?, remember: Boolean): User =
        post<GoogleFinish, UserResponse>("/api/auth/google/finish", GoogleFinish(ticket, secret, code?.takeIf { it.isNotBlank() }, if (code.isNullOrBlank()) null else remember)).user.let(::lasting)

    /** Who is signed in, or null when the session is gone. */
    suspend fun me(): User? = try {
        get<UserResponse>("/api/auth/me").user
    } catch (e: ApiException) {
        if (e.status == 401) null else throw e
    }

    /**
     * Ends the sign-in the app shows (or, with [all], every one on the phone) here and on the server; the others
     * stay. The trusted-device mark stays, as in a browser, so signing in again asks no code.
     */
    suspend fun signOut(all: Boolean = false) {
        runCatching { raw("POST", "/api/auth/logout", if (all) "{\"all\":true}" else null) }
        current = null
        if (all || !hasSession) forgetSession()
    }

    /** The name on team replies that say who sent them; null for the start of the address. */
    suspend fun setReplyName(name: String?): User {
        val body = kotlinx.serialization.json.buildJsonObject { put("replyName", name?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: kotlinx.serialization.json.JsonNull) }
        return json.decodeFromString<UserResponse>(put("/api/auth/me", body)).user
    }

    /** Says the language this phone shows Dakiya in, so the server writes reminders and the like in it too. */
    suspend fun setLanguage(language: String): User {
        val body = kotlinx.serialization.json.buildJsonObject { put("language", kotlinx.serialization.json.JsonPrimitive(language)) }
        return json.decodeFromString<UserResponse>(put("/api/auth/me", body)).user
    }

    suspend fun setMutedAccounts(ids: List<String>): User = json.decodeFromString<UserResponse>(put("/api/auth/me", MutedAccountsRequest(ids))).user

    // ---- Notifications ----

    suspend fun pushInfo() = get<PushInfo>("/api/push")

    suspend fun registerDevice(token: String) = postEmpty("/api/push/devices", DeviceToken(token))

    suspend fun unregisterDevice(token: String) {
        raw("DELETE", "/api/push/devices", json.encodeToString(DeviceToken.serializer(), DeviceToken(token)))
    }

    /** A test to this person's own phones and browsers; how many phones it reached. */
    suspend fun sendTestNotification(): Int = json.decodeFromString<TestResult>(raw("POST", "/api/push/test")).phones

    suspend fun notification(id: String) = get<PhoneNotificationResponse>("/api/push/notifications/$id").notification

    /** The sender's picture for a notification, as Sender pictures says; null where there is none. */
    suspend fun notificationPicture(emailId: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(Request.Builder().url(url("/api/push/pictures/$emailId")).apply { coroutineContext[AsUser]?.let { header(AS_HEADER, it.id) } }.build()).await().use { r -> if (r.isSuccessful) r.body?.bytes() else null }
        }.getOrNull()
    }

    /** Forgets the session after the server refused it, keeping the trusted-device mark. */
    fun forgetSession() {
        serverUrl?.toHttpUrlOrNull()?.let { jar.forget(it.host) }
    }

    // ---- A conversation, for its reader ----

    /** Keeps the conversation out of the inbox, and its new mail quiet; or lets it back. */
    suspend fun mute(emailId: String, muted: Boolean) = postEmpty("/api/emails/$emailId/mute", MutedRequest(muted))

    /** Announces new mail in the conversation even when only chosen mail is announced; or stops. */
    suspend fun follow(emailId: String, followed: Boolean) = postEmpty("/api/emails/$emailId/follow", FollowedRequest(followed))

    /** Unsubscribes from the list a message came from: "one_click" (the sender was told) or "email" (an email was sent). */
    suspend fun unsubscribe(emailId: String): String = post<Map<String, String>, UnsubscribeResponse>("/api/emails/$emailId/unsubscribe", emptyMap()).done

    /** Answers a request for a read receipt: sends one, or declines. */
    suspend fun answerReceipt(emailId: String, send: Boolean) = postEmpty("/api/emails/$emailId/receipt", ReceiptAnswer(send))

    /** The reader's own note on a message; empty takes it away. */
    suspend fun setNote(emailId: String, note: String) {
        raw("PUT", "/api/emails/$emailId/note", json.encodeToString(NoteRequest.serializer(), NoteRequest(note)))
    }

    /** The reader's own name for a conversation; empty goes back to its subject. */
    suspend fun nameThread(emailId: String, name: String) {
        raw("PUT", "/api/emails/$emailId/thread-name", json.encodeToString(NameRequest.serializer(), NameRequest(name)))
    }

    /** Merges the conversations of these messages (of one account) into one, for the reader. */
    suspend fun merge(ids: List<String>) = postEmpty("/api/emails/merge", IdsRequest(ids))

    /** Separates a merged conversation into those it was made of. */
    suspend fun separate(emailId: String) {
        raw("DELETE", "/api/emails/$emailId/merge")
    }

    /** Splits a message, with the replies to it, out of its conversation into one of their own. */
    suspend fun split(emailId: String) {
        raw("POST", "/api/emails/$emailId/split")
    }

    /** Puts a conversation split off back in the one it came from. */
    suspend fun putBack(emailId: String) {
        raw("DELETE", "/api/emails/$emailId/split")
    }

    /** The message exactly as it came, as a .eml file's bytes. */
    suspend fun original(emailId: String): ByteArray = withContext(Dispatchers.IO) {
        http.newCall(Request.Builder().url(url("/api/emails/$emailId/raw")).build()).await().use { r ->
            if (!r.isSuccessful) throw ApiException(r.code, "error", t("The server answered {code}.", "code" to r.code))
            r.body?.bytes() ?: ByteArray(0)
        }
    }

    // ---- Settings ----

    suspend fun updateIdentity(id: String, change: IdentityChange) = json.decodeFromString<IdentityResponse>(raw("PATCH", "/api/identities/$id", json.encodeToString(IdentityChange.serializer(), change))).identity

    suspend fun addIdentity(input: NewIdentity) = post<NewIdentity, IdentityResponse>("/api/identities", input).identity

    /** Aliases found for the account that are not sending addresses yet. */
    suspend fun suggestedAddresses(accountId: String) = get<SuggestedAddressesResponse>("/api/accounts/$accountId/suggested-addresses").suggestions

    suspend fun removeIdentity(id: String) {
        raw("DELETE", "/api/identities/$id")
    }

    suspend fun autoReplies() = get<AutoRepliesResponse>("/api/auto-replies")

    /** [target] is an account's id, or "all" for the reply shared by every account. */
    suspend fun saveAutoReply(target: String, input: AutoReplyInput): AutoRepliesResponse = json.decodeFromString(put("/api/auto-replies/$target", input))

    /** Which mail is announced: "all", "chosen" (VIPs and followed conversations) or "none". */
    suspend fun setNotifyMode(mode: String): User {
        val body = kotlinx.serialization.json.buildJsonObject { put("notifyMode", kotlinx.serialization.json.JsonPrimitive(mode)) }
        return json.decodeFromString<UserResponse>(put("/api/auth/me", body)).user
    }

    /** Hours when nothing is pushed or sounds; null takes them away. */
    suspend fun setQuietHours(hours: QuietHours?): User {
        val body = kotlinx.serialization.json.buildJsonObject { put("quietHours", hours?.let { json.encodeToJsonElement(QuietHours.serializer(), it) } ?: kotlinx.serialization.json.JsonNull) }
        return json.decodeFromString<UserResponse>(put("/api/auth/me", body)).user
    }

    suspend fun updateTemplate(id: String, input: TemplateInput) {
        raw("PUT", "/api/templates/$id", json.encodeToString(TemplateInput.serializer(), input))
    }

    suspend fun deleteTemplate(id: String) {
        raw("DELETE", "/api/templates/$id")
    }

    // ---- Rules, pictures, temporary addresses, import, links, agents, sources, groups ----

    suspend fun rules() = get<RulesResponse>("/api/rules").rules

    suspend fun createRule(input: RuleInput) = post<RuleInput, RuleResponse>("/api/rules", input).rule

    suspend fun setRuleEnabled(id: String, enabled: Boolean) {
        raw("PATCH", "/api/rules/$id", json.encodeToString(EnabledChange.serializer(), EnabledChange(enabled)))
    }

    /** Runs a rule over the inbox now. */
    /** Tries conditions on the newest inbox mail; nothing is changed. */
    suspend fun testRule(input: RuleTestInput) = post<RuleTestInput, RuleTestResult>("/api/rules/test", input)

    /**
     * Saves the whole of a rule: a new one when [id] is null, else every field of the one with that id. Every field is
     * sent, nulls too (no folder, no snooze), so a field turned off is turned off; a new rule's mailbox only when set.
     */
    suspend fun saveRule(id: String?, rule: Rule): Rule {
        val whole = fullJson.encodeToJsonElement(Rule.serializer(), rule).let { it as kotlinx.serialization.json.JsonObject }
        // The folder and snooze are one of two shapes each, sent without the other shape's empty field.
        fun bare(e: kotlinx.serialization.json.JsonElement) = if (e is kotlinx.serialization.json.JsonObject) kotlinx.serialization.json.JsonObject(e.filterValues { it !is kotlinx.serialization.json.JsonNull }) else e
        val body = kotlinx.serialization.json.JsonObject(
            whole.filterKeys { it != "id" && (it != "accountId" || (id == null && rule.accountId != null)) }.mapValues { (k, v) -> if (k == "moveTo" || k == "snooze") bare(v) else v },
        )
        val sent = if (id == null) raw("POST", "/api/rules", body.toString()) else raw("PATCH", "/api/rules/$id", body.toString())
        return json.decodeFromString<RuleResponse>(sent).rule
    }

    /** Puts the rules in this order, the first tried first. */
    suspend fun reorderRules(ids: List<String>) = post<RuleOrder, RulesResponse>("/api/rules/reorder", RuleOrder(ids)).rules

    suspend fun runRule(id: String) = json.decodeFromString<RuleRunResponse>(raw("POST", "/api/rules/$id/run", "{}"))

    suspend fun deleteRule(id: String) {
        raw("DELETE", "/api/rules/$id")
    }

    /** The order of sender pictures, and which are on. */
    suspend fun setPictureSources(sources: List<PictureSource>): User = json.decodeFromString<UserResponse>(put("/api/auth/me", PictureSourcesChange(sources))).user

    suspend fun mailcowAvailable() = runCatching { get<MailcowAvailable>("/api/mailcow").available }.getOrDefault(false)

    /** Something put in an address's path: encoded, a space as %20 (not +, which a path keeps as a plus). */
    private fun pathPart(value: String) = java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    /** What mailcow holds back for the reader's mailboxes. */
    suspend fun quarantine(): List<QuarantineItem> = get<QuarantineResponse>("/api/mailcow/quarantine").items

    /** Delivers a held message to its mailbox. */
    suspend fun releaseQuarantined(id: String) {
        raw("POST", "/api/mailcow/quarantine/${pathPart(id)}/release", "{}")
    }

    /** Deletes a held message for good. */
    suspend fun deleteQuarantined(id: String) {
        raw("DELETE", "/api/mailcow/quarantine/${pathPart(id)}")
    }

    suspend fun temporaryAddresses(accountId: String) = get<TemporaryAddresses>("/api/mailcow/aliases?accountId=$accountId").aliases

    suspend fun addTemporaryAddress(input: NewTemporaryAddress) = postEmpty("/api/mailcow/aliases", input)

    suspend fun removeTemporaryAddress(accountId: String, address: String) {
        raw("DELETE", "/api/mailcow/aliases", json.encodeToString(AddressOfAccount.serializer(), AddressOfAccount(accountId, address)))
    }

    suspend fun imports() = get<ImportsResponse>("/api/imports").imports

    suspend fun cancelImport(id: String) {
        raw("POST", "/api/imports/$id/cancel", "{}")
    }

    /** Sends bytes read from the phone to [path] as they are read, with no time limit while they go up; the answer's text. */
    private suspend fun streamUp(path: String, size: Long, open: () -> java.io.InputStream): String = withContext(Dispatchers.IO) {
        val body = object : okhttp3.RequestBody() {
            override fun contentType() = "application/octet-stream".toMediaType()
            override fun contentLength() = size
            override fun writeTo(sink: okio.BufferedSink) {
                open().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        sink.write(buffer, 0, n)
                    }
                }
            }
        }
        val slow = http.newBuilder().writeTimeout(0, TimeUnit.SECONDS).readTimeout(0, TimeUnit.SECONDS).build()
        slow.newCall(Request.Builder().url(url(path)).post(body).apply { coroutineContext[AsUser]?.let { header(AS_HEADER, it.id) } }.build()).await().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) {
                val error = runCatching { json.decodeFromString<ApiErrorBody>(text) }.getOrNull()
                throw ApiException(r.code, error?.error ?: "error", error?.shown() ?: t("The server answered {code}.", "code" to r.code), text)
            }
            text
        }
    }

    private fun query(vararg pairs: Pair<String, String>) = pairs.joinToString("&") { (k, v) -> k + "=" + java.net.URLEncoder.encode(v, "UTF-8") }

    /** Sends a mail file (mbox, .eml or .pst) from the phone to be copied into an account. */
    suspend fun importFile(accountId: String, name: String, size: Long, open: () -> java.io.InputStream): MailImport =
        json.decodeFromString<ImportResponse>(streamUp("/api/imports/file?" + query("accountId" to accountId, "name" to name), size, open)).import

    /** Keeps a file on Dakiya, to send as a link that works for [days]; too large to attach, say. */
    suspend fun shareFileAsLink(name: String, type: String, days: Int, size: Long, open: () -> java.io.InputStream): SharedFile =
        json.decodeFromString<SharedFileResponse>(streamUp("/api/links/files?" + query("name" to name, "type" to type, "days" to days.toString()), size, open)).file

    suspend fun links() = get<LinksResponse>("/api/links")

    suspend fun removeSharedFile(id: String) {
        raw("DELETE", "/api/links/files/$id")
    }

    suspend fun removeProtectedMessage(id: String) {
        raw("DELETE", "/api/links/messages/$id")
    }

    suspend fun agentKeys() = get<AgentKeys>("/api/auth/agents")

    /** A new key: shown once, with the list as it is now. */
    suspend fun addAgentKey(input: NewAgentKey) = post<NewAgentKey, AgentKeys>("/api/auth/agents", input)

    suspend fun removeAgentKey(id: String) {
        raw("DELETE", "/api/auth/agents/$id")
    }

    /** [kind] is "contact" or "calendar". */
    suspend fun syncSources(kind: String) = get<SyncSources>("/api/$kind-sources").sources

    /** The sources, and whether Google's and Microsoft's can be connected on this server. */
    suspend fun syncSourcesInfo(kind: String) = get<SyncSources>("/api/$kind-sources")

    suspend fun addSyncSource(kind: String, input: NewSyncSource) {
        raw("POST", "/api/$kind-sources", json.encodeToString(NewSyncSource.serializer(), input))
    }

    suspend fun syncSourceNow(kind: String, id: String) {
        raw("POST", "/api/$kind-sources/$id/sync", "{}")
    }

    /** The pictures one set for whole domains. */
    suspend fun domainPictures(): List<DomainPicture> = get<DomainPicturesResponse>("/api/sender-pictures/domains").domains

    /** Sets the picture for everyone at a domain: a PNG, JPEG or WebP `data:` address, at most 256 KB. */
    suspend fun setDomainPicture(domain: String, photo: String) {
        put("/api/sender-pictures/domains/${pathPart(domain)}", PhotoOnly(photo))
    }

    suspend fun removeDomainPicture(domain: String) {
        raw("DELETE", "/api/sender-pictures/domains/${pathPart(domain)}")
    }

    /** Gives an account kept in step (CalDAV or CardDAV) a new password; it is tried first, and syncs at once. */
    suspend fun newSyncSourcePassword(kind: String, id: String, password: String) {
        raw("PATCH", "/api/$kind-sources/$id", json.encodeToString(SyncSourcePassword.serializer(), SyncSourcePassword(password)))
    }

    suspend fun removeSyncSource(kind: String, id: String) {
        raw("DELETE", "/api/$kind-sources/$id")
    }

    /** Keeps a copy of a calendar published elsewhere, from its link. */
    suspend fun subscribe(input: NewSubscription) {
        raw("POST", "/api/calendar/subscriptions", json.encodeToString(NewSubscription.serializer(), input))
    }

    suspend fun contactGroups() = get<ContactGroups>("/api/contact-groups").groups

    suspend fun addContactGroup(name: String, contactIds: List<String>) {
        raw("POST", "/api/contact-groups", json.encodeToString(GroupInput.serializer(), GroupInput(name, contactIds)))
    }

    suspend fun updateContactGroup(id: String, input: GroupInput) {
        raw("PUT", "/api/contact-groups/$id", json.encodeToString(GroupInput.serializer(), input))
    }

    suspend fun deleteContactGroup(id: String) {
        raw("DELETE", "/api/contact-groups/$id")
    }

    // ---- Sign-ins sent out to the browser, finished in the app ----

    /** Where to sign in with Yahoo ("yahoo") or Google ("google") to add a mailbox; [key] is the hash of the app's secret. */
    suspend fun mailboxSignInStart(provider: String, address: String, displayName: String, color: String, key: String): String =
        post<SignInMailbox, GoogleStarted>("/api/accounts/$provider/start", SignInMailbox(address, displayName, color, key)).url

    /** Where to sign in with Google for its address books ([kind] "contact") or calendars ("calendar"). */
    suspend fun googleSourceStart(kind: String, key: String): String = post<AppOnly, GoogleStarted>("/api/$kind-sources/google/start", AppOnly(key)).url

    /** A code to approve on Microsoft's page, for its address books and calendars. */
    suspend fun microsoftSourceStart(kind: String): MicrosoftStart = json.decodeFromString(raw("POST", "/api/$kind-sources/microsoft/start", "{}"))

    suspend fun microsoftSourcePoll(kind: String, flowId: String) = post<MicrosoftPollRequest, MicrosoftPoll>("/api/$kind-sources/microsoft/poll", MicrosoftPollRequest(flowId)).shown()

    /** Finishes a sign-in the browser brought back to the app: how it went ("connected", "refused"…). */
    suspend fun finishAppReturn(ticket: String, secret: String): String = post<AppReturnFinish, AppReturnOutcome>("/api/app-return/finish", AppReturnFinish(ticket, secret)).outcome

    // ---- Mail accounts ----

    /** How an address's mail is reached: its servers, or that it needs signing in with its provider. */
    suspend fun discover(address: String) = post<AddressOnly, DiscoverResponse>("/api/accounts/discover", AddressOnly(address))

    /** Connects a mailbox with its password (or app password); the servers are checked before it is kept. */
    suspend fun addAccount(input: NewAccount) {
        raw("POST", "/api/accounts", json.encodeToString(NewAccount.serializer(), input))
    }

    suspend fun updateAccount(id: String, change: AccountChange) {
        raw("PATCH", "/api/accounts/$id", json.encodeToString(AccountChange.serializer(), change))
    }

    /** Disconnects a mailbox from Dakiya; its mail stays on its own server. */
    suspend fun removeAccount(id: String) {
        raw("DELETE", "/api/accounts/$id")
    }

    // ---- Security ----

    suspend fun changePassword(current: String, password: String) = postEmpty("/api/auth/password", PasswordChange(current, password))

    suspend fun twoStepStart() = json.decodeFromString<TwoStepStart>(raw("POST", "/api/auth/two-step/start"))

    /** Turns two-step sign-in on with the first code; the recovery codes, shown once. */
    suspend fun twoStepConfirm(code: String) = post<CodeRequest, RecoveryCodes>("/api/auth/two-step/confirm", CodeRequest(code)).recoveryCodes

    suspend fun twoStepDisable(password: String) = postEmpty("/api/auth/two-step/disable", PasswordOnly(password))

    suspend fun appPasswords() = get<AppPasswordsResponse>("/api/auth/app-passwords").appPasswords

    /** A new app password: shown once, with the list as it is now. */
    suspend fun addAppPassword(name: String) = post<NameOnly, AppPasswordsResponse>("/api/auth/app-passwords", NameOnly(name))

    suspend fun removeAppPassword(id: String) {
        raw("DELETE", "/api/auth/app-passwords/$id")
    }

    suspend fun activity() = get<ActivityResponse>("/api/auth/activity")

    suspend fun endSession(id: String) {
        raw("DELETE", "/api/auth/sessions/$id")
    }

    suspend fun signOutOthers() {
        raw("POST", "/api/auth/sessions/sign-out-others")
    }

    /** Where to link a Google account for signing in; [key] is the hash of the secret the app keeps meanwhile. */
    suspend fun googleLinkStart(key: String): String = post<GoogleStart, GoogleStarted>("/api/auth/google/link", GoogleStart(key)).url

    suspend fun googleLinkFinish(ticket: String, secret: String): User = post<GoogleLinkFinish, UserResponse>("/api/auth/google/link/finish", GoogleLinkFinish(ticket, secret)).user

    suspend fun googleUnlink(): User = json.decodeFromString<UserResponse>(raw("DELETE", "/api/auth/google")).user

    // ---- Writing ----

    suspend fun templates(): List<Template> = get<TemplatesResponse>("/api/templates").templates

    suspend fun saveTemplate(input: TemplateInput) = postEmpty("/api/templates", input)

    /** What this server can do with links: protected messages, files sent as links. */
    suspend fun linkSettings(): LinkSettings = get<LinksResponse>("/api/links").settings

    // ---- VIPs ----

    suspend fun vips(): List<String> = get<VipsResponse>("/api/vips").vips
    /** People to suggest for what is being typed, each with their pictures in the reader's order. */
    suspend fun recipients(typed: String): List<RecipientSuggestion> = get<RecipientsResponse>("/api/recipients?" + query("q" to typed)).recipients
    /** The people written to most lately, with their pictures. */
    suspend fun frequentRecipients(): List<RecipientSuggestion> = get<RecipientsResponse>("/api/recipients/frequent").recipients

    suspend fun addVip(value: String): List<String> = json.decodeFromString<VipsResponse>(put("/api/vips", VipValue(value))).vips

    suspend fun removeVip(value: String): List<String> =
        json.decodeFromString<VipsResponse>(raw("DELETE", "/api/vips", json.encodeToString(VipValue.serializer(), VipValue(value)))).vips

    // ---- S/MIME ----

    suspend fun smime() = get<SmimeOverview>("/api/smime")

    /** One's own certificate and key, from a .p12 file's bytes and its password. */
    suspend fun addSmimeCertificate(p12: ByteArray, password: String) =
        post<SmimeP12, SmimeOverview>("/api/smime/certificates", SmimeP12(java.util.Base64.getEncoder().encodeToString(p12), password))

    suspend fun removeSmimeCertificate(id: String): SmimeOverview = json.decodeFromString(raw("DELETE", "/api/smime/certificates/$id"))

    /** Someone's certificate, as PEM or as DER in base64. */
    suspend fun addSmimeContact(certificate: String) = post<SmimeGiven, SmimeOverview>("/api/smime/contacts", SmimeGiven(certificate))

    suspend fun removeSmimeContact(email: String): SmimeOverview = json.decodeFromString(raw("DELETE", "/api/smime/contacts/" + java.net.URLEncoder.encode(email, "UTF-8").replace("+", "%20")))

    suspend fun setSmimeDefaults(identityId: String, sign: Boolean, encrypt: Boolean): SmimeOverview =
        json.decodeFromString(put("/api/smime/identities/$identityId", SmimeDefaults(sign, encrypt)))

    // ---- Mail ----

    suspend fun accounts() = get<AccountsResponse>("/api/accounts").accounts
    suspend fun mailboxes() = get<MailboxesResponse>("/api/mailboxes").mailboxes
    suspend fun identities() = get<IdentitiesResponse>("/api/identities").identities

    /** Brings in the next older messages of a folder (view mailbox) or of a view's folders, from the mail servers. */
    suspend fun loadOlder(view: String, accountId: String? = null, mailboxId: String? = null): LoadOlderResponse =
        post("/api/emails/older", OlderRequest(view, mailboxId, accountId))

    /** Has the mail servers search whole messages and mail not loaded yet; what they find is kept, and returned newest first. */
    suspend fun searchServers(query: String, accountId: String? = null): ServerSearchResponse =
        post("/api/emails/search-server", ServerSearchRequest(query, accountId, java.util.TimeZone.getDefault().id))

    /** Has the mail server checked for an account now; the account as it then stands. */
    suspend fun checkAccount(accountId: String): Account = post<Map<String, String>, AccountResponse>("/api/accounts/$accountId/sync", emptyMap()).account

    /** One page of a list: `view` is inbox, starred, sent, ... mailbox with [mailboxId], or tag with [tag]; [query] searches instead. */
    suspend fun emails(view: String, accountId: String? = null, mailboxId: String? = null, before: String? = null, query: String? = null, threads: Boolean = true, tag: String? = null, section: String? = null, screener: Boolean = false): EmailListResponse {
        val url = url("/api/emails").toHttpUrl().newBuilder().apply {
            addQueryParameter("view", view)
            section?.let { addQueryParameter("section", it) }
            if (screener) addQueryParameter("screener", "1")
            accountId?.let { addQueryParameter("accountId", it) }
            mailboxId?.let { addQueryParameter("mailboxId", it) }
            tag?.let { addQueryParameter("tag", it) }
            before?.let { addQueryParameter("before", it) }
            if (!query.isNullOrBlank()) {
                addQueryParameter("q", query)
                addQueryParameter("tz", java.util.TimeZone.getDefault().id)
            }
            addQueryParameter("threads", if (threads && query.isNullOrBlank()) "1" else "0")
        }.build()
        return get(url.encodedPath + "?" + url.encodedQuery)
    }

    suspend fun email(id: String) = get<EmailDetailResponse>("/api/emails/$id")

    suspend fun setFlags(id: String, unread: Boolean? = null, flagged: Boolean? = null) = postEmpty("/api/emails/$id/flags", FlagsRequest(unread, flagged))

    suspend fun move(id: String, to: MoveTarget) = postEmpty("/api/emails/$id/move", MoveRequest(to.wire))

    // ---- AI help, as the web's Compose has it ----

    suspend fun aiStatus() = get<AiStatus>("/api/ai")

    /** A new message written from what the person says it should say; with a subject when one is asked for. */
    suspend fun aiWrite(request: AiWriteRequest) = post<AiWriteRequest, AiText>("/api/ai/write", request)

    /** A reply drafted from the conversation, and from what the person says it should say, if anything. */
    suspend fun aiReply(request: AiReplyRequest) = post<AiReplyRequest, AiText>("/api/ai/reply", request)

    /** The conversation a message is in, summed up in a few points, in [language]. */
    /** A question about one's mail, answered by AI from the messages a search for its words finds. */
    suspend fun aiAsk(question: String) = post<AskRequest, AiAnswer>("/api/ai/ask", AskRequest(question))

    suspend fun aiSummary(emailId: String, language: String) = post<AiSummaryRequest, AiSummary>("/api/ai/summary", AiSummaryRequest(emailId, language)).summary

    /** One message, its subject and text, put into [language]. */
    suspend fun aiTranslate(emailId: String, language: String) = post<AiTranslateRequest, AiTranslation>("/api/ai/translate", AiTranslateRequest(emailId, language))

    /** A folder, and tags that fit, suggested for each message; nothing is moved or tagged. */
    suspend fun aiSort(ids: List<String>) = post<IdsRequest, AiSortResponse>("/api/ai/sort", IdsRequest(ids)).suggestions

    /** Moves messages to one of the places every account has (archive, trash, junk, inbox), in one go. */
    suspend fun moveMany(ids: List<String>, to: MoveTarget) = post<BulkMoveRequest, BulkResponse>("/api/emails/bulk", BulkMoveRequest(ids, BulkMoveTo(to.wire)))

    /** A new folder in an account, at its top level. */
    suspend fun createFolder(accountId: String, name: String) = post<NewFolder, MailboxResponse>("/api/mailboxes", NewFolder(accountId, name)).mailbox

    suspend fun renameFolder(id: String, name: String) =
        json.decodeFromString<MailboxResponse>(raw("PATCH", "/api/mailboxes/$id", json.encodeToString(FolderName.serializer(), FolderName(name)))).mailbox

    /** Deletes a folder and the mail in it, on the mail server. */
    suspend fun deleteFolder(id: String) {
        raw("DELETE", "/api/mailboxes/$id")
    }

    /** Deletes everything in a Trash or Spam folder for good; how many messages went. */
    suspend fun emptyFolder(id: String): Int = post<Map<String, String>, EmptiedResponse>("/api/mailboxes/$id/empty", emptyMap()).removed

    /** Sent messages that have had no answer in the time their writer chose. */
    suspend fun followUps() = get<FollowUpsResponse>("/api/follow-ups").followUps

    /** Puts a no-reply reminder away. */
    suspend fun dismissFollowUp(id: String) {
        raw("DELETE", "/api/follow-ups/$id")
    }

    /** Moves messages into one folder of their account. */
    suspend fun moveToFolder(ids: List<String>, mailboxId: String) = post<FolderMoveRequest, BulkResponse>("/api/emails/bulk", FolderMoveRequest(ids, FolderMove(mailboxId)))

    /** A subject for the message from what it says: a new one, or [subject] (the one typed) made better. */
    suspend fun aiSubject(text: String, subject: String? = null) = post<AiSubjectRequest, AiSubject>("/api/ai/subject", AiSubjectRequest(text, subject)).subject

    /** What has been written, rewritten one of the set ways ([how]) or as the person says ([instructions]). */
    /** With [subject], the typed subject is rewritten the same way; with [suggestSubject], one is suggested for an empty one. */
    suspend fun aiRewrite(text: String, how: String? = null, instructions: String? = null, suggestSubject: Boolean = false, subject: String? = null) =
        post<AiRewriteRequest, AiText>("/api/ai/rewrite", AiRewriteRequest(text, how, instructions, suggestSubject.takeIf { it }, subject))

    // ---- Team mailboxes ----

    /** A message's conversation, as of now; fails (404) for mail not in a team mailbox. */
    suspend fun emailTeam(emailId: String) = get<TeamInfo>("/api/emails/$emailId/team")

    /** Who else has a message's team conversation open, and who is replying; fails (404) outside team mailboxes. */
    suspend fun presence(emailId: String) = get<PresenceResponse>("/api/emails/$emailId/presence")

    /** Says this screen ([view]) has the conversation open ("viewing"), is replying ("replying"), or left ("gone"). */
    suspend fun reportPresence(emailId: String, view: String, state: String) =
        post<PresenceReport, PresenceResponse>("/api/emails/$emailId/presence", PresenceReport(view, state))

    /** Takes over a reply a teammate is writing in a team conversation: it is this person's to write and send now. */
    suspend fun takeOver(draftId: String): Draft = json.decodeFromString<DraftResponse>(raw("POST", "/api/drafts/$draftId/take-over")).draft

    /** The searches the person kept, by name; the same list as the web's sidebar shows. */
    suspend fun savedSearches() = get<SavedSearchesResponse>("/api/saved-searches").searches

    /** Keeps a search under a name (the server keeps up to 50), and returns them all. */
    suspend fun saveSearch(name: String, query: String) = post<NewSavedSearch, SavedSearchesResponse>("/api/saved-searches", NewSavedSearch(name, query)).searches

    /** Forgets a kept search, and returns those left. */
    suspend fun deleteSavedSearch(id: String) = json.decodeFromString<SavedSearchesResponse>(raw("DELETE", "/api/saved-searches/$id")).searches

    /** The person's tags, made and coloured on the web. */
    suspend fun tags() = get<TagsResponse>("/api/tags").tags

    suspend fun createTag(name: String, color: String? = null) = post<NewTag, TagResponse>("/api/tags", NewTag(name, color)).tag

    /** Renames a tag or changes its colour; the mail it is on stays tagged. */
    suspend fun updateTag(id: String, name: String? = null, color: String? = null) =
        json.decodeFromString<TagResponse>(raw("PATCH", "/api/tags/$id", json.encodeToString(TagUpdate.serializer(), TagUpdate(name, color)))).tag

    /** Deletes a tag, taking it off the mail it is on. */
    suspend fun deleteTag(id: String) {
        raw("DELETE", "/api/tags/$id")
    }

    /** Puts tags on messages and takes them off, by keyword. */
    suspend fun tagMessages(ids: List<String>, add: List<String> = emptyList(), remove: List<String> = emptyList()) =
        post<TagRequest, BulkResponse>("/api/emails/bulk", TagRequest(ids, TagChange(add, remove)))

    suspend fun send(request: SendRequest) = postEmpty("/api/send", request)

    // ---- Snooze, the pile to reply to later, and sending later ----

    /** Hides messages until [until] (an ISO time), or, with null, brings snoozed ones straight back. */
    suspend fun snooze(ids: List<String>, until: String?) {
        val body = kotlinx.serialization.json.buildJsonObject {
            put("ids", kotlinx.serialization.json.JsonArray(ids.map { kotlinx.serialization.json.JsonPrimitive(it) }))
            // Sent even when null: null is what brings a message back.
            put("until", kotlinx.serialization.json.JsonPrimitive(until))
        }
        raw("POST", "/api/emails/snooze", body.toString())
    }

    /** Puts messages on the pile to reply to later, or takes them off. */
    suspend fun replyLater(ids: List<String>, later: Boolean) = post<LaterRequest, BulkResponse>("/api/emails/later", LaterRequest(ids, later))

    /** Sets a saved draft to send itself at [sendAt] (an ISO time); the server checks it is complete. */
    suspend fun scheduleDraft(id: String, sendAt: String, seen: String? = null): Draft = json.decodeFromString<DraftResponse>(raw("POST", "/api/drafts/$id/schedule", json.encodeToString(ScheduleRequest.serializer(), ScheduleRequest(sendAt, seen)))).draft

    /** Stops a scheduled send: the message stays as an ordinary draft. */
    suspend fun cancelSchedule(id: String): Draft = json.decodeFromString<DraftResponse>(raw("DELETE", "/api/drafts/$id/schedule")).draft

    // ---- Drafts, shared with the web ----

    suspend fun drafts() = get<DraftsResponse>("/api/drafts").drafts

    /** Creates or replaces a draft under an id the app chose, so saving twice never makes two. */
    suspend fun saveDraft(id: String, input: DraftInput): Draft = json.decodeFromString<DraftResponse>(put("/api/drafts/$id", input)).draft

    suspend fun deleteDraft(id: String) {
        raw("DELETE", "/api/drafts/$id")
    }

    /** Attaches a file to a saved draft, sent as the raw request body. */
    suspend fun attachToDraft(draftId: String, name: String, type: String, bytes: ByteArray): DraftAttachment = withContext(Dispatchers.IO) {
        val query = "filename=" + java.net.URLEncoder.encode(name, "UTF-8") + "&type=" + java.net.URLEncoder.encode(type, "UTF-8")
        val request = Request.Builder().url(url("/api/drafts/$draftId/attachments?$query"))
            .post(bytes.toRequestBody("application/octet-stream".toMediaType())).build()
        val response = try { http.newCall(request).await() } catch (e: IOException) { throw UnreachableException(e) }
        response.use {
            val body = it.body?.string().orEmpty()
            if (!it.isSuccessful) {
                val error = runCatching { json.decodeFromString<ApiErrorBody>(body) }.getOrNull()
                throw ApiException(it.code, error?.error ?: "error", error?.shown() ?: t("The server answered {code}.", "code" to it.code))
            }
            json.decodeFromString<AttachmentResponse>(body).attachment
        }
    }

    suspend fun removeDraftAttachment(draftId: String, attachmentId: String) {
        raw("DELETE", "/api/drafts/$draftId/attachments/$attachmentId")
    }

    /** Copies a message's attachments onto a draft, for forwarding it. Gives every attachment the draft then has. */
    suspend fun forwardAttachments(draftId: String, emailId: String) =
        post<Map<String, String>, AttachmentsResponse>("/api/drafts/$draftId/attachments/from/$emailId", emptyMap()).attachments

    /** The blocked and safe senders, shared with the web. */
    suspend fun senders() = get<SendersResponse>("/api/senders").senders

    /** Puts a sender on one list, taking them off the other. */
    suspend fun putSender(entry: SenderEntry) = json.decodeFromString<SendersResponse>(put("/api/senders", entry)).senders

    suspend fun removeSender(value: String) = json.decodeFromString<SendersResponse>(raw("DELETE", "/api/senders", json.encodeToString(SenderValue.serializer(), SenderValue(value)))).senders

    suspend inline fun <reified B> put(path: String, body: B): String = raw("PUT", path, json.encodeToString(kotlinx.serialization.serializer<B>(), body))

    // ---- Calendar ----

    suspend fun calendars() = get<CalendarsResponse>("/api/calendar/calendars").calendars

    /** A calendar of one's own, in Dakiya. */
    suspend fun createCalendar(input: NewCalendar) {
        raw("POST", "/api/calendar/calendars", json.encodeToString(NewCalendar.serializer(), input))
    }

    /** Renames or recolours a calendar of one's own; for one read from a link, how often it is fetched too. */
    suspend fun updateCalendar(id: String, change: CalendarChange) {
        put("/api/calendar/calendars/$id", change)
    }

    /** Deletes a calendar of one's own and its events. */
    suspend fun deleteCalendar(id: String) {
        raw("DELETE", "/api/calendar/calendars/$id")
    }

    /** Chooses the calendar new events go in. */
    suspend fun makeDefaultCalendar(id: String) {
        put("/api/calendar/default", DefaultCalendarRequest(id))
    }

    /** Fetches a calendar's link now. */
    suspend fun refreshCalendar(id: String) {
        raw("POST", "/api/calendar/calendars/$id/refresh", "{}")
    }

    /** Brings the events of a calendar file into a calendar. */
    suspend fun importCalendar(id: String, ics: String): CalendarImportResult =
        post("/api/calendar/import", CalendarImportRequest(ics, id))

    /** A whole calendar as an .ics file's bytes. */
    suspend fun exportCalendar(id: String): ByteArray = withContext(Dispatchers.IO) {
        http.newCall(Request.Builder().url(url("/api/calendar/calendars/$id/export")).build()).await().use { r ->
            if (!r.isSuccessful) throw ApiException(r.code, "error", t("The server answered {code}.", "code" to r.code))
            r.body!!.bytes()
        }
    }

    /** When people on this server are busy between two moments: times only. */
    suspend fun busy(emails: List<String>, from: java.time.Instant, to: java.time.Instant) = get<BusyResponse>(
        "/api/calendar/busy?from=" + java.net.URLEncoder.encode(from.toString(), "UTF-8") + "&to=" + java.net.URLEncoder.encode(to.toString(), "UTF-8") +
            "&emails=" + java.net.URLEncoder.encode(emails.joinToString(","), "UTF-8"),
    )

    /** Every event that may fall between two moments; a repeating one comes once, with its rule, for the app to lay out. */
    suspend fun events(from: java.time.Instant, to: java.time.Instant) =
        get<EventsResponse>("/api/calendar/events?from=${java.net.URLEncoder.encode(from.toString(), "UTF-8")}&to=${java.net.URLEncoder.encode(to.toString(), "UTF-8")}").events

    suspend fun createEvent(input: EventInput) = post<EventInput, EventResponse>("/api/calendar/events", input).event

    suspend fun updateEvent(id: String, input: EventInput) {
        put("/api/calendar/events/$id", input)
    }

    /** One date of a repeating event changed by itself, the rest of the series as it was. */
    suspend fun changeOccurrence(id: String, change: OccurrenceChange) {
        put("/api/calendar/events/$id/occurrence", change)
    }

    /** One date of a repeating event taken out of it. */
    suspend fun skipDate(id: String, start: String) {
        postEmpty("/api/calendar/events/$id/skip", SkipDate(start))
    }

    /** The event one added from an invitation, by the invitation's id, while it is still in one's calendars. */
    suspend fun eventByUid(uid: String): CalendarEvent? = get<MaybeEvent>("/api/calendar/by-uid?uid=" + java.net.URLEncoder.encode(uid, "UTF-8")).event

    /** Where a file attached to an event is downloaded from. */
    fun eventFileUrl(eventId: String, fileId: String) = url("/api/calendar/events/$eventId/attachments/$fileId")

    /** Attaches a file to an event, sent as the raw request body. */
    suspend fun attachToEvent(eventId: String, name: String, type: String, bytes: ByteArray): Unit = withContext(Dispatchers.IO) {
        val query = "filename=" + java.net.URLEncoder.encode(name, "UTF-8") + "&type=" + java.net.URLEncoder.encode(type, "UTF-8")
        val request = Request.Builder().url(url("/api/calendar/events/$eventId/attachments?$query"))
            .post(bytes.toRequestBody("application/octet-stream".toMediaType())).build()
        val response = try { http.newCall(request).await() } catch (e: IOException) { throw UnreachableException(e) }
        response.use {
            if (!it.isSuccessful) {
                val error = runCatching { json.decodeFromString<ApiErrorBody>(it.body?.string().orEmpty()) }.getOrNull()
                throw ApiException(it.code, error?.error ?: "error", error?.shown() ?: t("The server answered {code}.", "code" to it.code))
            }
        }
    }

    suspend fun removeEventFile(eventId: String, fileId: String) {
        raw("DELETE", "/api/calendar/events/$eventId/attachments/$fileId")
    }

    /** Answers the invitation a message carries: the organiser is told, and the calendar follows. */
    suspend fun answerInvitation(emailId: String, response: String) {
        postEmpty("/api/emails/$emailId/invitation", EventAnswer(response))
    }

    /** Answers an invitation in the calendar; the organiser is told. */
    suspend fun respondEvent(id: String, response: String) {
        postEmpty("/api/calendar/events/$id/respond", EventAnswer(response))
    }

    suspend fun deleteEvent(id: String) {
        raw("DELETE", "/api/calendar/events/$id")
    }

    // ---- Contacts ----

    suspend fun contacts() = get<ContactsResponse>("/api/contacts").contacts

    /** The contacts and the shared books they may be in, with what may be done in each. */
    suspend fun contactsAndBooks() = get<ContactsResponse>("/api/contacts")

    /** Brings the contacts of a vCard file into one's own contacts, or a shared book one may change. */
    suspend fun importContacts(vcard: String, bookId: String? = null): ContactImportResult =
        post("/api/contacts/import", ContactImportRequest(vcard, bookId))

    /** One's own contacts (or a shared book's) as a vCard file's bytes. */
    suspend fun exportContacts(bookId: String? = null): ByteArray = withContext(Dispatchers.IO) {
        val path = "/api/contacts/export" + (bookId?.let { "?bookId=" + java.net.URLEncoder.encode(it, "UTF-8") } ?: "")
        http.newCall(Request.Builder().url(url(path)).build()).await().use { r ->
            if (!r.isSuccessful) throw ApiException(r.code, "error", t("The server answered {code}.", "code" to r.code))
            r.body!!.bytes()
        }
    }

    /** Chooses where new contacts go: an address book kept in step, a shared book, or (neither) Dakiya only. */
    suspend fun setContactDefault(place: ContactPlace): ContactPlace =
        json.decodeFromString<DefaultPlaceResponse>(put("/api/contacts/default", place)).defaultPlace

    suspend fun createContact(input: ContactInput) = post<ContactInput, ContactResponse>("/api/contacts", input).contact

    suspend fun updateContact(id: String, input: ContactInput) = json.decodeFromString<ContactResponse>(put("/api/contacts/$id", input)).contact

    suspend fun deleteContact(id: String) {
        raw("DELETE", "/api/contacts/$id")
    }

    /** Sets the person's own picture, as a `data:` address, or with null takes it away; their sign-in as it is then. */
    suspend fun setMyPhoto(photo: String?): User {
        val body = kotlinx.serialization.json.buildJsonObject { put("photo", kotlinx.serialization.json.JsonPrimitive(photo)) }
        return json.decodeFromString<UserResponse>(raw("PUT", "/api/auth/photo", body.toString())).user
    }

    // ---- Accounts ----

    /** Sets the account's picture, as a `data:` address, or with null takes it away. */
    suspend fun setAccountPhoto(accountId: String, photo: String?) {
        val body = kotlinx.serialization.json.buildJsonObject { put("photo", kotlinx.serialization.json.JsonPrimitive(photo)) }
        raw("PUT", "/api/accounts/$accountId/photo", body.toString())
    }

    /** How full the account is on its mail server; null where the server does not say or an administrator hid it. */
    suspend fun accountStorage(accountId: String) = get<AccountStorageResponse>("/api/accounts/$accountId/storage").storage

    /** A new password for a password account, tried on its mail server before it is kept. */
    suspend fun reconnect(accountId: String, password: String) {
        raw("PATCH", "/api/accounts/$accountId", json.encodeToString(ReconnectRequest.serializer(), ReconnectRequest(password)))
    }

    /** Microsoft's sign-in for an account: a code to type at Microsoft's page, then [microsoftPoll] until it is done. */
    suspend fun microsoftStart(address: String, displayName: String, color: String) =
        post<MicrosoftStartRequest, MicrosoftStart>("/api/accounts/microsoft/start", MicrosoftStartRequest(address, displayName, color))

    suspend fun microsoftPoll(flowId: String) = post<MicrosoftPollRequest, MicrosoftPoll>("/api/accounts/microsoft/poll", MicrosoftPollRequest(flowId)).shown()

    /** The address an attachment downloads from, to fetch with [http] (it carries the session). */
    fun attachmentUrl(emailId: String, index: Int) = url("/api/emails/$emailId/attachments/$index")

    fun imageProxyUrl(src: String) = url("/api/image-proxy?url=" + java.net.URLEncoder.encode(if (src.startsWith("//")) "https:$src" else src, "UTF-8"))

    /** What the server says as it happens, while collected. Ends with an error when the stream drops. */
    fun events(): Flow<ServerEvent> = callbackFlow {
        val source = EventSources.createFactory(streaming).newEventSource(
            Request.Builder().url(url("/api/events")).header("accept", "text/event-stream").build(),
            object : EventSourceListener() {
                override fun onOpen(eventSource: EventSource, response: Response) {
                    trySend(ServerEvent(type = "open"))
                }

                override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                    runCatching { json.decodeFromString<ServerEvent>(data) }.onSuccess { trySend(it) }
                }

                override fun onClosed(eventSource: EventSource) {
                    close(IOException(t("The live updates ended.")))
                }

                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    close(if (response?.code == 401) ApiException(401, "unauthorized", t("Signed out.")) else IOException(t?.message ?: t("The live updates dropped."), t))
                }
            },
        )
        awaitClose { source.cancel() }
    }
}

suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) = continuation.resume(response)
        override fun onFailure(call: Call, e: IOException) {
            if (!continuation.isCancelled) continuation.resumeWithException(e)
        }
    })
    continuation.invokeOnCancellation { runCatching { cancel() } }
}
