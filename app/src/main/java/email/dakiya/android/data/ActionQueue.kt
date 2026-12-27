package email.dakiya.android.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import email.dakiya.android.api.ApiException
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.api.MoveTarget
import email.dakiya.android.api.SendRequest
import email.dakiya.android.api.UnreachableException
import java.io.File
import email.dakiya.android.i18n.t

/** Something done to mail while Dakiya could not be reached, made once it can. */
@Serializable
sealed class WaitingAction {
    /** Whose it is: made only while that same person is signed in. */
    abstract val owner: String

    @Serializable
    @SerialName("move")
    data class Move(override val owner: String, val emailId: String, val to: String) : WaitingAction()

    @Serializable
    @SerialName("flags")
    data class Flags(override val owner: String, val emailId: String, val unread: Boolean? = null, val flagged: Boolean? = null) : WaitingAction()

    @Serializable
    @SerialName("send")
    data class Send(override val owner: String, val request: SendRequest) : WaitingAction()

    @Serializable
    @SerialName("draft")
    data class SaveDraft(override val owner: String, val id: String, val input: email.dakiya.android.api.DraftInput) : WaitingAction()

    @Serializable
    @SerialName("discard")
    data class DeleteDraft(override val owner: String, val id: String) : WaitingAction()

    @Serializable
    @SerialName("tag")
    data class Tag(override val owner: String, val ids: List<String>, val add: List<String> = emptyList(), val remove: List<String> = emptyList()) : WaitingAction()

    /** Snoozed until a time (ISO), or brought back with none. */
    @Serializable
    @SerialName("snooze")
    data class Snooze(override val owner: String, val ids: List<String>, val until: String? = null) : WaitingAction()

    @Serializable
    @SerialName("later")
    data class Later(override val owner: String, val ids: List<String>, val later: Boolean) : WaitingAction()
}

/**
 * Archiving, deleting, marking and sending, done at once when Dakiya can be reached and otherwise kept on the phone
 * (in order, surviving a restart) and made as soon as it can. While anything waits, what comes after waits behind it,
 * so the order holds. What the server then refuses (a message deleted elsewhere meanwhile) is dropped and told.
 */
class ActionQueue(
    private val api: DakiyaApi,
    private val file: File?,
    /** Who is signed in, as last told by the server; null when not known. */
    private val owner: () -> String?,
    /** Asks for the waiting actions to be made once there is a connection (a background job in the app). */
    private val wake: () -> Unit = {},
    /** Told of an action the server refused when it was finally made. */
    private val refused: (WaitingAction, String) -> Unit = { _, _ -> },
    /** Told of a reply held back because its conversation changed while it waited; it is in Drafts. */
    private val held: (WaitingAction.Send, String) -> Unit = { _, _ -> },
) {
    private val json = Json { ignoreUnknownKeys = true; classDiscriminator = "type" }
    private val lock = Mutex()
    private val _waiting = MutableStateFlow(read())
    /** What is waiting, oldest first. */
    val waiting: StateFlow<List<WaitingAction>> = _waiting.asStateFlow()

    private fun read(): List<WaitingAction> =
        runCatching { file?.takeIf { it.exists() }?.readText()?.let { json.decodeFromString(ListSerializer(WaitingAction.serializer()), it) } }.getOrNull() ?: emptyList()

    private suspend fun save(list: List<WaitingAction>) {
        _waiting.value = list
        withContext(Dispatchers.IO) {
            runCatching {
                val target = file ?: return@runCatching
                if (list.isEmpty()) { target.delete(); return@runCatching }
                val temp = File(target.path + ".tmp")
                temp.writeText(json.encodeToString(ListSerializer(WaitingAction.serializer()), list))
                temp.renameTo(target)
            }
        }
    }

    /** Messages moved (or snoozed) while out of reach: left out of lists until that is made. */
    fun movedAway(): Set<String> = _waiting.value.filterIsInstance<WaitingAction.Move>().map { it.emailId }.toSet() + snoozedAway()

    /** Moves a message. True when done now, false when kept to be done once Dakiya can be reached. */
    suspend fun move(emailId: String, to: MoveTarget) = run(WaitingAction.Move(who(), emailId, to.wire)) { api.move(emailId, to) }

    suspend fun setFlags(emailId: String, unread: Boolean? = null, flagged: Boolean? = null) =
        run(WaitingAction.Flags(who(), emailId, unread, flagged)) { api.setFlags(emailId, unread, flagged) }

    suspend fun send(request: SendRequest) = run(WaitingAction.Send(who(), request)) { api.send(request) }

    /** Saves a draft. Kept while out of reach: a later save of the same draft takes the earlier one's place. */
    suspend fun saveDraft(id: String, input: email.dakiya.android.api.DraftInput) = run(WaitingAction.SaveDraft(who(), id, input)) { api.saveDraft(id, input) }

    suspend fun deleteDraft(id: String) = run(WaitingAction.DeleteDraft(who(), id)) { api.deleteDraft(id) }

    /** Puts tags on messages and takes others off, by keyword. */
    suspend fun tag(ids: List<String>, add: List<String> = emptyList(), remove: List<String> = emptyList()) =
        run(WaitingAction.Tag(who(), ids, add, remove)) { api.tagMessages(ids, add, remove) }

    /** Snoozes messages until [until] (an ISO time), or brings them back with null. */
    suspend fun snooze(ids: List<String>, until: String?) = run(WaitingAction.Snooze(who(), ids, until)) { api.snooze(ids, until) }

    /** Puts messages on the pile to reply to later, or takes them off. */
    suspend fun replyLater(ids: List<String>, later: Boolean) = run(WaitingAction.Later(who(), ids, later)) { api.replyLater(ids, later) }

    /** Messages snoozed while out of reach: left out of lists until the snooze is made, as a move is. */
    fun snoozedAway(): Set<String> = buildMap {
        // The last word on each message counts: snoozed, then brought back while still offline, shows again.
        for (s in _waiting.value.filterIsInstance<WaitingAction.Snooze>()) for (id in s.ids) put(id, s.until != null)
    }.filterValues { it }.keys

    /** The newest copy of a draft still waiting to be saved, if one is: what the person last wrote. */
    fun waitingDraft(id: String): email.dakiya.android.api.DraftInput? =
        _waiting.value.filterIsInstance<WaitingAction.SaveDraft>().lastOrNull { it.id == id }?.input

    /** Drafts saved while out of reach, newest last, for listing with those on the server. */
    fun waitingDrafts(): List<WaitingAction.SaveDraft> =
        _waiting.value.filterIsInstance<WaitingAction.SaveDraft>().let { saves -> saves.filter { s -> saves.last { it.id == s.id } === s } }

    /** Whose it is: the person a notification's action is for, else whoever the app shows. */
    private suspend fun who() = kotlin.coroutines.coroutineContext[email.dakiya.android.api.AsUser]?.id ?: owner() ?: ""

    private suspend fun run(action: WaitingAction, now: suspend () -> Unit): Boolean {
        // Behind anything already waiting, so the order holds.
        if (_waiting.value.isEmpty()) {
            try {
                now()
                return true
            } catch (_: UnreachableException) {
            }
        }
        lock.withLock {
            // A draft saved again while the first save still waits: only the newest is worth sending, in its place.
            val earlier = (action as? WaitingAction.SaveDraft)?.let { a -> _waiting.value.indexOfLast { it is WaitingAction.SaveDraft && it.id == a.id } } ?: -1
            save(if (earlier >= 0) _waiting.value.toMutableList().apply { set(earlier, action) } else _waiting.value + action)
        }
        wake()
        return false
    }

    /**
     * Makes what is waiting, oldest first, stopping where Dakiya still cannot be reached. Returns true when nothing is
     * left waiting. Each is made as the person who did it, of those signed in on the phone; one whose sign-in has
     * gone from the phone since is dropped, never made as someone else.
     */
    suspend fun flush(): Boolean = lock.withLock {
        val me = owner()
        var list = _waiting.value
        while (list.isNotEmpty()) {
            val action = list.first()
            try {
                email.dakiya.android.api.asUser(action.owner) { when (action) {
                    is WaitingAction.Move -> api.move(action.emailId, MoveTarget.entries.first { it.wire == action.to })
                    is WaitingAction.Flags -> api.setFlags(action.emailId, action.unread, action.flagged)
                    is WaitingAction.Send -> api.send(action.request)
                    is WaitingAction.SaveDraft -> api.saveDraft(action.id, action.input)
                    is WaitingAction.DeleteDraft -> api.deleteDraft(action.id)
                    is WaitingAction.Tag -> api.tagMessages(action.ids, action.add, action.remove)
                    is WaitingAction.Snooze -> api.snooze(action.ids, action.until)
                    is WaitingAction.Later -> api.replyLater(action.ids, action.later)
                } }
            } catch (_: UnreachableException) {
                return@withLock false
            } catch (e: ApiException) {
                // Another person's, whose sign-in is no longer on the phone: dropped.
                if (e.status == 401 && action.owner.isNotEmpty() && action.owner != me) { list = list.drop(1); save(list); continue }
                // The mail server refused the message itself: it would again, holding up everything behind it.
                if (action is WaitingAction.Send && e.code == "send_failed") {
                    keepAsDraft(action)
                    refused(action, e.message ?: t("The server refused it."))
                    list = list.drop(1)
                    save(list)
                    continue
                }
                // Signed out meanwhile, or the server itself failing: kept, to be made later.
                if (e.status == 401 || e.status == 429 || e.status >= 500) return@withLock false
                if (action is WaitingAction.Send && e.collision() != null) holdBack(action, e.message ?: "")
                else refused(action, e.message ?: t("The server refused it."))
            }
            list = list.drop(1)
            save(list)
        }
        true
    }

    /**
     * A reply written offline whose conversation changed before it could go (a customer wrote again, a teammate
     * answered): kept as a draft, as it was written, for its writer to look at the conversation and send again.
     */
    private suspend fun holdBack(action: WaitingAction.Send, why: String) {
        // Not even kept as a draft: its words are in the notification.
        if (keepAsDraft(action)) held(action, why) else refused(action, why)
    }

    /** Puts a message that could not go in its writer's Drafts, whoever the app shows. False when it could not be kept there. */
    private suspend fun keepAsDraft(action: WaitingAction.Send): Boolean {
        val r = action.request
        val draft = email.dakiya.android.api.DraftInput(
            identityId = r.identityId, to = r.to.joinToString(", "), cc = r.cc.joinToString(", "), bcc = r.bcc.joinToString(", "),
            subject = r.subject, text = r.text, html = r.html, inReplyTo = r.inReplyTo,
            important = r.important == true, followUpDays = r.followUpDays, readReceipt = r.readReceipt == true,
            deliveryReceipt = r.deliveryReceipt == true, smime = r.smime,
        )
        return try {
            email.dakiya.android.api.asUser(action.owner) { api.saveDraft(r.draftId ?: java.util.UUID.randomUUID().toString(), draft) }
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    /** Signing out: nothing waiting is made for whoever signs in next. */
    suspend fun clear() = lock.withLock { save(emptyList()) }
}
