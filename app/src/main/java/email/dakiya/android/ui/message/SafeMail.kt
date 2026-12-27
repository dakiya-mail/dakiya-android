package email.dakiya.android.ui.message

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** Taken out with everything in them, as the web takes them out (sanitize.ts). */
private const val REMOVED = "script,style,noscript,template,iframe,frame,frameset,object,embed,applet,base,link,meta,title,svg,math,audio,video,input,select,textarea"
/** Taken out, their contents kept: a newsletter's button or form still says what it says. */
private const val UNWRAPPED = "form,button"
private val LOADING = setOf("srcset", "data-srcset", "ping", "action", "formaction", "background", "poster")

/** An email's HTML as a tree without anything that runs, loads or goes somewhere by itself, and its styles, apart. */
internal class CleanMail(val body: Element, val styles: String)

/**
 * Reads an email's HTML as a browser would and takes out what a message has no use for. What is left is whole: every
 * element it opens it closes, so nothing in it can end the box the page puts it in.
 */
internal fun cleanMail(html: String): CleanMail {
    val document: Document = Jsoup.parse(html)
    document.outputSettings().prettyPrint(false)
    val styles = document.select("style").joinToString("\n") { scopedStyles(it.data()) }
    document.select(REMOVED).remove()
    document.select(UNWRAPPED).unwrap()
    for (element in document.body().allElements) {
        val gone = element.attributes().asList().map { it.key }.filter { key -> key.lowercase().let { it.startsWith("on") || it in LOADING || it == "data-hidden" || it == "data-dk-me" } }
        gone.forEach { element.removeAttr(it) }
    }
    return CleanMail(document.body(), styles)
}

/**
 * An email's style sheet, holding only inside the message (`.mail`): written for a page of its own, it could otherwise
 * hide or restyle what the app says above the message (who it is from, and the warnings). Only plain rules, and those
 * for a screen's size, are kept; anything not simply understood is left out rather than let through.
 */
internal fun scopedStyles(css: String, depth: Int = 0): String {
    if (depth > 4 || css.length > 500_000) return ""
    val text = if (depth == 0) withoutComments(css) else css
    val out = StringBuilder()
    var at = 0
    while (at < text.length) {
        val open = nextOf(text, at, "{;}")
        if (open < 0) break
        // "@import …;", or something left over: not kept.
        if (text[open] != '{') { at = open + 1; continue }
        val close = closing(text, open)
        val prelude = text.substring(at, open).trim()
        val block = text.substring(open + 1, close)
        at = close + 1
        if (prelude.startsWith("@")) {
            val name = prelude.drop(1).takeWhile { it.isLetter() || it == '-' }.lowercase()
            if ((name == "media" || name == "supports") && whole(prelude)) {
                val inner = scopedStyles(block, depth + 1)
                if (inner.isNotEmpty()) out.append(prelude).append('{').append(inner).append('}')
            }
            continue
        }
        if (prelude.isEmpty() || !whole(prelude) || !whole(block)) continue
        val selectors = parts(prelude).map { it.trim() }
        if (selectors.any { it.isEmpty() }) continue
        // One that goes on from the message to what stands beside it ("~ div", "body + div") would reach the app's own parts.
        val inside = selectors.map { it.replace(PAGE, "").trim() }.filter { it.isEmpty() || (it[0] !in "+~>|" && '&' !in it) }
        if (inside.isEmpty()) continue
        out.append(inside.joinToString(",") { if (it.isEmpty()) ".mail" else ".mail $it" }).append('{').append(block.trim()).append('}')
    }
    return out.toString()
}

/** The page itself at the start of a selector ("body", "html body table"): inside the message, that is the message. */
private val PAGE = Regex("""^(?:(?:html|body|:root)(?=[\s>]|$)\s*>?\s*)+""", RegexOption.IGNORE_CASE)

private fun withoutComments(css: String): String {
    val out = StringBuilder(css.length)
    var at = 0
    while (at < css.length) {
        val start = css.indexOf("/*", at)
        if (start < 0) { out.append(css, at, css.length); break }
        out.append(css, at, start).append(' ')
        val end = css.indexOf("*/", start + 2)
        at = if (end < 0) css.length else end + 2
    }
    // Older mail wraps its styles in an HTML comment.
    return out.toString().replace("<!--", "").replace("-->", "")
}

/** Where the next of [wanted] is that is not in quotes, or -1. */
private fun nextOf(text: String, from: Int, wanted: String): Int {
    var quote = '\u0000'
    var at = from
    while (at < text.length) {
        val c = text[at]
        when {
            c == '\\' -> at++
            quote != '\u0000' -> if (c == quote || c == '\n') quote = '\u0000'
            c == '"' || c == '\'' -> quote = c
            c in wanted -> return at
        }
        at++
    }
    return -1
}

/** Where the block opened at [open] ends; the end of the text when it never does. */
private fun closing(text: String, open: Int): Int {
    var depth = 0
    var at = open
    while (true) {
        at = nextOf(text, at, "{}")
        if (at < 0) return text.length
        depth += if (text[at] == '{') 1 else -1
        if (depth == 0) return at
        at++
    }
}

/** A selector list's parts, by the commas not inside brackets. */
private fun parts(list: String): List<String> {
    val found = ArrayList<String>()
    var depth = 0
    var start = 0
    for ((i, c) in list.withIndex()) when (c) {
        '(', '[' -> depth++
        ')', ']' -> depth--
        ',' -> if (depth == 0) { found += list.substring(start, i); start = i + 1 }
    }
    return found + list.substring(start)
}

/** Whether a piece of a style sheet ends all it begins, whatever way it is read, so it cannot run on into what follows. */
private fun whole(piece: String): Boolean {
    if (piece.any { it == '{' || it == '}' || it == '<' || it == '\\' }) return false
    if (piece.count { it == '"' } % 2 != 0 || piece.count { it == '\'' } % 2 != 0) return false
    if (Regex("""["'][^"']*[\n\r\u000C]""").containsMatchIn(piece) && !evenOnEachLine(piece)) return false
    // Brackets each closed by their own kind and in turn, and none (nor a comma) in quotes, where a browser does not count it.
    val open = ArrayDeque<Char>()
    var quote: Char? = null
    for (c in piece) when {
        quote != null -> if (c == quote) quote = null else if (c in "()[],") return false
        c == '"' || c == '\'' -> quote = c
        c == '(' || c == '[' -> open.addLast(c)
        c == ')' || c == ']' -> if (open.removeLastOrNull() != (if (c == ')') '(' else '[')) return false
    }
    return quote == null && open.isEmpty()
}

private fun evenOnEachLine(piece: String) = piece.split('\n', '\r', '\u000C').all { line -> line.count { it == '"' } % 2 == 0 && line.count { it == '\'' } % 2 == 0 }
