package app.pi.ui.a2ui

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceError
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import app.pi.ui.components.PiSpinner
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.pi.i18n.tr
import app.pi.protocol.a2ui.A2uiSessionFold
import app.pi.ui.components.PiDialog
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.genui.GenBlockCard
import app.pi.ui.render.rich.svg.PiWebViewBootstrap
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import com.composables.icons.lucide.AppWindow
import com.composables.icons.lucide.Lucide
import dev.ynagai.a2ui.compose.A2uiComponentScope
import dev.ynagai.a2ui.compose.ComponentRenderer
import dev.ynagai.a2ui.compose.rememberAction
import java.io.ByteArrayInputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * The canvas tier (D8, tasks 4.1–4.3). The conversation row only ever holds a native
 * summary card; "Open" shows the model's self-contained HTML in a full-height sheet, in a
 * WebView that refuses every request, carries a strict CSP, and has no file or content
 * access. A canvas that sends something back does it through `pi.canvas.submit(payload)`;
 * the first submit from an open canvas shows the exact payload natively, and only on
 * approval is an `a2ui.action` sent. Later submits from the same open canvas go straight
 * through, each leaving a receipt. Closing and reopening asks again.
 */
internal object A2uiCanvas {
    const val MAX_BYTES = 512 * 1024
    const val MAX_PAYLOAD = 16 * 1024

    val renderers: Map<String, ComponentRenderer> = mapOf("Canvas" to ComponentRenderer { s, m -> A2CanvasCard(s, m) })

    /** `default-src 'none'` plus inline script and style; data: images and fonts only. */
    const val CSP = "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src data: blob:; font-src data:; media-src data: blob:"

    /**
     * The document as loaded: CSP first, then the bridge, then the theme's base colours,
     * then the model's HTML. The base style comes before the model's own CSS, so a canvas
     * that styles itself wins; one that doesn't still matches the app instead of white.
     */
    fun document(html: String, colors: CanvasColors? = null): String {
        val base = colors?.let {
            "<style>:root{color-scheme:${if (it.dark) "dark" else "light"}}" +
                "html,body{margin:0;background:${it.background};color:${it.text};" +
                "font-family:system-ui,sans-serif;-webkit-text-size-adjust:100%}</style>"
        }.orEmpty()
        val head = "<meta http-equiv=\"Content-Security-Policy\" content=\"$CSP\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">" +
            "<script>window.pi=window.pi||{};window.pi.canvas={submit:function(p){try{PiCanvasBridge.submit(JSON.stringify(p===undefined?null:p))}catch(e){}}};</script>" +
            base
        return "<!DOCTYPE html><html><head>$head</head><body>$html</body></html>"
    }

    /**
     * The one request the locked-down WebView lets through: its own top-level document.
     * `loadDataWithBaseURL(null, …)` loads the canvas as a `data:` main-frame request, and
     * WebView offers that to `shouldInterceptRequest` like any other; refusing it is what
     * showed "Webpage not available · ERR_HTTP_RESPONSE_CODE_FAILURE". Everything else
     * (subframes, images, scripts, any scheme) is still refused, and the page cannot
     * navigate the top frame anywhere ([lockedDownWebView] overrides every navigation).
     */
    fun admits(scheme: String?, mainFrame: Boolean): Boolean = mainFrame && scheme.equals("data", ignoreCase = true)
}

/** The theme colours a canvas starts from, as CSS hex. */
internal data class CanvasColors(val background: String, val text: String, val dark: Boolean, /** More of the theme, as CSS variables, for a page that Research wrote. */ val vars: String = "")

internal fun cssHex(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)

@Composable
private fun A2CanvasCard(scope: A2uiComponentScope, modifier: Modifier) {
    val title = scope.text("title") ?: tr("画布", "Canvas")
    val kind = scope.text("kind")
    val summary = scope.text("summary")
    val html = scope.text("html").orEmpty()
    val submit = scope.rememberAction("submit")
    val env = LocalA2uiEnv.current
    val view = LocalView.current
    val tooLarge = remember(html) { A2uiSessionFold.utf8Length(html) > A2uiCanvas.MAX_BYTES }
    var open by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(false) }
    GenBlockCard(
        glyph = Lucide.AppWindow,
        name = title,
        meta = kind,
        modifier = modifier,
        footer = {
            Text(
                text = if (tooLarge) tr("超过 512 KiB，无法打开", "Over 512 KiB; can't open") else tr("离线运行，不联网", "Runs offline, no network"),
                style = PiType.caption,
                color = PiTheme.palette.muted,
                modifier = Modifier.weight(1f),
            )
            PiPrimaryButton(
                label = tr("打开", "Open"),
                compact = true,
                glossy = true,
                enabled = html.isNotBlank() && !tooLarge,
                onClick = { open = true },
            )
        },
    ) {
        summary?.let { Text(it, style = PiType.body, color = PiTheme.palette.text) }
    }
    if (open) {
        A2uiCanvasSheet(
            title = title,
            kind = kind,
            html = html,
            onDismiss = { open = false },
            onSubmit = if (submit == null || env == null) null else { payload ->
                scope.fire(submit, canvasSummary(title, payload), env, view, mapOf("payload" to payload))
            },
        )
    }
}

internal fun canvasSummary(title: String, payload: JsonElement): String {
    val keys = (payload as? JsonObject)?.keys?.take(3)?.joinToString(", ")
    return if (keys.isNullOrBlank()) tr("$title：已提交", "$title: submitted") else tr("$title：$keys", "$title: $keys")
}

internal enum class CanvasPhase { Loading, Ready, Failed }

/**
 * The open canvas, in a native frame: header (glyph, title, kind, Close), the page on the
 * theme's card surface, and a footer that says what the canvas can do. The WebView stays
 * invisible until its page has loaded, so neither a white flash nor Android's own error
 * page is ever shown; the frame draws its own loading and error states instead.
 * [onSubmit] is null for a display-only canvas: it never asks anything.
 */
@Composable
private fun A2uiCanvasSheet(title: String, kind: String?, html: String, onDismiss: () -> Unit, onSubmit: ((JsonElement) -> Unit)?) {
    // Per open: approval is forgotten when the sheet closes (D8).
    var approved by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<JsonElement?>(null) }
    var phase by remember { mutableStateOf(CanvasPhase.Loading) }
    val submitRef = rememberUpdatedState(onSubmit)
    val approvedRef = rememberUpdatedState(approved)
    val palette = PiTheme.palette
    val surface = palette.cardBg
    val colors = remember(surface, palette.text) {
        CanvasColors(background = cssHex(surface.toArgb()), text = cssHex(palette.text.toArgb()), dark = surface.luminance() < 0.5f)
    }
    PiSheet(onDismiss = onDismiss, fullHeight = true, dragToDismiss = false) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = PiSpacing.pageHorizontal, vertical = PiSpacing.inline),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
        ) {
            Icon(Lucide.AppWindow, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = PiType.sectionTitle, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                kind?.takeIf { it.isNotBlank() }?.let { Text(it, style = PiType.caption, color = palette.muted, maxLines = 1) }
            }
            PiTextAction(label = tr("关闭", "Close"), onClick = onDismiss, tone = palette.muted)
        }
        Box(
            Modifier.fillMaxWidth().weight(1f).padding(horizontal = PiSpacing.pageHorizontal)
                .clip(PiShapes.cardInner).background(surface),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    PiWebViewBootstrap.ensureWholeDocumentDraw()
                    lockedDownWebView(
                        context,
                        onSubmit = { raw ->
                            val payload = runCatching { Json.parseToJsonElement(raw) }.getOrNull() ?: return@lockedDownWebView
                            if (raw.length > A2uiCanvas.MAX_PAYLOAD) return@lockedDownWebView
                            val send = submitRef.value ?: return@lockedDownWebView
                            if (approvedRef.value) send(payload) else pending = payload
                        },
                        onLoaded = { if (phase == CanvasPhase.Loading) phase = CanvasPhase.Ready },
                        onFailed = { phase = CanvasPhase.Failed },
                    ).also {
                        it.setBackgroundColor(surface.toArgb())
                        it.visibility = View.INVISIBLE
                        it.loadDataWithBaseURL(null, A2uiCanvas.document(html, colors), "text/html", "utf-8", null)
                    }
                },
                update = { it.visibility = if (phase == CanvasPhase.Ready) View.VISIBLE else View.INVISIBLE },
                onRelease = { it.destroy() },
            )
            when (phase) {
                CanvasPhase.Loading -> PiSpinner(modifier = Modifier.align(Alignment.Center), size = 24.dp)
                CanvasPhase.Failed -> Column(
                    Modifier.align(Alignment.Center).padding(PiSpacing.cardPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(PiSpacing.inline),
                ) {
                    Text(tr("这个画布打不开", "This canvas couldn't open"), style = PiType.sectionTitle, color = palette.text)
                    Text(
                        tr("页面没有加载出来。关闭后可以让 Pi 重新生成。", "The page didn't load. Close it and ask Pi to make it again."),
                        style = PiType.caption, color = palette.muted, textAlign = TextAlign.Center,
                    )
                }
                CanvasPhase.Ready -> Unit
            }
        }
        Text(
            text = if (onSubmit == null) tr("离线运行，不联网 · 只显示", "Runs offline, no network · Display only")
            else tr("离线运行，不联网 · 发给 Pi 前会先问你", "Runs offline, no network · Asks before sending anything to Pi"),
            style = PiType.caption,
            color = palette.muted,
            modifier = Modifier.fillMaxWidth().padding(horizontal = PiSpacing.pageHorizontal, vertical = PiSpacing.inline),
        )
    }
    val waiting = pending
    if (waiting != null) {
        A2uiCanvasConfirm(
            payload = waiting,
            onApprove = {
                approved = true
                pending = null
                submitRef.value?.invoke(waiting)
            },
            onDeny = { pending = null },
        )
    }
}

@Composable
private fun A2uiCanvasConfirm(payload: JsonElement, onApprove: () -> Unit, onDeny: () -> Unit) {
    val pretty = remember(payload) { Json { prettyPrint = true }.encodeToString(JsonElement.serializer(), payload) }
    val palette = PiTheme.palette
    PiDialog(onDismissRequest = onDeny) {
        Column(Modifier.padding(PiSpacing.cardPadding), verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            Text(tr("把这些发给 Pi？", "Send this to Pi?"), style = PiType.sectionTitle, color = palette.text)
            Text(tr("这是画布要发送的全部内容。同意后，这次打开期间的后续提交会直接发送。", "This is exactly what the canvas will send. If you allow it, later submits while it stays open go straight through."),
                style = PiType.caption, color = palette.muted)
            SelectionContainer {
                Text(
                    pretty,
                    style = PiTheme.text.mono,
                    color = palette.text,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp).clip(PiShapes.cardInner).background(palette.cardBg)
                        .verticalScroll(rememberScrollState()).padding(PiSpacing.inner),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline, Alignment.End)) {
                PiTextAction(label = tr("不发送", "Don't send"), onClick = onDeny, tone = palette.muted)
                PiPrimaryButton(label = tr("发送", "Send"), compact = true, onClick = onApprove)
            }
        }
    }
}

/**
 * The page view of a canvas and a space. It keeps every touch, or, in a list, only what the page asked for
 * (openspec spaces-in-the-timeline D4): the list moves it with [scrollPage] then.
 */
@SuppressLint("ViewConstructor")
internal class LockedWebView(context: android.content.Context, private val keepsTouch: () -> Boolean) : WebView(context) {
    private var touching = false
    private var sideways = false
    private var fromX = 0f
    private var fromY = 0f

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { touching = true; sideways = false; fromX = event.x; fromY = event.y; if (keepsTouch()) keep(true) }
            MotionEvent.ACTION_MOVE -> {
                val dx = kotlin.math.abs(event.x - fromX)
                if (keepsTouch() || (sideways && dx > 2f && dx > kotlin.math.abs(event.y - fromY))) keep(true)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { touching = false; keep(false) }
        }
        return super.onTouchEvent(event)
    }

    /** The page was moved by this many px, down when positive. */
    var onMoved: (Int) -> Unit = {}
    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) { super.onScrollChanged(l, t, oldl, oldt); onMoved(t - oldt) }

    /** What is under the finger needs this gesture: all of it, or only a drag to the side. */
    fun hold(all: Boolean) {
        if (!touching) return
        if (all) keep(true) else sideways = true
    }

    private fun keep(on: Boolean) { parent?.requestDisallowInterceptTouchEvent(on) }

    /** Moves the page by at most [dy] px and says how far it went. */
    fun scrollPage(dy: Int): Int {
        val to = (scrollY + dy).coerceIn(0, (computeVerticalScrollRange() - height).coerceAtLeast(0))
        val by = to - scrollY
        if (by != 0) scrollTo(scrollX, to)
        return by
    }
}

/**
 * D8's lockdown: JavaScript on; every request refused (network, file, content, data URLs
 * the CSP would not admit anyway); no file or content access; no navigation away; no
 * storage. Exposed for its unit of truth: [refuses].
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
internal fun lockedDownWebView(
    context: android.content.Context,
    onSubmit: (String) -> Unit,
    onLoaded: () -> Unit = {},
    onFailed: () -> Unit = {},
    /** A space's own pictures, by file name; called off the main thread. Null: no picture is served (a canvas). */
    pictures: ((String) -> ByteArray?)? = null,
    /** False while the page is part of a list that scrolls. */
    keepsTouch: () -> Boolean = { true },
): LockedWebView {
    val main = Handler(Looper.getMainLooper())
    return LockedWebView(context, keepsTouch).apply {
        // Compose's AndroidView gives a view with unset layoutParams WRAP_CONTENT, so
        // Chromium measures the page at 0 px and 100vh / flex canvases collapse. MATCH_PARENT
        // lets the AndroidView's fillMaxSize constraints pass through as EXACTLY.
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            blockNetworkLoads = true
            // With pictures the renderer must be allowed to ask; every request still ends in shouldInterceptRequest.
            blockNetworkImage = pictures == null
            domStorageEnabled = false
            databaseEnabled = false
            setGeolocationEnabled(false)
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            cacheMode = WebSettings.LOAD_NO_CACHE
            mediaPlaybackRequiresUserGesture = true
        }
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                if (A2uiCanvas.admits(request?.url?.scheme, request?.isForMainFrame == true)) return null
                val file = pictures?.let { A2uiSpace.pictureFile(request?.url?.toString()) }
                val bytes = file?.let { runCatching { pictures?.invoke(it) }.getOrNull() }
                return if (bytes != null) WebResourceResponse("image/jpeg", null, 200, "OK", emptyMap(), ByteArrayInputStream(bytes))
                else WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

            // The native frame shows its own loading and error states; Android's error page
            // never becomes visible because the view stays hidden until onLoaded.
            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) onFailed()
            }

            override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
                if (request?.isForMainFrame == true) onFailed()
            }

            override fun onPageFinished(view: WebView?, url: String?) = onLoaded()

            // Android ends the whole app when this is not answered; the page alone is lost.
            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean { onFailed(); return true }
        }
        addJavascriptInterface(
            object {
                @JavascriptInterface
                fun submit(json: String) {
                    main.post { onSubmit(json) }
                }
            },
            "PiCanvasBridge",
        )
    }
}
