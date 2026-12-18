package app.pi.ui.a2ui

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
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

    /** The document as loaded: CSP first, then the bridge, then the model's HTML. */
    fun document(html: String): String {
        val head = "<meta http-equiv=\"Content-Security-Policy\" content=\"$CSP\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">" +
            "<script>window.pi=window.pi||{};window.pi.canvas={submit:function(p){try{PiCanvasBridge.submit(JSON.stringify(p===undefined?null:p))}catch(e){}}};</script>"
        return "<!DOCTYPE html><html><head>$head</head><body>$html</body></html>"
    }
}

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
            PiPrimaryButton(label = tr("打开", "Open"), compact = true, enabled = html.isNotBlank() && !tooLarge, onClick = { open = true })
        },
    ) {
        summary?.let { Text(it, style = PiType.body, color = PiTheme.palette.text) }
    }
    if (open) {
        A2uiCanvasSheet(
            title = title,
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

/** The open canvas. [onSubmit] is null for a display-only canvas: it never asks anything. */
@Composable
private fun A2uiCanvasSheet(title: String, html: String, onDismiss: () -> Unit, onSubmit: ((JsonElement) -> Unit)?) {
    // Per open: approval is forgotten when the sheet closes (D8).
    var approved by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<JsonElement?>(null) }
    val submitRef = rememberUpdatedState(onSubmit)
    val approvedRef = rememberUpdatedState(approved)
    PiSheet(onDismiss = onDismiss, fullHeight = true) {
        Row(Modifier.fillMaxWidth().padding(horizontal = PiSpacing.pageHorizontal, vertical = PiSpacing.inline), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = PiType.sectionTitle, color = PiTheme.palette.text, modifier = Modifier.weight(1f))
            PiTextAction(label = tr("关闭", "Close"), onClick = onDismiss, tone = PiTheme.palette.muted)
        }
        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f).clip(PiShapes.cardInner),
            factory = { context ->
                PiWebViewBootstrap.ensureWholeDocumentDraw()
                lockedDownWebView(context) { raw ->
                    val payload = runCatching { Json.parseToJsonElement(raw) }.getOrNull() ?: return@lockedDownWebView
                    if (raw.length > A2uiCanvas.MAX_PAYLOAD) return@lockedDownWebView
                    val send = submitRef.value ?: return@lockedDownWebView
                    if (approvedRef.value) send(payload) else pending = payload
                }.also { it.loadDataWithBaseURL(null, A2uiCanvas.document(html), "text/html", "utf-8", null) }
            },
            onRelease = { it.destroy() },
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
 * D8's lockdown: JavaScript on; every request refused (network, file, content, data URLs
 * the CSP would not admit anyway); no file or content access; no navigation away; no
 * storage. Exposed for its unit of truth: [refuses].
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
internal fun lockedDownWebView(context: android.content.Context, onSubmit: (String) -> Unit): WebView {
    val main = Handler(Looper.getMainLooper())
    return WebView(context).apply {
        settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            blockNetworkLoads = true
            blockNetworkImage = true
            domStorageEnabled = false
            databaseEnabled = false
            setGeolocationEnabled(false)
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            cacheMode = WebSettings.LOAD_NO_CACHE
            mediaPlaybackRequiresUserGesture = true
        }
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse =
                WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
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
