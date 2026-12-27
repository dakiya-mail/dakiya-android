package email.dakiya.android.ui.message

import okhttp3.HttpUrl.Companion.toHttpUrl
import android.content.Intent
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import email.dakiya.android.api.AttachmentInfo
import email.dakiya.android.api.Caution
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.ui.fileSize
import email.dakiya.android.ui.initials
import email.dakiya.android.ui.theme.DakiyaColors
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import email.dakiya.android.i18n.t
import email.dakiya.android.api.EmailAddress
import email.dakiya.android.i18n.tn

/** Where the message's own document pretends to live, so every load it makes comes through [shouldInterceptRequest]. */
private const val ORIGIN = "https://message.dakiya.invalid/"
private const val PROXY = "https://pictures.dakiya.invalid/?u="
/** A picture that could not be fetched shows as nothing, not as a broken-picture mark: one see-through pixel. */
private val BLANK_GIF = java.util.Base64.getDecoder().decode("R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7")
/**
 * Said with every picture handed to the page: some emails mark their pictures crossorigin, and the page then refuses
 * one that does not say it may be shown anywhere. They are the email's own pictures, fetched by Dakiya.
 */
private val PICTURE_HEADERS = mapOf("Access-Control-Allow-Origin" to "*")
/**
 * Links in the page that are the app's own buttons rather than places to go. The part made up at each start is known
 * only here, so an email cannot carry a link that answers an invitation or trusts its sender when tapped.
 */
internal val ACTION = "https://app.dakiya.invalid/" + java.util.UUID.randomUUID() + "/"

/**
 * An email's HTML made safe to show: inline pictures (cid:) written in from the message itself; pictures on the web
 * counted, and loaded only when [allowImages], through Dakiya's image proxy so the sender never sees the reader.
 * Returns the body and how many web pictures it has. The mentions of [mentionsOf], the mailbox's own addresses the
 * message mentions, are marked (data-dk-me) to be picked out.
 */
fun mailBody(html: String?, text: String?, attachments: List<AttachmentInfo>, allowImages: Boolean, mentionsOf: List<String> = emptyList()): SafeBody {
    val inline = attachments.mapNotNull { a -> if (a.contentId != null && a.dataUrl != null) a.contentId to a.dataUrl else null }.toMap()
    var remote = 0
    var deceptive = 0
    val body = if (html != null) {
        val clean = cleanMail(html)
        for (img in clean.body.select("img")) {
            val src = img.attr("src").trim()
            when {
                // A picture the message names but does not carry is left out, not drawn broken.
                src.startsWith("cid:", ignoreCase = true) -> inline[src.substring(4)]?.let { img.attr("src", it) } ?: hide(img)
                src.startsWith("http://", true) || src.startsWith("https://", true) || src.startsWith("//") -> {
                    remote += 1
                    if (allowImages) img.attr("src", PROXY + URLEncoder.encode(src, "UTF-8")) else hide(img)
                }
                // Whatever picture is left with an address the page will not load is hidden, never drawn broken.
                !src.startsWith("data:", true) -> hide(img)
            }
        }
        for (link in clean.body.select("a[href]")) {
            val href = link.attr("href").trim()
            val words = link.wholeText()
            // The reader's own mentions, picked out.
            if (mentionsOf.isNotEmpty() && mentionOf(link.shallowClone().outerHtml(), href, words, mentionsOf)) link.attr("data-dk-me", "")
            // A link whose words name one website and which leads to another is asked about before it opens.
            val claimed = claimedHost(words)
            if (claimed != null && linkDeceives(words, href)) {
                deceptive += 1
                link.attr("href", ACTION + "link?to=" + URLEncoder.encode(href, "UTF-8") + "&shown=" + URLEncoder.encode(claimed, "UTF-8"))
            }
        }
        (if (clean.styles.isEmpty()) "" else "<style>${clean.styles}</style>") + clean.body.html()
    } else {
        "<pre style=\"white-space:pre-wrap;word-wrap:break-word;font:inherit;margin:0\">" + escape(text ?: "") + "</pre>"
    }
    return SafeBody(body, remote, deceptive)
}

/**
 * Whether a link is a mention of one of [addresses]: a link to it written as a name after @ or +, or marked as a
 * mention by the app that wrote it; as the web and the server find them.
 */
internal fun mentionOf(tag: String, href: String, words: String, addresses: List<String>): Boolean {
    val target = Regex("^mailto:([^?]+)", RegexOption.IGNORE_CASE).find(href.trim())?.groupValues?.get(1) ?: return false
    val address = runCatching { java.net.URLDecoder.decode(target.replace("+", "%2B"), "UTF-8") }.getOrNull()?.trim()?.lowercase() ?: return false
    if (address !in addresses) return false
    val open = tag.substringBefore('>')
    val marked = Regex("""\bdata-mention\b|\bid\s*=\s*["']?OWAAM|\bclass\s*=\s*["']?[^"'>]*mention""", RegexOption.IGNORE_CASE).containsMatchIn(open)
    return marked || Regex("""^[@+]\S""").containsMatchIn(words.trim())
}

/**
 * Keeps the message in its own box: what it places by itself is placed from there, and what it draws above or below is
 * cut off, so it cannot cover who it is from. To the right it may reach out, as a wide email is measured by that.
 */
private const val CONTAINED = "position:relative!important;transform:translate(0,0)!important;clip-path:inset(0 -9999px 0 -9999px)!important"

/** An email made safe to show: its HTML, how many pictures on the web it has, and how many links deceive. */
data class SafeBody(val body: String, val remote: Int, val deceptive: Int = 0)

private fun hide(img: org.jsoup.nodes.Element) {
    img.attr("src", "")
    img.attr("data-hidden", "1")
}

/** The website some link words claim to go to, when the words are themselves an address. */
internal fun claimedHost(text: String): String? =
    Regex("""^\s*(?:https?://)?((?:[a-z0-9-]+\.)+[a-z]{2,})(?:[/?#:]\S*)?\s*$""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.lowercase()?.removePrefix("www.")

/** True when link words that read as a web address belong to another site than the link opens; as the web finds it. */
fun linkDeceives(text: String, href: String): Boolean {
    val claimed = claimedHost(text) ?: return false
    // Read as a browser reads it, which opens much that is not written properly; an address on the web that cannot be read
    // is not taken for the site named.
    val address = href.filter { it != '\t' && it != '\n' && it != '\r' }.trim { it <= ' ' }
    if (address.isEmpty() || address.startsWith("#")) return false
    val scheme = Regex("^([a-z][a-z0-9+.-]*):", RegexOption.IGNORE_CASE).find(address)?.groupValues?.get(1)?.lowercase()
    if (scheme != null && scheme != "http" && scheme != "https") return false
    val actual = "https://message.invalid/".toHttpUrl().resolve(address)?.host?.removePrefix("www.") ?: return true
    // A link to a part of the site named, or the other way round, is the same site.
    return actual != claimed && !actual.endsWith(".$claimed") && !claimed.endsWith(".$actual")
}

/** An attribute's value as a browser reads it: the character references in it turned into the characters. */
internal fun unescapeAttribute(value: String): String =
    Regex("&(#[xX][0-9a-fA-F]+|#[0-9]+|amp|quot|apos|lt|gt);").replace(value) { m ->
        when (val name = m.groupValues[1]) {
            "amp" -> "&"
            "quot" -> "\""
            "apos" -> "'"
            "lt" -> "<"
            "gt" -> ">"
            else -> runCatching { String(Character.toChars(if (name[1] == 'x' || name[1] == 'X') name.substring(2).toInt(16) else name.substring(1).toInt())) }.getOrDefault(m.value)
        }
    }

/** One other message of the conversation: above the open one when it came [before] it, below when after. */
data class ThreadLine(val id: String, val from: String, val preview: String, val unread: Boolean, val date: String = "", val before: Boolean = true)

/** Everything around the email itself, drawn by the app in the page. */
data class PageHeader(
    val subject: String,
    val fromName: String,
    val fromAddress: String,
    val toLine: String,
    val ccLine: String,
    /** In full, in the sender's fold. */
    val date: String,
    /** As a list says it ("3:01 AM", "Mon", "Oct 8"), beside the sender. */
    val shortDate: String = "",
    val starred: Boolean,
    val cautions: List<Caution>,
    val thread: List<ThreadLine>,
    val attachments: List<AttachmentInfo>,
    /** The sender's picture (contact photo or BIMI logo) as a data: address, shown in place of their initials. */
    val logo: String? = null,
    /** The colour behind it, as CSS, when it has see-through parts. */
    val logoBacking: String? = null,
    /** The event the message carries, shown as a card above it. */
    val invitation: InvitationCard? = null,
    /** Whom it went to and was copied to, each tappable for their card; the lines above say the same in words. */
    val to: List<EmailAddress> = emptyList(),
    val cc: List<EmailAddress> = emptyList(),
    /** The rest of its particulars, as the web's details have them: reply to, Bcc, mailing list, who sent and signed it. */
    val details: List<Pair<String, String>> = emptyList(),
    /** The sender's address may be made a safe sender here, so their pictures always show. */
    val mayTrust: Boolean = false,
)

/** An invitation as the page shows it: what and when, and whether it can be answered. */
data class InvitationCard(
    val title: String, val whenText: String, val location: String?, val organizer: String?, val answerable: Boolean, val note: String?, val answer: String?,
    /** A calendar file that asks for no answer: true once it is in one's calendar, false while it may be added, null for neither. */
    val inCalendar: Boolean? = null,
)

/** What a tap on one of the app's own parts of the page asks for. */
sealed interface PageAction {
    data object ShowImages : PageAction
    data class Open(val id: String) : PageAction
    data class Attachment(val index: Int) : PageAction
    data class Answer(val response: String) : PageAction
    /** Someone it is from or to, for their card. */
    data class Person(val address: String) : PageAction
    /** A link whose words name another site than it leads to: asked about before it opens. */
    data class Link(val to: String, val shown: String) : PageAction
    /** The sender's pictures, always: they become a safe sender. */
    data object TrustSender : PageAction
    data object AddToCalendar : PageAction
    data object RemoveFromCalendar : PageAction
}

private fun hex(color: Color) = String.format("#%06X", color.toArgb() and 0xFFFFFF)

/**
 * The whole message as one page, so it scrolls as one: the app's header (subject, sender, warnings, the rest of the
 * conversation), the email on its white paper, and its attachments. The app's parts are styled inline and
 * `!important`, so nothing in the email's own styles can restyle or hide them. The page cannot run scripts, and
 * loads nothing but data: pictures and, once allowed, the proxied ones. A wide email is shrunk on its own ([zoom]).
 */
fun messagePage(header: PageHeader, body: String, remoteHidden: Int, colors: DakiyaColors, zoom: Float = 1f, allowImages: Boolean = false): String {
    val c = colors
    val text = hex(c.text)
    val text2 = hex(c.text2)
    val text3 = hex(c.text3)
    val line = hex(c.lineStrong)
    val muted = "font:13px/1.45 -apple-system,Roboto,sans-serif!important;color:$text3!important;margin:0!important"
    fun action(path: String) = ACTION + path
    val sb = StringBuilder()
    sb.append("<div style=\"padding:4px 16px 8px!important;font-family:-apple-system,Roboto,sans-serif!important;color:$text!important\">")
    sb.append("<div style=\"font:600 20px/1.3 -apple-system,Roboto,sans-serif!important;color:$text!important;margin:0 0 10px!important;overflow-wrap:anywhere!important\">")
        .append(escape(header.subject.ifBlank { t("(no subject)") })).append("</div>")
    for (caution in header.cautions) {
        val tone = if (caution.level == "warning") hex(c.important) else hex(c.flag)
        sb.append("<p style=\"$muted;color:$text2!important;padding:2px 0 2px 10px!important;border-left:2px solid $tone!important;margin:0 0 6px!important\">").append(escape(caution.text)).append("</p>")
    }
    /** One other message of the conversation, as a row: picture, sender, date, and the start of what it says. */
    fun row(item: ThreadLine) {
        val weight = if (item.unread) 600 else 500
        sb.append("<a href=\"${action("open/" + URLEncoder.encode(item.id, "UTF-8"))}\" style=\"display:flex!important;gap:12px!important;align-items:center!important;padding:10px 0!important;border-bottom:1px solid ${hex(c.line)}!important;text-decoration:none!important\">")
        sb.append("<span style=\"flex:none!important;width:32px!important;height:32px!important;border-radius:50%!important;background:${hex(c.selected)}!important;color:$text2!important;display:flex!important;align-items:center!important;justify-content:center!important;font:500 12px -apple-system,Roboto,sans-serif!important\">")
            .append(escape(initials(item.from))).append("</span>")
        sb.append("<span style=\"min-width:0!important;flex:1!important\"><span style=\"display:flex!important;gap:8px!important;align-items:baseline!important\">")
        sb.append("<span style=\"flex:1!important;min-width:0!important;overflow:hidden!important;text-overflow:ellipsis!important;white-space:nowrap!important;font:$weight 14px/1.35 -apple-system,Roboto,sans-serif!important;color:$text!important\">").append(escape(item.from)).append("</span>")
        sb.append("<span style=\"flex:none!important;font:12px -apple-system,Roboto,sans-serif!important;color:$text3!important\">").append(escape(item.date)).append("</span></span>")
        sb.append("<span style=\"display:block!important;overflow:hidden!important;text-overflow:ellipsis!important;white-space:nowrap!important;font:13px/1.4 -apple-system,Roboto,sans-serif!important;color:$text3!important\">").append(escape(item.preview)).append("</span></span></a>")
    }
    // What came before the open message, oldest first; a long run of them folded, keeping the last two in sight.
    val earlier = header.thread.filter { it.before }
    if (earlier.size > 3) {
        sb.append("<details style=\"margin:0!important\"><summary style=\"list-style:none!important;cursor:pointer!important;padding:10px 0!important;border-bottom:1px solid ${hex(c.line)}!important;$muted;color:$text2!important\">")
            .append(escape(tn(earlier.size - 2, "{n} earlier message", "{n} earlier messages"))).append("</summary>")
        earlier.dropLast(2).forEach(::row)
        sb.append("</details>")
        earlier.takeLast(2).forEach(::row)
    } else earlier.forEach(::row)
    // The open message's sender, with who else it went to under a fold that opens without scripts.
    sb.append("<details style=\"margin:${if (earlier.isEmpty()) 6 else 14}px 0 8px!important\"><summary style=\"list-style:none!important;display:flex!important;gap:12px!important;align-items:flex-start!important;cursor:pointer!important\">")
    // Behind a picture, only what it needs (nothing, for most): the grey is for initials.
    val behind = if (header.logo != null) header.logoBacking ?: "transparent" else hex(c.selected)
    // The picture and name are the sender's card; the rest of the row opens the fold.
    val senderLink = if (header.fromAddress.isNotBlank()) action("person/" + URLEncoder.encode(header.fromAddress, "UTF-8")) else null
    if (senderLink != null) sb.append("<a href=\"$senderLink\" aria-label=\"").append(escape(header.fromName.ifBlank { header.fromAddress })).append("\" style=\"flex:none!important;text-decoration:none!important\">")
    sb.append("<span style=\"flex:none!important;width:40px!important;height:40px!important;border-radius:50%!important;background:$behind!important;color:$text2!important;display:flex!important;align-items:center!important;justify-content:center!important;font:500 14px -apple-system,Roboto,sans-serif!important\">")
        .append(
            if (header.logo != null) "<img alt=\"\" src=\"${escape(header.logo)}\" style=\"width:40px!important;height:40px!important;border-radius:50%!important;display:block!important\">"
            else escape(initials(header.fromName.ifBlank { header.fromAddress })),
        ).append("</span>")
    if (senderLink != null) sb.append("</a>")
    sb.append("<span style=\"min-width:0!important;flex:1!important\"><span style=\"display:block!important;font:500 15px/1.4 -apple-system,Roboto,sans-serif!important;color:$text!important;overflow-wrap:anywhere!important\">")
    if (senderLink != null) sb.append("<a href=\"$senderLink\" style=\"color:$text!important;text-decoration:none!important\">")
    sb.append(escape(header.fromName.ifBlank { header.fromAddress }))
    if (senderLink != null) sb.append("</a>")
    if (header.starred) sb.append(" <span style=\"color:${hex(c.flag)}!important\">⚑</span>")
    sb.append("</span><span style=\"display:block!important;$muted;overflow:hidden!important;text-overflow:ellipsis!important;white-space:nowrap!important\">").append(escape(t("to {who}", "who" to header.toLine.ifBlank { t("you") }))).append("</span></span>")
    sb.append("<span style=\"flex:none!important;$muted;margin-top:2px!important\">").append(escape(header.shortDate.ifBlank { header.date })).append("</span></summary>")
    sb.append("<div style=\"padding:6px 0 0 52px!important\">")
    // Each person a link to their card, underlined as something to tap.
    fun person(address: String, shown: String) =
        "<a href=\"${action("person/" + URLEncoder.encode(address, "UTF-8"))}\" style=\"color:inherit!important;text-decoration:underline!important;text-decoration-color:${hex(c.lineStrong)}!important;text-underline-offset:3px!important\">${escape(shown)}</a>"
    fun people(list: List<EmailAddress>, line: String) = if (list.isEmpty()) escape(line) else list.joinToString(", ") { person(it.address, it.toString()) }
    sb.append("<p style=\"$muted\">").append(if (header.fromAddress.isNotBlank()) person(header.fromAddress, header.fromAddress) else "").append("</p>")
    sb.append("<p style=\"$muted\">").append(escape(t("To: "))).append(people(header.to, header.toLine)).append("</p>")
    if (header.ccLine.isNotBlank() || header.cc.isNotEmpty()) sb.append("<p style=\"$muted\">").append(escape(t("Cc: "))).append(people(header.cc, header.ccLine)).append("</p>")
    sb.append("<p style=\"$muted\">").append(escape(header.date)).append("</p>")
    for ((label, value) in header.details) sb.append("<p style=\"$muted;overflow-wrap:anywhere!important\">").append(escape(label)).append(escape(value)).append("</p>")
    sb.append("</div></details>")
    if (remoteHidden > 0 && !allowImages) {
        sb.append("<div style=\"display:flex!important;align-items:center!important;gap:8px!important;margin:6px 0 2px!important\"><span style=\"$muted;flex:1!important\">").append(escape(t("Pictures from the sender's servers are hidden."))).append("</span>")
            .append("<a href=\"${action("show-images")}\" style=\"font:500 14px -apple-system,Roboto,sans-serif!important;color:$text!important;text-decoration:none!important;padding:8px 4px!important\">").append(escape(t("Show"))).append("</a></div>")
        if (header.mayTrust) sb.append("<p style=\"$muted;margin:0 0 4px!important\"><a href=\"${action("trust-sender")}\" style=\"color:$text2!important;text-decoration:underline!important;text-underline-offset:3px!important\">").append(escape(t("Always show from this sender"))).append("</a></p>")
    }
    // The event the message carries, as a card: what and when, and the answers to give.
    header.invitation?.let { inv ->
        sb.append("<div style=\"margin:8px 0 6px!important;padding:14px!important;border-radius:12px!important;background:${hex(c.panel2)}!important\">")
        sb.append("<div style=\"font:600 16px/1.35 -apple-system,Roboto,sans-serif!important;color:$text!important;overflow-wrap:anywhere!important\">").append(escape(inv.title)).append("</div>")
        sb.append("<p style=\"$muted;color:$text2!important;margin:3px 0 0!important\">").append(escape(inv.whenText)).append("</p>")
        if (!inv.location.isNullOrBlank()) sb.append("<p style=\"$muted;overflow-wrap:anywhere!important\">").append(escape(inv.location)).append("</p>")
        if (!inv.organizer.isNullOrBlank()) sb.append("<p style=\"$muted\">").append(escape(t("From {organizer}", "organizer" to inv.organizer))).append("</p>")
        if (inv.note != null) sb.append("<p style=\"$muted;color:$text2!important;margin:8px 0 0!important\">").append(escape(inv.note)).append("</p>")
        if (inv.inCalendar == true) {
            sb.append("<div style=\"display:flex!important;align-items:center!important;gap:8px!important;margin:10px 0 0!important\"><span style=\"$muted;flex:1!important\">").append(escape(t("In your calendar"))).append("</span>")
                .append("<a href=\"${action("calendar-remove")}\" style=\"padding:10px 16px!important;border-radius:10px!important;text-decoration:none!important;font:500 14px -apple-system,Roboto,sans-serif!important;color:$text!important;border:1px solid $line!important\">").append(escape(t("Remove"))).append("</a></div>")
        } else if (inv.inCalendar == false) {
            sb.append("<a href=\"${action("calendar-add")}\" style=\"display:block!important;text-align:center!important;margin:12px 0 0!important;padding:10px 0!important;border-radius:10px!important;text-decoration:none!important;font:500 14px -apple-system,Roboto,sans-serif!important;background:${hex(c.primaryBg)}!important;color:${hex(c.primaryFg)}!important\">").append(escape(t("Add to calendar"))).append("</a>")
        }
        if (inv.answerable) {
            sb.append("<div style=\"display:flex!important;gap:8px!important;margin:12px 0 0!important\">")
            for ((response, label) in listOf("accepted" to t("Accept"), "tentative" to t("Maybe"), "declined" to t("Decline"))) {
                val chosen = inv.answer == response
                val look = if (chosen) "background:${hex(c.primaryBg)}!important;color:${hex(c.primaryFg)}!important;border:1px solid ${hex(c.primaryBg)}!important"
                    else "background:transparent!important;color:$text!important;border:1px solid $line!important"
                sb.append("<a href=\"${action("answer/$response")}\" style=\"flex:1!important;text-align:center!important;padding:10px 0!important;border-radius:10px!important;text-decoration:none!important;font:500 14px -apple-system,Roboto,sans-serif!important;$look\">").append(label).append("</a>")
            }
            sb.append("</div>")
        }
        sb.append("</div>")
    }
    sb.append("</div>")
    // The email on white paper, as the web shows it, shrunk as a whole when it is wider than the phone. The box around it
    // has no name an email's styles could use: the paper itself can be moved by them, but not out of the box.
    sb.append("<div style=\"$CONTAINED\">")
    sb.append("<div class=\"mail\" style=\"background:#ffffff!important;color:#161617!important;margin:0 8px!important;border-radius:10px!important;padding:12px 14px!important;zoom:$zoom!important;$CONTAINED\">")
    sb.append(body)
    sb.append("</div></div>")
    val files = header.attachments
    if (files.isNotEmpty()) {
        sb.append("<div style=\"padding:12px 16px 4px!important\">")
        for (file in files) {
            sb.append("<a href=\"${action("attachment/${file.index}")}\" style=\"display:block!important;margin:0 0 8px!important;padding:12px 14px!important;background:${hex(c.panel2)}!important;border-radius:10px!important;text-decoration:none!important\">")
            // A calendar part sent without a name is the invitation's file.
            val name = if (Regex("^attachment-\\d+$").matches(file.filename) && (file.mimeType.startsWith("text/calendar") || file.mimeType == "application/ics")) "Invitation.ics" else file.filename
            sb.append("<span style=\"display:block!important;font:14px/1.4 -apple-system,Roboto,sans-serif!important;color:$text!important;overflow:hidden!important;text-overflow:ellipsis!important;white-space:nowrap!important\">").append(escape(name)).append("</span>")
            sb.append("<span style=\"display:block!important;$muted\">").append(fileSize(file.size)).append("</span></a>")
        }
        sb.append("</div>")
    }
    // What came after it, oldest first.
    val later = header.thread.filter { !it.before }
    if (later.isNotEmpty()) {
        sb.append("<div style=\"padding:8px 16px 0!important\">")
        later.forEach(::row)
        sb.append("</div>")
    }
    val policy = "default-src 'none'; img-src data: ${if (allowImages) "https://pictures.dakiya.invalid" else ""}; style-src 'unsafe-inline'; font-src data:"
    return """<!doctype html><html><head><meta charset="utf-8">
<meta http-equiv="Content-Security-Policy" content="$policy">
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>
html{background:${hex(c.bg)}}
.mail{font:15px/1.5 -apple-system,Roboto,"Segoe UI",sans-serif;overflow-wrap:anywhere}
.mail img{max-width:100%!important;height:auto!important}
.mail table{max-width:100%!important}
.mail td,.mail th{word-break:break-word}
.mail pre{white-space:pre-wrap}
.mail img[data-hidden]{visibility:hidden}
.mail a{color:#3d3bb0}
.mail blockquote{margin:0 0 0 8px;padding-left:10px;border-left:2px solid #d5d5d1;color:#48484d}
.mail a[data-dk-me]{background:#fde68a!important;color:#3d2e00!important;border-radius:4px;padding:0 3px;font-weight:600;text-decoration:none!important}
summary::-webkit-details-marker{display:none}
</style></head><body style="margin:0!important;padding:0 0 24px!important;background:${hex(c.bg)}!important">$sb</body></html>"""
}

private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

/**
 * The message page in a WebView that cannot do anything but be read: JavaScript off, no file or content access, no
 * network of its own. It scrolls itself, as one page. Links to the web open in the browser; the app's own parts
 * come back through [onAction]; [onWide] says how much a wider-than-the-phone email should be shrunk.
 */
@Composable
fun MessagePage(page: String, api: DakiyaApi, background: Color, onAction: (PageAction) -> Unit, onWide: (Float) -> Unit, modifier: Modifier = Modifier) {
    val act by rememberUpdatedState(onAction)
    val wide by rememberUpdatedState(onWide)
    val client = remember(api) {
        object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url
                val link = url.toString()
                // Only a tap goes anywhere: nothing the message does by itself.
                if (!request.hasGesture()) return true
                if (link.startsWith(ACTION)) {
                    val path = link.removePrefix(ACTION)
                    when {
                        path == "show-images" -> act(PageAction.ShowImages)
                        path == "trust-sender" -> act(PageAction.TrustSender)
                        path == "calendar-add" -> act(PageAction.AddToCalendar)
                        path == "calendar-remove" -> act(PageAction.RemoveFromCalendar)
                        path.startsWith("link?") -> {
                            val to = url.getQueryParameter("to")
                            val shown = url.getQueryParameter("shown")
                            if (to != null && shown != null && android.net.Uri.parse(to).scheme?.lowercase() in setOf("http", "https")) act(PageAction.Link(to, shown))
                        }
                        path.startsWith("open/") -> act(PageAction.Open(java.net.URLDecoder.decode(path.removePrefix("open/"), "UTF-8")))
                        path.startsWith("attachment/") -> path.removePrefix("attachment/").toIntOrNull()?.let { act(PageAction.Attachment(it)) }
                        path.startsWith("person/") -> java.net.URLDecoder.decode(path.removePrefix("person/"), "UTF-8").takeIf { it.contains('@') }?.let { act(PageAction.Person(it)) }
                        path.startsWith("answer/") -> path.removePrefix("answer/").takeIf { it in setOf("accepted", "tentative", "declined") }?.let { act(PageAction.Answer(it)) }
                    }
                    return true
                }
                if (url.scheme?.lowercase() in setOf("http", "https", "mailto", "tel")) {
                    runCatching { view.context.startActivity(Intent(Intent.ACTION_VIEW, url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                return true
            }

            override fun onPageFinished(view: WebView, url: String?) {
                // Once laid out, an email wider than the phone asks to be shrunk to fit.
                for (wait in longArrayOf(60, 250, 600, 1200)) view.postDelayed({
                    val content = view.computeHorizontalScrollRangePublic()
                    if (view.width > 0 && content > view.width + 2) wide((view.width.toFloat() / content).coerceIn(0.25f, 1f))
                }, wait)
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val url = request.url.toString()
                // The message's own page, handed over by loadDataWithBaseURL; some WebView versions ask about it too.
                if (request.isForMainFrame && (request.url.scheme == "data" || url == ORIGIN)) return null
                if (url.startsWith(PROXY)) {
                    // Fetched by Dakiya for the reader, with the session, never by the phone from the sender's server.
                    return runCatching {
                        val src = java.net.URLDecoder.decode(url.removePrefix(PROXY), "UTF-8")
                        api.http.newCall(Request.Builder().url(api.imageProxyUrl(src)).build()).execute().use { r ->
                            // Only a picture is shown as one; a page or an error in its place would draw a broken-picture mark.
                            val type = r.header("content-type")?.substringBefore(';')?.trim()?.lowercase()
                            if (!r.isSuccessful || type == null || !type.startsWith("image/")) return@use null
                            WebResourceResponse(type, null, 200, "OK", PICTURE_HEADERS, ByteArrayInputStream(r.body!!.bytes()))
                        }
                    }.getOrNull() ?: WebResourceResponse("image/gif", null, 200, "OK", PICTURE_HEADERS, ByteArrayInputStream(BLANK_GIF))
                }
                // Anything else the page tries to load is refused.
                return WebResourceResponse("text/plain", null, 403, t("Refused"), emptyMap(), ByteArrayInputStream(ByteArray(0)))
            }
        }
    }
    AndroidView(
        modifier = modifier,
        factory = { context ->
            // One viewer, made at launch and lent to each message in turn: making one costs a frame or three.
            WebViews.obtain(context).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.domStorageEnabled = false
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.setSupportMultipleWindows(false)
                settings.javaScriptCanOpenWindowsAutomatically = false
                webViewClient = client
                isVerticalScrollBarEnabled = true
                overScrollMode = WebView.OVER_SCROLL_IF_CONTENT_SCROLLS
                setBackgroundColor(background.toArgb())
            }
        },
        onRelease = { view -> WebViews.release(view) },
        update = { view ->
            view.setBackgroundColor(background.toArgb())
            if (view.tag != page) {
                // Drawn again (pictures allowed, shrunk to fit), the message keeps its place; each message has its own view.
                val keep = if (view.tag != null) view.scrollY else 0
                view.tag = page
                view.loadDataWithBaseURL(ORIGIN, page, "text/html", "utf-8", null)
                if (keep > 0) view.postDelayed({ view.scrollTo(0, keep) }, 150)
            }
        },
    )
}

/** A WebView whose page width can be read from outside, to tell when an email is wider than the phone. */
class PageWebView(context: android.content.Context) : WebView(context) {
    fun range() = computeHorizontalScrollRange()
}

private fun WebView.computeHorizontalScrollRangePublic(): Int = (this as? PageWebView)?.range() ?: width

/**
 * The message viewer, kept for the next message rather than made anew each time. It lives on a MutableContextWrapper
 * so it can be lent to the screen showing it and handed back to the application between messages.
 */
object WebViews {
    private var spare: PageWebView? = null

    /** Makes the spare ahead of time, so the first message does not wait for it either. */
    fun warm(context: android.content.Context) {
        if (spare == null) spare = PageWebView(android.content.MutableContextWrapper(context.applicationContext))
    }

    fun obtain(context: android.content.Context): PageWebView {
        val view = spare?.takeIf { it.parent == null } ?: PageWebView(android.content.MutableContextWrapper(context.applicationContext))
        spare = null
        (view.context as? android.content.MutableContextWrapper)?.baseContext = context
        view.tag = null
        view.scrollTo(0, 0)
        return view
    }

    fun release(view: PageWebView) {
        (view.parent as? android.view.ViewGroup)?.removeView(view)
        // Nothing of the last message is left in it.
        view.loadUrl("about:blank")
        view.clearHistory()
        view.webViewClient = WebViewClient()
        (view.context as? android.content.MutableContextWrapper)?.baseContext = view.context.applicationContext
        if (spare == null) spare = view else view.destroy()
    }
}
