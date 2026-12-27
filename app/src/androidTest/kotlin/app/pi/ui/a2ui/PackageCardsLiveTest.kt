package app.pi.ui.a2ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.protocol.AssistantText
import app.pi.ui.theme.PiTheme
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** openspec draw-assistant-packages, with a stand-in for the Mac. Pictures for the comparison go to files/package-cards. */
@RunWith(AndroidJUnit4::class)
class PackageCardsLiveTest {
    @get:Rule val rule = createComposeRule()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val job = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val connected = MutableStateFlow(true)
    private val calls = java.util.concurrent.CopyOnWriteArrayList<Pair<String, JsonObject>>()
    private var dark by mutableStateOf(false)
    private var scale by mutableStateOf(1f)
    private var handed = "waiting"
    private var routine = "active"

    private val page = """
        <h1>Go</h1><img id="own" src="pictures/saturn-0a1b.jpg" width="200"><img id="web" src="https://example.com/x.jpg">
        <script>
        const say=(k,v)=>pi.space.save([{op:'set',path:'/seen/'+k,value:v}]);
        own.onload=()=>say('own',own.naturalWidth);own.onerror=()=>say('own',0);
        web.onload=()=>say('web','loaded');web.onerror=()=>say('web','refused');
        fetch('https://example.com').then(()=>say('fetch','loaded')).catch(()=>say('fetch','refused'));
        say('start',pi.space.data.list[0].name);
        </script>"""

    private fun picture(): String = ByteArrayOutputStream().also { out ->
        Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888).also { Canvas(it).drawColor(Color.rgb(180, 140, 90)) }.compress(Bitmap.CompressFormat.JPEG, 80, out)
    }.toByteArray().let { Base64.encodeToString(it, Base64.NO_WRAP) }

    private fun answer(name: String, args: JsonObject): JsonElement = Json.parseToJsonElement(
        when (name) {
            "spaceLoad" -> JsonObject(mapOf("html" to JsonPrimitive(page), "data" to Json.parseToJsonElement("""{"seen":{},"list":[{"name":"</script>Saturn"}]}"""))).toString()
            "spacePicture" -> """{"type":"image/jpeg","base64":"${picture()}"}"""
            "outboxMark", "outboxLoad" -> {
                if (name == "outboxMark") handed = when (args.str("mark")) { "opened" -> "handed-over"; "sent" -> "owner-sent"; else -> "withdrawn" }
                """{"state":"$handed","updated":"2026-12-26T09:14:00-07:00"}"""
            }
            "routineSet" -> { routine = "ended"; "null" }
            else -> "{}"
        },
    )

    private fun show(name: String) {
        val gallery = JSONArray(instrumentation.context.assets.open("a2ui-golden/gallery.json").bufferedReader().readText())
        val fence = (0 until gallery.length()).map { gallery.getJSONObject(it) }.first { it.getString("name") == name }.getString("fence")
        lateinit var store: A2uiSessionStore
        instrumentation.runOnMainSync {
            store = A2uiSessionStore(job, flowOf(listOf(AssistantText("m1", 0, "```a2ui\n$fence\n```"))), connected, {
                A2uiLink { command, args, _ ->
                    val fn = args.str("name").orEmpty(); val inner = args["args"]?.jsonObject ?: JsonObject(emptyMap())
                    calls += (if (command == "a2ui.call") fn else command) to inner
                    if (fn == "routineLoad") error("no answer")
                    JsonObject(mapOf("agentFunctionResponse" to JsonObject(mapOf("value" to answer(fn, inner)))))
                }
            })
        }
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalA2uiStore provides { store }, LocalA2uiItemKey provides "m1") {
                PiTheme(dark = dark) {
                    Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                        Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(14.dp).testTag("page")) { A2uiFence(fence, closed = true) }
                    }
                }
            }
        }
    }

    private fun until(what: () -> Boolean) = rule.waitUntil(15_000, what)
    private fun shot(name: String, tag: String = "page") {
        rule.waitForIdle()
        val dir = File(instrumentation.targetContext.filesDir, "package-cards").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { rule.onNodeWithTag(tag).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun saved() = calls.filter { it.first == "spaceSave" }.flatMap { it.second["ops"] as JsonArray }.associate { it.str("path")!! to it.str("value") }
    private fun exists(tag: String) = runCatching { rule.onNodeWithTag(tag).fetchSemanticsNode() }.isSuccess

    @After fun stop() = job.cancel()

    @Test fun aSpaceShowsItsPicturesSavesEachChangeAndReachesNothingElse() {
        show("space")
        until { exists("space-open") && calls.count { it.first == "spacePicture" } >= 5 }
        shot("space"); dark = true; shot("space-dark"); dark = false; scale = 1.5f; shot("space-large"); scale = 1f
        rule.onNodeWithTag("space-open").performClick()
        until { saved().keys.containsAll(listOf("/seen/own", "/seen/web", "/seen/fetch", "/seen/start")) }
        assertEquals(mapOf("/seen/own" to "320", "/seen/web" to "refused", "/seen/fetch" to "refused", "/seen/start" to "</script>Saturn"), saved())
        until { runCatching { rule.onNodeWithText("Saved on your Mac", substring = true).assertExists() }.isSuccess }
        assertTrue("no change is sent twice", calls.filter { it.first == "spaceSave" }.map { it.second.str("from") }.let { it.size == it.toSet().size })
        rule.onNodeWithTag("space-close").performClick()
        until { !exists("space-close") }
    }

    @Test fun onlyTheOwnerSaysThatItWasSent() {
        handed = "handed-over"
        show("handover-text")
        until { exists("hand-sent") }
        shot("text-back")
        rule.onNodeWithTag("hand-sent").performScrollTo().performClick()
        until { exists("hand-over-done") }
        assertEquals(listOf("sent"), calls.filter { it.first == "outboxMark" }.map { it.second.str("mark") })
        assertTrue("no turn is started", calls.none { it.first == "a2ui.action" })
        shot("text-sent")
    }

    @Test fun cards() {
        var first = true
        for (name in listOf("space-plain", "handover-text", "handover-email", "handover-invite", "watching-fell", "watching-new", "watching-words", "watching-past")) {
            if (System.getProperty("card") ?: InstrumentationRegistry.getArguments().getString("card") ?: "watching-fell" != name) continue
            check(first); first = false
            show(name)
            until { calls.isNotEmpty() || name.startsWith("space") }
            if (name == "watching-past") rule.onNodeWithTag("watching-past").performScrollTo().performClick()
            shot(name); dark = true; shot("$name-dark"); dark = false; scale = 1.5f; shot("$name-large")
        }
    }
}
