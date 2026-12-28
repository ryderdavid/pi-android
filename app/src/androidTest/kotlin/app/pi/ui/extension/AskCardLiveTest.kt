package app.pi.ui.extension

import android.graphics.Bitmap
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.studio.chat.engineLive
import app.pi.studio.chat.openFreshStudioSession
import app.pi.ui.PiSessionViewModel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A permission in a coding chat is a card and no window (openspec assistant-fixes-himself D14). Against `idea-lab.ts`, whose word
 * "archive" makes the agent ask for one; the app is paired to it first (StudioPairingTest). Needs `-e wholeApp yes`.
 */
@RunWith(AndroidJUnit4::class)
class AskCardLiveTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ui = instrumentation.uiAutomation
    private fun until(what: String, seconds: Int = 60, done: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (System.currentTimeMillis() < end) { if (runCatching(done).getOrDefault(false)) return; Thread.sleep(150) }
        shot("failed"); throw AssertionError("timed out: $what")
    }
    private fun shot(name: String) { Thread.sleep(900); File(instrumentation.targetContext.filesDir, "ask-$name.png").outputStream().use { ui.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) } }
    private fun see(text: String): AccessibilityNodeInfo? {
        fun find(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? = if (n == null || (n.isVisibleToUser && n.text?.contains(text) == true)) n else (0 until n.childCount).firstNotNullOfOrNull { find(n.getChild(it)) }
        ui.clearCache(); return find(ui.rootInActiveWindow)
    }
    private fun press(text: String) {
        val at = Rect(); until(text) { see(text)?.also { it.getBoundsInScreen(at) } != null && at.height() > 8 }; Thread.sleep(500); see(text)?.getBoundsInScreen(at)
        ui.executeShellCommand("input tap ${at.centerX()} ${at.centerY()}").close()
    }

    @Test fun aPermissionIsACardInTheConversation() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("wholeApp") == "yes")
        lateinit var vm: PiSessionViewModel
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { vm.state.value.engineLive() }
            instrumentation.runOnMainSync { vm.openFreshStudioSession("repo:reader"); vm.send("archive") }
            until("the card") { see("Archive this chat?") != null && see("Approve") != null }; shot("card")
            // A dialog would be a window of its own, without the page beneath it.
            assertEquals("no window covers the page", true, see("archive") != null && ExtensionAsks.inConversation)
            press("Refuse"); until("answered") { vm.state.value.extensionDialog == null && !vm.state.value.streaming && see("Archive this chat?") == null }; shot("answered")
        }
    }
}
