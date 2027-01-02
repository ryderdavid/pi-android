package app.pi.ui.a2ui

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.i18n.tr
import app.pi.ui.PiTopBarIcon
import app.pi.ui.components.PiCard
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.genui.GenPendingCard
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import java.security.MessageDigest
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A page that Research wrote for one answer (openspec research-pages D1 to D4). It runs in the host of the small apps, with the
 * app's own kit before it. It has no data of its own and asks the Mac for nothing but its pictures.
 */
internal object A2uiPage {
    const val FENCE = "page"
    /** As in pi-remote-daemon/src/research-pages.ts. */
    const val MAX = 40 * 1024
    /** No name of a space has a colon. */
    private const val PREFIX = "page:"
    private val PICTURE = Regex("""pictures/([A-Za-z0-9][A-Za-z0-9._-]*)""")
    private var read: String? = null

    fun key(html: String): String = PREFIX + MessageDigest.getInstance("SHA-256").digest(html.trim().toByteArray()).take(12).joinToString("") { "%02x".format(it) }
    /** What a page is before anything of it is written. It is loaded with the kit by then, so that the first stroke is seen at once. */
    const val EMPTY = "<i id=\"pi-wait\"></i>"
    fun growingKey(call: String) = "$PREFIX~$call"
    fun isKey(space: String) = space.startsWith(PREFIX)

    /** The pictures that [html] shows, also while it is still being written. The last name may be cut off, so it has to be followed by something. */
    fun pictures(html: String): List<String> = PICTURE.findAll(html).filter { it.range.last < html.lastIndex }.map { it.groupValues[1] }.filter(A2uiSpace::isFile).distinct().toList()

    private val LEADING = Regex("\\A\\s*```page[ \\t]*\\n([\\s\\S]*?)\\n```[ \\t]*(?:\\n|\\z)")
    /** An answer that begins with its page: the page, and the text after it. */
    fun leading(text: String): Pair<String, String>? = if ("```page" !in text) null else LEADING.find(text)?.takeIf { it.groupValues[1].length <= MAX }?.let { it.groupValues[1] to text.substring(it.range.last + 1) }

    fun kit(context: Context): String = read ?: run {
        fun asset(name: String) = context.assets.open("page/$name").bufferedReader().use { it.readText() }
        "<style>${asset("kit.css")}</style><style>${asset("chart.css")}</style><script>${asset("kit.js")}</script><script>${asset("chart.js")}</script><script>${asset("grow.js")}</script>".also { read = it }
    }

    fun document(html: String, colors: CanvasColors, kit: String, marks: List<String> = emptyList()): String =
        "<!DOCTYPE html><html class=\"${(listOf(if (colors.dark) "dark" else "light") + marks).joinToString(" ")}\"><head><meta http-equiv=\"Content-Security-Policy\" content=\"${A2uiSpace.CSP}\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">$kit" +
            "<style>:root,:root.dark{${colors.vars}}</style><script>(()=>{${A2uiSpace.LAYOUT}})()</script></head><body>$html</body></html>"

    /** The theme over the first block of kit.css. */
    @Composable
    fun themeVars(): String {
        val palette = PiTheme.palette
        val scheme = MaterialTheme.colorScheme
        val dark = PiTheme.isDark
        fun css(c: Color) = "rgba(${(c.red * 255).toInt()},${(c.green * 255).toInt()},${(c.blue * 255).toInt()},${c.alpha})"
        return remember(palette, scheme, dark) {
            "--ground:${cssHex(palette.cardBg.toArgb())};--page:${cssHex(palette.pageBg.toArgb())};--text:${cssHex(palette.text.toArgb())};--soft:${cssHex(palette.muted.toArgb())};" +
                "--accent:${cssHex(palette.accent.toArgb())};--on:${cssHex(scheme.onPrimary.toArgb())};--line:${css(scheme.outlineVariant)};" +
                "--well:${cssHex((if (dark) scheme.surfaceContainerHigh else scheme.surfaceContainerHighest).toArgb())};" +
                "--raised:${cssHex((if (dark) lerp(scheme.surfaceContainerHighest, palette.accent, 0.11f) else scheme.surfaceBright).toArgb())}"
        }
    }
}

/** The fence `page` of an answer. */
@Composable
fun PageFence(body: String, closed: Boolean, modifier: Modifier = Modifier) {
    val handle = LocalA2uiStore.current
    DisableSelection {
        if (handle == null) return@DisableSelection GenPendingCard(A2uiPage.FENCE, modifier)
        val store = remember(handle) { handle() }
        val connected by store.connected.collectAsStateWithLifecycle()
        val pictures = remember(body) { A2uiPage.pictures(body) }
        when {
            closed && body.length <= A2uiPage.MAX -> PageCard(store, body, pictures, connected, modifier.padding(top = PiSpacing.blockGap))
            pictures.isNotEmpty() -> PlateCard(store, pictures.first(), tr("正在添加标注", "Adding the labels"), modifier.padding(top = PiSpacing.blockGap))
            else -> GenPendingCard(A2uiPage.FENCE, modifier.padding(top = PiSpacing.blockGap))
        }
    }
}

@Composable
private fun PageCard(store: A2uiSessionStore, html: String, pictures: List<String>, connected: Boolean, modifier: Modifier) {
    val history = remember(store, html) { store.history(GraphicVerdicts.key(html), html) }
    LaunchedEffect(history, connected) { if (connected) history.load() }
    val shown = history.shown.html ?: html
    val app = remember(store, shown) { store.spaceApps.page(shown) }
    remember(app, history.versions.size) { app.numbered = history.versions.size > 1; if (history.fresh == history.shown.key) { app.uncover = true; history.uncovered() } }
    LaunchedEffect(history, app.ready, history.redraw) { if (app.ready) history.arrived() }
    DisposableEffect(history, app) { history.onLeave = { app.picture() }; onDispose { } }
    PageFrame(store, app, shown, if (shown == html) pictures else remember(shown) { A2uiPage.pictures(shown) }, connected, null, FIRST, modifier, history)
}

/**
 * A page that he watches being written (openspec graphics-library D16; board research-live revision 2), until the answer that
 * shows it is there. [call]: the tool call that has it made. [html]: what is written so far, with [ended] all of it. [says]: what
 * is being done; null once it is finished.
 */
@Composable
internal fun PageGrowing(store: A2uiSessionStore, call: String, html: String, ended: Boolean, says: String?, modifier: Modifier = Modifier) {
    val connected by store.connected.collectAsStateWithLifecycle()
    val app = remember(store, call) { store.spaceApps.growing(call, html) }
    LaunchedEffect(app, html, ended, says == null) {
        app.grow(html, ended)
        if (says == null) store.spaceApps.grown(app, html)
    }
    PageFrame(store, app, html, remember(html) { A2uiPage.pictures(html) }, connected, says, GROWING, modifier)
}

/** Gets the page of [call] ready while there is nothing to draw yet: starting it takes about a second. */
@Composable
internal fun PageWarm(store: A2uiSessionStore, call: String) {
    val app = remember(store, call) { store.spaceApps.growing(call, A2uiPage.EMPTY) }
    val colors = spaceColors(app)
    val context = LocalContext.current
    LaunchedEffect(app, colors) { app.warm(context, colors) }
    DisposableEffect(app) { onDispose { app.unneeded() } }
}

@Composable
private fun PageFrame(store: A2uiSessionStore, app: A2uiSpaceApp, html: String, pictures: List<String>, connected: Boolean, says: String?, first: Float, modifier: Modifier, history: GraphicHistory? = null) {
    // As high as what is in it, up to two windows: it is part of the answer and does not scroll by itself.
    val most = LocalConfiguration.current.screenHeightDp * 2f
    val key = remember(html) { GraphicVerdicts.key(html) }
    val density = LocalContext.current.resources.displayMetrics.density
    val vars = A2uiPage.themeVars()
    val dark = PiTheme.isDark
    var wide by remember { mutableIntStateOf(0) }
    LaunchedEffect(store, key, connected, wide, vars, says == null) {
        if (!connected || wide == 0 || says != null) return@LaunchedEffect
        store.verdicts.load(key, JsonObject(mapOf("vars" to JsonPrimitive(vars), "dark" to JsonPrimitive(dark), "width" to JsonPrimitive((wide / density).roundToInt()))))
    }
    // No line around it: it ends where its colour ends (openspec graphics-library D1).
    PiCard(modifier.fillMaxWidth().onSizeChanged { wide = it.width }.testTag("page-card"), containerColor = PiTheme.palette.cardBg, borderColor = Color.Transparent) {
        val dim by animateFloatAsState(if (history?.redraw == Redraw.Busy) DIMMED else 1f, PiMotion.tweenStandard(), label = "redrawing")
        Box {
            // All versions have one place, so the card keeps its height until the next one has said its own.
            Box(Modifier.graphicsLayer { alpha = dim }) {
                PageInChat(app, history?.let { "page:" + it.root } ?: app.space, connected, most, first = first) {
                    val still = history?.still
                    if (still != null) Image(still, null, Modifier.fillMaxWidth().graphicsLayer { alpha = DIMMED }, contentScale = ContentScale.FillWidth, alignment = Alignment.TopCenter)
                    else pictures.firstOrNull()?.let { PlatePicture(store, it, Modifier.fillMaxSize()) }
                }
            }
            if (history != null && history.versions.size > 1) GraphicVersionBadge(history, Modifier.align(Alignment.TopEnd).padding(top = PiSpacing.inline, end = PiSpacing.inline), { app.picture() })
        }
        if (says != null) GraphicStrip(says) else GraphicStrip(if (pictures.isEmpty()) tr("为这个回答制作", "Made for this answer") else tr("为这个回答绘制，已简化", "Painted for this answer, simplified"), store.verdicts, key, history) {
            val name = tr("全屏打开", "Open full screen")
            Box(Modifier.testTag("page-expand")) { PiTopBarIcon({ store.spaceApps.open = A2uiSpaceApps.Open(app.space, "", history) }, name, PiIcons.OpenInFull, tint = PiTheme.palette.muted, size = PiIconSize.Row) }
        }
    }
}

/** A plate that has passed, before its page is there. */
@Composable
internal fun PlateCard(store: A2uiSessionStore, file: String, says: String, modifier: Modifier = Modifier, shape: Float = 4f / 3f) {
    PiCard(modifier.fillMaxWidth().testTag("page-plate"), containerColor = PiTheme.palette.cardBg, borderColor = Color.Transparent) {
        PlatePicture(store, file, Modifier.fillMaxWidth().aspectRatio(shape))
        GraphicStrip(says)
    }
}

@Composable
private fun PlatePicture(store: A2uiSessionStore, file: String, modifier: Modifier) {
    val key = "page/$file"
    var image by remember(key) { mutableStateOf(A2uiImageCache.get(key)) }
    val connected by store.connected.collectAsStateWithLifecycle()
    LaunchedEffect(key, connected) { if (image == null) image = A2uiImageCache.load(key) { A2uiSpacePictures.load(store, "page", A2uiPage.key(""), file) } }
    Box(modifier.background(PiTheme.palette.cardBg)) { image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillWidth, alignment = Alignment.TopCenter) } }
}

private const val FIRST = 320f
/** How much of the old one is seen while the next one is drawn. */
private const val DIMMED = 0.36f
/** The height of a picture that is being drawn, until it says its own. */
private const val GROWING = 240f
