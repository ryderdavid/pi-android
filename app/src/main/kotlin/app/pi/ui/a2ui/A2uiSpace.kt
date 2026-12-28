package app.pi.ui.a2ui

import android.widget.FrameLayout
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.i18n.tr
import app.pi.ui.PiTopBar
import app.pi.ui.PiTopBarIcon
import app.pi.ui.components.ConfigurePiDialogWindow
import app.pi.ui.components.OverlayOpened
import app.pi.ui.components.PiCard
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiSecondaryButton
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.ProvidePiUiScale
import com.composables.icons.lucide.AppWindow
import com.composables.icons.lucide.Lucide
import dev.ynagai.a2ui.compose.A2uiComponentScope
import dev.ynagai.a2ui.compose.ComponentRenderer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * A small app of `pi-spaces` (openspec draw-assistant-packages, spaces-in-the-timeline). The card holds a cover and the
 * id. The page and its present data come from the Mac, run in the card or on a screen of their own ([A2uiSpaceApp]),
 * and each change is saved there at once. The page runs in the canvas's locked-down WebView; the only requests it can
 * make are for its own pictures.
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

    /** The revision a card was made at: `pi-spaces` ends the name of its surface with it. */
    fun revision(surfaceId: String): Int = surfaceId.substringAfterLast('-').toIntOrNull() ?: 0

    /**
     * What the page tells the card (openspec spaces-in-the-timeline D3, D4, D6): how tall it is, where the field with
     * the keyboard is, and that what is under the finger needs the drag. A field stays in view while the page grows.
     */
    private const val LAYOUT = "const B=window.PiSpaceBridge;if(B)addEventListener('DOMContentLoaded',()=>{const b=document.body;let last=-1;" +
        "const typing=()=>{const e=document.activeElement;return e&&(e.isContentEditable||e.tagName==='TEXTAREA'||e.tagName==='INPUT'&&!/^(checkbox|radio|button|submit|reset|range|color|file|image)${'$'}/.test(e.type))?e:null};" +
        "const field=()=>{const e=typing(),r=e&&e.getBoundingClientRect();r?B.field(r.top,r.bottom):B.field(0,0)};" +
        "const size=()=>{const h=Math.ceil(b.getBoundingClientRect().bottom+scrollY+(parseFloat(getComputedStyle(b).marginBottom)||0));if(h!==last){last=h;B.height(h)}};" +
        "const keep=()=>{const e=typing();if(e){e.scrollIntoView({block:'nearest'});field()}};" +
        // The window changes with the keyboard, the body with what is added.
        "new ResizeObserver(()=>{size();keep()}).observe(b);addEventListener('resize',keep);size();" +
        "addEventListener('focusin',()=>setTimeout(field));addEventListener('focusout',()=>setTimeout(field));" +
        "addEventListener('touchstart',v=>{for(let e=v.target;e instanceof Element;e=e.parentElement){const c=getComputedStyle(e);" +
        "if(c.touchAction==='none')return B.hold(true);if(e.type==='range'||e!==b&&e!==document.documentElement&&e.scrollWidth>e.clientWidth+1&&/auto|scroll/.test(c.overflowX))return B.hold(false)}},{passive:true,capture:true})});"

    /** The page with `pi.space`: the change shows at once, and goes to the app. The paths work as in pi-spaces' ops.ts. */
    fun document(id: String, html: String, data: JsonElement, colors: CanvasColors, version: Int = 0): String =
        "<!DOCTYPE html><html><head><meta http-equiv=\"Content-Security-Policy\" content=\"$CSP\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">" +
            "<style>:root{color-scheme:${if (colors.dark) "dark" else "light"}}html{color:${colors.text};font-family:system-ui,sans-serif;-webkit-text-size-adjust:100%}body{margin:0;background:${colors.background}}</style>" +
            "<script>(()=>{const copy=v=>JSON.parse(JSON.stringify(v));" +
            "const at=(l,k)=>k.startsWith('id=')?l.findIndex(v=>String(v&&v.id)===k.slice(3)):+k;" +
            "const one=o=>{if(o.path===''){S.data=copy(o.value);return}const k=o.path.slice(1).split('/').map(p=>p.replace(/~1/g,'/').replace(/~0/g,'~')),z=k.pop();let n=S.data;for(const p of k)n=Array.isArray(n)?n[at(n,p)]:n[p];" +
            "if(Array.isArray(n)){const i=z==='-'?n.length:at(n,z);o.op==='add'?n.splice(i,0,o.value):o.op==='set'?n[i]=o.value:n.splice(i,1)}" +
            "else if(o.op==='remove')delete n[z];else if(o.op==='add'&&Array.isArray(n[z]))n[z].push(o.value);else n[z]=o.value};" +
            "const S={id:${inline(JsonPrimitive(id))},data:${inline(data)},save(ops){ops=copy([].concat(ops));for(const o of ops)one(o);PiCanvasBridge.submit(JSON.stringify({page:$version,ops}));return Promise.resolve(S.data)}};" +
            "window.pi=window.pi||{};pi.space=S;$LAYOUT})()</script></head><body>$html</body></html>"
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
    val store = env?.agent?.takeIf { space.isNotEmpty() }
    val app = store?.spaceApps?.of(space)
    PiCard(modifier.fillMaxWidth().testTag("space-card"), containerColor = palette.cardBg) {
        Row(
            Modifier.fillMaxWidth().padding(start = PiSpacing.cardPadding, end = PiSpacing.small, top = PiSpacing.small, bottom = PiSpacing.small).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner),
        ) {
            Icon(Lucide.AppWindow, null, Modifier.size(20.dp), tint = palette.accent)
            Column(Modifier.weight(1f)) {
                Text(title, style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = palette.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val line = app?.let { spaceState(it.saving) }
                Text(
                    line?.text ?: tr("你的改动保存在 Mac 上", "Keeps what you change, on your Mac"), Modifier.testTag("space-line").semantics { liveRegion = LiveRegionMode.Polite },
                    style = PiType.caption, color = line?.tone?.takeIf { it == palette.warning } ?: palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            if (app?.saving?.refused != null) PiTextAction(tr("重新加载", "Reload"), app::reload)
            if (store != null) Box(Modifier.testTag("space-expand")) {
                PiTopBarIcon({ store.spaceApps.open = A2uiSpaceApps.Open(space, title) }, tr("全屏打开${title}", "Open $title full screen"), PiIcons.OpenInFull)
            }
        }
        if (app != null) SpaceInChat(app, scope.surfaceId, env.connected, cover, summary)
        else if (cover != null) SpaceCover(space, cover, scope.surfaceId)
        else if (summary != null) Text(summary, Modifier.padding(PiSpacing.cardPadding), style = PiType.body, color = palette.text)
    }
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

/** Loading, or why there is no page. */
@Composable
private fun SpaceNotYet(app: A2uiSpaceApp, modifier: Modifier, waiting: @Composable () -> Unit) {
    val palette = PiTheme.palette
    val problem = if (app.broken) tr("页面没有加载出来。", "The page didn't load.") else app.problem
    if (problem == null) return Box(modifier, contentAlignment = Alignment.Center) { waiting() }
    Column(modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding, Alignment.CenterVertically)) {
        Text(problem, style = PiType.body, color = palette.text, textAlign = TextAlign.Center)
        PiSecondaryButton(tr("再试一次", "Try again"), { app.retry() }, Modifier.testTag("space-retry"))
    }
}

/** The running page in this place. */
@Composable
private fun SpacePage(app: A2uiSpaceApp, inChat: Boolean, modifier: Modifier) {
    val palette = PiTheme.palette
    val surface = palette.cardBg
    val colors = remember(surface, palette.text) { CanvasColors(cssHex(surface.toArgb()), cssHex(palette.text.toArgb()), surface.luminance() < 0.5f) }
    val frames = remember(app) { arrayOfNulls<FrameLayout>(1) }
    // A list keeps rows that left the screen for later use, so the view's own release would come too late.
    DisposableEffect(app) { onDispose { frames[0]?.let(app::detach) } }
    AndroidView(
        factory = { FrameLayout(it) },
        modifier = modifier.testTag("space-page"),
        update = { frames[0] = it; app.attach(it, colors, inChat) },
        onRelease = { app.detach(it) },
    )
}

/**
 * The page in its card (D2 to D4): as tall as its content up to a limit, moved by the chat's own scrolling, and made
 * only once the card is seen and rests.
 */
@Composable
private fun SpaceInChat(app: A2uiSpaceApp, surfaceId: String, connected: Boolean, cover: JsonObject?, summary: String?) {
    val palette = PiTheme.palette
    val density = LocalDensity.current
    val place = remember(app) { A2uiSpacePlace() }
    var top by remember { mutableIntStateOf(0) }
    var seen by remember { mutableStateOf(false) }
    var rests by remember(app) { mutableStateOf(app.running) }
    LaunchedEffect(app, seen) {
        if (!seen) { app.leave(place); return@LaunchedEffect }
        app.enter(place, top.toFloat())
        if (!app.running) snapshotFlow { top }.collectLatest { delay(REST_MS); rests = true } else rests = true
    }
    DisposableEffect(app) { onDispose { app.leave(place) } }
    LaunchedEffect(app, seen, connected) { if (seen && connected) { app.expect(A2uiSpace.revision(surfaceId)); app.refresh() } else if (seen && app.html == null) app.refresh() }

    // CSS px are the screen's own dp, which the app's text size does not change.
    val unit = LocalContext.current.resources.displayMetrics.density
    val most = (LocalConfiguration.current.screenHeightDp * 0.62f).coerceIn(280f, 640f)
    var last by rememberSaveable(surfaceId) { mutableIntStateOf(0) }
    app.height?.let { SideEffect { last = it } }
    val tall = (app.height ?: last.takeIf { it > 0 })?.toFloat()?.coerceIn(120f, most) ?: most
    val here = app.host === place && rests && app.html != null && !app.broken

    val bring = remember { BringIntoViewRequester() }
    val ime = WindowInsets.ime
    val field = app.field.takeIf { here }
    LaunchedEffect(field) {
        if (field == null) return@LaunchedEffect
        snapshotFlow { ime.getBottom(density) }.collectLatest { keyboard ->
            if (keyboard == 0) return@collectLatest
            delay(KEYBOARD_MS)
            // Room for the header above and the message box below, which lie over the list.
            val room = most * 0.22f
            bring.bringIntoView(Rect(0f, (field.start.coerceAtLeast(0f) - room) * unit, 1f, (field.endInclusive.coerceAtMost(tall) + room) * unit))
        }
    }
    val rest = remember { floatArrayOf(0f) }
    val scrolling = rememberScrollableState { delta ->
        val want = rest[0] - delta
        val whole = want.toInt()
        val went = app.scroll(whole)
        rest[0] = if (went == whole) want - whole else 0f
        if (went == whole) delta else -went.toFloat()
    }
    Box(
        Modifier.fillMaxWidth().height(with(density) { (tall * unit).toDp() }).clipToBounds()
            .onGloballyPositioned { at -> top = at.positionInWindow().y.toInt(); seen = at.boundsInWindow().height > 1f }
            .bringIntoViewRequester(bring).scrollable(scrolling, Orientation.Vertical).testTag("space-in-chat"),
    ) {
        if (here) SpacePage(app, inChat = true, Modifier.fillMaxSize())
        if (!here || !app.ready) SpaceNotYet(app, Modifier.fillMaxSize().background(hex(cover.str("color")) ?: palette.cardBg)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding)) {
                if (cover != null) SpaceCover(app.space, cover, surfaceId)
                else if (summary != null) Text(summary, Modifier.padding(horizontal = 28.dp), style = PiType.body, color = palette.muted, textAlign = TextAlign.Center)
                if (app.host != null && app.host !== place) PiSecondaryButton(tr("在这里使用", "Use here"), { app.take(place) }, Modifier.testTag("space-here"))
                else if (cover == null) PiSpinner(size = 24.dp)
            }
        }
    }
}

private const val REST_MS = 160L
private const val KEYBOARD_MS = 120L

/** The space of [store] that was opened on the whole screen (D5). Drawn at the chat's root: its card may be gone by now. */
@Composable
internal fun A2uiSpaceScreen(store: A2uiSessionStore) {
    val open = store.spaceApps.open ?: return
    val app = store.spaceApps.of(open.space)
    val connected by store.connected.collectAsStateWithLifecycle()
    val close = { store.spaceApps.open = null }
    val place = remember(app) { A2uiSpacePlace() }
    DisposableEffect(app) { app.enter(place, Float.MAX_VALUE); onDispose { app.leave(place) } }
    LaunchedEffect(app, connected) { app.refresh() }
    OverlayOpened()
    Dialog(close, DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        ProvidePiUiScale {
            ConfigurePiDialogWindow(isDark = PiTheme.isDark)
            val palette = PiTheme.palette
            Column(Modifier.fillMaxSize().background(palette.pageBg).windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).union(WindowInsets.ime)).testTag("space-screen")) {
                PiTopBar(open.title, onBack = close)
                val here = app.host === place && app.html != null && !app.broken
                Box(Modifier.fillMaxWidth().weight(1f).background(palette.cardBg)) {
                    if (here) SpacePage(app, inChat = false, Modifier.fillMaxSize())
                    if (!here || !app.ready) SpaceNotYet(app, Modifier.fillMaxSize().background(palette.cardBg)) { PiSpinner(size = 24.dp) }
                }
                SpaceState(app)
            }
        }
    }
}

private class SpaceStateLine(val text: String, val tone: Color, val icon: ImageVector? = null)

/** Whether what the owner sees is stored; null when there is nothing to say. */
@Composable
private fun spaceState(saving: A2uiSpaceSaves.Saving): SpaceStateLine? {
    val palette = PiTheme.palette
    return when {
        saving.refused != null -> SpaceStateLine(tr("没有保存：${saving.refused}", "Not saved: ${saving.refused}"), palette.warning, PiIcons.Warning)
        saving.held && saving.waiting > 0 -> SpaceStateLine(waitingText(saving.waiting), palette.warning, PiIcons.Warning)
        saving.waiting > 0 -> SpaceStateLine(tr("正在保存", "Saving"), palette.muted)
        saving.savedAt != null -> SpaceStateLine(tr("已保存到你的 Mac，${clockAt(saving.savedAt!!)}", "Saved on your Mac at ${clockAt(saving.savedAt!!)}"), palette.success, PiIcons.Check)
        else -> null
    }
}

@Composable
private fun SpaceState(app: A2uiSpaceApp) {
    val palette = PiTheme.palette
    val line = spaceState(app.saving)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = PiSpacing.cardPadding).heightIn(min = 24.dp).testTag("space-state").semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
    ) {
        line?.icon?.let { Icon(it, null, Modifier.size(17.dp), tint = line.tone) }
        Text(line?.text ?: tr("你的改动会马上保存到 Mac", "Your changes are saved on your Mac at once"), Modifier.weight(1f), style = PiType.caption, color = palette.muted)
        if (app.saving.refused != null) PiTextAction(tr("重新加载", "Reload"), app::reload)
    }
}
