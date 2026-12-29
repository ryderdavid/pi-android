package app.pi.ui.a2ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.protocol.AssistantText
import app.pi.protocol.TranscriptItem
import app.pi.ui.render.PiMarkdownText
import app.pi.ui.theme.PiTheme
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A product on a card opens its page (openspec open-links-from-elements). */
@RunWith(AndroidJUnit4::class)
class ElementLinksTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val sent = CopyOnWriteArrayList<String>()
    private val opened = CopyOnWriteArrayList<String>()
    private val list = LazyListState()
    @After fun end() { scope.cancel() }

    private val names = listOf("Copper kettle", "Steel kettle", "Glass kettle")
    private fun card(last: String) = """{"version":"1.0","createSurface":{"surfaceId":"element-picks-1","catalogId":"pi.chat/v1","components":[{"id":"root","component":"Element","name":"ProductPicks","version":2,"title":"Three kettles","child":"c"},{"id":"c","component":"Column","children":["l0","l1","l2"]},""" +
        names.mapIndexed { i, n -> """{"id":"l$i","component":"Link","child":"r$i","url":"${if (i == 2) last else "https://www.shop.example/dp/$i"}","label":"$n"},{"id":"r$i","component":"Column","children":["n$i","p$i"]},{"id":"n$i","component":"Words","text":"$n","role":"heading"},{"id":"p$i","component":"Words","text":"${'$'}${40 + i}, from the shop","role":"caption"}""" }.joinToString(",") + "]}}"

    private fun show(last: String = "https://www.shop.example/dp/2", live: Boolean = true, scale: Float = 1f, handler: UriHandler? = object : UriHandler { override fun openUri(uri: String) { opened += uri } }) {
        val fence = "```a2ui\n${card(last)}\n```"
        val items = MutableStateFlow<List<TranscriptItem>>(listOf(AssistantText("m1", 1, fence)))
        val store = A2uiSessionStore(scope, items, MutableStateFlow(live), { A2uiLink { command, args, _ -> if (args.str("name") != "elementClient") sent += command; JsonObject(emptyMap()) } }, waiting = null)
        rule.setContent {
            PiTheme(dark = true) {
                CompositionLocalProvider(LocalA2uiStore provides { store }, LocalA2uiItemKey provides "m1", LocalUriHandler provides (handler ?: LocalUriHandler.current), LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        LazyColumn(Modifier.fillMaxSize().padding(12.dp), list) { items(12) { Text("Earlier $it", Modifier.padding(16.dp)) }; item { PiMarkdownText(fence) }; items(20) { Text("Later $it", Modifier.padding(16.dp)) } }
                        A2uiLinkConfirm(store)
                    }
                }
            }
        }
        rule.runOnIdle { list.requestScrollToItem(11) }
        rule.waitUntil(8000) { rule.onAllNodes(product(0)).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun product(i: Int) = hasClickAction() and hasContentDescription(names[i], substring = true)
    private fun shot(name: String) { rule.waitForIdle(); Thread.sleep(700); val w = instrumentation.targetContext.resources.configuration.screenWidthDp; File(File(instrumentation.targetContext.getExternalFilesDir(null), "versions").apply { mkdirs() }, "$name-$w.png").outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) } }

    @Test fun eachProductOpensItsOwnPage() {
        show(); shot("links")
        val least = with(rule.density) { 47.5.dp.toPx() }
        for (i in 0..2) { val n = rule.onNode(product(i) and hasContentDescription("opens shop.example", substring = true)).performScrollTo(); assertTrue(n.fetchSemanticsNode().size.height >= least); n.performClick() }
        assertEquals((0..2).map { "https://www.shop.example/dp/$it" }, opened)
        assertEquals("nothing is sent, and the card stays", emptyList<String>(), sent); rule.onNode(product(0)).assertExists()
    }
    @Test fun offlineToo() { show(live = false); rule.onNode(product(1)).performScrollTo().performClick(); assertEquals(1, opened.size) }
    @Test fun largeText() { show(scale = 1.8f); shot("links-large"); rule.onNode(product(2)).performScrollTo().performClick(); assertEquals(1, opened.size) }

    @Test fun anAddressThatCarriesMoreAsksFirst() {
        val url = "https://shop.example/?q=something+private"
        show(last = url)
        rule.onNode(product(2)).performScrollTo().performClick()
        rule.onNodeWithText("Open this link?").assertExists(); rule.onNodeWithText(url).assertExists(); assertTrue(opened.isEmpty())
        rule.onNodeWithText("Open").performClick(); assertEquals(listOf(url), opened)
    }
    @Test fun aWrongAddressShowsTheWordsWithoutALink() {
        val fence = card("http://shop.example/")
        rule.setContent { PiTheme(dark = false) { A2uiStandaloneFence(fence, true, Modifier, interactive = true) } }
        rule.onNodeWithText("Glass kettle").assertExists(); assertTrue(rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().isEmpty())
    }

    @Test fun backReturnsToTheSamePlace() {
        // Asked in the shell: Android does not tell an app which browsers there are.
        val browser = android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("cmd package resolve-activity --brief -a android.intent.action.VIEW -d https://www.shop.example/")).use { it.readBytes().decodeToString() }
        assumeTrue("a browser: $browser", '/' in browser)
        show(handler = null)
        rule.onNode(product(1)).performScrollTo(); val at = rule.runOnIdle { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }
        rule.onNode(product(1)).performClick()
        val activity = rule.activity
        fun until(what: String, done: () -> Boolean) { val end = System.currentTimeMillis() + 15_000; while (!done()) { check(System.currentTimeMillis() < end) { "not in time: $what" }; Thread.sleep(200) } }
        until("the browser is in front") { !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }; Thread.sleep(2500)
        // A browser that is started for the first time may ask things of its own.
        for (n in 1..4) { if (activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) break; instrumentation.uiAutomation.executeShellCommand("input keyevent 4").close(); Thread.sleep(1500) }
        until("back in the chat") { activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        assertEquals(at, rule.runOnIdle { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }); rule.onNode(product(1)).assertExists()
    }
}
