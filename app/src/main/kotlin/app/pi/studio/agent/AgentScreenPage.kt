package app.pi.studio.agent

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import app.pi.ui.render.rich.svg.PiWebViewBootstrap
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * The page that draws the agent's screen (openspec agent-live-view D2). It comes from his computer, which is
 * not trusted and may not reach what this phone can. So it runs without cookies, storage and files, may load
 * only from its own address, and can tell the app nothing but one of a few words.
 */
internal object AgentScreenPage {
    private val WORDS = listOf("loading", "connecting", "connected", "failed", "disconnected", "input")
    private val WORD = Regex("""\{"rakazoScreen":"([a-z]+)"\}""")
    fun word(message: String?): String? = message?.takeIf { it.length < 100 }?.let { WORD.matchEntire(it) }?.groupValues?.get(1)?.takeIf { it in WORDS }

    /** Everything the page may load starts with this: `https://host/novnc/session/view/<pass>/`. */
    fun base(url: String): String? {
        val at = Regex("""(https?://[^/?#]+/novnc/session/(?:view|control)/[^/?#]+/)[^/?#]+(?:\?.*)?""").matchEntire(url) ?: return null
        return at.groupValues[1]
    }
    fun admits(base: String, url: String): Boolean = url.startsWith(base) && ".." !in url && "%2e" !in url.lowercase()

    fun policy(base: String): String {
        val host = base.substringAfter("://").substringBefore('/')
        val socket = if (base.startsWith("https:")) "wss://$host" else "ws://$host"
        return "default-src 'none'; script-src 'unsafe-inline' $base; style-src 'unsafe-inline' $base; img-src data: blob: $base; " +
            "font-src data: $base; connect-src $socket $base; base-uri 'none'; form-action 'none'"
    }

    /**
     * Rakazo's page floats its zoom and scroll buttons, 60 px each, over the middle of his screen, and keeps a
     * bar of keys in front of it. Here they are small, in one row with its other buttons, and the keys come with
     * the keyboard. A page without these parts is not changed.
     */
    private const val STYLE = """<style>
#mobile-paste,#mobile-keyboard,#mobile-trackpad,#mobile-view-controls button{width:40px;height:40px;padding:9px;border-radius:12px}
#mobile-controls{gap:6px;top:calc(var(--mobile-visual-top,0px) + var(--mobile-visual-height,100dvh) - 48px)}
#mobile-view-controls{left:12px;right:auto;transform:none;grid-template-columns:repeat(4,40px);gap:6px;top:calc(var(--mobile-visual-top,0px) + var(--mobile-visual-height,100dvh) - 48px)}
#mobile-key-bar{top:calc(var(--mobile-visual-top,0px) + var(--mobile-visual-height,100dvh) - 94px)}
@media (orientation:landscape){#mobile-view-controls{grid-template-columns:repeat(2,40px);top:calc(var(--mobile-visual-top,0px) + var(--mobile-visual-height,100dvh) - 94px)}}
html:not(.mobile-keyboard-open) body:not(.mobile-keyboard-open) #mobile-key-bar{display:none}
</style>"""
    fun tidy(html: String): String = if ("id=\"mobile-controls\"" in html) html.replaceFirst("</head>", "$STYLE</head>") else html

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    fun view(context: Context, url: String, control: Boolean, glance: Boolean = false, onWord: (String) -> Unit): WebView? {
        val base = base(url) ?: return null
        PiWebViewBootstrap.ensureWholeDocumentDraw()
        val main = Handler(Looper.getMainLooper())
        fun say(word: String) { main.post { onWord(word) } }
        return object : WebView(context) {
            // Neither the Sessions drawer nor a scroll above it may take a gesture that began on his screen.
            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    // Without it the page's keyboard button does nothing when it is the first thing touched.
                    if (control && !hasFocus()) requestFocus()
                }
                return super.onTouchEvent(event)
            }
        }.apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            keepScreenOn = !glance
            settings.apply {
                javaScriptEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                domStorageEnabled = false
                databaseEnabled = false
                setGeolocationEnabled(false)
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                cacheMode = WebSettings.LOAD_NO_CACHE
                // Pinching enlarges the picture while watching. In control, two fingers belong to his screen.
                setSupportZoom(!control && !glance); builtInZoomControls = !control && !glance; displayZoomControls = false
            }
            android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            webChromeClient = object : WebChromeClient() {
                // The console names the page's address, which is a pass.
                override fun onConsoleMessage(message: ConsoleMessage?) = true
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) = true
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val asked = request?.url?.toString().orEmpty()
                    return when {
                        request?.isForMainFrame == true -> if (asked == url) document(url, base) ?: refused().also { say("failed") } else refused()
                        admits(base, asked) -> null
                        else -> refused()
                    }
                }
                override fun onRenderProcessGone(view: WebView?, detail: android.webkit.RenderProcessGoneDetail?): Boolean { say("failed"); return true }
            }
            // The name Rakazo's page looks for to tell a native app how the screen is doing.
            addJavascriptInterface(object { @JavascriptInterface fun postMessage(message: String?) { word(message)?.let(::say) } }, "ReactNativeWebView")
            loadUrl(url)
        }
    }

    private fun refused() = WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))

    /** The document, with the app's policy added to what the server sent. */
    private fun document(url: String, base: String): WebResourceResponse? = runCatching {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false; useCaches = false; connectTimeout = 10_000; readTimeout = 10_000
        }
        try {
            if (connection.responseCode != 200 || connection.contentType?.startsWith("text/html") != true) return@runCatching null
            val body = connection.inputStream.use { it.readNBytesCompat(MAX_PAGE_BYTES + 1) }
            if (body.size > MAX_PAGE_BYTES) return@runCatching null
            val sent = connection.getHeaderField("Content-Security-Policy")
            val policy = listOfNotNull(sent, policy(base)).joinToString(", ")
            WebResourceResponse("text/html", "utf-8", 200, "OK", mapOf("Content-Security-Policy" to policy, "Cache-Control" to "no-store"), ByteArrayInputStream(tidy(body.decodeToString()).toByteArray()))
        } finally { connection.disconnect() }
    }.getOrNull()
    private const val MAX_PAGE_BYTES = 1024 * 1024

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val part = ByteArray(16 * 1024)
        while (out.size() < limit) { val n = read(part, 0, minOf(part.size, limit - out.size())); if (n < 0) break; out.write(part, 0, n) }
        return out.toByteArray()
    }
}
