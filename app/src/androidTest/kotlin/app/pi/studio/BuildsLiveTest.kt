package app.pi.studio

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.protocol.UserMessage
import app.pi.studio.builds.StudioBuilds
import app.pi.studio.library.sessionRecordKey
import app.pi.ui.NavRequest
import app.pi.ui.PiSessionViewModel
import app.pi.ui.screens.BuildTags
import java.io.File
import java.net.URL
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Changes tab in the whole app (openspec show-builds-in-line). Needs `node pi-remote-daemon/scripts/builds-lab.ts 4199`,
 * `adb reverse` of 4199 and 4200, pairing with repo:other (StudioPairingTest) and `-e buildsLab yes`.
 */
@RunWith(AndroidJUnit4::class)
class BuildsLiveTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun lab(word: String) = JSONObject(URL("http://127.0.0.1:4200/$word").readText())
    private fun until(what: String, ms: Long = 30_000, test: () -> Boolean) = try {
        compose.waitUntil(ms) { test() }
    } catch (e: Throwable) {
        shot("failed"); throw AssertionError("Never: $what. line=${StudioBuilds.line}", e)
    }
    private fun there(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun says(text: String) = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    /** The list below names the same chats. */
    private fun inCard(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(hasTestTag("changes-list")), useUnmergedTree = true)
    private fun shot(name: String) {
        repeat(4) { compose.waitForIdle(); Thread.sleep(200) }
        val i = InstrumentationRegistry.getInstrumentation()
        val dir = File(i.targetContext.filesDir, "builds").apply { mkdirs() }
        File(dir, "live-$name.png").outputStream().use { i.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun askOpenAndEmpty() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("buildsLab") == "yes")
        val i = InstrumentationRegistry.getInstrumentation()
        i.uiAutomation.grantRuntimePermission(i.targetContext.packageName, "android.permission.POST_NOTIFICATIONS")
        val archived = lab("chats").getString("Standing portraits")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var vm: PiSessionViewModel
            scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
            fun drawer() { scenario.onActivity { vm.requestNav(NavRequest.SessionList) }; until("the drawer") { there("sessions-list") } }
            fun chat() = vm.state.value.meta.sessionFile?.let(::sessionRecordKey)
            until("the line", 90_000) { StudioBuilds.line.size == 3 }
            drawer()
            fun changes() {
                assertTrue(!there(BuildTags.CARD))
                compose.onNodeWithText("Changes").performClick()
                until("changes") { there("changes-list") }
            }
            changes()
            until("queued work") { says("Following another copy") }
            inCard("Following another copy").assertIsDisplayed()
            inCard("Started outside a chat").assertIsDisplayed()
            shot("open")

            // The chat that is asked is archived, and its process gets the message without being on screen.
            val before = chat()
            compose.onAllNodesWithTag(BuildTags.ASK)[0].performClick()
            until("asked") { says("Asked") }
            assertEquals("the chat on screen stays", before, chat())
            shot("asked")

            inCard("Standing portraits").performClick()
            until("detail") { there("change-detail") }
            compose.onNodeWithTag("linked-$archived").performScrollTo().performClick()
            until("the archived chat opens") { chat() == archived && vm.state.value.fresh == null }
            until("the drawer closes") { !there("change-detail") }
            until("the message is in it") { vm.state.value.transcript.any { it is UserMessage && it.text.contains("\"Following another copy\" (branch follow-other-copy") } }
            assertEquals("asked once", 1, vm.state.value.transcript.count { it is UserMessage && it.text.contains("Ask this chat to add it") })
            shot("chat")

            // Ready work, ticked and sent as one build (openspec send-ready-builds).
            i.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            until("Back returns to the detail") { there("change-detail") }
            i.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            until("two are ready") { compose.onAllNodesWithTag(BuildTags.TICK).fetchSemanticsNodes().size == 2 }
            compose.onAllNodesWithTag(BuildTags.TICK)[0].performScrollTo().performClick(); compose.onAllNodesWithTag(BuildTags.TICK)[1].performScrollTo().performClick()
            shot("ticked")
            compose.onNodeWithTag(BuildTags.SEND).performScrollTo().performClick()
            until("it is in line") { StudioBuilds.line.size == 4 && StudioBuilds.ready.isEmpty() }
            assertEquals("Files for the assistant, Quotes in the box", StudioBuilds.line.last().name)
            until("the card shows it") { !there(BuildTags.TICK) }
            shot("sent")
            inCard("Files for the assistant").performScrollTo().performClick()
            val lead = lab("chats").getString("Files for the assistant")
            until("lead chat") { there("linked-$lead") }
            compose.onNodeWithTag("linked-$lead").performScrollTo().performClick()
            until("the leading chat has the message") { vm.state.value.transcript.any { it is UserMessage && it.text.contains("It is not a yes to install") } }

            drawer()
            changes()
            lab("merge")
            until("the warning goes") { says("Contains the build ahead") }
            lab("empty")
            until("no outstanding builds") { StudioBuilds.line.isEmpty() && !there(BuildTags.ASK) }
            assertTrue(there("changes-list"))
            shot("none")

            // Nobody said anything: the Mac finds it (openspec find-finished-work).
            lab("out")
            until("found work", 60_000) { StudioBuilds.ready.any { it.name == "files" } && there("changes-list") }
            shot("found")
        }
    }
}
