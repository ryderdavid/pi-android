package app.pi.studio

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.studio.chat.engineLive
import app.pi.ui.NavRequest
import app.pi.ui.PiSessionViewModel
import java.io.File
import java.net.URL
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Checklists answered from Changes, in the whole app (openspec answer-checks-in-changes). Needs
 * `node pi-remote-daemon/scripts/checks-lab.ts 4199`, `adb reverse` of 4199 and 4200, pairing with repo:other and `-e checksLab yes`.
 */
@RunWith(AndroidJUnit4::class)
class ChecksLiveTest {
    @get:Rule val compose = createEmptyComposeRule()
    private lateinit var vm: PiSessionViewModel
    private lateinit var scenario: ActivityScenario<MainActivity>

    private fun lab(chat: String) = JSONObject(URL("http://127.0.0.1:4200/$chat").readText())
    private fun until(what: String, ms: Long = 30_000, test: () -> Boolean) = try {
        compose.waitUntil(ms) { test() }
    } catch (e: Throwable) { shot("failed"); throw AssertionError("Never: $what", e) }
    private fun there(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun says(text: String) = compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun tap(text: String) = compose.onAllNodesWithText(text, useUnmergedTree = true)[0].performClick()
    private fun shot(name: String) {
        repeat(4) { compose.waitForIdle(); Thread.sleep(200) }
        val i = InstrumentationRegistry.getInstrumentation()
        val dir = File(i.targetContext.filesDir, "checks").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { i.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Before fun start() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("checksLab") == "yes")
        val i = InstrumentationRegistry.getInstrumentation()
        i.uiAutomation.grantRuntimePermission(i.targetContext.packageName, "android.permission.POST_NOTIFICATIONS")
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
        until("attached", 90_000) { vm.state.value.engineLive() }
    }
    private fun change(title: String) {
        scenario.onActivity { vm.requestNav(NavRequest.SessionList) }
        until("the tabs") { says("Changes") }
        tap("Changes")
        until("the change", 60_000) { says(title) }
        tap(title)
        until("its detail") { there("change-detail") }
    }
    private fun arrives(title: String, button: String) {
        change(title)
        if (button != "It works") { until("Sign off") { there("signoff-open") }; compose.onNodeWithTag("signoff-open").performClick() }
        until("the way there") { says(button) }
        tap(button)
        until("the checklist is loaded", 40_000) { there("signoff:item-1") }
        Thread.sleep(2500)
        compose.onNodeWithTag("signoff:item-1", useUnmergedTree = true).assertIsDisplayed()
    }

    private val way = InstrumentationRegistry.getArguments().getString("way") ?: "Open in chat"
    @Test fun aNearChecklistIsShown() { arrives("A list of colours", way); shot("near") }
    @Test fun aFarChecklistIsShown() { arrives("A calmer theme", way); shot("far") }

    /** Answered without leaving Changes; what the chat got is read from its file on the Mac. */
    @Test fun answeredInChanges() {
        change("Files in a chat")
        until("Sign off") { there("signoff-open") }
        compose.onNodeWithTag("signoff-open").performClick()
        shot("unfolded")
        compose.onNodeWithContentDescription("A file opens: works").performClick()
        compose.onNodeWithContentDescription("A picture shows: problem").performClick()
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("signoff-note:item-2"))).performTextInput("It stays grey")
        compose.onNodeWithTag("signoff-send").performScrollTo().performClick()
        until("the chat has it") { lab("three").getJSONArray("answers").length() == 1 }
        val got = lab("three").getJSONArray("answers").getJSONObject(0)
        assertEquals("""["item-1"]""", got.getJSONArray("works").toString())
        assertEquals("It stays grey", got.getJSONArray("problems").getJSONObject(0).getString("note"))
        assertEquals("""["item-3"]""", got.getJSONArray("waiting").toString())
        // The real package has recorded it, and only what was not tried is still asked, here.
        until("recorded") { lab("three").getJSONObject("check").getJSONArray("items").let { it.getJSONObject(0).getString("state") == "works" && it.getJSONObject(1).getString("state") == "problem" } }
        // The page asks every eight seconds, by the clock of the test, which hardly moves while it waits.
        until("one is left") { compose.mainClock.advanceTimeBy(1_000); Thread.sleep(300); there("change-detail") && !there("signoff:item-1") && says("Sending is quick") }
        shot("answered")
    }
}
