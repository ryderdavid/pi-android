package app.pi.ui.a2ui

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.runtime.Composable
import androidx.activity.compose.setContent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.protocol.AssistantText
import app.pi.protocol.TranscriptItem
import app.pi.ui.theme.PiTheme
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** openspec spaces-in-the-timeline, in a list as a chat has it, with a stand-in for the Mac and a real finger and keyboard. */
@RunWith(AndroidJUnit4::class)
class SpaceInChatTest {
    // A plain activity: the clock of the Compose test rule stands still while a real finger moves.
    @get:Rule val rule = ActivityScenarioRule(ComponentActivity::class.java)
    private lateinit var activity: ComponentActivity
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private var job = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val connected = MutableStateFlow(true)
    private val messages = MutableStateFlow<List<TranscriptItem>>(emptyList())
    private val calls = CopyOnWriteArrayList<Pair<String, JsonObject>>()
    private val list = LazyListState()
    private val rows = mutableStateListOf<String>()
    private var dark by mutableStateOf(false)
    private var scale by mutableStateOf(1f)
    private var store by mutableStateOf<A2uiSessionStore?>(null)
    private val folder = File(instrumentation.targetContext.cacheDir, "spaces-test")

    private var data: JsonElement = Json.parseToJsonElement("""{"items":[${(1..14).joinToString { """{"id":"i$it","name":"Thing $it","done":false}""" }}]}""")
    private var rev = 1
    private val page = """
        <style>body{background:#F2F4EC;color:#1D2A1A;font:18px system-ui;padding:16px}button,input{font:inherit;color:inherit;height:52px;box-sizing:border-box}
        .t{display:block;width:100%;height:60px;border:0;border-bottom:1px solid #ccd;background:none;text-align:left}.t.done{text-decoration:line-through;opacity:.5}
        form{display:flex;gap:8px;margin-top:20px}input{flex:1;min-width:0}</style>
        <h1 id="head"></h1><input type="range" id="slide" style="width:100%"><div id="list"></div><form id="add"><input id="new"><button>Add</button></form>
        <script>const draw=()=>{const d=pi.space.data.items;head.textContent=d.filter(i=>!i.done).length+' to get';list.textContent='';
        d.forEach(i=>{const b=document.createElement('button');b.className='t'+(i.done?' done':'');b.id=i.id;b.textContent=i.name;b.onclick=()=>{pi.space.save([{op:'set',path:'/items/id='+i.id+'/done',value:!i.done}]);draw()};list.append(b)})};
        add.onsubmit=e=>{e.preventDefault();pi.space.save([{op:'add',path:'/items/-',value:{id:'n'+pi.space.data.items.length,name:document.getElementById('new').value,done:false}}]);document.getElementById('new').value='';draw()};draw()</script>"""

    private fun answer(name: String, args: JsonObject): JsonElement {
        calls += name to args
        if (!connected.value) error("no connection")
        if (name == "spaceSave") { data = A2uiSpaceOps.apply(data, args["ops"]!!)!!; rev++ }
        return JsonObject(mapOf("rev" to JsonPrimitive(rev), "data" to data) + if (name == "spaceLoad") mapOf("html" to JsonPrimitive(page)) else emptyMap())
    }
    private fun fence(rev: Int, space: String = "things-0a1b") = """{"version":"1.0","createSurface":{"surfaceId":"space-$space-$rev","catalogId":"pi.chat/v1","components":[{"id":"root","component":"Space","title":"Things to get","summary":"Fourteen things","space":"$space","cover":{"title":"14 to get","over":"Things","under":"From today","color":"#F2F4EC"}}]}}"""
    private fun start() = instrumentation.runOnMainSync {
        store = A2uiSessionStore(job, messages, connected, { A2uiLink { _, args, _ ->
            JsonObject(mapOf("agentFunctionResponse" to JsonObject(mapOf("value" to answer(args.str("name")!!, args["args"]!!.jsonObject)))))
        } }, waiting = A2uiSpaceWaiting(folder))
    }

    /** Rows of text are "t…", a card is its fence. */
    private fun show(vararg rows: String) {
        this.rows += rows
        messages.value = rows.mapIndexedNotNull { i, r -> if (r.startsWith("{")) AssistantText("m$i", 0, "```a2ui\n$r\n```") else null }
        start()
        rule.scenario.onActivity { a ->
            activity = a
            WindowCompat.setDecorFitsSystemWindows(a.window, false)
            a.setContent { Chat() }
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Composable
    private fun Chat() {
            val store = store ?: return
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalA2uiStore provides { store }) {
                PiTheme(dark = dark) {
                    Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }.background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.ime)) {
                        LazyColumn(Modifier.fillMaxSize().testTag("chat"), list, contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 90.dp, bottom = 120.dp)) {
                            items(this@SpaceInChatTest.rows.size, key = { it }) { i ->
                                val row = this@SpaceInChatTest.rows[i]
                                if (row.startsWith("{")) CompositionLocalProvider(LocalA2uiItemKey provides "m$i") { A2uiFence(row, closed = true, Modifier.padding(vertical = 8.dp)) }
                                else Text(row, Modifier.fillMaxWidth().height(90.dp), color = MaterialTheme.colorScheme.onBackground)
                            }
                        }
                    }
                    A2uiSpaceScreen(store)
                }
            }
    }
    private fun texts(n: Int) = Array(n) { "t$it" }

    // ------------------------------------------------------------------ eyes and hands

    private val app get() = store!!.spaceApps.of("things-0a1b")
    private fun until(what: String, seconds: Int = 15, found: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + seconds * 1000
        while (!runCatching(found).getOrDefault(false)) {
            if (SystemClock.elapsedRealtime() > end) { shot("failed"); throw AssertionError("Timed out: $what") }
            Thread.sleep(40)
        }
    }
    private fun <T> main(what: () -> T): T { var out: Result<T>? = null; instrumentation.runOnMainSync { out = runCatching(what) }; return out!!.getOrThrow() }
    private fun js(code: String): String {
        val done = CountDownLatch(1); var out = ""
        main { app.web!!.evaluateJavascript(code) { out = it; done.countDown() } }
        assertTrue(done.await(5, TimeUnit.SECONDS)); return out.trim('"')
    }
    private fun shell(command: String) = instrumentation.uiAutomation.executeShellCommand(command).use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes().decodeToString() }
    /** Where [element] of the page is on the screen. */
    private fun at(element: String): Rect {
        val (l, t, r, b) = js("(()=>{const r=($element).getBoundingClientRect();return [r.left,r.top,r.right,r.bottom].join()})()").split(",").map { it.toFloat() }
        val origin = IntArray(2); main { app.web!!.getLocationOnScreen(origin) }
        val d = instrumentation.targetContext.resources.displayMetrics.density
        return Rect((origin[0] + l * d).toInt(), (origin[1] + t * d).toInt(), (origin[0] + r * d).toInt(), (origin[1] + b * d).toInt())
    }
    private fun tap(element: String) { val r = at(element); shell("input tap ${r.centerX()} ${r.centerY()}") }
    private fun drag(x: Int, from: Int, to: Int, ms: Int = 600, toX: Int = x) { shell("input swipe $x $from $toX $to $ms"); Thread.sleep(500) }
    private fun shot(name: String) {
        Thread.sleep(700)
        val dir = File(instrumentation.targetContext.filesDir, "spaces").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun ready() = until("the page runs") { main { app.ready && app.web?.parent != null } }
    private fun nodes(of: AccessibilityNodeInfo?, test: (AccessibilityNodeInfo) -> Boolean): List<AccessibilityNodeInfo> =
        if (of == null) emptyList() else (if (test(of)) listOf(of) else emptyList()) + (0 until of.childCount).flatMap { nodes(of.getChild(it), test) }
    private fun seen(test: (AccessibilityNodeInfo) -> Boolean): List<AccessibilityNodeInfo> { instrumentation.uiAutomation.clearCache(); return nodes(instrumentation.uiAutomation.rootInActiveWindow, test) }
    private fun count(tag: String) = seen { it.viewIdResourceName == tag }.size
    private fun press(words: String) {
        val r = Rect(); until("$words is there") { seen { words in (it.text ?: it.contentDescription ?: "") }.firstOrNull()?.getBoundsInScreen(r) != null }
        shell("input tap ${r.centerX()} ${r.centerY()}")
    }
    private val full get() = main { store!!.spaceApps.open != null }
    private fun place() = main { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }
    private fun saved() = until("it is saved") { main { app.saving.waiting == 0 && app.saving.savedAt != null } }
    private fun keyboard() = shell("dumpsys input_method").contains("mInputShown=true")
    private fun loads() = calls.count { it.first == "spaceLoad" }

    @Before fun clean() { folder.deleteRecursively(); shell("settings put secure show_ime_with_hard_keyboard 1") }
    @After fun stop() { job.cancel(); instrumentation.runOnMainSync { A2uiSpaceParked.clear() }; folder.deleteRecursively() }

    @Test fun itIsUsedInTheChat() {
        show("t0", fence(1), *texts(12)); ready()
        assertEquals("nothing had to be opened", null, main { store!!.spaceApps.open })
        shot("card")
        tap("document.getElementById('i2')")
        until("ticked") { js("head.textContent") == "13 to get" }; saved()
        assertTrue(data.toString().contains(""""id":"i2","name":"Thing 2","done":true"""))
        // The entry field is at the end of the page, below what the card shows.
        val card = Rect().also { r -> main { app.web!!.getGlobalVisibleRect(r) } }
        for (n in 1..3) if (at("document.getElementById('new')").bottom > card.bottom) drag(card.centerX(), card.bottom - 200, card.top + 100)
        tap("document.getElementById('new')")
        until("the keyboard") { keyboard() }; Thread.sleep(900)
        shot("card-typing")
        val screen = instrumentation.targetContext.resources.displayMetrics.heightPixels
        val field = at("document.getElementById('new')")
        assertTrue("the field is above the keyboard: $field of $screen", field.bottom < screen * 0.62 && field.top > 0)
        shell("input text Lemons"); until("typed") { js("document.getElementById('new').value") == "Lemons" }
        shell("input keyevent 66")
        until("added") { js("head.textContent") == "14 to get" }; saved()
        assertTrue(data.toString().contains("Lemons")); Thread.sleep(600)
        val after = at("document.getElementById('new')")
        assertTrue("the field stays in sight while the list grows: $after", after.bottom < screen * 0.62 && after.top > 0)
        assertEquals("one load, and no page was replaced", 1, main { app.version })
        assertTrue("no turn is started", calls.all { it.first.startsWith("space") })
    }

    @Test fun thereAndBackWithAHalfWord() {
        show(*texts(3), fence(1), *texts(12)); ready()
        main { list.requestScrollToItem(2, 30) }; Thread.sleep(500)
        val before = place()
        js("document.getElementById('new').value='Lem'")
        tap("document.getElementById('i1')"); until("ticked") { js("head.textContent") == "13 to get" }
        val view = main { app.web }
        press("full screen")
        until("the screen") { full && main { app.web?.parent != null && app.host?.y == Float.MAX_VALUE } }
        shot("screen")
        assertEquals("the same page", view, main { app.web }); assertEquals("Lem", js("document.getElementById('new').value")); assertEquals("13 to get", js("head.textContent"))
        // An answer arrives and the list moves on: the card is gone, the screen stays.
        instrumentation.runOnMainSync { rows += texts(20) }; main { list.requestScrollToItem(25) }; Thread.sleep(500)
        assertTrue(full); assertTrue("the card is gone", main { list.layoutInfo.visibleItemsInfo.none { it.index == 3 } }); assertTrue(main { app.web?.parent != null })
        main { list.requestScrollToItem(before.first, before.second) }; Thread.sleep(300)
        tap("document.getElementById('i4')"); until("ticked there") { js("head.textContent") == "12 to get" }
        js("document.getElementById('new').scrollIntoView()"); tap("document.getElementById('new')")
        until("the keyboard") { keyboard() }; Thread.sleep(900); shot("screen-typing")
        assertTrue(at("document.getElementById('new')").bottom < instrumentation.targetContext.resources.displayMetrics.heightPixels * 0.68)
        shell("input text on"); until("typed") { js("document.getElementById('new').value").length == 5 }
        shell("input keyevent 4"); until("only the keyboard goes") { !keyboard() }
        assertTrue(full)
        shell("input keyevent 4"); until("back") { !full && main { app.web?.parent != null } }
        assertEquals("the chat is where it was", before, place())
        assertEquals("12 to get", js("head.textContent")); assertEquals(5, js("document.getElementById('new').value").length)
        saved(); assertEquals(1, main { app.version })
        assertEquals("no change is sent twice", 2, calls.filter { it.first == "spaceSave" }.map { it.second.str("from") }.toSet().size)
    }

    @Test fun theChatIsNeverHeldFast() {
        show(*texts(2), fence(1), *texts(30)); ready()
        val r = Rect().also { r -> main { app.web!!.getGlobalVisibleRect(r) } }
        drag(r.centerX(), r.bottom - 150, r.bottom - 450)
        assertEquals("the page moves first", 0, place().second); assertTrue(main { app.web!!.scrollY } > 200)
        for (n in 1..3) drag(r.centerX(), r.bottom - 100, r.top + 100)
        assertTrue("then the chat, from the same finger", place().let { it.first > 0 || it.second > 0 })
        // A slider in the page keeps a drag to the side.
        main { list.requestScrollToItem(0); app.web!!.scrollTo(0, 0) }; Thread.sleep(500)
        val s = at("slide"); drag(s.left + s.width() / 4, s.centerY(), s.centerY(), 700, toX = s.right - s.width() / 8)
        assertTrue("slid to ${js("slide.value")}", js("slide.value").toInt() > 60)
        // A flick over it goes on in the chat, and nothing in the page is pressed.
        shell("input swipe ${r.centerX()} ${r.bottom - 100} ${r.centerX()} ${r.top} 60"); Thread.sleep(1800)
        shell("input swipe ${r.centerX()} ${r.bottom - 100} ${r.centerX()} ${r.top} 60"); Thread.sleep(1800)
        assertTrue("it went on to ${place()}", place().first >= 2)
        assertEquals(0, calls.count { it.first == "spaceSave" })
    }

    @Test fun onlyWhatIsSeenRuns() {
        val others = Array(6) { fence(1, "other-000$it") }
        show("t0", fence(1), *texts(12), *others, *texts(12)); ready()
        main { list.requestScrollToItem(rows.size - 1) }; until("it is paused") { main { app.web?.parent == null } }
        main { list.requestScrollToItem(0) }; ready()
        assertEquals("the page was kept", 1, main { app.version })
        for (i in 14 until 20) { main { list.requestScrollToItem(i) }; Thread.sleep(700) }
        main { list.requestScrollToItem(rows.size - 1) }; Thread.sleep(500)
        val made = main { (0 until 6).count { store!!.spaceApps.of("other-000$it").running } + (if (app.running) 1 else 0) }
        assertTrue("$made pages are kept", made <= 2)
        // Made again without asking for what it already has.
        main { A2uiSpaceParked.clear(); list.requestScrollToItem(0) }; ready()
        assertEquals("14 to get", js("head.textContent"))
    }

    @Test fun twiceInTheChat() {
        data = Json.parseToJsonElement("""{"items":[{"id":"i1","name":"Only one","done":false}]}""")
        show(fence(1), fence(1)); ready(); Thread.sleep(500)
        assertEquals(2, count("space-card")); assertEquals("the other offers to take it", 1, count("space-here"))
        shot("twice")
        val lower = Rect().also { r -> main { app.web!!.getGlobalVisibleRect(r) } }
        press("Use here"); Thread.sleep(500)
        assertTrue("it moved up", Rect().also { r -> main { app.web!!.getGlobalVisibleRect(r) } }.top < lower.top)
        tap("document.getElementById('i1')"); saved(); assertEquals(1, main { app.version })
        // The agent changes it and shows it again.
        data = Json.parseToJsonElement("""{"items":[{"id":"i1","name":"Only one","done":true},{"id":"i2","name":"Two","done":false},{"id":"i3","name":"Three","done":false}]}"""); rev = 9
        instrumentation.runOnMainSync { rows += fence(9); messages.value = rows.mapIndexed { i, r -> AssistantText("m$i", 0, "```a2ui\n$r\n```") } }
        main { list.requestScrollToItem(2) }
        until("the new data") { js("head.textContent") == "2 to get" }
    }

    @Test fun aChangeWithoutAConnectionSurvivesARestart() {
        show("t0", fence(1), *texts(4)); ready()
        connected.value = false
        tap("document.getElementById('i3')"); until("it waits") { main { app.saving.held && app.saving.waiting == 1 } }
        shot("waiting")
        // The app ends: nothing of it is left but its files.
        job.cancel(); job = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        main { app.drop(); store = null }; Thread.sleep(200)
        assertFalse(data.toString().contains("true"))
        connected.value = true; start(); ready(); saved()
        assertTrue(data.toString().contains(""""name":"Thing 3","done":true""")); assertEquals("13 to get", js("head.textContent"))
        assertTrue(A2uiSpaceWaiting(folder).of("things-0a1b").isEmpty())
    }

    @Test fun looks() {
        show("t0", fence(1), *texts(4)); ready(); dark = true; shot("card-dark"); scale = 1.5f; shot("card-large"); dark = false; scale = 1f
        val frames = CopyOnWriteArrayList<Long>()
        val meter = android.view.Window.OnFrameMetricsAvailableListener { _, m, _ -> frames += m.getMetric(android.view.FrameMetrics.TOTAL_DURATION) / 1_000_000 }
        instrumentation.runOnMainSync { rows += texts(60); activity.window.addOnFrameMetricsAvailableListener(meter, android.os.Handler(android.os.Looper.getMainLooper())) }
        fun flick(what: String, from: Int) {
            main { list.requestScrollToItem(from) }; Thread.sleep(900); frames.clear()
            for (n in 1..4) { shell("input swipe 500 1700 500 700 90"); Thread.sleep(900) }
            for (n in 1..4) { shell("input swipe 500 700 500 1700 90"); Thread.sleep(900) }
            val sorted = frames.sorted()
            android.util.Log.i("SpaceInChat", "$what: ${sorted.size} frames, median ${sorted[sorted.size / 2]} ms, 95% ${sorted[sorted.size * 95 / 100]} ms, worst ${sorted.last()} ms")
        }
        flick("words only", 20); flick("past a space", 0); flick("words only", 20); flick("past a space", 0)
        assertNull(main { store!!.spaceApps.open })
    }
}
