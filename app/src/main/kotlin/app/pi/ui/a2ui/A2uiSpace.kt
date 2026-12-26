package app.pi.ui.a2ui

import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.pi.i18n.tr
import app.pi.ui.blocks.formatClock
import app.pi.ui.components.PiCard
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSecondaryButton
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.render.rich.svg.PiWebViewBootstrap
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import com.composables.icons.lucide.AppWindow
import com.composables.icons.lucide.Lucide
import dev.ynagai.a2ui.compose.A2uiComponentScope
import dev.ynagai.a2ui.compose.ComponentRenderer
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * A small app of `pi-spaces` (openspec draw-assistant-packages D2, D3, D9). The card holds a cover and the id. The
 * sheet loads the page and its present data from the Mac, saves each change there at once, and says whether it is
 * saved. The page runs in the canvas's locked-down WebView; the only requests it can make are for its own pictures.
 */
internal object A2uiSpace {
    val renderers: Map<String, ComponentRenderer> = mapOf("Space" to ComponentRenderer { s, m -> A2SpaceCard(s, m) })

    /** Never resolved: every request to it is answered or refused here. */
    const val ORIGIN = "https://space.invalid/"
    const val CSP = "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src data: blob: ${ORIGIN}pictures/; font-src data:; media-src data: blob:"
    private val FILE = Regex("[a-z0-9][a-z0-9-]{0,60}\\.jpg")

    fun pictureFile(url: String?): String? = url?.takeIf { it.startsWith("${ORIGIN}pictures/") }?.removePrefix("${ORIGIN}pictures/")?.takeIf { FILE.matches(it) }
    fun isFile(name: String?) = name != null && FILE.matches(name)

    /** JSON that can stand inside a script element. */
    fun inline(value: JsonElement): String = value.toString().replace("<", "\\u003c").replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")

    /** The page with `pi.space`: the change shows at once, and goes to the app. The paths work as in pi-spaces' ops.ts. */
    fun document(id: String, html: String, data: JsonElement, colors: CanvasColors): String =
        "<!DOCTYPE html><html><head><meta http-equiv=\"Content-Security-Policy\" content=\"$CSP\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">" +
            "<style>:root{color-scheme:${if (colors.dark) "dark" else "light"}}html,body{margin:0;background:${colors.background};color:${colors.text};font-family:system-ui,sans-serif;-webkit-text-size-adjust:100%}</style>" +
            "<script>(()=>{const copy=v=>JSON.parse(JSON.stringify(v));" +
            "const at=(l,k)=>k.startsWith('id=')?l.findIndex(v=>String(v&&v.id)===k.slice(3)):+k;" +
            "const one=o=>{if(o.path===''){S.data=copy(o.value);return}const k=o.path.slice(1).split('/').map(p=>p.replace(/~1/g,'/').replace(/~0/g,'~')),z=k.pop();let n=S.data;for(const p of k)n=Array.isArray(n)?n[at(n,p)]:n[p];" +
            "if(Array.isArray(n)){const i=z==='-'?n.length:at(n,z);o.op==='add'?n.splice(i,0,o.value):o.op==='set'?n[i]=o.value:n.splice(i,1)}" +
            "else if(o.op==='remove')delete n[z];else if(o.op==='add'&&Array.isArray(n[z]))n[z].push(o.value);else n[z]=o.value};" +
            "const S={id:${inline(JsonPrimitive(id))},data:${inline(data)},save(ops){ops=copy([].concat(ops));for(const o of ops)one(o);PiCanvasBridge.submit(JSON.stringify(ops));return Promise.resolve(S.data)}};" +
            "window.pi=window.pi||{};pi.space=S})()</script></head><body>$html</body></html>"
}

private fun hex(text: String?): Color? = text?.takeIf { Regex("#[0-9a-fA-F]{6}").matches(it) }?.let { Color(android.graphics.Color.parseColor(it)) }

/** A picture of a space. It has its size from the start; one that doesn't come leaves a quiet surface. */
@Composable
private fun SpacePicture(space: String, file: String, size: Dp, shape: Shape, ink: Color, surfaceId: String) {
    val store = LocalA2uiEnv.current?.agent
    val connected = LocalA2uiEnv.current?.connected
    val key = "space:$space/$file"
    var image by remember(key) { mutableStateOf(A2uiImageCache.get(key)) }
    LaunchedEffect(key, connected) { if (image == null && store != null) image = A2uiImageCache.load(key) { A2uiSpacePictures.load(store, surfaceId, space, file) } }
    Box(Modifier.size(size).clip(shape).background(ink.copy(alpha = 0.08f))) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

@Composable
private fun A2SpaceCard(scope: A2uiComponentScope, modifier: Modifier) {
    val title = scope.text("title") ?: tr("小应用", "App")
    val summary = scope.text("summary")?.takeIf { it.isNotBlank() }
    val space = scope.text("space").orEmpty()
    val cover = scope.value("cover") as? JsonObject
    val palette = PiTheme.palette
    val env = LocalA2uiEnv.current
    var open by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(false) }
    val saving = env?.agent?.spaces?.of(space)
    PiCard(modifier.fillMaxWidth().testTag("space-card"), containerColor = palette.cardBg) {
        if (cover != null) SpaceCover(space, cover, scope.surfaceId)
        Row(
            Modifier.fillMaxWidth().padding(PiSpacing.cardPadding).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner),
        ) {
            if (cover == null) Icon(Lucide.AppWindow, null, Modifier.size(20.dp), tint = palette.accent)
            Column(Modifier.weight(1f)) {
                Text(title, style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val waiting = saving?.waiting ?: 0
                Text(
                    if (waiting > 0 && saving?.held == true) waitingText(waiting) else if (cover == null && summary != null) summary else tr("你的改动保存在 Mac 上", "Keeps what you change, on your Mac"),
                    style = PiType.caption, color = palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            PiPrimaryButton(tr("打开", "Open"), { open = true }, Modifier.testTag("space-open"), enabled = space.isNotEmpty() && env?.agent != null)
        }
    }
    if (open && env?.agent != null) SpaceSheet(env.agent, scope.surfaceId, space, title) { open = false }
}

private fun waitingText(n: Int) = if (n == 1) tr("有 1 处改动在等连接", "One change waits for the connection") else tr("有 $n 处改动在等连接", "$n changes wait for the connection")

@Composable
private fun SpaceCover(space: String, cover: JsonObject, surfaceId: String) {
    val palette = PiTheme.palette
    val fill = hex(cover.str("color")) ?: palette.pageBg
    // The colour comes from the page, so the words on it follow its brightness and not the theme.
    val ink = if (cover.str("color") == null) palette.text else if (fill.luminance() < 0.4f) Color.White else Color.Black
    val round = (cover["round"] as? JsonPrimitive)?.booleanOrNull == true
    val more = (cover["more"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.filter { A2uiSpace.isFile(it) }?.take(4).orEmpty()
    Column(Modifier.fillMaxWidth().background(fill).padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            cover.str("picture")?.takeIf { A2uiSpace.isFile(it) }?.let { SpacePicture(space, it, 124.dp, if (round) CircleShape else PiShapes.card, ink, surfaceId) }
            Column(Modifier.weight(1f)) {
                cover.str("over")?.let { Text(it, style = PiType.caption, color = ink.copy(alpha = 0.76f), maxLines = 2, overflow = TextOverflow.Ellipsis) }
                cover.str("title")?.let { Text(it, style = PiType.display, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                cover.str("under")?.let { Text(it, style = PiType.caption, color = ink.copy(alpha = 0.76f), maxLines = 3, overflow = TextOverflow.Ellipsis) }
            }
        }
        if (more.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            more.forEach { SpacePicture(space, it, 44.dp, PiShapes.cardInner, ink, surfaceId) }
            cover.str("note")?.let { Text(it, Modifier.weight(1f).padding(start = 6.dp), style = PiType.caption, color = ink.copy(alpha = 0.76f), maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
}

private class SpacePage(val html: String, val data: JsonElement)

@Composable
private fun SpaceSheet(store: A2uiSessionStore, surfaceId: String, space: String, title: String, onDismiss: () -> Unit) {
    val palette = PiTheme.palette
    val saves = store.spaces
    val saving = saves.of(space)
    var tries by remember { mutableIntStateOf(0) }
    var page by remember { mutableStateOf<SpacePage?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tries) {
        problem = null
        page = null
        // Changes from before go first, so that the page never shows older data than the owner made.
        if (saving.waiting > 0 && !saves.settle(space, 4000)) { problem = tr("连不上你的 Mac。你的改动还在这里，连上后会保存。", "No connection to your Mac. Your changes are still here and are saved when it is back."); return@LaunchedEffect }
        when (val out = store.call(surfaceId, UUID.randomUUID().toString(), "spaceLoad", JsonObject(mapOf("id" to JsonPrimitive(space))))) {
            is A2uiSessionStore.CallOutcome.Value -> {
                val html = out.value.str("html")
                if (html == null) problem = tr("这个小应用打不开。", "This app can't be opened.")
                else page = SpacePage(html, (out.value as? JsonObject)?.get("data") ?: JsonNull)
            }
            is A2uiSessionStore.CallOutcome.Failed -> problem = when {
                out.reason == "not_found" -> tr("这个会话里没有 pi-spaces，打不开小应用。", "pi-spaces isn't running in this chat, so the app can't be opened.")
                out.unreachable -> tr("连不上你的 Mac。", "No connection to your Mac.")
                else -> out.message ?: tr("这个小应用打不开。", "This app can't be opened.")
            }
        }
    }
    PiSheet(onDismiss = onDismiss, fullHeight = true, dragToDismiss = false) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = PiSpacing.pageHorizontal, vertical = PiSpacing.small),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
        ) {
            Icon(Lucide.AppWindow, null, Modifier.size(20.dp), tint = palette.accent)
            Text(title, Modifier.weight(1f), style = PiType.sectionTitle, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            PiTextAction(tr("关闭", "Close"), onDismiss, Modifier.heightIn(min = 48.dp).testTag("space-close"), tone = palette.muted)
        }
        Box(Modifier.fillMaxWidth().weight(1f).background(palette.cardBg)) {
            val shown = page
            if (shown != null) key(shown) { SpaceView(store, surfaceId, space, shown) { saves.save(space, it) } }
            else if (problem == null) PiSpinner(Modifier.align(Alignment.Center), size = 24.dp)
            problem?.let {
                Column(Modifier.align(Alignment.Center).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
                    Text(it, style = PiType.body, color = palette.text, textAlign = TextAlign.Center)
                    PiSecondaryButton(tr("再试一次", "Try again"), { tries++ }, Modifier.testTag("space-retry"))
                }
            }
        }
        SpaceState(saving) { tries++ }
    }
}

/** Whether what the owner sees is stored. */
@Composable
private fun SpaceState(saving: A2uiSpaceSaves.Saving, reload: () -> Unit) {
    val palette = PiTheme.palette
    val (text, tone, icon) = when {
        saving.refused != null -> Triple(tr("没有保存：${saving.refused}", "Not saved: ${saving.refused}"), palette.warning, PiIcons.Warning)
        saving.held && saving.waiting > 0 -> Triple(waitingText(saving.waiting), palette.warning, PiIcons.Warning)
        saving.waiting > 0 -> Triple(tr("正在保存", "Saving"), palette.muted, null)
        saving.savedAt != null -> Triple(tr("已保存到你的 Mac，${formatClock(saving.savedAt!!)}", "Saved on your Mac at ${formatClock(saving.savedAt!!)}"), palette.success, PiIcons.Check)
        else -> Triple(tr("你的改动会马上保存到 Mac", "Your changes are saved on your Mac at once"), palette.muted, null)
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = PiSpacing.cardPadding).heightIn(min = 24.dp).testTag("space-state").semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
    ) {
        icon?.let { Icon(it, null, Modifier.size(17.dp), tint = tone) }
        Text(text, Modifier.weight(1f), style = PiType.caption, color = palette.muted)
        if (saving.refused != null) PiTextAction(tr("重新加载", "Reload"), { saving.refused = null; reload() })
    }
}

@Composable
private fun SpaceView(store: A2uiSessionStore, surfaceId: String, space: String, page: SpacePage, onSave: (JsonElement) -> Unit) {
    val palette = PiTheme.palette
    val surface = palette.cardBg
    val colors = remember(surface, palette.text) { CanvasColors(cssHex(surface.toArgb()), cssHex(palette.text.toArgb()), surface.luminance() < 0.5f) }
    var phase by remember { mutableStateOf(CanvasPhase.Loading) }
    val save = rememberUpdatedState(onSave)
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize().testTag("space-page"),
            factory = { context ->
                PiWebViewBootstrap.ensureWholeDocumentDraw()
                lockedDownWebView(
                    context,
                    onSubmit = { raw -> runCatching { Json.parseToJsonElement(raw) }.getOrNull()?.let { save.value(it) } },
                    onLoaded = { if (phase == CanvasPhase.Loading) phase = CanvasPhase.Ready },
                    onFailed = { phase = CanvasPhase.Failed },
                    pictures = { file -> runBlocking { withTimeoutOrNull(20_000) { A2uiSpacePictures.load(store, surfaceId, space, file) } } },
                ).also {
                    it.setBackgroundColor(surface.toArgb())
                    it.visibility = View.INVISIBLE
                    it.loadDataWithBaseURL(A2uiSpace.ORIGIN, A2uiSpace.document(space, page.html, page.data, colors), "text/html", "utf-8", null)
                }
            },
            // Shown before its pictures are there: words first.
            update = { it.visibility = if (phase == CanvasPhase.Failed) View.INVISIBLE else View.VISIBLE },
            onRelease = { it.destroy() },
        )
        if (phase == CanvasPhase.Failed) Text(tr("页面没有加载出来。关闭后再打开试试。", "The page didn't load. Close it and open it again."), Modifier.align(Alignment.Center).padding(28.dp), style = PiType.body, color = palette.text, textAlign = TextAlign.Center)
    }
}
