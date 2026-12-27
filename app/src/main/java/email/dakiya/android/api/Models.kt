package email.dakiya.android.api

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import email.dakiya.android.i18n.t
import email.dakiya.android.i18n.serverText

// The gateway's JSON, as packages/shared/src/index.ts describes it. Only what the app uses is declared;
// everything else is ignored when read.

@Serializable
data class User(
    val id: String,
    val email: String,
    val isAdmin: Boolean = false,
    val twoStep: Boolean = false,
    val mustChangePassword: Boolean = false,
    val mustSetUpTwoStep: Boolean = false,
    /** The Google account linked for signing in, when there is one. */
    val google: GoogleLink? = null,
    /** They sign in with the organisation's directory (LDAP), which keeps their password. */
    val directory: Boolean = false,
    val mainAccountId: String? = null,
    /** Brand logos and which picture comes first: chosen on the web, followed here. */
    val language: String? = null,
    val senderPictures: SenderPictures = SenderPictures(),
    /** Which mail is announced, and from which accounts: kept with the sign-in, on every device. */
    val notify: NotifySettings = NotifySettings(),
    /** What the person's role allows, area by area ("mail_send": "edit"). Empty when not known (opened offline). */
    val permissions: Map<String, String> = emptyMap(),
    /** Their name on replies from team mailboxes that say who sent them; null for the start of their address. */
    val replyName: String? = null,
    /** Their own picture, shown beside their sign-in; null for none. */
    val photoUrl: String? = null,
    /** Their organisation's directory sets their picture, and they cannot change it. */
    val photoLocked: Boolean = false,
    /** Until they choose their own, their picture is the directory's (if it has one). */
    val photoFromDirectory: Boolean = false,
)

private val LEVELS = listOf("none", "view", "edit")

/** Whether the role allows this area at this level. Not known (empty) counts as allowed: the server still decides. */
fun allows(permissions: Map<String, String>, area: String, level: String = "edit"): Boolean {
    if (permissions.isEmpty()) return true
    return LEVELS.indexOf(permissions[area] ?: "none") >= LEVELS.indexOf(level)
}

@Serializable
data class GoogleLink(val email: String)

@Serializable
data class PasswordChange(val current: String, val password: String)

@Serializable
data class TwoStepStart(val secret: String, val uri: String)

@Serializable
data class CodeRequest(val code: String)

@Serializable
data class PasswordOnly(val password: String)

@Serializable
data class RecoveryCodes(val recoveryCodes: List<String> = emptyList())

/** A password for a phone's calendar, contacts or another mail app, instead of one's own. */
@Immutable
@Serializable
data class AppPassword(val id: String, val name: String, val createdAt: String = "", val lastUsedAt: String? = null)

@Serializable
data class AppPasswordsResponse(val appPasswords: List<AppPassword> = emptyList(), val password: String? = null)

@Serializable
data class NameOnly(val name: String)

/** A browser or phone signed in as this person, and what has happened to the sign-in lately. */
@Immutable
@Serializable
data class SignInSession(val id: String, val current: Boolean = false, val createdAt: String = "", val lastSeenAt: String = "", val ip: String = "", val userAgent: String = "")

@Immutable
@Serializable
data class SecurityEvent(val id: String, val at: String, val kind: String, val ip: String = "", val userAgent: String = "")

@Serializable
data class ActivityResponse(val sessions: List<SignInSession> = emptyList(), val events: List<SecurityEvent> = emptyList())

@Serializable
data class GoogleLinkFinish(val ticket: String, val secret: String)

@Serializable
data class NotifySettings(
    val mode: String = "all",
    val mutedAccounts: List<String> = emptyList(),
    /** When nothing is pushed or sounds: "22:00" to "07:00" on these days (0 is Sunday). */
    val quietHours: QuietHours? = null,
)

@Serializable
data class QuietHours(val start: String, val end: String, val days: List<Int> = emptyList())

@Serializable
data class MutedAccountsRequest(val mutedAccounts: List<String>)

// ---- Notifications ----

/** What the app starts Firebase with: the server's own project, so one app works with any Dakiya. */
@Serializable
data class FirebaseClient(val projectId: String, val appId: String, val apiKey: String, val senderId: String)

@Serializable
data class PushInfo(val available: Boolean = false, val firebase: FirebaseClient? = null)

@Serializable
data class DeviceToken(val token: String)

@Serializable
data class TestResult(val phones: Int = 0)

@Serializable
data class PhoneMailItem(val id: String, val from: EmailAddress, val subject: String = "", val preview: String = "", val receivedAt: String = "")

/** What a notification says, fetched from Dakiya when Firebase wakes the app with its id. */
@Serializable
data class PhoneNotification(
    val kind: String,
    val title: String = "",
    val body: String = "",
    val accountId: String? = null,
    val accountAddress: String? = null,
    val messages: List<PhoneMailItem> = emptyList(),
    val eventId: String? = null,
    /** Whose it is, of the sign-ins on the phone: set by the app from Firebase's message, not sent by the server here. */
    val user: String? = null,
)

@Serializable
data class PhoneNotificationResponse(val notification: PhoneNotification)

@Serializable
data class UserResponse(val user: User)

@Immutable
@Serializable
data class Account(
    val id: String,
    val kind: String,
    val address: String,
    val displayName: String = "",
    val color: String = "",
    /** The account's own picture, where one was set on the web or here. */
    val photoUrl: String? = null,
    val unread: Int = 0,
    val lastError: String? = null,
    val signInRefused: Boolean = false,
    val access: String = "full",
    /** How it signs in when not with a password: "microsoft" or "yahoo". */
    val signIn: String? = null,
    val shared: Boolean = false,
    val lastSyncAt: String? = null,
)

@Serializable
data class AccountsResponse(val accounts: List<Account>)

/** How much of an account's space on its mail server is used, in bytes; `limit` is null where the server sets none. */
@Serializable
data class AccountStorage(val used: Long, val limit: Long? = null)

@Serializable
data class AccountStorageResponse(val storage: AccountStorage? = null)

@Immutable
@Serializable
data class Mailbox(
    val id: String,
    val accountId: String,
    val path: String,
    val name: String,
    val role: String? = null,
    val delimiter: String = "/",
    /** A colour the reader gave the folder on the web, as #rrggbb. */
    val color: String? = null,
    val totalEmails: Int = 0,
    val unreadEmails: Int = 0,
)

@Serializable
data class MailboxesResponse(val mailboxes: List<Mailbox>)

@Serializable
data class Identity(
    val id: String,
    val accountId: String,
    val address: String,
    val displayName: String = "",
    val signature: String? = null,
    val isDefault: Boolean = false,
    /** A team mailbox's signature as it goes on this person's replies, their name filled in. */
    val replySignature: String? = null,
    val replyTo: String? = null,
    /** The signature with its formatting; [signature] is its plain text. */
    val signatureHtml: String? = null,
    /** Copies put on every message from this address, as typed. */
    val autoCc: String? = null,
    val autoBcc: String? = null,
)

/** A change to a sending address; what is left out stays, and an empty string clears it. */
@Serializable
data class IdentityChange(
    val displayName: String? = null,
    val replyTo: String? = null,
    val signature: String? = null,
    val signatureHtml: String? = null,
    val isDefault: Boolean? = null,
    val autoCc: String? = null,
    val autoBcc: String? = null,
)

@Serializable
data class NewIdentity(val accountId: String, val address: String, val displayName: String? = null)

/** An address the account may well send from that is not a sending address yet: Microsoft lists it, or mail arrives at it. */
@Serializable
data class SuggestedAddress(val address: String, val source: String = "received", val messages: Int? = null)

@Serializable
data class SuggestedAddressesResponse(val suggestions: List<SuggestedAddress> = emptyList())

@Serializable
data class IdentityResponse(val identity: Identity)

/** One automatic reply, for an account or for all of them, and which mail it answers ([conditions], [exceptions]). */
@Serializable
data class AutoReply(
    val accountId: String? = null,
    val enabled: Boolean = false,
    val message: String = "",
    val startsAt: String? = null,
    val endsAt: String? = null,
    val match: String = "all",
    val conditions: List<RuleCondition> = emptyList(),
    val exceptions: List<RuleCondition> = emptyList(),
    val intervalDays: Int = 4,
    /** For the one reply for all: whether it stands in for each account's own. */
    val applyToAll: Boolean = false,
)

@Serializable
data class AutoRepliesResponse(val all: AutoReply = AutoReply(), val autoReplies: List<AutoReply> = emptyList())

/** As the server takes it: the dates sent as null when there are none. */
@Serializable
data class AutoReplyInput(
    val enabled: Boolean,
    val message: String,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.ALWAYS) val startsAt: String? = null,
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.ALWAYS) val endsAt: String? = null,
    val match: String,
    val conditions: List<RuleCondition>,
    val exceptions: List<RuleCondition>,
    val intervalDays: Int,
    val applyToAll: Boolean? = null,
)

@Serializable
data class IdentitiesResponse(val identities: List<Identity>)

@Immutable
@Serializable
data class EmailAddress(val name: String? = null, val address: String) {
    /** The name when there is one, else the address. */
    val shown: String get() = name?.takeIf { it.isNotBlank() } ?: address
    override fun toString() = if (name.isNullOrBlank()) address else "$name <$address>"
}

@Immutable
@Serializable
data class ConversationInfo(val count: Int, val ids: List<String>, val senders: List<String> = emptyList())

@Immutable
@Serializable
data class EmailSummary(
    val id: String,
    val accountId: String,
    val mailboxId: String,
    val threadId: String = "",
    val from: List<EmailAddress> = emptyList(),
    val to: List<EmailAddress> = emptyList(),
    val subject: String = "",
    val preview: String = "",
    val receivedAt: String,
    val isUnread: Boolean = false,
    val isFlagged: Boolean = false,
    val hasAttachment: Boolean = false,
    val isImportant: Boolean = false,
    val category: String? = null,
    val conversation: ConversationInfo? = null,
    /** The sender's first picture other than a contact photo, for mail that proved it came from them. */
    val senderLogo: String? = null,
    /** Every such picture, in the reader's order, each with where it came from. */
    val senderLogos: List<SenderLogo> = emptyList(),
    /** Its tags, by keyword; for a conversation, those on any of its messages. */
    val tags: List<String> = emptyList(),
    /** On the reader's pile to reply to later. */
    val replyLater: Boolean = false,
    /** It mentions the reader's mailbox with @. */
    val mentionsMe: Boolean = false,
    /** Snoozed until then (in the Snoozed view). */
    val snoozedUntil: String? = null,
    /** Back from a snooze, placed as if it had just arrived. */
    val backFromSnooze: Boolean = false,
    /** In a team mailbox: the teammate who sent it from Dakiya. */
    val sentBy: TeamPerson? = null,
) {
    /** Every message the row stands for: the whole conversation, or just this one. */
    val ids: List<String> get() = conversation?.ids ?: listOf(id)
}

@Serializable
data class EmailListResponse(
    val emails: List<EmailSummary>,
    val nextBefore: String? = null,
    val olderOnServer: Boolean = false,
)

/** Older messages of a folder, or of one kind of folder in every account, brought in from the mail servers. */
@Serializable
data class OlderRequest(val view: String, val mailboxId: String? = null, val accountId: String? = null)

@Serializable
data class LoadOlderResponse(val loaded: Int, val more: Boolean = false)

/** A search the mail servers themselves make, through whole messages and mail not loaded yet. */
@Serializable
data class ServerSearchRequest(val q: String, val accountId: String? = null, val tz: String? = null)

@Serializable
data class ServerSearchProblem(val address: String, val reason: String)

@Serializable
data class ServerSearchResponse(val emails: List<EmailSummary>, val folders: Int = 0, val problems: List<ServerSearchProblem> = emptyList())

@Serializable
data class AccountResponse(val account: Account)

@Serializable
data class AttachmentInfo(
    val index: Int,
    val filename: String,
    val mimeType: String,
    val size: Long,
    val inline: Boolean = false,
    val contentId: String? = null,
    val dataUrl: String? = null,
)

@Serializable
data class Caution(val level: String, val text: String)

/** What S/MIME a message carried, once the server opened it. */
@Serializable
data class SmimeStatus(val encrypted: Boolean = false, val signed: SmimeSigned? = null, val problem: String? = null)

@Serializable
data class SmimeSigned(val status: String, val signer: String? = null, val matchesSender: Boolean = false)

/** One's own S/MIME certificate, kept with its key on the server. */
@Immutable
@Serializable
data class SmimeCertificate(val id: String, val emails: List<String> = emptyList(), val subject: String = "", val notAfter: String = "", val fingerprint: String = "", val revoked: Boolean = false, val inBrowser: Boolean = false)

/** Someone else's certificate, to encrypt to them. */
@Immutable
@Serializable
data class SmimeContact(val email: String, val notAfter: String = "", val revoked: Boolean = false)

/** Whether one of one's addresses signs and encrypts what it sends unless a message says otherwise. */
@Immutable
@Serializable
data class SmimeIdentity(val id: String, val address: String, val sign: Boolean = false, val encrypt: Boolean = false)

/**
 * Settings › S/MIME: one's certificates, others' known, and how each address sends. [policy] is an administrator's
 * rule: with "available" or "required", every address with a certificate signs.
 */
@Immutable
@Serializable
data class SmimeOverview(
    val certificates: List<SmimeCertificate> = emptyList(),
    val contacts: List<SmimeContact> = emptyList(),
    val identities: List<SmimeIdentity> = emptyList(),
    val policy: String = "off",
) {
    /** Whether an administrator's rule signs everything [address] sends: it has a certificate, and the rule is on. */
    fun ruled(address: String): Boolean = policy != "off" && certificates.any { address.lowercase() in it.emails }
}

/** Signing and encrypting one message, over what its address does by default. */
@Serializable
data class SmimeChoice(val sign: Boolean, val encrypt: Boolean)

@Serializable
data class SmimeP12(val p12: String, val password: String)

@Serializable
data class SmimeGiven(val certificate: String)

@Serializable
data class SmimeDefaults(val sign: Boolean, val encrypt: Boolean)

@Serializable
data class EmailDetail(
    val id: String,
    val accountId: String,
    val mailboxId: String,
    val from: List<EmailAddress> = emptyList(),
    val to: List<EmailAddress> = emptyList(),
    val cc: List<EmailAddress> = emptyList(),
    val replyTo: List<EmailAddress> = emptyList(),
    /** Whom it was blind-copied to: known only for mail one sent. */
    val bcc: List<EmailAddress> = emptyList(),
    val subject: String = "",
    val receivedAt: String,
    val isUnread: Boolean = false,
    val isFlagged: Boolean = false,
    val text: String? = null,
    val html: String? = null,
    val attachments: List<AttachmentInfo> = emptyList(),
    val cautions: List<Caution> = emptyList(),
    val senderLogo: String? = null,
    val senderLogos: List<SenderLogo> = emptyList(),
    val smime: SmimeStatus? = null,
    /** The event the message invites to, answers about or calls off, when it carries one. */
    val invitation: Invitation? = null,
    /** Its tags, by keyword. */
    val tags: List<String> = emptyList(),
    /** On the reader's pile to reply to later. */
    val replyLater: Boolean = false,
    /** It mentions the reader's mailbox with @. */
    val mentionsMe: Boolean = false,
    /** The mailbox's own addresses it mentions, in lower case: their mentions are picked out in the message. */
    val mentionsOf: List<String> = emptyList(),
    /** The reader's snooze on it, while one runs. */
    val snoozedUntil: String? = null,
    /** How to stop getting mail like this, when the sender says (List-Unsubscribe). */
    val unsubscribe: Unsubscribe? = null,
    /** The sender asked to be told when it is read: where the receipt would go, and whether it was answered. */
    val receiptRequest: ReceiptRequest? = null,
    /** The sender is one of the reader's VIPs. */
    val isVip: Boolean = false,
    /** Set when the reader renamed the conversation: the subject it was sent with. */
    val originalSubject: String? = null,
    /** Where it came from, as far as its headers say: here, only the mailing list. */
    val origin: MessageOrigin? = null,
)

/** The ways a sender offers to be unsubscribed from; [oneClick]: the address may be told directly (RFC 8058). */
@Immutable
@Serializable
data class Unsubscribe(val url: String? = null, val mailto: String? = null, val oneClick: Boolean = false)

@Immutable
@Serializable
data class ReceiptRequest(val to: String, val answered: Boolean = false)

@Immutable
@Serializable
data class MessageOrigin(
    val mailingList: String? = null,
    /** The domain bounces go back to: the service that actually sent it. */
    val mailedBy: String? = null,
    /** The domain whose signature on it the receiving server checked and accepted. */
    val signedBy: String? = null,
    /** Reached the mail provider encrypted: the TLS version, or "" when not said; absent when the provider did not record it. */
    val tls: String? = null,
    /** How spam-like the receiving server's filter scored it, and where it starts calling mail spam. */
    val spam: SpamScore? = null,
)

@Immutable
@Serializable
data class SpamScore(val score: Double, val threshold: Double? = null)

@Serializable
data class UnsubscribeResponse(val done: String)

@Serializable
data class MutedRequest(val muted: Boolean)

@Serializable
data class FollowedRequest(val followed: Boolean)

@Serializable
data class ReceiptAnswer(val send: Boolean)

@Serializable
data class NoteRequest(val note: String)

@Serializable
data class NameRequest(val name: String)

@Serializable
data class VipValue(val value: String)

@Serializable
data class RecipientSuggestion(val address: String, val name: String? = null, val group: Int? = null, val pictures: List<String> = emptyList())

@Serializable
data class RecipientsResponse(val recipients: List<RecipientSuggestion> = emptyList())

@Serializable
data class VipsResponse(val vips: List<String> = emptyList())

@Immutable
@Serializable
data class Invitation(
    val uid: String,
    val title: String,
    val start: String,
    val end: String,
    val allDay: Boolean = false,
    val location: String? = null,
    val organizer: String? = null,
    /** REQUEST invites or updates, REPLY is someone's answer, CANCEL calls it off. */
    val method: String = "REQUEST",
    val myResponse: String? = null,
    val recurring: Boolean = false,
    val cancelled: Boolean = false,
)

@Serializable
data class EmailDetailResponse(
    val email: EmailDetail,
    val thread: List<EmailSummary> = emptyList(),
    /** The reader's own note on it, which nobody else sees. */
    val note: String? = null,
    /** The reader muted the conversation. */
    val muted: Boolean = false,
    /** The reader merged other conversations into this one. */
    val merged: Boolean = false,
    /** The reader split this conversation off from another, so it can be put back. */
    val split: Boolean = false,
    /** The reader follows the conversation: its new mail is announced even when only chosen mail is. */
    val followed: Boolean = false,
)

@Serializable
data class LoginRequest(val email: String, val password: String, val code: String? = null, val remember: Boolean? = null, val add: Boolean? = null)

/** One of the sign-ins the phone holds. [administrative]: an administrator's, which holds no mail. */
@Immutable
@Serializable
data class SignIn(val id: String, val email: String, val administrative: Boolean = false, val photoUrl: String? = null)

@Serializable
data class SignInsResponse(val signIns: List<SignIn> = emptyList())

/** What the server offers on its sign-in page. */
@Serializable
data class AuthOptions(val google: Boolean = false, val allowSignup: Boolean = false)

/** Whether the server can send a link to choose a new password at all. */
@Serializable
data class ResetAvailable(val available: Boolean = false)

@Serializable
data class EmailOnly(val email: String)

@Serializable
data class SignUpRequest(val email: String, val password: String)

/** Starts signing in with Google for this app: the hash of the secret it keeps until it finishes. */
@Serializable
data class GoogleStart(val app: String, val add: Boolean? = null)

@Serializable
data class GoogleStarted(val url: String)

/** Finishes it with the ticket Google's return gave, the secret, and the two-step code when one is asked. */
@Serializable
data class GoogleFinish(val ticket: String, val secret: String, val code: String? = null, val remember: Boolean? = null)

@Serializable
data class FlagsRequest(val unread: Boolean? = null, val flagged: Boolean? = null)

@Serializable
data class MoveRequest(val to: String)

/** A tag the person can put on messages: their name and colour for it, and the keyword that marks the mail. */
@Immutable
@Serializable
data class Tag(val id: String, val name: String, val keyword: String, val color: String)

@Serializable
data class TagsResponse(val tags: List<Tag>)

/** A search the person kept to run again: its name in the menu, and the search text itself. */
@Serializable
data class SavedSearch(val id: String, val name: String, val query: String)

@Serializable
data class SavedSearchesResponse(val searches: List<SavedSearch>)

@Serializable
data class NewSavedSearch(val name: String, val query: String)

@Serializable
data class TagResponse(val tag: Tag)

@Serializable
data class NewTag(val name: String, val color: String? = null)

/** A tag renamed or recoloured; what is left out stays. */
@Serializable
data class TagUpdate(val name: String? = null, val color: String? = null)

/** The colours offered for folders and tags, as the web offers them (packages/shared FOLDER_COLORS). */
val TAG_COLORS = listOf(
    "#e5604d", "#e8894a", "#d9a938", "#a8b545", "#58b368", "#3fb7a0", "#4bb4d1", "#6fb1ff",
    "#6f8df7", "#8f8df5", "#b07fe8", "#d58fd0", "#e57fa3", "#b98a6a", "#8c98a8", "#c9ccd2",
)

@Serializable
data class TagChange(val add: List<String> = emptyList(), val remove: List<String> = emptyList())

@Serializable
data class TagRequest(val ids: List<String>, val tags: TagChange)

@Serializable
data class BulkResponse(val done: Int = 0, val skipped: Int = 0)

@Serializable
data class LaterRequest(val ids: List<String>, val later: Boolean)

@Serializable
data class ScheduleRequest(val sendAt: String, val seen: String? = null)

/** Whether AI help is on for the person, and how many requests they have left today. */
@Serializable
data class AiStatus(val available: Boolean = false, val remaining: Int? = null)

@Serializable
data class AskRequest(val question: String)

/** A message an answer was drawn from, numbered as the answer cites it: [1] is the first. */
@Immutable
@Serializable
data class AskSource(val id: String, val subject: String = "", val from: String = "", val receivedAt: String = "")

/** An answer to a question about one's mail, and the messages it cites. */
@Serializable
data class AiAnswer(val answer: String, val sources: List<AskSource> = emptyList())

/** When people on this server are busy on a day, by address, times only; addresses of no one here are unknown. */
@Serializable
data class BusyResponse(val busy: Map<String, List<BusySpan>> = emptyMap(), val unknown: List<String> = emptyList())

@Serializable
data class BusySpan(val start: String, val end: String)

@Serializable
data class NewCalendar(val name: String, val color: String)

/** What AI wrote, and the subject it suggests when one was asked for. */
@Serializable
data class AiText(val text: String, val subject: String? = null)

@Serializable
data class AiWriteRequest(val instructions: String, val subject: String? = null, val to: List<String>? = null, val name: String? = null, val suggestSubject: Boolean? = null)

/** [language] is the one to write in: the reader's own, by its English name. */
@Serializable
data class AiSummaryRequest(val emailId: String, val language: String? = null)

@Serializable
data class AiSummary(val summary: String)

@Serializable
data class AiTranslateRequest(val emailId: String, val language: String)

/** A message put into another language: [from] is the one it was in; [same] when it was already in the one asked for. */
@Serializable
data class AiTranslation(val from: String = "", val same: Boolean = false, val subject: String? = null, val text: String? = null)

@Serializable
data class AiReplyRequest(val emailId: String, val instructions: String? = null, val name: String? = null)

/** Where AI suggests a message goes, and which of the reader's tags fit it, by keyword; neither when nothing fits. */
@Serializable
data class AiSortSuggestion(val emailId: String, val mailboxId: String? = null, val tags: List<String> = emptyList(), val reason: String = "")

@Serializable
data class AiSortResponse(val suggestions: List<AiSortSuggestion>)

@Serializable
data class IdsRequest(val ids: List<String>)

@Serializable
data class BulkMoveTo(val to: String)

@Serializable
data class BulkMoveRequest(val ids: List<String>, val move: BulkMoveTo)

@Serializable
data class NewFolder(val accountId: String, val name: String)

@Serializable
data class FolderName(val name: String)

@Serializable
data class MailboxResponse(val mailbox: Mailbox)

@Serializable
data class EmptiedResponse(val removed: Int = 0)

/** A sent message that has had no answer in the time its writer chose. */
@Serializable
data class FollowUp(
    val id: String,
    val subject: String = "",
    /** Who it was sent to, as typed. */
    val to: String = "",
    val accountId: String = "",
    val sentAt: String,
    /** The sent message, to open it; absent until its folder has been read. */
    val emailId: String? = null,
)

@Serializable
data class FollowUpsResponse(val followUps: List<FollowUp> = emptyList())

@Serializable
data class FolderMove(val mailboxId: String)

@Serializable
data class FolderMoveRequest(val ids: List<String>, val move: FolderMove)

@Serializable
data class AiSubjectRequest(val text: String, val subject: String? = null)

@Serializable
data class AiSubject(val subject: String)

/** `how` is one of shorter, longer, formal, friendly or proofread; or `instructions` say how, in the person's words. */
@Serializable
data class AiRewriteRequest(val text: String, val how: String? = null, val instructions: String? = null, val suggestSubject: Boolean? = null, val subject: String? = null)

@Serializable
data class SendRequest(
    val identityId: String,
    val to: List<String>,
    val cc: List<String> = emptyList(),
    val bcc: List<String> = emptyList(),
    val subject: String,
    val text: String,
    /** The same message formatted, when it was written with the formatting editor. */
    val html: String? = null,
    val inReplyTo: String? = null,
    /** The draft it was written in: its attachments go with it, and it is removed once sent. */
    val draftId: String? = null,
    /** A reply in a team conversation: when its writer last looked at it (TeamInfo.asOf). Anything newer stops it. */
    val seen: String? = null,
    /** Signing or encrypting it with S/MIME, when chosen for this message; otherwise its address's own. */
    val smime: SmimeChoice? = null,
    /** Marked as important for whoever receives it. */
    val important: Boolean? = null,
    /** Remind the writer this many days after sending if nobody has answered by then. */
    val followUpDays: Int? = null,
    /** Asks the recipients' mail apps to say when it is opened. */
    val readReceipt: Boolean? = null,
    /** Asks the mail servers on the way to report when it is delivered. */
    val deliveryReceipt: Boolean? = null,
    /** Kept on Dakiya instead of sent: recipients get a link that works for [ProtectChoice.days], with the password if one is given. */
    val protect: ProtectChoice? = null,
)

@Serializable
data class ProtectChoice(val days: Int, val password: String? = null)

/** A message of one's own kept to start others from. Its fields, such as {first name}, are filled in when it is used. */
@Immutable
@Serializable
data class Template(val id: String, val name: String, val subject: String = "", val text: String = "", val html: String = "")

@Serializable
data class TemplateInput(val name: String, val subject: String, val text: String, val html: String)

@Serializable
data class TemplatesResponse(val templates: List<Template> = emptyList())

/** Whether this server can protect messages (it knows its own address), and send files as links. */
@Serializable
data class SharedFileResponse(val file: SharedFile)

@Serializable
data class LinkSettings(val files: Boolean = false, val protect: Boolean = false, val maxFileBytes: Long = 0)

@Serializable
data class LinksResponse(val settings: LinkSettings = LinkSettings(), val files: List<SharedFile> = emptyList(), val messages: List<ProtectedMessage> = emptyList())

/** A file kept on Dakiya and sent as a link. */
@Immutable
@Serializable
data class SharedFile(val id: String, val filename: String, val size: Long = 0, val url: String = "", val expiresAt: String = "", val downloads: Int = 0)

/** A message sent as a link to read on Dakiya. */
@Immutable
@Serializable
data class ProtectedMessage(val id: String, val subject: String = "", val to: String = "", val expiresAt: String = "", val hasPassword: Boolean = false, val opened: Int = 0)

/** A rule, as listed: what it does is set on the web. */
@Immutable
@Serializable
data class Rule(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    /** "all" of the conditions, or "any" one of them. */
    val match: String = "all",
    val conditions: List<RuleCondition> = emptyList(),
    /** Mail that meets any of these is left alone, though the conditions hold. */
    val exceptions: List<RuleCondition> = emptyList(),
    /** Whether mail it matches is kept from later rules (the usual case). */
    val stopProcessing: Boolean = true,
    val moveTo: RuleDestination? = null,
    val markRead: Boolean = false,
    val star: Boolean = false,
    val forwardTo: List<String> = emptyList(),
    val snooze: RuleSnooze? = null,
    /** By keyword. */
    val tags: List<String> = emptyList(),
    /** The organisation mailbox it is for; null for one's own, which covers the accounts one connected. */
    val accountId: String? = null,
)

/** How long a rule snoozes mail: so many [hours], or until the [next] evening, tomorrow, weekend or monday. */
@Serializable
data class RuleSnooze(val hours: Int? = null, val next: String? = null)

/** What a rule looks at: [field] is from, to, subject…, [op] contains, equals… */
@Serializable
data class RuleCondition(val field: String, val op: String, val value: String)

/** Where a rule moves mail: a role (archive, junk, trash), or a folder by name. */
@Serializable
data class RuleDestination(val role: String? = null, val folder: String? = null)

/** A rule as it is made: what it matches and what it does. Leaving [moveTo] out keeps the mail in the inbox. */
@Serializable
data class RuleInput(
    val name: String,
    val match: String = "all",
    val conditions: List<RuleCondition>,
    val moveTo: RuleDestination? = null,
    val markRead: Boolean = false,
    val star: Boolean = false,
    val tags: List<String> = emptyList(),
)

@Serializable
data class RuleResponse(val rule: Rule)

@Serializable
data class RulesResponse(val rules: List<Rule> = emptyList())

@Serializable
data class RuleOrder(val ids: List<String>)

@Serializable
data class EnabledChange(val enabled: Boolean)

@Serializable
data class RuleTestInput(
    val match: String = "all", val conditions: List<RuleCondition>, val exceptions: List<RuleCondition> = emptyList(),
    val accountId: String? = null, val emailId: String? = null, val further: Boolean = false,
)

/** What a rule would catch among recent inbox mail, without doing anything to it; [matches] for the message it was made from. */
@Serializable
data class RuleTestResult(val checked: Int = 0, val matched: Int = 0, val examples: List<RuleTestExample> = emptyList(), val matches: Boolean? = null, val more: Boolean = false)

@Serializable
data class RuleTestExample(val id: String, val subject: String = "", val from: String = "", val receivedAt: String = "")

@Serializable
data class RuleRunResponse(val matched: Int = 0, val moved: Int = 0, val failed: List<String> = emptyList())

@Serializable
data class MailcowAvailable(val available: Boolean = false)

/** A temporary address on the mail server, forwarding to the mailbox until it runs out. */
@Immutable
@Serializable
data class TemporaryAddress(val address: String, val description: String? = null, val expiresAt: String = "")

@Serializable
data class TemporaryAddresses(val aliases: List<TemporaryAddress> = emptyList())

@Serializable
data class NewTemporaryAddress(val accountId: String, val hours: Int, val description: String)

@Serializable
data class AddressOfAccount(val accountId: String, val address: String)

/** Mail being copied in from a file. */
@Immutable
@Serializable
data class MailImport(
    val id: String,
    val file: ImportFile? = null,
    val toAccountId: String = "",
    val status: String = "running",
    val total: Int = 0,
    val copied: Int = 0,
    val skipped: Int = 0,
    val error: String? = null,
)

@Serializable
data class ImportFile(val name: String, val kind: String = "")

@Serializable
data class ImportsResponse(val imports: List<MailImport> = emptyList())

@Serializable
data class ImportResponse(val import: MailImport)

/** A key an AI agent works with one's mail by, over MCP, within the scopes given. */
@Immutable
@Serializable
data class AgentKey(val id: String, val name: String, val scopes: List<String> = emptyList(), val createdAt: String = "", val lastUsedAt: String? = null, val expiresAt: String? = null)

@Serializable
data class AgentKeys(val agents: List<AgentKey> = emptyList(), val mayManage: Boolean = true, val key: String? = null)

@Serializable
data class NewAgentKey(val name: String, val scopes: List<String>, val days: Int? = null)

/** An address book or calendar server kept in step: iCloud, Yahoo, a mail server's, Google's or Microsoft's. */
@Immutable
@Serializable
data class SyncSource(
    val id: String,
    val kind: String = "",
    val name: String = "",
    val account: String = "",
    val contacts: Int = 0,
    val calendars: Int = 0,
    val events: Int = 0,
    val lastSyncAt: String? = null,
    val lastError: String? = null,
)

@Serializable
data class SyncSources(val sources: List<SyncSource> = emptyList(), val google: Boolean = false, val microsoft: Boolean = false)

/** Starts adding a mailbox by signing in with its provider, from the app: [app] is the hash of the secret it keeps. */
@Serializable
data class SignInMailbox(val address: String, val displayName: String, val color: String, val app: String)

@Serializable
data class AppOnly(val app: String)

@Serializable
data class AppReturnFinish(val ticket: String, val secret: String)

@Serializable
data class AppReturnOutcome(val outcome: String)

/** A message mailcow held back for one of the reader's mailboxes, as spam or for a virus. */
@Immutable
@Serializable
data class QuarantineItem(val id: String, val accountId: String = "", val subject: String = "", val sender: String = "", val recipient: String = "", val score: Double? = null, val virus: Boolean = false, val at: String = "")

@Serializable
data class QuarantineResponse(val items: List<QuarantineItem> = emptyList())

/** A picture one set for everyone who writes from a domain (and the domains inside it). */
@Immutable
@Serializable
data class DomainPicture(val domain: String, val url: String)

@Serializable
data class DomainPicturesResponse(val domains: List<DomainPicture> = emptyList())

@Serializable
data class PhotoOnly(val photo: String)

/** A new password for an account kept in step, after the old one stopped working. */
@Serializable
data class SyncSourcePassword(val password: String)

@Serializable
data class NewSyncSource(val provider: String, val name: String? = null, val serverUrl: String? = null, val username: String, val password: String)

@Serializable
data class NewSubscription(val name: String, val color: String, val url: String)

/** A group of one's contacts, to write to all at once. */
@Immutable
@Serializable
data class ContactGroup(val id: String, val name: String, val contactIds: List<String> = emptyList())

@Serializable
data class ContactGroups(val groups: List<ContactGroup> = emptyList())

@Serializable
data class GroupInput(val name: String? = null, val contactIds: List<String>? = null)

@Serializable
data class PictureSourcesChange(val pictureSources: List<PictureSource>)

/** Someone else with a team conversation open. `state`: viewing or replying. */
@Immutable
@Serializable
data class TeamPresence(val id: String, val email: String, val state: String)

/** A file on a teammate's reply: its name and size only. */
@Immutable
@Serializable
data class TeamDraftFile(val filename: String, val size: Long = 0)

/**
 * A reply a teammate is writing in a team conversation, as far as they saved it. [mayTakeOver]: the one asking may send
 * from the mailbox, and it is not set to be sent.
 */
@Immutable
@Serializable
data class TeamDraft(
    val id: String,
    val by: TeamPerson,
    val to: String = "",
    val cc: String = "",
    val subject: String = "",
    val text: String = "",
    val attachments: List<TeamDraftFile> = emptyList(),
    val updatedAt: String = "",
    val scheduled: Boolean = false,
    val mayTakeOver: Boolean = false,
)

/** Who else is in a team conversation, and the replies others are writing to it. */
@Serializable
data class PresenceResponse(val conversationId: String = "", val people: List<TeamPresence> = emptyList(), val drafts: List<TeamDraft> = emptyList())

@Serializable
data class PresenceReport(val view: String, val state: String)

/** Something that came into a team conversation after the writer of a reply last looked. `kind`: message or reply. */
@Immutable
@Serializable
data class TeamChange(val kind: String, val at: String, val who: String, val emailId: String? = null)

/** A reply stopped because its conversation changed; sent again with `seen = asOf`, it goes. */
@Serializable
data class CollisionError(val error: String = "", val message: String = "", val changes: List<TeamChange> = emptyList(), val asOf: String)

/** Someone in a team mailbox's team. */
@Immutable
@Serializable
data class TeamPerson(val id: String, val email: String) {
    /** The part of the address before the @, as the team calls them. */
    val shortName: String get() = email.substringBefore('@')
}

/** A conversation of a team mailbox, as of when it was read. */
@Immutable
@Serializable
data class TeamInfo(
    val conversationId: String,
    /** When this was read, by the server's clock: a reply sent with it as `seen` stops if anything came in since. */
    val asOf: String? = null,
)

/** A file attached to a draft; its contents stay on the server. */
@Immutable
@Serializable
data class DraftAttachment(val id: String, val filename: String, val mimeType: String = "application/octet-stream", val size: Long = 0)

/** An unsent message, saved as it is written, shared with the web. Recipients are kept as typed. */
@Immutable
@Serializable
data class Draft(
    val id: String,
    val identityId: String? = null,
    val to: String = "",
    val cc: String = "",
    val bcc: String = "",
    val subject: String = "",
    val text: String = "",
    val html: String? = null,
    val inReplyTo: String? = null,
    val important: Boolean = false,
    val followUpDays: Int? = null,
    val readReceipt: Boolean = false,
    val deliveryReceipt: Boolean = false,
    /** Signing and encrypting chosen for this message; null, as its sending address is set to. */
    val smime: SmimeChoice? = null,
    val attachments: List<DraftAttachment> = emptyList(),
    /** Set while it waits to be sent at a time: it cannot be changed then. */
    val sendAt: String? = null,
    val sendError: String? = null,
    val updatedAt: String = "",
)

/** What a draft is saved as. */
@Serializable
data class DraftInput(
    val identityId: String? = null,
    val to: String = "",
    val cc: String = "",
    val bcc: String = "",
    val subject: String = "",
    val text: String = "",
    /** The formatted message, as the web's editor keeps it too. */
    val html: String? = null,
    val inReplyTo: String? = null,
    // More sending options and S/MIME, so a message sent later goes as chosen. Defaults are left out of what is sent.
    val important: Boolean = false,
    val followUpDays: Int? = null,
    val readReceipt: Boolean = false,
    val deliveryReceipt: Boolean = false,
    val smime: SmimeChoice? = null,
)

@Serializable
data class DraftsResponse(val drafts: List<Draft>)

@Serializable
data class DraftResponse(val draft: Draft)

@Serializable
data class AttachmentResponse(val attachment: DraftAttachment)

@Serializable
data class AttachmentsResponse(val attachments: List<DraftAttachment>)

@Serializable
data class ApiErrorBody(
    val error: String? = null,
    val message: String? = null,
    /** With `vars`: the message with `{name}` in it, which is what is translated, then filled. */
    val template: String? = null,
    val vars: Map<String, String>? = null,
    /** A mail server refused the password itself, rather than not being reached. */
    val passwordRefused: Boolean = false,
) {
    /** The message in the phone's language, with what a refused password often means after it. */
    fun shown(): String? = message?.let {
        val said = serverText(it, template, vars)
        if (!passwordRefused) said
        else said + (if (said.lastOrNull() in listOf('.', '!', '?', '।')) " " else ". ") + t("If this account uses two-step sign-in (2FA), it may need an app password instead of its usual one.")
    }
}

/** What the server says over /api/events. Unknown kinds are kept as `type` alone. */
@Serializable
data class ServerEvent(
    val type: String,
    val accountId: String? = null,
    /** For presence: the team conversation whose people changed. */
    val conversationId: String? = null,
    val messages: List<EventMessage> = emptyList(),
    val quiet: Boolean = false,
    val subject: String? = null,
    val reason: String? = null,
)

@Serializable
data class EventMessage(val id: String, val from: String = "", val subject: String = "")

/** A blocked or safe sender: an address, or everyone at a domain written "@example.com". Blocked with `trash`, their mail goes to Trash. */
@Serializable
data class SenderEntry(val kind: String, val value: String, val trash: Boolean? = null)

@Serializable
data class SendersResponse(val senders: List<SenderEntry> = emptyList())

@Serializable
data class SenderValue(val value: String)

/** The folders the gateway lets a message be moved to by kind. */
enum class MoveTarget(val wire: String) { Archive("archive"), Trash("trash"), Junk("junk"), Inbox("inbox") }

// ---- Calendar ----

@Immutable
@Serializable
data class Calendar(
    val id: String,
    val name: String,
    val color: String = "#8f8df5",
    val shared: Boolean = false,
    val access: String = "edit",
    val isDefault: Boolean = false,
    /** One of the calendars of an account elsewhere, kept in step both ways. */
    val syncedWith: CalendarSyncedWith? = null,
    /** Present when it is read from a link published elsewhere; its events cannot be changed here. */
    val subscription: CalendarSubscription? = null,
)

/** Where a calendar read from a link comes from, how often it is fetched, and how the last fetch went. */
@Immutable
@Serializable
data class CalendarSubscription(val url: String = "", val refreshMinutes: Int = 60, val syncedAt: String? = null, val error: String? = null)

/** A calendar's name and colour changed; for one read from a link, how often it is fetched too. */
@Serializable
data class CalendarChange(val name: String, val color: String, val refreshMinutes: Int? = null)

@Serializable
data class DefaultCalendarRequest(val calendarId: String)

/** A calendar file to bring into a calendar. */
@Serializable
data class CalendarImportRequest(val ics: String, val calendarId: String)

/** What a calendar file brought: events added, those already there brought up to date, and those given a simpler repeat. */
@Serializable
data class CalendarImportResult(val added: Int = 0, val updated: Int = 0, val simplified: Int = 0)

/** The picture beside each sender, as chosen on the web: brand logos (BIMI) shown or not, and contact photo or logo first. */
@Immutable
@Serializable
data class SenderPictures(val brandLogos: Boolean = true, val order: String = "contact", val sources: List<PictureSource> = emptyList())

/** A source of sender pictures in the reader's order, on or off: contact, domain, bimi, website, simpleicons, brandfetch, gravatar. */
@Immutable
@Serializable
data class PictureSource(val id: String, val on: Boolean)

/** A picture found for a sender, and where from. */
@Immutable
@Serializable
data class SenderLogo(val source: String, val url: String)

/** A file attached to an event; one with [url] is a link to the file elsewhere. */
@Immutable
@Serializable
data class EventAttachment(val id: String, val name: String, val contentType: String = "application/octet-stream", val size: Long = 0, val url: String? = null)

/** One's answer to an invitation: accepted, tentative or declined. */
@Serializable
data class EventAnswer(val response: String)

@Immutable
@Serializable
data class CalendarSyncedWith(val sourceId: String, val name: String, val account: String = "")

@Serializable
data class CalendarsResponse(val calendars: List<Calendar>)

@Immutable
@Serializable
data class EventRepeat(
    val freq: String,
    val interval: Int = 1,
    val until: String? = null,
    val count: Int? = null,
    val weekdays: List<Int>? = null,
    val weekOfMonth: Int? = null,
)

@Immutable
@Serializable
data class Attendee(val email: String, val name: String? = null, val status: String = "needs-action", val optional: Boolean = false)

@Immutable
@Serializable
data class EventOverride(val original: String, val start: String, val end: String, val title: String? = null, val location: String? = null, val notes: String? = null)

@Immutable
@Serializable
data class CalendarEvent(
    val id: String,
    val calendarId: String,
    val title: String,
    val start: String,
    val end: String,
    val allDay: Boolean = false,
    val location: String = "",
    val notes: String = "",
    val repeat: EventRepeat? = null,
    val reminderMinutes: Int? = null,
    val skipped: List<String> = emptyList(),
    val overrides: List<EventOverride> = emptyList(),
    val uid: String? = null,
    val attendees: List<Attendee> = emptyList(),
    val organizer: String? = null,
    val myStatus: String? = null,
    /** Files attached to it. */
    val attachments: List<EventAttachment> = emptyList(),
)

@Serializable
data class EventsResponse(val events: List<CalendarEvent>)

@Serializable
data class EventResponse(val event: CalendarEvent)

/** What creating or changing an event sends. Guests are kept as they are when changing; the app does not invite yet. */
@Serializable
data class EventInput(
    val title: String,
    val start: String,
    val end: String,
    val allDay: Boolean,
    val location: String = "",
    val notes: String = "",
    val calendarId: String? = null,
    val repeat: EventRepeat? = null,
    val reminderMinutes: Int? = null,
    /** The guests, for one's own event; left out, the guests stay as they are. */
    val attendees: List<GuestInput>? = null,
    /** The invitation's own id, for an event added from a message, so it is known as that one. */
    val uid: String? = null,
)

/** One date of a repeating event changed by itself: when it fell in the series, and what it is now. */
@Serializable
data class OccurrenceChange(val original: String, val start: String, val end: String, val title: String? = null, val location: String? = null, val notes: String? = null)

@Serializable
data class SkipDate(val start: String)

@Serializable
data class MaybeEvent(val event: CalendarEvent? = null)

@Serializable
data class GuestInput(val email: String)

// ---- Contacts ----

@Immutable
@Serializable
data class Contact(
    val id: String,
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val company: String = "",
    val notes: String = "",
    val jobTitle: String = "",
    val address: String = "",
    val website: String = "",
    val birthday: String = "",
    val moreEmails: List<String> = emptyList(),
    val morePhones: List<String> = emptyList(),
    val emailLabels: List<String> = emptyList(),
    val phoneLabels: List<String> = emptyList(),
    val photoUrl: String? = null,
    val bookId: String? = null,
    val sourceId: String? = null,
) {
    val shown: String get() = name.ifBlank { email }
    val emails: List<String> get() = (listOf(email) + moreEmails).filter { it.isNotBlank() }
    val phones: List<String> get() = (listOf(phone) + morePhones).filter { it.isNotBlank() }
}

/** What a vCard file brought: contacts added, and those skipped as already there (or without an address). */
@Serializable
data class ContactImportResult(val added: Int = 0, val skipped: Int = 0)

@Serializable
data class ContactImportRequest(val vcard: String, val bookId: String? = null)

@Serializable
data class DefaultPlaceResponse(val defaultPlace: ContactPlace = ContactPlace())

@Serializable
data class ContactsResponse(val contacts: List<Contact>, val books: List<ContactBook> = emptyList(), val defaultPlace: ContactPlace = ContactPlace())

/** Where a new contact goes: an address book kept in step elsewhere, a shared book, or (neither) Dakiya only. */
@Serializable
data class ContactPlace(val sourceId: String? = null, val bookId: String? = null)

/** A shared address book one can see: "view" ones (and those the directory keeps) are read-only. */
@Serializable
data class ContactBook(val id: String, val name: String = "", val access: String = "view")

@Serializable
data class ContactResponse(val contact: Contact)

@Serializable
data class ContactInput(
    val name: String,
    val email: String,
    val phone: String = "",
    val company: String = "",
    val notes: String = "",
    val jobTitle: String = "",
    val address: String = "",
    val website: String = "",
    val birthday: String = "",
    val moreEmails: List<String> = emptyList(),
    val morePhones: List<String> = emptyList(),
    val emailLabels: List<String> = emptyList(),
    val phoneLabels: List<String> = emptyList(),
    /**
     * Left out to keep the picture there is; a `data:` address to set one; JSON null to take it away. A JsonElement,
     * as null is otherwise left out of what is sent.
     */
    val photo: kotlinx.serialization.json.JsonElement? = null,
    /** For a new contact, where it is kept: a shared book, an address book kept in step, or Dakiya only. Left out, it goes where the person's new contacts go. */
    val bookId: String? = null,
    val sourceId: String? = null,
    val local: Boolean? = null,
)

// ---- Reconnecting accounts ----

@Serializable
data class ReconnectRequest(val password: String)

@Serializable
data class MicrosoftStartRequest(val address: String, val displayName: String, val color: String)

@Serializable
data class MicrosoftStart(val flowId: String, val userCode: String, val verificationUri: String, val expiresIn: Int = 900, val interval: Int = 5)

@Serializable
data class MicrosoftPollRequest(val flowId: String)

/** A mail server to connect to: "tls", "starttls" or "none". */
@Serializable
data class ServerSettings(val host: String, val port: Int, val security: String)

/** What Dakiya found for an address: the kind of account, and its servers when a password can add it. */
@Serializable
data class DiscoverResponse(
    val kind: String = "imap",
    val supported: Boolean = true,
    val imap: ServerSettings? = null,
    val smtp: ServerSettings? = null,
    val note: String? = null,
    val provider: String? = null,
    val signIn: String? = null,
    /** Where the servers came from: "provider", "dns", or "guess". */
    val source: String = "guess",
)

@Serializable
data class AddressOnly(val address: String)

@Serializable
data class NewAccount(
    val kind: String,
    val address: String,
    val displayName: String,
    val color: String,
    val username: String? = null,
    val password: String,
    val imap: ServerSettings,
    val smtp: ServerSettings,
)

@Serializable
data class AccountChange(val displayName: String? = null, val color: String? = null)

@Serializable
data class MicrosoftPoll(val status: String, val accountId: String? = null, val message: String? = null) {
    /** With its message in the phone's language. */
    fun shown() = copy(message = message?.let { serverText(it) })
}
