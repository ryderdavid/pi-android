package app.pi.ui

import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.studio.chat.engineLive
import app.pi.studio.chat.openFreshStudioSession
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * openspec composer-slash-key, against `pi-remote-daemon/scripts/idea-lab.ts`. Taps the real keys after the app
 * changed workspace. Opt-in (`-e ideaLab yes`), paired as for `StudioMoveTest`.
 */
@RunWith(AndroidJUnit4::class)
class ComposerKeysLiveTest {
    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    private lateinit var vm: PiSessionViewModel

    private fun main(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)
    private fun until(what: String, test: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 45_000
        while (!test()) { check(SystemClock.elapsedRealtime() < end) { "Timed out: $what" }; Thread.sleep(30) }
    }
    private fun find(node: AccessibilityNodeInfo?, test: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        node ?: return null
        if (test(node)) return node
        for (i in 0 until node.childCount) find(node.getChild(i), test)?.let { return it }
        return null
    }
    private fun box(): AccessibilityNodeInfo {
        var node: AccessibilityNodeInfo? = null
        until("message box") { node = find(automation.rootInActiveWindow) { it.isEditable }; node != null }
        return node!!
    }
    private fun shell(command: String) =
        android.os.ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { String(it.readBytes()) }
    private fun keyboard(what: String) = until("keyboard $what") { "mInputShown=true" in shell("dumpsys input_method") }
    private fun labelled(text: String) =
        find(automation.rootInActiveWindow) { it.contentDescription?.toString() == text || it.actionList.any { a -> a.label?.toString() == text } }
    private fun tap(description: String) {
        var node: AccessibilityNodeInfo? = null
        until(description) {
            node = labelled(description)
            while (node != null && !node!!.isClickable) node = node!!.parent
            node != null
        }
        // A finger, not an accessibility click: the keyboard treats them differently.
        val at = android.graphics.Rect().also { node!!.getBoundsInScreen(it) }
        shell("input tap ${at.centerX()} ${at.centerY()}")
        Thread.sleep(700)
    }
    private fun put(text: String, start: Int, end: Int = start) {
        box().performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        box().performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) })
        Thread.sleep(400)
        box().performAction(
            AccessibilityNodeInfo.ACTION_SET_SELECTION,
            Bundle().apply { putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, start); putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, end) },
        )
        Thread.sleep(400)
    }
    private fun shot(name: String) = java.io.File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "commands-$name.png").outputStream()
        .use { automation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    private fun is_(text: String, cursor: Int) {
        assertEquals(text, vm.composerDraft.text.value)
        // The cached copy of the screen can still hold the cursor of the text before.
        val box = box().apply { refresh() }
        assertEquals("cursor in \"$text\" of \"${box.text}\"", cursor, box.textSelectionEnd)
    }

    @Test fun theKeysTypeAtTheCursorAfterAWorkspaceChange() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("ideaLab") == "yes")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            until("attached") { vm.state.value.engineLive() && vm.state.value.meta.sessionId != null }
            for (workspace in listOf("repo:pi-android", "repo:reader")) {
                val before = vm.state.value.meta.sessionId
                main { vm.openFreshStudioSession(workspace) }
                until("opened") { vm.state.value.fresh == null && vm.state.value.engineLive() && vm.state.value.meta.sessionId != before }
                Thread.sleep(1_200)
            }
            main { vm.composerDraft.clear() }
            Thread.sleep(400)
            box().performAction(AccessibilityNodeInfo.ACTION_FOCUS)

            put("read  now", 5); tap("Mention workspace file"); is_("read @ now", 6)

            fun open() { tap("All commands"); until("picker") { labelled("Close commands") != null }; keyboard("in the picker") }
            fun search(text: String) { put(text, text.length) }
            put("look in src for it", 11); open(); shot("picker"); search("btw-lab"); shot("search")
            tap("Choose /btw-lab"); until("typed") { "btw-lab" in vm.composerDraft.text.value }
            Thread.sleep(900); is_("look in src /btw-lab for it", 21)
            check(box().isFocused) { "the message box has the focus again" }
            keyboard("back in the message box")
            shot("typed")

            put("my draft", 8); open(); search("model"); tap("Choose /model"); Thread.sleep(900)
            assertEquals("my draft", vm.composerDraft.text.value)
            shot("model")
            main { InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK) }
            Thread.sleep(700)
            put("my draft", 2); open(); tap("Close commands"); Thread.sleep(500)
            assertEquals("my draft", vm.composerDraft.text.value)
            main { vm.composerDraft.clear() }
        }
    }
}
