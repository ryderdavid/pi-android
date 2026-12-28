package app.pi.ui.a2ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.theme.PiTheme
import java.io.File
import org.json.JSONArray
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The assistant's own cards as they come from pi-elements (openspec assistant-made-elements). */
@RunWith(AndroidJUnit4::class)
class ElementCardsTest {
    @get:Rule val rule = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun show(name: String, dark: Boolean = false, text: Float = 1f) {
        val all = JSONArray(instrumentation.context.assets.open("a2ui-golden/gallery.json").bufferedReader().readText())
        val fence = (0 until all.length()).map(all::getJSONObject).first { it.getString("name") == name }.getString("fence")
        rule.setContent {
            PiTheme(dark = dark) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, text)) {
                    Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                        Box(Modifier.background(MaterialTheme.colorScheme.background).padding(16.dp).testTag("surface")) { A2uiStandaloneFence(fence, true, Modifier, interactive = true) }
                    }
                }
            }
        }
        rule.waitForIdle()
    }
    private fun keep(name: String) {
        val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "elements").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { rule.onNodeWithTag("surface").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    /** Everything that can be tapped is large enough. */
    private fun targets() {
        val least = with(rule.density) { 47.5.dp.toPx() }
        for (n in rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()) assertTrue("${n.config} is ${n.size}", n.size.height >= least && n.touchBoundsInRoot.width >= least)
    }

    @Test fun aDayOpensInPlace() {
        show("element-agenda"); targets(); keep("agenda-light")
        rule.onAllNodesWithText("Bring the insurance card", substring = true).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        rule.onNode(hasClickAction() and hasText("Dentist", substring = true)).performScrollTo().performClick()
        rule.onNodeWithText("Bring the insurance card", substring = true).assertExists()
        rule.onNodeWithText("Not confirmed").assertExists()
        keep("agenda-open")
        rule.onNode(hasClickAction() and hasText("Dentist", substring = true)).performClick()
        rule.onNodeWithText("Bring the insurance card", substring = true).assertDoesNotExist()
        assertTrue(rule.onAllNodesWithText("Not read yet").fetchSemanticsNodes().size == 2)
    }
    @Test fun dark() { show("element-agenda", dark = true); rule.onNode(hasClickAction() and hasText("Dentist", substring = true)).performScrollTo().performClick(); keep("agenda-dark") }
    @Test fun large() { show("element-agenda", text = 1.8f); targets(); keep("agenda-large") }

    @Test fun everyBlock() {
        show("element-every-block"); targets(); keep("blocks-light")
        rule.onNodeWithText("Tuesday is chosen").assertExists()
        rule.onNodeWithContentDescription("Day 5").assertIsSelected()
        rule.onNodeWithContentDescription("Day 7").performClick().assertIsSelected()
        rule.onNodeWithContentDescription("Day 5").assertIsNotSelected()
        rule.onNodeWithText("Another day, or none").assertExists()
        rule.onNodeWithContentDescription("Day 7").performClick().assertIsNotSelected()
        rule.onNodeWithContentDescription("Moon 30% lit").assertExists()
    }
}

/** Without the Compose rule: its clock stands still while a real finger moves. */
@RunWith(AndroidJUnit4::class)
class ElementScrollTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    /** Six agendas in a chat against words only. Read the numbers with `adb logcat -s ElementCards`. */
    @Test fun framesOfAFlick() {
        val all = JSONArray(instrumentation.context.assets.open("a2ui-golden/gallery.json").bufferedReader().readText())
        val fence = (0 until all.length()).map(all::getJSONObject).first { it.getString("name") == "element-agenda" }.getString("fence")
        val frames = java.util.concurrent.CopyOnWriteArrayList<Long>()
        val meter = android.view.Window.OnFrameMetricsAvailableListener { _, m, _ -> frames += m.getMetric(android.view.FrameMetrics.TOTAL_DURATION) / 100_000 }
        lateinit var list: androidx.compose.foundation.lazy.LazyListState
        androidx.test.core.app.ActivityScenario.launch(androidx.activity.ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.window.addOnFrameMetricsAvailableListener(meter, android.os.Handler(android.os.Looper.getMainLooper()))
                activity.setContentView(androidx.compose.ui.platform.ComposeView(activity).apply {
                    setContent {
                        list = androidx.compose.foundation.lazy.rememberLazyListState()
                        PiTheme(dark = false) {
                            androidx.compose.foundation.lazy.LazyColumn(Modifier.background(MaterialTheme.colorScheme.background), list) {
                                items(120, key = { it }, contentType = { it < 60 && it % 10 == 5 }) { i ->
                                    // The same card under six names.
                                    if (i < 60 && i % 10 == 5) A2uiStandaloneFence(fence.replace("element-cccccccc-1", "element-cccccccc-$i"), true, Modifier.padding(12.dp), interactive = true)
                                    else androidx.compose.material3.Text("Row $i. " + "Some words of an ordinary answer. ".repeat(6), Modifier.padding(12.dp))
                                }
                            }
                        }
                    }
                })
            }
            Thread.sleep(2500)
            fun flick(what: String, from: Int) {
                instrumentation.runOnMainSync { list.requestScrollToItem(from) }; Thread.sleep(900); frames.clear()
                repeat(6) { android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("input swipe 500 1700 500 600 90")).use { it.readBytes() }; Thread.sleep(800) }
                val s = frames.sorted()
                android.util.Log.i("ElementCards", "$what: ${s.size} frames, median ${s[s.size / 2] / 10f} ms, 95% ${s[s.size * 95 / 100] / 10f} ms, worst ${s.last() / 10f} ms")
            }
            repeat(3) { flick("words only", 62); flick("past agendas", 0) }
        }
        assertTrue(frames.isNotEmpty())
    }
}
