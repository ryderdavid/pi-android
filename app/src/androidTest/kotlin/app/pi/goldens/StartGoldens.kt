package app.pi.goldens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.engine.EngineFailure
import app.pi.engine.EngineFailureKind
import app.pi.runtime.RuntimeProvisioner
import app.pi.ui.Boot
import app.pi.ui.a2ui.A2uiStandaloneFence
import app.pi.ui.screens.BootScreen
import app.pi.protocol.TranscriptItem
import app.pi.ui.a2ui.A2uiChats
import app.pi.ui.a2ui.A2uiLink
import app.pi.ui.a2ui.A2uiSessionStore
import app.pi.ui.a2ui.A2uiSpaceApps
import app.pi.ui.a2ui.A2uiSpaceScreen
import app.pi.ui.a2ui.A2uiSpaceTalk
import app.pi.ui.a2ui.A2uiSpaceWaiting
import app.pi.ui.a2ui.ChatRows
import app.pi.ui.a2ui.SpaceSaid
import androidx.compose.runtime.remember
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

internal fun start() = listOf(
    Golden("start/choose", "First start: choose a system") { BootScreen(Boot.ChooseSystem, {}, {}) },
    Golden("start/working", "First start: setting up") { BootScreen(Boot.Working(RuntimeProvisioner.Step("Unpacking Ubuntu", 2, 5, "2,340 of 5,120 files", 0.45f)), {}, {}) },
    Golden("start/failed", "The engine did not start") { BootScreen(Boot.Failed(EngineFailure(EngineFailureKind.InsufficientStorage, title = "Not enough storage", explanation = "The system needs about 1.2 GB. Free some space and try again.", detail = "ENOSPC: no space left on device")), {}, {}) },
)

/** Every kind of card the app draws, with the fences of the protocol's own tests. */
internal fun cards(): List<Golden> {
    val all = JSONArray(InstrumentationRegistry.getInstrumentation().context.assets.open("a2ui-golden/gallery.json").bufferedReader().readText())
    return pages() + (0 until all.length()).map { all.getJSONObject(it) }.map { card ->
        val name = card.getString("name"); val fence = card.getString("fence")
        Golden("cards/$name", "Card: " + name.replace('-', ' ')) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).verticalScroll(rememberScrollState()).padding(16.dp)) { A2uiStandaloneFence(fence, closed = true, modifier = Modifier, interactive = true) }
        }
    }
}

/** Pages the assistant made, with the frame the app puts around them. */
private const val PAGE = """<style>html{background:#F2F4EC}body{background:#F2F4EC;color:#1D2A1A;font:18px sans-serif;padding:20px 16px}h1{font-size:30px;margin:70px 0 14px}p{padding:17px 2px;margin:0;border-bottom:1px solid #ccd3c4}</style><h1>5 to pack</h1><p>Head torch</p><p>Red blanket</p><p>Binoculars</p><p>Power bank</p><p>Thermos</p>"""
private fun pages(): List<Golden> {
    val on = InstrumentationRegistry.getInstrumentation(); var shown: A2uiSessionStore? = null
    val talk = object : A2uiSpaceTalk {
        override val name = "Cpt. Barnacles"; override val ready = true; override val busy = false; override val last = SpaceSaid("m1", "Here it is.")
        override fun say(text: String) = Unit
    }
    return listOf(
        Golden("cards/chats-found", "Card: chats it has found") {
            val found = remember { A2uiChats.parse(json("""{"chats":[{"id":"one","file":"/s/x_one.jsonl","workspaceId":"repo:reader","cwd":"/Users/you/Code/reader","name":"Offline search finds highlights","activeAt":${now() - 2 * HOUR},"state":"working","note":"The index holds highlights now. Next are the notes."},
                {"id":"two","file":"/s/x_two.jsonl","workspaceId":"repo:keyboard","cwd":"/Users/you/Code/keyboard","name":"Keyboard lags on the first letter","activeAt":${now() - 3 * DAY},"state":"waiting","attention":{"kind":"answer"},"note":"Shall I keep the sound of the keys?"},{"id":"three","gone":true}]}""")) }
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).padding(16.dp)) { ChatRows(listOf("one", "two", "three"), found, "", now()) {} }
        },
        Golden("cards/canvas-open", "Card: a small page in full", false, then = { settle(2_000) }) { Hidden("app.pi.ui.a2ui.A2uiCanvasKt", "A2uiCanvasSheet", "Cabin weekend", null, PAGE, {}, null) },
        Golden("cards/space-open", "A page of the assistant in full", false, then = {
            settle(2_500)
            // The app sometimes gives this room to a page that is being replaced ("starts underneath the back button" in Beads). The golden shows how it is meant.
            onMain { shown!!.spaceApps.of("cabin-0a1b").let { app -> app.javaClass.getDeclaredMethod("giveRoom").apply { isAccessible = true }.invoke(app) } }; settle(800)
        }) {
            val store = remember {
                A2uiSessionStore(CoroutineScope(SupervisorJob() + Dispatchers.Main), MutableStateFlow(emptyList<TranscriptItem>()), MutableStateFlow(true), { A2uiLink { _, _, _ -> json("""{"agentFunctionResponse":{"value":{"rev":1,"data":{},"html":${JSONObject.quote(PAGE)}}}}""") } }, waiting = A2uiSpaceWaiting(File(on.targetContext.cacheDir, "spaces-golden").apply { deleteRecursively() }))
                    .also { shown = it; it.spaceApps.open = A2uiSpaceApps.Open("cabin-0a1b", "Cabin weekend") }
            }
            A2uiSpaceScreen(store) { talk }
        },
    )
}
