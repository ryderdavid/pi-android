package app.pi.ui.a2ui

import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.pi.i18n.tr
import app.pi.ui.render.rich.svg.PiWebViewBootstrap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** The spaces of one chat (openspec spaces-in-the-timeline). Main thread only. */
@Stable
internal class A2uiSpaceApps(
    private val scope: CoroutineScope, private val saves: A2uiSpaceSaves,
    private val picture: suspend (space: String, file: String) -> ByteArray? = { _, _ -> null },
    private val now: () -> Long = { SystemClock.elapsedRealtime() },
    private val call: suspend (name: String, args: JsonObject) -> A2uiSessionStore.CallOutcome,
) {
    /** [history]: a page with versions; what he asks for there makes the next one (openspec redraw-with-note D7). */
    class Open(val space: String, val title: String, val history: GraphicHistory? = null)

    /** The space on the full screen. */
    var open by mutableStateOf<Open?>(null)
    /** What is half written in its message box. */
    var draft by mutableStateOf("")

    internal val all = HashMap<String, A2uiSpaceApp>()
    fun of(space: String): A2uiSpaceApp = all.getOrPut(space) { A2uiSpaceApp(space, scope, saves, picture, now, call) }
    /** A page that stands in an answer (openspec research-pages D2). It is known by what is in it, so the same answer has the same page in every place. */
    fun page(html: String): A2uiSpaceApp = A2uiPage.key(html).let { key -> all.getOrPut(key) { A2uiSpaceApp(key, scope, saves, picture, now, call, page = html) } }
    /** A page that he watches being written (openspec graphics-library D16), known by the tool call that has it made. [html]: what is there so far. */
    fun growing(call: String, html: String): A2uiSpaceApp = A2uiPage.growingKey(call).let { key -> all.getOrPut(key) { A2uiSpaceApp(key, scope, saves, picture, now, this.call, page = html) } }
    /** [app] has become the page [html]: the answer that shows it goes on with the same view. */
    fun grown(app: A2uiSpaceApp, html: String) { all.putIfAbsent(A2uiPage.key(html), app) }
}

/** Somewhere a space can be shown: a card, or the full screen. */
internal class A2uiSpacePlace { internal var y = 0f }

/**
 * One space: its page, its present data, and the one view it runs in, which moves between the places that show it (D1).
 * So a card and the full screen can't disagree, and what is half typed goes along.
 */
@Stable
internal class A2uiSpaceApp(
    val space: String, private val scope: CoroutineScope, private val saves: A2uiSpaceSaves,
    private val picture: suspend (String, String) -> ByteArray?, private val now: () -> Long,
    private val call: suspend (String, JsonObject) -> A2uiSessionStore.CallOutcome,
    /** The text of a page that needs nothing from the Mac but its pictures. Null: a space. */
    page: String? = null,
) {
    var page: String? = page; private set
    val saving = saves.of(space)

    // ------------------------------------------------------------------ page and data (D7)

    var html by mutableStateOf(page); private set
    var data: JsonElement = JsonNull; private set
    /** Grows when the page has to be loaded again. */
    var version by mutableIntStateOf(0); private set
    var problem by mutableStateOf<String?>(null); private set
    private var rev = 0
    private var askedAt = 0L
    /** A picture of the page did not come, so it is worth another try once there is a connection. */
    @Volatile private var missed = false
    private var job: Job? = null

    /** The owner changed something in the page of [from]. */
    fun changed(ops: JsonElement, from: Int = version) {
        data = A2uiSpaceOps.apply(data, ops) ?: data
        saves.save(space, ops)
        // The page was replaced while the change was on its way here, so what is shown lacks it.
        if (from != version) version++
    }

    /** Nothing waits any more, and [answer] has the present data. */
    fun settled(answer: JsonElement?) {
        if (html == null) return refresh(force = true)
        val o = answer as? JsonObject ?: return
        note(o)
        o["data"]?.let { show(html!!, it) }
    }

    /** Asks the Mac for the present state, unless it was asked a moment ago. */
    fun refresh(force: Boolean = false) {
        if (page != null) { if (missed) { missed = false; version++ }; return }
        if (job?.isActive == true || (!force && html != null && now() - askedAt < FRESH_MS)) return
        askedAt = now()
        job = scope.launch { load() }
    }

    /** A card says that the space has reached [cardRev]. */
    fun expect(cardRev: Int) { if (html != null && cardRev > rev) refresh(force = true) }

    /** The page again as the Mac has it, after a change that was refused. */
    fun reload() { saving.refused = null; refresh(force = true) }

    /** For a test that failed. */
    override fun toString() = "space $space: html ${html?.length}, version $version, loaded ${loaded?.first}, ready $ready, broken $broken, problem $problem, asking ${job?.isActive}, host ${host != null} of ${places.size}, view ${web != null} in ${web?.parent != null} ${web?.width}x${web?.height}, waiting ${saving.waiting}"

    /** After a problem: ask again, and run the page again. */
    fun retry() { if (broken) { broken = false; loaded = null; version++ }; refresh(force = true) }

    private suspend fun load() {
        problem = null
        repeat(3) {
            // Changes from before go first, so that the page never shows older data than the owner made.
            if (saving.waiting > 0 && !saves.settle(space, 4000)) {
                if (html == null) problem = tr("连不上你的 Mac。你的改动还在这里，连上后会保存。", "No connection to your Mac. Your changes are still here and are saved when it is back.")
                return
            }
            val edits = saving.edits
            when (val out = call("spaceLoad", JsonObject(mapOf("id" to JsonPrimitive(space))))) {
                is A2uiSessionStore.CallOutcome.Value -> {
                    // Overtaken by a change of the owner's: ask again.
                    if (saving.edits != edits) return@repeat
                    val o = out.value as? JsonObject
                    val page = o.str("html")
                    if (o == null || page == null) problem = tr("这个小应用打不开。", "This app can't be opened.").takeIf { html == null }
                    else { note(o); show(page, o["data"] ?: JsonNull) }
                    return
                }
                is A2uiSessionStore.CallOutcome.Failed -> {
                    if (html == null) problem = when {
                        out.reason == "not_found" -> tr("这个会话里没有 pi-spaces，打不开小应用。", "pi-spaces isn't running in this chat, so the app can't be opened.")
                        out.unreachable -> tr("连不上你的 Mac。", "No connection to your Mac.")
                        else -> out.message ?: tr("这个小应用打不开。", "This app can't be opened.")
                    }
                    return
                }
            }
        }
    }

    /** What was given to the running page last, and whether it was the whole text. */
    private var given: Pair<String, Boolean>? = null
    /** He watches it being written, or has just done so. */
    val grows: Boolean get() = given != null
    /** More of it is still to come, so its card gets no lower than it was when it was empty. */
    val writing: Boolean get() = given?.second == false

    /** Starts the page before it has a place to stand in. */
    fun warm(context: android.content.Context, colors: CanvasColors) {
        if (web != null || html != A2uiPage.EMPTY) return
        attach(FrameLayout(context), colors, inChat = true)
    }
    /** What was made ready goes away again, unless something was drawn in it meanwhile. */
    fun unneeded() { web?.postDelayed({ if (html == A2uiPage.EMPTY && host == null) drop() }, UNNEEDED_MS) }

    /** What is written of the page by now, or with [ended] all of it. What runs takes it over without being loaded again. */
    fun grow(text: String, ended: Boolean) {
        if (given == text to ended) return
        // Another designer began anew.
        val anew = !ended && html != A2uiPage.EMPTY && html?.take(SAME)?.let { !text.startsWith(it.take(text.length)) } == true
        page = text; html = text; given = text to ended
        if (anew) version++ else if (ready) hand()
    }
    private fun hand() {
        val (text, ended) = given ?: return
        val view = web ?: return
        view.evaluateJavascript("window.pi&&pi.grow?pi.grow(${A2uiSpace.inline(JsonPrimitive(text))},$ended):'again'") { said ->
            if (said == "\"again\"" && web === view && given?.first == text) version++
        }
    }

    private fun note(o: JsonObject) { (o["rev"] as? JsonPrimitive)?.intOrNull?.let { rev = maxOf(rev, it) } }

    private fun show(page: String, present: JsonElement) {
        if (page == html && present == data) return
        html = page
        data = present
        version++
    }

    // ------------------------------------------------------------------ who shows it (D1)

    private val places = ArrayList<A2uiSpacePlace>()
    /** The one place that has the page now. */
    var host by mutableStateOf<A2uiSpacePlace?>(null); private set

    /** [place] can be seen. Of several, the lowest on the screen gets the page. */
    fun enter(place: A2uiSpacePlace, y: Float) {
        if (place in places) return
        place.y = y
        places.add(places.indexOfFirst { it.y > y }.takeIf { it >= 0 } ?: places.size, place)
        host = places.last()
    }

    /**
     * The answer takes over the page that he has just watched being drawn. It has it from its first frame on: until a place has
     * been seen on the screen, the card would be empty. False when there is nothing to take over.
     */
    fun handOver(place: A2uiSpacePlace): Boolean {
        if (given == null || web == null || !ready) return false
        // The list takes the old card away before it makes the new one, so for a moment nobody has the page.
        if (host == null && now() - leftAt > HAND_MS) return false
        place.y = host?.y ?: leftY
        still = picture()
        places.add(place)
        host = place
        return true
    }

    /** The owner wants it here. */
    fun take(place: A2uiSpacePlace) {
        if (!places.remove(place)) return
        place.y = maxOf(place.y, places.lastOrNull()?.y ?: place.y)
        places.add(place)
        host = place
    }

    fun leave(place: A2uiSpacePlace) {
        if (places.remove(place) && places.isEmpty()) { leftAt = now(); leftY = place.y }
        host = places.lastOrNull()
    }

    /** What stands over the page while Android draws it again in its new place, which takes a few frames. */
    var still by mutableStateOf<ImageBitmap?>(null); private set
    internal fun picture(): ImageBitmap? = web?.takeIf { it.width > 0 && it.height > 0 && it.width.toLong() * it.height < STILL_PX }?.let { view ->
        runCatching { Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }.asImageBitmap() }.getOrNull()
    }
    private fun clearStill(view: WebView) {
        if (still == null) return
        view.postVisualStateCallback(0, object : WebView.VisualStateCallback() {
            override fun onComplete(id: Long) { view.postDelayed({ still = null }, STILL_MS) }
        })
        // Should it never say so.
        view.postDelayed({ still = null }, STILL_MS * 5)
    }
    private var leftAt = Long.MIN_VALUE / 2
    private var leftY = 0f

    // ------------------------------------------------------------------ the running page

    /** What the page draws is there. */
    var ready by mutableStateOf(false); private set
    var broken by mutableStateOf(false); private set
    /** The height of its content in CSS px, once known. A page that measures itself by the window has none (D3). */
    var height by mutableStateOf<Int?>(null); private set
    /** Where the field with the keyboard is, from the top of the page's window, in CSS px. */
    var field by mutableStateOf<ClosedFloatingPointRange<Float>?>(null); private set

    /** The page's own colour, as 0xRRGGBB (openspec space-screen-glass D2). */
    var ground by mutableStateOf<Int?>(null); private set
    /** Parts of the page are fixed to its window, or measured by it: room inside the page would not reach them (D3). */
    val fixed: Boolean get() = html?.let { VIEWPORT.containsMatchIn(it) || FIXED.containsMatchIn(it) } == true
    /** Told how far the page moved, in px. */
    var onMoved: (Int) -> Unit = {}
    /** Its number stands at the top right, so the title leaves room for it. */
    var numbered = false
        set(value) { if (field != value) { field = value; web?.evaluateJavascript("document.documentElement.classList.toggle('numbered',$value)", null) } }
    /** It has just been drawn again and is uncovered once, when it is loaded next. */
    var uncover = false
    private var room = 0 to 0
    private var place = 0

    /** Room at the top and the end of the page, in CSS px, for what floats over it. */
    fun room(top: Int, bottom: Int) {
        if (room == top to bottom) return
        room = top to bottom
        giveRoom()
    }
    private fun giveRoom() {
        val (top, bottom) = room
        web?.evaluateJavascript("(s=>{for(const [k,v] of [['top',$top],['bottom',$bottom]]){for(const p of ['padding-','scroll-padding-'])v?s.setProperty(p+k,v+'px','important'):s.removeProperty(p+k)}})(document.documentElement.style)", null)
    }

    internal var web: LockedWebView? = null; private set
    private var inChat = false
    private var loaded: Pair<Int, CanvasColors>? = null
    private var loadedAt = 0L
    private var shownText: String? = null
    val running: Boolean get() = web != null

    /** Puts the page into [frame], and makes or loads it when needed. */
    fun attach(frame: FrameLayout, colors: CanvasColors, inChat: Boolean) {
        val page = html ?: return
        val shown = version
        if (broken && loaded == shown to colors) return
        A2uiSpaceParked.use(this)
        this.inChat = inChat
        val view = web ?: make(frame).also { web = it }
        // In the chat the page is part of the list and has none of its own: they came up beside and below it with every scroll.
        view.isVerticalScrollBarEnabled = !inChat
        view.isHorizontalScrollBarEnabled = !inChat
        (view.context as? MutableContextWrapper)?.baseContext = frame.context
        if (view.parent !== frame) {
            (view.parent as? ViewGroup)?.removeView(view)
            frame.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            view.onResume()
            clearStill(view)
        }
        if (loaded != shown to colors) {
            // The same page with new data goes back to where the owner was (openspec space-screen-glass D6).
            place = if (loaded != null && ready) view.scrollY else 0
            loaded = shown to colors
            loadedAt = now()
            shownText = page
            ready = false; broken = false; field = null
            if (VIEWPORT.containsMatchIn(page)) height = Int.MAX_VALUE else if (height == Int.MAX_VALUE) height = null
            view.visibility = View.INVISIBLE
            view.setBackgroundColor(android.graphics.Color.parseColor(colors.background))
            view.loadDataWithBaseURL(A2uiSpace.ORIGIN, if (this.page != null) A2uiPage.document(page, colors, A2uiPage.kit(frame.context), listOfNotNull("numbered".takeIf { numbered }, "uncover".takeIf { uncover }).also { uncover = false }) else A2uiSpace.document(space, page, data, colors, shown), "text/html", "utf-8", null)
        }
    }

    /** [frame] goes away. The page is kept for a while, paused, unless another place already took it. */
    fun detach(frame: FrameLayout) {
        val view = web ?: return
        if (view.parent !== frame) return
        frame.removeView(view)
        view.onPause()
        (view.context as? MutableContextWrapper)?.let { it.baseContext = it.applicationContext }
        A2uiSpaceParked.park(this)
    }

    /** Ends the page. Its data stays, so it can be made again. */
    fun drop() {
        val view = web ?: return
        web = null; loaded = null; ready = false; field = null
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
    }

    /** Moves the page in its card, see [LockedWebView.scrollPage]. */
    fun scroll(dy: Int): Int = web?.scrollPage(dy) ?: 0

    private fun appeared() {
        val view = web ?: return
        if (ready) return
        ready = true
        view.visibility = View.VISIBLE
        giveRoom()
        // More was written while it was being loaded.
        if (given != null && given?.first != shownText) hand()
        val back = place
        // Its height is only known to the view a moment later.
        if (back > 0) view.postDelayed({ if (web === view && view.scrollY == 0) view.scrollPage(back) }, 60)
    }

    private fun failed() {
        // One that ran for a while was only cleared away by Android, and is made again.
        val again = ready && now() - loadedAt > CRASH_MS
        val before = loaded
        drop()
        if (again) version++ else { broken = true; loaded = before }
    }

    private fun make(frame: FrameLayout): LockedWebView {
        PiWebViewBootstrap.ensureWholeDocumentDraw()
        val main = Handler(Looper.getMainLooper())
        return lockedDownWebView(
            MutableContextWrapper(frame.context),
            onSubmit = { raw ->
                val o = runCatching { Json.parseToJsonElement(raw) }.getOrNull() as? JsonObject
                o?.get("ops")?.let { changed(it, (o["page"] as? JsonPrimitive)?.intOrNull ?: version) }
            },
            onLoaded = ::appeared,
            onFailed = { main.post(::failed) },
            pictures = { file -> runBlocking { withTimeoutOrNull(20_000) { picture(space, file) } }.also { if (it == null) missed = true } },
            keepsTouch = { !inChat },
        ).also { view ->
            view.onMoved = { onMoved(it) }
            // Numbers for the layout only (D10). What a page says about itself is bounded where it is used.
            view.addJavascriptInterface(object {
                @JavascriptInterface fun height(css: Int) { main.post { if (web === view && html == A2uiPage.EMPTY) appeared() else if (web === view) { if (height != Int.MAX_VALUE) height = if (css < MIN_CONTENT) Int.MAX_VALUE else css; appeared() } } }
                @JavascriptInterface fun field(top: Float, bottom: Float) { main.post { if (web === view) field = if (bottom > top && top.isFinite() && bottom.isFinite()) top..bottom else null } }
                @JavascriptInterface fun ground(css: String) { val c = A2uiSpace.colour(css); main.post { if (web === view) ground = c } }
                @JavascriptInterface fun hold(all: Boolean) { main.post { view.hold(all) } }
            }, "PiSpaceBridge")
        }
    }

    internal companion object {
        const val FRESH_MS = 3000L
        const val CRASH_MS = 10_000L
        /** Between the card in which it was drawn and the one of the answer. */
        const val HAND_MS = 400L
        const val STILL_MS = 100L
        const val UNNEEDED_MS = 4000L
        const val STILL_PX = 12_000_000L
        /** So much of its beginning tells a page from another one. */
        const val SAME = 120
        /** A body lower than this has its content outside of itself, so its height says nothing. */
        const val MIN_CONTENT = 40
        val FIXED = Regex("""position\s*:\s*(fixed|sticky)""")
        val VIEWPORT = Regex("""\d[dsl]?vh\b""")
    }
}

/** Pages that left the screen a moment ago, paused, so that scrolling back shows them at once. Cleared by `PiMemoryTrimmer`. */
internal object A2uiSpaceParked {
    private const val MAX = 2
    private val parked = ArrayDeque<A2uiSpaceApp>()

    fun use(app: A2uiSpaceApp) { parked.remove(app) }
    fun park(app: A2uiSpaceApp) {
        parked.remove(app)
        parked.addLast(app)
        while (parked.size > MAX) parked.removeFirst().drop()
    }
    fun clear() { while (parked.isNotEmpty()) parked.removeFirst().drop() }
}
