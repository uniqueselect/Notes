package com.unique.select.notes

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.text.Html
import android.os.Handler
import android.os.Looper
import java.util.Locale
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/** HTML-backed content model. Existing plain-text/Markdown notes are normalized on first edit. */
object RichNoteContent {
    private const val MARKER = "data-usn-rich=\"1\""

    fun isRich(value: String): Boolean = value.contains(MARKER, ignoreCase = true)

    fun toEditorHtml(value: String): String {
        if (isRich(value)) return sanitize(value)
        if (value.isBlank()) return "<div $MARKER><p><br></p></div>"
        var converted = escape(value)
        converted = converted.replace(Regex("(?s)\\*\\*(.+?)\\*\\*"), "<strong>$1</strong>")
            .replace(Regex("(?s)~~(.+?)~~"), "<s>$1</s>")
            .replace(Regex("(?s)(?<!\\*)\\*([^*]+)\\*(?!\\*)"), "<em>$1</em>")
            .replace(Regex("(?is)&lt;u&gt;(.*?)&lt;/u&gt;"), "<u>$1</u>")
        val lines = converted.split('\n')
        val output = StringBuilder("<div $MARKER>")
        var inUl = false
        var inOl = false
        fun closeLists() { if (inUl) { output.append("</ul>"); inUl = false }; if (inOl) { output.append("</ol>"); inOl = false } }
        lines.forEach { line ->
            val trimmed = line.trim()
            when {
                trimmed.startsWith("- [ ] ") || trimmed.startsWith("- [x] ", true) -> { if (inOl) { output.append("</ol>"); inOl = false }; if (!inUl) { output.append("<ul>"); inUl = true }; output.append("<li>☐ ").append(trimmed.drop(6)).append("</li>") }
                trimmed.startsWith("- ") || trimmed.startsWith("• ") -> { if (inOl) { output.append("</ol>"); inOl = false }; if (!inUl) { output.append("<ul>"); inUl = true }; output.append("<li>").append(trimmed.drop(2)).append("</li>") }
                Regex("^\\d+\\. ").containsMatchIn(trimmed) -> { if (inUl) { output.append("</ul>"); inUl = false }; if (!inOl) { output.append("<ol>"); inOl = true }; output.append("<li>").append(trimmed.replaceFirst(Regex("^\\d+\\. "), "")).append("</li>") }
                trimmed.startsWith("## ") -> { closeLists(); output.append("<h2>").append(trimmed.drop(3)).append("</h2>") }
                trimmed.startsWith("&gt; ") -> { closeLists(); output.append("<blockquote>").append(trimmed.drop(5)).append("</blockquote>") }
                trimmed.isBlank() -> { closeLists(); output.append("<p><br></p>") }
                else -> { closeLists(); output.append("<p>").append(trimmed).append("</p>") }
            }
        }
        closeLists()
        output.append("</div>")
        return sanitize(output.toString())
    }

    fun sanitize(html: String): String {
        var safe = html.replace(Regex("(?is)<(script|iframe|object|embed|form)[^>]*>.*?</\\1>"), "")
            .replace(Regex("(?is)<(script|iframe|object|embed|form)[^>]*/?>"), "")
            .replace(Regex("(?i)\\s+on[a-z]+\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)"), "")
            .replace(Regex("(?i)(href|src)\\s*=\\s*(['\"])\\s*javascript:[^'\"]*\\2"), "$1=\"#\"")
        val stylePattern = Regex("(?i)\\s+style\\s*=\\s*([\"'])(.*?)\\1")
        val allowedStyles = setOf("font-weight", "font-style", "text-decoration", "text-align", "color", "background-color", "font-size", "vertical-align", "margin-left", "margin-right")
        safe = stylePattern.replace(safe) { match ->
            val declarations = match.groupValues[2].split(';').mapNotNull { declaration ->
                val parts = declaration.split(':', limit = 2)
                if (parts.size != 2) null else {
                    val property = parts[0].trim().lowercase(Locale.ROOT)
                    val value = parts[1].trim()
                    if (property in allowedStyles && value.length <= 80 && !value.contains("url", true) && !value.contains("expression", true) && !value.contains("javascript", true)) "$property: $value" else null
                }
            }
            if (declarations.isEmpty()) "" else " style=\"${declarations.joinToString("; ")}\""
        }
        if (!isRich(safe)) safe = "<div $MARKER>$safe</div>"
        return safe
    }

    fun plainText(value: String): String {
        if (value.isBlank()) return ""
        val html = if (value.contains('<') && value.contains('>')) value else escape(value).replace("\n", "<br>")
        var plain = Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString().replace('\u00a0', ' ')
        if (!value.contains('<') || !value.contains('>')) {
            plain = plain.replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
                .replace(Regex("(?<!\\*)\\*([^*]+)\\*(?!\\*)"), "$1")
                .replace(Regex("~~(.+?)~~"), "$1")
                .replace(Regex("(?m)^\\s*(?:[-•]|\\d+\\.)\\s+"), "")
                .replace(Regex("(?m)^\\s*>\\s?"), "")
        }
        return plain.trim()
    }

    private fun escape(value: String): String = value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    fun document(content: String, isDark: Boolean = false): String {
        val safe = toEditorHtml(content)
        val bg = if (isDark) "#151219" else "#ffffff"
        val text = if (isDark) "#E7E0E8" else "#263238"
        val placeholder = if (isDark) "#938D99" else "#78909c"
        val quoteBorder = if (isDark) "#626B78" else "#b0bec5"
        val quoteText = if (isDark) "#C4C9D2" else "#546e7a"
        val linkColor = if (isDark) "#A8CBE7" else "#008b9a"
        return """<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no"><style>
            *{box-sizing:border-box}html,body{margin:0;padding:0;background:$bg;color:$text;font-family:Roboto,Arial,sans-serif;font-size:18px;line-height:1.55;min-height:100%;}body{padding:12px 2px 24px}#editor{min-height:100vh;outline:none;overflow-wrap:anywhere}#editor div[data-usn-rich=\"1\"] p:first-child:only-child:has(br:only-child):before{content:'Start writing note…';color:$placeholder;pointer-events:none}p{margin:0 0 12px}h1{font-size:1.65em;line-height:1.25}h2{font-size:1.35em;line-height:1.3}blockquote{border-left:4px solid $quoteBorder;margin:12px 0;padding:4px 0 4px 14px;color:$quoteText}ul,ol{padding-left:28px}a{color:$linkColor;text-decoration:underline}img{display:block;width:100% !important;max-width:100% !important;height:auto !important;margin:12px 0;border-radius:12px;box-shadow:0 2px 8px rgba(0,0,0,0.18);}
            </style></head><body><div id="editor" contenteditable="true" spellcheck="true">$safe</div><script>
            const e=document.getElementById('editor'); function notify(){USN.onChanged(e.innerHTML)}; e.addEventListener('input',notify); e.addEventListener('blur',notify);
            function cmd(c,v){e.focus();document.execCommand(c,false,v||null);notify()}; function setLink(u){cmd('createLink',u)}; function getHtml(){return e.innerHTML};
            </script></body></html>"""
    }
}

private class RichEditorBridge(private val onChanged: (String) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    @JavascriptInterface fun onChanged(html: String) { val safe = RichNoteContent.sanitize(html); main.post { onChanged(safe) } }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RichNoteEditorView(
    initialHtml: String,
    isDark: Boolean,
    onHtmlChanged: (String) -> Unit,
    onWebViewReady: (WebView) -> Unit,
    modifier: Modifier = Modifier
) {
    val bridge = remember(onHtmlChanged) { RichEditorBridge(onHtmlChanged) }
    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { context: Context ->
            WebView(context).apply {
                val desiredBg = if (isDark) 0xFF151219.toInt() else android.graphics.Color.WHITE
                setBackgroundColor(desiredBg)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.useWideViewPort = false
                settings.loadWithOverviewMode = false
                settings.defaultTextEncodingName = "UTF-8"
                isVerticalScrollBarEnabled = true
                webChromeClient = WebChromeClient()
                addJavascriptInterface(bridge, "USN")
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) { onWebViewReady(view) }
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val target = request.url
                        if (target.scheme == "https" || target.scheme == "http") {
                            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, target)) }
                        }
                        return true
                    }
                }
                loadDataWithBaseURL("https://appassets.androidplatform.net/", RichNoteContent.document(initialHtml, isDark), "text/html", "UTF-8", null)
            }
        },
        update = { webView ->
            val desiredBg = if (isDark) 0xFF151219.toInt() else android.graphics.Color.WHITE
            webView.setBackgroundColor(desiredBg)
        }
    )
}
