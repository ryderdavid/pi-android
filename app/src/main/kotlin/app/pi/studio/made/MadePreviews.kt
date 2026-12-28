package app.pi.studio.made

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.util.LruCache
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.scale
import app.pi.studio.agent.AgentStore
import app.pi.ui.a2ui.A2uiSpace
import app.pi.ui.a2ui.A2uiSpacePictures
import app.pi.ui.a2ui.CanvasColors
import app.pi.ui.a2ui.LockedWebView
import app.pi.ui.a2ui.cssHex
import app.pi.ui.a2ui.lockedDownWebView
import app.pi.ui.a2ui.str
import app.pi.ui.components.PiType
import app.pi.ui.render.rich.svg.PiWebViewBootstrap
import app.pi.ui.theme.PiTheme
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Pictures of the things themselves, taken on this phone (openspec made-things-gallery D5): one for each state of a
 * thing, kept in the cache. In memory they are cleared by `PiMemoryTrimmer`.
 */
internal object MadePreviews {
    /** Pixels of a side. A held thing is shown larger than a tile. */
    const val SIDE = 512
    private const val KEEP = 240
    private const val TRIES = 2

    data class Want(val thing: MadeThing, val dark: Boolean) { val id = "${thing.key}|${thing.rev}|$dark" }

    private val memory = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) { override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4 }
    /** What is on screen and has no picture yet, in the order it came. */
    val wanted = mutableStateListOf<Want>()
    /** Grows for a picture that was made. */
    val made = mutableStateMapOf<String, Int>()
    private val failures = HashMap<String, Int>()

    fun clear() = memory.evictAll()
    fun ready(want: Want): ImageBitmap? = memory.get(want.id)
    fun tries(want: Want) = failures[want.id] ?: 0
    fun gaveUp(want: Want) = tries(want) >= TRIES
    /** The owner looks again: what failed before may work now. */
    fun again() = failures.clear()

    suspend fun load(context: Context, want: Want): ImageBitmap? = memory.get(want.id) ?: withContext(Dispatchers.IO) {
        file(context, want).takeIf { it.isFile }?.let { f -> f.setLastModified(System.currentTimeMillis()); BitmapFactory.decodeFile(f.path)?.asImageBitmap() }
    }?.also { memory.put(want.id, it) }

    /** [picture] null: it could not be taken. */
    suspend fun taken(context: Context, want: Want, picture: Bitmap?) {
        if (picture == null) failures[want.id] = tries(want) + 1
        else {
            memory.put(want.id, picture.asImageBitmap())
            withContext(Dispatchers.IO) {
                runCatching {
                    val to = file(context, want); to.parentFile?.mkdirs()
                    val part = File(to.path + ".part")
                    @Suppress("DEPRECATION")
                    part.outputStream().use { picture.compress(Bitmap.CompressFormat.WEBP, 88, it) }
                    part.renameTo(to)
                    to.parentFile?.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(KEEP).forEach { it.delete() }
                }
            }
            made[want.id] = (made[want.id] ?: 0) + 1
        }
        // One that failed goes to the end, so that it holds nobody up.
        wanted.remove(want)
        if (picture == null && !gaveUp(want)) wanted.add(want)
    }
    private fun file(context: Context, want: Want) = File(File(context.cacheDir, "made-things"), MessageDigest.getInstance("SHA-256").digest(want.id.toByteArray()).take(16).joinToString("") { "%02x".format(it) } + ".webp")
}

/** The picture of [thing], once there is one. While this is on screen it is asked for. */
@Composable
internal fun rememberMadePreview(thing: MadeThing, dark: Boolean): ImageBitmap? {
    val context = LocalContext.current
    val want = remember(thing.key, thing.rev, dark) { MadePreviews.Want(thing, dark) }
    var picture by remember(want) { mutableStateOf(MadePreviews.ready(want)) }
    val made = MadePreviews.made[want.id]
    LaunchedEffect(want, made) {
        if (picture == null) picture = MadePreviews.load(context, want)
        if (picture == null && !MadePreviews.gaveUp(want) && want !in MadePreviews.wanted) MadePreviews.wanted.add(want)
    }
    DisposableEffect(want) { onDispose { MadePreviews.wanted.remove(want) } }
    return picture
}

private val STAGE = 320.dp

/** A card or a report is laid out narrower than a phone, so that its words can still be told apart in a tile. */
private val PAPER = 256.dp

/** Where the pictures are taken, one at a time. It must be drawn beneath something opaque: a page paints only what is on screen. */
@Composable
internal fun MadeStage() {
    val want = MadePreviews.wanted.firstOrNull() ?: return
    val context = LocalContext.current
    Box(Modifier.requiredSize(STAGE).clipToBounds().clearAndSetSemantics { }) {
        key(want.id, MadePreviews.tries(want)) {
            val done: suspend (Bitmap?) -> Unit = { MadePreviews.taken(context, want, it) }
            if (want.thing.type == "space") SpaceShot(want, done) else PaperShot(want, done)
        }
    }
}

@Composable
private fun SpaceShot(want: MadePreviews.Want, done: suspend (Bitmap?) -> Unit) {
    val palette = PiTheme.palette
    val space = want.thing.space ?: return
    var page by remember { mutableStateOf<Pair<String, String>?>(null) }
    val web = remember { arrayOfNulls<LockedWebView>(1) }
    var loaded by remember { mutableStateOf<Boolean?>(null) }
    val surface = palette.cardBg
    LaunchedEffect(Unit) {
        val answer = runCatching { AgentStore.ask("spaceLoad", JsonObject(mapOf("id" to JsonPrimitive(space)))) }.getOrNull() as? JsonObject
        val html = answer?.str("html") ?: return@LaunchedEffect done(null)
        val colors = CanvasColors(cssHex(surface.toArgb()), cssHex(palette.text.toArgb()), surface.luminance() < 0.5f)
        page = html to A2uiSpace.document(space, html, answer["data"] ?: JsonNull, colors)
        withTimeoutOrNull(15_000) { while (loaded == null) delay(50) }
        val view = web[0]
        if (loaded != true || view == null) return@LaunchedEffect done(null)
        // Its pictures come one by one from the Mac.
        withTimeoutOrNull(8_000) { while (view.ask("[...document.images].every(i=>i.complete)") != "true") delay(120) }
        delay(350)
        val picture = runCatching {
            Bitmap.createBitmap(MadePreviews.SIDE, MadePreviews.SIDE, Bitmap.Config.ARGB_8888).also { b ->
                val to = Canvas(b); val by = MadePreviews.SIDE / view.width.toFloat()
                to.drawColor(surface.toArgb()); to.scale(by, by); to.translate(-view.scrollX.toFloat(), -view.scrollY.toFloat()); view.draw(to)
            }
        }.getOrNull()
        done(picture)
    }
    val shown = page ?: return
    AndroidView(
        factory = { context ->
            PiWebViewBootstrap.ensureWholeDocumentDraw()
            FrameLayout(context).also { frame ->
                frame.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                frame.descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                frame.addView(lockedDownWebView(
                    // What it saves while its picture is taken is dropped: nobody did anything.
                    context, onSubmit = { }, onLoaded = { loaded = true }, onFailed = { loaded = false },
                    pictures = { file -> runBlocking { withTimeoutOrNull(10_000) { A2uiSpacePictures.load(MadeStore.reader, "made", space, file) } } },
                ).also {
                    web[0] = it
                    it.settings.textZoom = 100; it.isVerticalScrollBarEnabled = false; it.isHorizontalScrollBarEnabled = false
                    it.setBackgroundColor(surface.toArgb())
                    it.loadDataWithBaseURL(A2uiSpace.ORIGIN, shown.second, "text/html", "utf-8", null)
                })
            }
        },
        modifier = Modifier.fillMaxSize(),
        onRelease = { it.removeAllViews(); web[0]?.destroy(); web[0] = null },
    )
}
private suspend fun LockedWebView.ask(code: String): String = suspendCancellableCoroutine { next -> evaluateJavascript(code) { if (next.isActive) next.resume(it) } }

/** A card as the chat draws it, or a report on a sheet of paper. */
@Composable
private fun PaperShot(want: MadePreviews.Want, done: suspend (Bitmap?) -> Unit) {
    var text by remember { mutableStateOf<String?>(null) }
    val layer = rememberGraphicsLayer()
    LaunchedEffect(Unit) {
        val got = MadeStore.text(want.thing) ?: return@LaunchedEffect done(null)
        text = got
        // Long text is laid out off the main thread, and a card may load its data first.
        delay(if (want.thing.type == "report") 700 else 1600)
        done(runCatching { layer.toImageBitmap().asAndroidBitmap().let { b -> b.copy(Bitmap.Config.ARGB_8888, false).scale(MadePreviews.SIDE, MadePreviews.SIDE) } }.getOrNull())
    }
    val shown = text ?: return
    val report = want.thing.type == "report"
    // The same at every text size: it is a picture, not something to read.
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1f)) {
        val sheet: @Composable () -> Unit = {
            // What is lower than the picture stands in its middle; what is higher begins at its top.
            Box(Modifier.requiredSize(PAPER).drawWithContent { layer.record { this@drawWithContent.drawContent() } }.background(if (report) PiTheme.palette.cardBg else PiTheme.palette.pageBg)) {
                Column(
                    Modifier.requiredWidth(PAPER).layout { m, _ ->
                        val side = PAPER.roundToPx(); val p = m.measure(Constraints.fixedWidth(side))
                        layout(side, side) { p.place(0, if (report) 0 else ((side - p.height) / 2).coerceAtLeast(0)) }
                    }.padding(if (report) 18.dp else 6.dp),
                ) {
                    if (report) Text(want.thing.title, Modifier.padding(bottom = 10.dp), style = PiType.screenTitle, color = PiTheme.palette.text, maxLines = 3)
                    MadeContent(shown)
                }
            }
        }
        if (report) PiTheme(dark = false, content = sheet) else sheet()
    }
}
