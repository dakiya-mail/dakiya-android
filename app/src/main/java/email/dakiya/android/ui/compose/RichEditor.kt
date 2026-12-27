package email.dakiya.android.ui.compose

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import email.dakiya.android.api.DakiyaApi
import email.dakiya.android.ui.theme.DakiyaColors
import okhttp3.Request
import org.json.JSONObject
import email.dakiya.android.i18n.t

/** Text made safe to show as HTML. */
fun escapeHtml(text: String): String = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

/** Plain text as the editor's HTML: one paragraph per blank-line-separated block, lines kept. */
fun textToHtml(text: String): String =
    if (text.isBlank()) "" else text.trim('\n').split(Regex("\n{2,}")).joinToString("") { "<p>" + escapeHtml(it).replace("\n", "<br>") + "</p>" }

/** The formatting where the cursor is, to show which buttons are on. */
data class Formats(
    val bold: Boolean = false, val italic: Boolean = false, val underline: Boolean = false, val bullets: Boolean = false, val numbers: Boolean = false,
    val strike: Boolean = false,
    /** The paragraph's kind: p, h1, h2, h3 or blockquote. */
    val block: String = "p",
    /** left, center or right. */
    val align: String = "left",
    /** The cursor is in a table, so its rows and columns can be changed. */
    val inTable: Boolean = false,
)

/** Fonts every mail app has, or falls back from gracefully, as the web offers them. */
val EDITOR_FONTS: List<Pair<String, String>> get() = listOf(
    t("Default font") to "", t("Sans serif") to "Arial, Helvetica, sans-serif", t("Serif") to "Georgia, \"Times New Roman\", serif",
    t("Wide") to "Verdana, Geneva, sans-serif", t("Narrow") to "\"Arial Narrow\", \"Helvetica Condensed\", sans-serif", t("Fixed width") to "\"Courier New\", Courier, monospace",
)
val EDITOR_SIZES: List<Pair<String, String>> get() = listOf(t("Normal size") to "", t("Small") to "12px", t("Large") to "18px", t("Huge") to "24px")
/** Mid-tone colours, readable on the white page mail is read on and on a dark editor while writing. */
val TEXT_COLOURS = listOf("#d93025", "#e8710a", "#b06000", "#188038", "#129eaf", "#1a73e8", "#9334e6", "#c5221f", "#5f6368")
/** Light colours to mark text with; the text on them is kept dark. */
val HIGHLIGHTS = listOf("#fff475", "#fbbc04", "#ccff90", "#a7ffeb", "#cbf0f8", "#aecbfa", "#d7aefb", "#fdcfe8", "#e8eaed")

/** How a quotation looks in mail apps, which ignore style sheets, as the web writes it. */
private const val QUOTE_STYLE = "margin:0 0 0 .8ex;border-left:1px solid currentColor;padding-left:1ex"

/**
 * The editor's HTML made ready to send, as the web's is: an empty paragraph holds a line open, and tables and
 * quotations carry their look on themselves (mail apps ignore style sheets). Elements that have a style keep it.
 */
fun htmlForSending(html: String): String {
    var out = html.replace("\u200B", "").replace("<p></p>", "<p><br></p>")
    fun styled(tag: String, css: String) {
        out = Regex("<$tag(\\s[^>]*)?>", RegexOption.IGNORE_CASE).replace(out) { m ->
            val attrs = m.groupValues[1]
            val style = Regex("\\sstyle\\s*=\\s*\"([^\"]*)\"", RegexOption.IGNORE_CASE).find(attrs)
            if (style == null) "<$tag style=\"$css\"$attrs>"
            else "<$tag" + attrs.replaceRange(style.range, " style=\"$css;" + style.groupValues[1] + "\"") + ">"
        }
    }
    if (Regex("<table\\b", RegexOption.IGNORE_CASE).containsMatchIn(out)) {
        styled("table", "border-collapse:collapse;margin:0 0 .6em")
        styled("td", "border:1px solid #c8c8c8;padding:4px 8px;vertical-align:top;text-align:left")
        styled("th", "border:1px solid #c8c8c8;padding:4px 8px;vertical-align:top;text-align:left")
    }
    if (out.contains("<blockquote", ignoreCase = true) && !out.contains("border-left:1px solid currentColor")) styled("blockquote", QUOTE_STYLE)
    // A mention is kept whole while writing; the mail goes without that.
    out = out.replace(" contenteditable=\"false\"", "")
    return out
}

/**
 * What the editor holds and how to act on it: its HTML and plain text as last written, the formatting at the cursor,
 * and its height, for the page to grow with it.
 */
@Stable
class RichEditorState {
    var html by mutableStateOf("")
        private set
    var text by mutableStateOf("")
        private set
    var formats by mutableStateOf(Formats())
        private set
    /** The content's height in CSS pixels, and where the cursor's bottom is, for keeping it in view. */
    var contentHeight by mutableStateOf(0)
        private set
    var caretBottom by mutableStateOf(0)
        private set
    var focused by mutableStateOf(false)
        private set
    /** The name being typed after an @ at the cursor ("" for a lone @), while there is one: people are offered for it. */
    var mentioning by mutableStateOf<String?>(null)
        private set
    internal var view: WebView? = null
    /** What to show once the page is ready, if it was set before. */
    internal var pending: String? = null
    internal var ready = false

    /** Replaces what is written. */
    fun show(value: String) {
        html = value
        text = ""
        val v = view
        if (v == null || !ready) { pending = value; return }
        v.evaluateJavascript("dk.set(${JSONObject.quote(value)})", null)
    }

    /** Applies a formatting command where the cursor is: bold, italic, underline, strikeThrough, insertUnorderedList, insertOrderedList, justifyLeft… */
    fun command(name: String) = view?.evaluateJavascript("dk.cmd(${JSONObject.quote(name)})", null)

    /** Makes the paragraph a kind: p, h1, h2, h3, or blockquote (a quotation; again, back to a paragraph). */
    fun block(tag: String) = view?.evaluateJavascript("dk.block(${JSONObject.quote(tag)})", null)

    /** Colours the selected words ("" takes the colour off), or marks them with [highlight]. */
    fun colour(value: String, highlight: Boolean) = view?.evaluateJavascript("dk.colour(${JSONObject.quote(value)}, $highlight)", null)

    /** The selected words in a font, or a size; "" goes back to the usual. */
    fun font(value: String) = view?.evaluateJavascript("dk.span('fontFamily', ${JSONObject.quote(value)})", null)
    fun size(value: String) = view?.evaluateJavascript("dk.span('fontSize', ${JSONObject.quote(value)})", null)

    /** Takes all formatting off the selection, its paragraph a plain one again. */
    fun clear() = view?.evaluateJavascript("dk.clear()", null)

    /** A table of three rows and three columns where the cursor is. */
    fun table() = view?.evaluateJavascript("dk.table()", null)

    /** Changes the table the cursor is in: rowAbove, rowBelow, colLeft, colRight, delRow, delCol, delTable. */
    fun tableDo(action: String) = view?.evaluateJavascript("dk.tableDo(${JSONObject.quote(action)})", null)

    /** Makes the selected words a link; with nothing selected, writes the address as one. */
    fun link(address: String) = view?.evaluateJavascript("dk.link(${JSONObject.quote(address)})", null)

    /** Places a picture where the cursor is, by its address. */
    fun picture(src: String, alt: String) = view?.evaluateJavascript("dk.picture(${JSONObject.quote(src)}, ${JSONObject.quote(alt)})", null)

    /** Puts formatted words (a template of one's own) where the cursor is. */
    fun insert(html: String) = view?.evaluateJavascript("dk.insert(${JSONObject.quote(html)})", null)

    fun focus() = view?.let { it.requestFocus(); it.evaluateJavascript("dk.focus()", null) }

    /** Writes the @ being typed as a mention of someone: their name, as a link to their address. */
    fun mention(address: String, label: String) {
        val typed = mentioning ?: return
        mentioning = null
        view?.evaluateJavascript("dk.mention(${typed.length + 1}, ${JSONObject.quote(address)}, ${JSONObject.quote(label)})", null)
    }

    internal fun typed(before: String) {
        mentioning = mentionTyped(before)
    }

    internal fun changed(html: String, text: String) {
        this.html = html
        this.text = text
    }

    internal fun moved(formats: Formats, height: Int, caret: Int, focused: Boolean) {
        this.formats = formats
        this.contentHeight = height
        this.caretBottom = caret
        this.focused = focused
    }
}

@Composable
fun rememberRichEditorState(): RichEditorState = remember { RichEditorState() }

private fun css(color: Color) = String.format("#%06X", color.toArgb() and 0xFFFFFF)

/** The editing page: one editable area, styled in the app's colours, with a few commands for the app to call. */
internal fun page(colors: DakiyaColors, placeholder: String, server: String, nonce: String): String = """
<!doctype html><html><head><meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'nonce-$nonce'; style-src 'unsafe-inline'; img-src data: $server/api/drafts/">
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>
html, body { margin: 0; padding: 0; background: ${css(colors.bg)}; color: ${css(colors.text)}; font: 16px/1.5 -apple-system, Roboto, sans-serif; }
#e { min-height: 240px; padding: 12px 16px 24px; outline: none; overflow-wrap: anywhere; caret-color: ${css(colors.text)}; }
#e:empty:before { content: attr(data-placeholder); color: ${css(colors.text3)}; }
#e p { margin: 0 0 0.6em; }
#e img { max-width: 100%; height: auto; border-radius: 6px; }
#e a { color: ${css(colors.accentText)}; }
#e a[data-mention] { font-weight: 500; text-decoration: none; }
#e blockquote { margin: 0 0 0 4px; padding-left: 10px; border-left: 2px solid ${css(colors.lineStrong)}; color: ${css(colors.text2)}; }
#e h1 { font-size: 1.6em; line-height: 1.25; margin: 0 0 0.4em; }
#e h2 { font-size: 1.3em; line-height: 1.3; margin: 0 0 0.4em; }
#e h3 { font-size: 1.1em; line-height: 1.35; margin: 0 0 0.4em; }
#e table { border-collapse: collapse; margin: 0 0 0.6em; }
#e td, #e th { border: 1px solid ${css(colors.lineStrong)}; padding: 4px 8px; vertical-align: top; min-width: 2em; }
#e [style*="background-color"] { color: #161617; }
</style></head><body><div id="e" contenteditable="true" data-placeholder="${escapeHtml(placeholder)}"></div>
<script nonce="$nonce">
(function () {
  var e = document.getElementById('e');
  var timer = null;
  var before = null;
  function state() {
    var r = null, caret = 0;
    var s = window.getSelection();
    if (s && s.rangeCount) { r = s.getRangeAt(0).getBoundingClientRect(); caret = Math.round((r.bottom || 0) + window.scrollY); }
    var q = function (c) { try { return document.queryCommandState(c); } catch (x) { return false; } };
    var block = 'p', cell = null;
    try { block = (document.queryCommandValue('formatBlock') || 'p').toLowerCase(); } catch (x) {}
    if (s && s.anchorNode) { var n = s.anchorNode.nodeType === 1 ? s.anchorNode : s.anchorNode.parentNode; cell = n && n.closest ? n.closest('td, th') : null; if (cell && !e.contains(cell)) cell = null; }
    var align = q('justifyCenter') ? 'center' : q('justifyRight') ? 'right' : 'left';
    Dakiya.moved(JSON.stringify({ bold: q('bold'), italic: q('italic'), underline: q('underline'), bullets: q('insertUnorderedList'), numbers: q('insertOrderedList'),
      strike: q('strikeThrough'), block: block, align: align, inTable: !!cell }),
      Math.ceil(document.documentElement.scrollHeight), caret, document.activeElement === e);
    // The words before the cursor in its line of text, for an @ being typed there.
    var now = '';
    if (document.activeElement === e && s && s.isCollapsed && s.anchorNode && s.anchorNode.nodeType === 3 && e.contains(s.anchorNode)) now = s.anchorNode.data.slice(0, s.anchorOffset);
    if (now !== before) { before = now; Dakiya.typed(now); }
  }
  function changed() {
    clearTimeout(timer);
    timer = setTimeout(function () { Dakiya.changed(e.innerHTML === '<br>' ? '' : e.innerHTML, e.innerText.replace(/ /g, ' ').replace(/\u200B/g, '')); }, 200);
    state();
  }
  e.addEventListener('input', changed);
  e.addEventListener('focus', state);
  e.addEventListener('blur', state);
  document.addEventListener('selectionchange', state);
  // Pasted text comes as text: another app's styling and its pictures from elsewhere stay out.
  e.addEventListener('paste', function (ev) {
    var t = (ev.clipboardData || window.clipboardData).getData('text/plain');
    if (t == null) return;
    ev.preventDefault();
    document.execCommand('insertText', false, t);
  });
  // What is put in (a draft, a template) is read in a page of its own, where nothing runs or loads, and comes across
  // without scripts, frames, event handlers or script links: this page runs scripts, and may fetch the draft's pictures.
  // Browsers skip spaces and control characters in a link's scheme, so they are skipped here too.
  var scheme = /^(javascript|vbscript):/i;
  var unsafe = { test: function (v) { return scheme.test(String(v).replace(/[\s\u0000-\u001f]/g, '')); } };
  function clean(h) {
    var d = new DOMParser().parseFromString('<!doctype html><body>' + h, 'text/html');
    Array.prototype.forEach.call(d.body.querySelectorAll('script, iframe, frame, object, embed, applet, link, meta, base, form, style, template, svg, math, noscript, noembed, noframes, xmp, plaintext, title, textarea'), function (n) { n.remove(); });
    Array.prototype.forEach.call(d.body.querySelectorAll('*'), function (n) {
      Array.prototype.slice.call(n.attributes).forEach(function (a) {
        if (/^on/i.test(a.name) || (/^(href|src|xlink:href|action|formaction|srcdoc)$/i.test(a.name) && (a.name.toLowerCase() === 'srcdoc' || unsafe.test(a.value)))) n.removeAttribute(a.name);
      });
    });
    // This page runs scripts and the one it was read in does not, so what these hold is read differently here.
    var notes = d.createTreeWalker(d.body, NodeFilter.SHOW_COMMENT), gone = [];
    while (notes.nextNode()) gone.push(notes.currentNode);
    gone.forEach(function (n) { n.remove(); });
    return d.body.innerHTML;
  }
  // A mention is taken out and put back whole, never half a name.
  function whole() { Array.prototype.forEach.call(e.querySelectorAll('a[data-mention]'), function (a) { a.setAttribute('contenteditable', 'false'); }); }
  var attr = function (v) { return String(v).replace(/&/g, '&amp;').replace(/"/g, '&quot;').replace(/</g, '&lt;'); };
  window.dk = {
    clean: clean,
    set: function (h) { e.innerHTML = clean(h); whole(); changed(); },
    mention: function (n, address, label) {
      var s = window.getSelection();
      if (!s || !s.rangeCount || !s.anchorNode || s.anchorNode.nodeType !== 3 || s.anchorOffset < n || unsafe.test(address)) return;
      var r = document.createRange();
      r.setStart(s.anchorNode, s.anchorOffset - n);
      r.setEnd(s.anchorNode, s.anchorOffset);
      s.removeAllRanges();
      s.addRange(r);
      document.execCommand('insertHTML', false, '<a href="mailto:' + attr(address) + '" data-mention="" contenteditable="false">@' + attr(label) + '</a>\u00a0');
      changed();
    },
    cmd: function (c) { e.focus(); document.execCommand(c, false, null); changed(); },
    link: function (a) {
      if (unsafe.test(a)) return;
      e.focus();
      var s = window.getSelection();
      if (s && !s.isCollapsed) document.execCommand('createLink', false, a);
      else document.execCommand('insertHTML', false, '<a href="' + a.replace(/"/g, '&quot;') + '">' + a.replace(/</g, '&lt;') + '</a>');
      changed();
    },
    picture: function (src, alt) {
      e.focus();
      document.execCommand('insertHTML', false, '<img src="' + src.replace(/"/g, '&quot;') + '" alt="' + alt.replace(/"/g, '&quot;') + '"><br>');
      changed();
    },
    insert: function (html) {
      e.focus();
      document.execCommand('insertHTML', false, clean(html));
      changed();
    },
    focus: function () { e.focus(); },
    block: function (tag) {
      e.focus();
      var now = (document.queryCommandValue('formatBlock') || '').toLowerCase();
      document.execCommand('formatBlock', false, '<' + (tag === 'blockquote' && now === 'blockquote' ? 'p' : tag) + '>');
      changed();
    },
    colour: function (value, highlight) {
      e.focus();
      if (value) {
        document.execCommand('styleWithCSS', false, true);
        document.execCommand(highlight ? 'hiliteColor' : 'foreColor', false, value);
        document.execCommand('styleWithCSS', false, false);
        changed();
        return;
      }
      // Taking a colour off is done here: the browsers' own commands have no "none" (Chromium makes "inherit" a
      // transparent colour, and a phone's view another one).
      var s = window.getSelection();
      if (!s || !s.rangeCount) return;
      var coloured = function (n) {
        return n.nodeType === 1 && n !== e && (highlight ? !!n.style.backgroundColor : (n.tagName === 'FONT' && n.hasAttribute('color')) || !!n.style.color);
      };
      var strip = function (n) {
        if (highlight) n.style.backgroundColor = '';
        else { n.removeAttribute('color'); n.style.color = ''; }
        if (!n.getAttribute('style')) n.removeAttribute('style');
        if ((n.tagName === 'FONT' || n.tagName === 'SPAN') && !n.attributes.length) n.replaceWith.apply(n, Array.prototype.slice.call(n.childNodes));
      };
      if (s.isCollapsed) {
        // The cursor in coloured words: what follows it is split off, and typing goes on between, in no colour.
        var r = s.getRangeAt(0), top = null;
        for (var n = r.startContainer; n && n !== e; n = n.parentNode) if (coloured(n)) top = n;
        if (!top) return;
        var rest = document.createRange();
        rest.setStart(r.startContainer, r.startOffset);
        rest.setEndAfter(top);
        var after = rest.extractContents();
        var gap = document.createTextNode('​');
        top.parentNode.insertBefore(gap, top.nextSibling);
        if (after.textContent) gap.parentNode.insertBefore(after, gap.nextSibling);
        if (!top.textContent) top.remove();
        var at = document.createRange();
        at.setStart(gap, 1);
        at.collapse(true);
        s.removeAllRanges();
        s.addRange(at);
        changed();
        return;
      }
      // Words chosen: coloured with a mark first, which splits the colours around them, then the mark and any colour
      // inside it taken off.
      var mark = 'rgb(1, 2, 3)';
      document.execCommand('styleWithCSS', false, true);
      document.execCommand(highlight ? 'hiliteColor' : 'foreColor', false, '#010203');
      document.execCommand('styleWithCSS', false, false);
      // The mark may be put on any element (a bold one, say), and only a font or span with nothing left is unwrapped.
      Array.prototype.forEach.call(e.querySelectorAll('*'), function (n) {
        var marked = highlight ? n.style.backgroundColor === mark : n.getAttribute('color') === '#010203' || n.style.color === mark;
        if (!marked || !n.isConnected) return;
        Array.prototype.forEach.call(n.querySelectorAll('*'), function (inner) { if (coloured(inner)) strip(inner); });
        strip(n);
      });
      changed();
    },
    // A font or a size over the selection: marked with a font name of its own, then each mark made a span with the style.
    span: function (prop, value) {
      e.focus();
      var s = window.getSelection();
      if (!s || s.isCollapsed) return;
      document.execCommand('styleWithCSS', false, false);
      document.execCommand('fontName', false, 'dk-mark');
      Array.prototype.forEach.call(e.querySelectorAll('font[face="dk-mark"]'), function (f) {
        // Words already in a span of their own: the change is made on it.
        var parent = f.parentNode;
        while (parent && parent !== e && parent.tagName === 'SPAN' && parent.textContent === f.textContent) {
          parent.style[prop] = '';
          var up = parent.parentNode;
          if (!parent.getAttribute('style')) parent.replaceWith.apply(parent, Array.prototype.slice.call(parent.childNodes));
          parent = up;
        }
        // What was set inside before gives way to this.
        Array.prototype.forEach.call(f.querySelectorAll('span'), function (inner) { inner.style[prop] = ''; if (!inner.getAttribute('style')) inner.replaceWith.apply(inner, Array.prototype.slice.call(inner.childNodes)); });
        if (value) { var span = document.createElement('span'); span.style[prop] = value; while (f.firstChild) span.appendChild(f.firstChild); f.replaceWith(span); }
        else f.replaceWith.apply(f, Array.prototype.slice.call(f.childNodes));
      });
      changed();
    },
    clear: function () {
      e.focus();
      document.execCommand('removeFormat', false, null);
      document.execCommand('formatBlock', false, '<p>');
      document.execCommand('justifyLeft', false, null);
      changed();
    },
    table: function () {
      e.focus();
      var cellHtml = '<td><br></td>', row = '<tr>' + cellHtml + cellHtml + cellHtml + '</tr>';
      document.execCommand('insertHTML', false, '<table><tbody>' + row + row + row + '</tbody></table><p><br></p>');
      changed();
    },
    tableDo: function (action) {
      var s = window.getSelection();
      if (!s || !s.anchorNode) return;
      var n = s.anchorNode.nodeType === 1 ? s.anchorNode : s.anchorNode.parentNode;
      var cell = n.closest ? n.closest('td, th') : null;
      if (!cell || !e.contains(cell)) return;
      var row = cell.parentNode, table = cell.closest('table'), at = cell.cellIndex;
      var blank = function (like) { var c = document.createElement(like.tagName); c.innerHTML = '<br>'; if (like.getAttribute('style')) c.setAttribute('style', like.getAttribute('style')); return c; };
      var rows = Array.prototype.slice.call(table.rows);
      // The cursor into a cell still there (or past the table, once it is gone), so the next change has somewhere to act.
      var place = function (target, atEnd) {
        if (!target) return;
        var r = document.createRange();
        r.selectNodeContents(target);
        r.collapse(!atEnd);
        s.removeAllRanges();
        s.addRange(r);
      };
      var gone = function () {
        var after = table.nextElementSibling;
        if (!after) { after = document.createElement('p'); after.innerHTML = '<br>'; table.parentNode.insertBefore(after, table.nextSibling); }
        table.remove();
        place(after, false);
      };
      if (action === 'rowAbove' || action === 'rowBelow') {
        var fresh = document.createElement('tr');
        Array.prototype.forEach.call(row.cells, function (c) { fresh.appendChild(blank(c)); });
        row.parentNode.insertBefore(fresh, action === 'rowAbove' ? row : row.nextSibling);
      } else if (action === 'colLeft' || action === 'colRight') {
        rows.forEach(function (r) { var like = r.cells[Math.min(at, r.cells.length - 1)]; if (!like) return; r.insertBefore(blank(like), action === 'colLeft' ? like : like.nextSibling); });
      } else if (action === 'delRow') {
        if (rows.length <= 1) gone();
        else { var next = row.nextElementSibling || row.previousElementSibling; row.remove(); place(next.cells[Math.min(at, next.cells.length - 1)], true); }
      } else if (action === 'delCol') {
        rows.forEach(function (r) { if (r.cells[at]) r.cells[at].remove(); });
        if (!row.cells.length) gone(); else place(row.cells[Math.min(at, row.cells.length - 1)], true);
      } else if (action === 'delTable') {
        gone();
      }
      changed();
    }
  };
  Dakiya.ready();
})();
</script></body></html>
""".trimIndent()

/**
 * The message being written, formatted: a small editing page in a WebView, as the web's editor works, giving HTML the
 * gateway sends as it sends the web's. The screen sizes it to what is written (the page around it scrolls); it loads nothing from
 * anywhere but the draft's own pictures, fetched with the session, and takes pasted text as text.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RichEditor(state: RichEditorState, api: DakiyaApi, colors: DakiyaColors, placeholder: String, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(colors.bg.toArgb())
                settings.javaScriptEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.blockNetworkLoads = false
                isVerticalScrollBarEnabled = false
                overScrollMode = WebView.OVER_SCROLL_NEVER
                addJavascriptInterface(object {
                    @JavascriptInterface fun changed(html: String, text: String) = post { state.changed(html, text) }
                    @JavascriptInterface fun moved(json: String, height: Int, caret: Int, focused: Boolean) = post {
                        val o = JSONObject(json)
                        state.moved(Formats(
                            o.optBoolean("bold"), o.optBoolean("italic"), o.optBoolean("underline"), o.optBoolean("bullets"), o.optBoolean("numbers"),
                            strike = o.optBoolean("strike"), block = o.optString("block", "p").ifEmpty { "p" }, align = o.optString("align", "left"), inTable = o.optBoolean("inTable"),
                        ), height, caret, focused)
                    }
                    @JavascriptInterface fun typed(before: String) = post { state.typed(before) }
                    @JavascriptInterface fun ready() = post {
                        state.ready = true
                        state.pending?.let { value -> evaluateJavascript("dk.set(${JSONObject.quote(value)})", null) }
                        state.pending = null
                    }
                }, t("Dakiya"))
                webViewClient = object : WebViewClient() {
                    // Only the draft's own pictures load, with the session; nothing else leaves the phone from here.
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                        val url = request.url
                        if (url.path?.matches(Regex("/api/drafts/[0-9a-f-]+/attachments/[0-9a-f-]+")) == true && api.ownAddress(url.toString())) {
                            return runCatching {
                                api.http.newCall(Request.Builder().url(url.toString()).build()).execute().let { r ->
                                    WebResourceResponse(r.header("content-type")?.substringBefore(';') ?: "image/png", null, r.body!!.byteStream())
                                }
                            }.getOrNull()
                        }
                        return if (url.scheme == "data" || (url.path == "/__editor" && api.ownAddress(url.toString()))) null else WebResourceResponse("text/plain", null, null)
                    }
                    // A link tapped while writing is not followed.
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                }
                state.view = this
                loadDataWithBaseURL((api.serverUrl ?: "https://dakiya.invalid") + "/__editor", page(colors, placeholder, api.serverUrl ?: "https://dakiya.invalid", java.util.UUID.randomUUID().toString().replace("-", "")), "text/html", "utf-8", null)
            }
        },
        // Its height is set by the screen, from the content's (state.contentHeight): the page around it scrolls.
    )
}
