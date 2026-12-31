package app.pi.studio.research

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.di.SessionPlace
import app.pi.goldens.ResearchPractice
import app.pi.protocol.AssistantText
import app.pi.protocol.TranscriptItem
import app.pi.protocol.UserMessage
import app.pi.studio.OwnersTheme
import app.pi.studio.agent.AgentStore
import app.pi.ui.PiSessionViewModel
import app.pi.ui.a2ui.A2uiSpacePictures
import app.pi.ui.navigation.AppTab
import app.pi.ui.navigation.AppTabFrame
import app.pi.ui.navigation.AppTabs
import app.pi.ui.theme.applyPiSystemBars
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** openspec research-pages: a page in the chat under a real finger. The clock of the Compose test rule would stand still meanwhile. */
@RunWith(AndroidJUnit4::class)
class PageFingerTest {
    @get:Rule val rule = ActivityScenarioRule(ComponentActivity::class.java)
    private val on = InstrumentationRegistry.getInstrumentation()
    private lateinit var vm: PiSessionViewModel
    private val now = System.currentTimeMillis()
    private val told = StringBuilder()

    @Before fun ready() = rule.scenario.onActivity { a ->
        AgentStore.resetForTest(on.targetContext); vm = PiSessionViewModel(a.application, SessionPlace.Research); AppTabs.place = AppTab.Research
        ResearchPractice.fill(vm, on.targetContext)
        for (f in listOf("seal-diving.jpg", "seal-diving-deep-dive.jpg")) A2uiSpacePictures.put(f, asset(f))
    }.let {}
    @After fun back() { on.runOnMainSync { ResearchPractice.clear(on.targetContext); AgentStore.resetForTest(null); AppTabs.place = AppTab.Agents }; File(on.targetContext.filesDir, "boards").mkdirs(); File(on.targetContext.filesDir, "boards/finger.txt").appendText(told.toString()) }

    private fun asset(name: String) = on.context.assets.open("page/$name").use { it.readBytes() }
    private fun page(n: Int) = AssistantText("a$n", now, "```page\n" + asset("seal.html").decodeToString() + "\n<!-- $n -->\n```\n<!--more-->\nThe rest of answer $n.")
    private fun show(items: List<TranscriptItem>) {
        rule.scenario.onActivity { a ->
            ResearchPractice.put(vm, 3, false, items); applyPiSystemBars(a.window, dark = false)
            a.setContent { OwnersTheme(false) { AppTabFrame(AppTab.Research, {}) { ResearchPage(vm, WindowInsets.statusBars.asPaddingValues(), false) } } }
        }
        Thread.sleep(3500)
    }
    private fun shell(c: String) = on.uiAutomation.executeShellCommand(c).use { ParcelFileDescriptor.AutoCloseInputStream(it).readBytes().decodeToString() }
    private val size by lazy { on.targetContext.resources.displayMetrics.let { it.widthPixels to it.heightPixels } }
    private fun swipe(from: Float, to: Float, ms: Int = 250) { shell("input swipe ${size.first / 2} ${(size.second * from).toInt()} ${size.first / 2} ${(size.second * to).toInt()} $ms"); Thread.sleep(1300) }
    /** Where each running page stands on the screen. */
    private fun tops(): List<Int> { var out = emptyList<Int>(); on.runOnMainSync { out = vm.a2ui.spaceApps.all.values.mapNotNull { it.web }.filter { it.isAttachedToWindow }.map { w: View -> IntArray(2).also(w::getLocationOnScreen)[1] }.sorted() }; return out }
    private fun shot(name: String) = File(on.targetContext.filesDir, "boards").apply { mkdirs() }.let { File(it, "finger-$name.png").outputStream().use { o -> on.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, o) } }
    private fun say(what: String) { told.append(what).append('\n') }

    @Test fun onePage() {
        show(listOf(UserMessage("u1", now, "How do seals hold their breath?"), AssistantText("s1", now, "They store oxygen in blood and muscle."), page(1)))
        val rest = tops(); say("one: at rest $rest"); shot("rest")
        swipe(.35f, .6f); val pulled = tops(); say("one: pulled $pulled"); shot("pulled")
        Thread.sleep(2000); val later = tops(); say("one: two seconds later $later")
        swipe(.6f, .3f); say("one: pushed back ${tops()}")
        assertTrue(told.toString(), pulled.isNotEmpty() && pulled[0] > rest[0] + 100); assertEquals("it stays where he left it. $told", pulled, later)
    }
    @Test fun twoPages() {
        show(listOf(UserMessage("u1", now, "First"), page(1), UserMessage("u2", now, "Second"), page(2)))
        say("two: at rest ${tops()}"); repeat(5) { swipe(.35f, .7f); say("two: pulled ${it + 1} ${tops()}"); shot("two-$it") }
        val up = tops(); Thread.sleep(1500); assertEquals(told.toString(), up, tops())
        repeat(5) { swipe(.7f, .3f) }; say("two: at the end again ${tops()}"); shot("two-end")
    }
    @Test fun plainText() {
        show(listOf(UserMessage("u1", now, "First")) + AssistantText("a1", now, (1..60).joinToString("\n\n") { "Line $it of a plain answer." }))
        shot("plain-rest"); swipe(.35f, .6f); shot("plain-pulled")
    }
}
