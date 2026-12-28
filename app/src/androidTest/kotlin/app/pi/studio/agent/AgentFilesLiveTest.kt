package app.pi.studio.agent

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.provider.MediaStore
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.remote.StudioApi
import app.pi.ui.StagedFile
import app.pi.ui.theme.PiTheme
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Attaching files to a message for the assistant, against a real daemon (openspec assistant-attachments):
 * `node pi-remote-daemon/scripts/files-lab.ts 4298`, `adb reverse tcp:4298 tcp:4298`, and `-e filesLab <token it prints>`.
 * Pictures are left in the app's files as files-*.png.
 */
@RunWith(AndroidJUnit4::class)
class AgentFilesLiveTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val arguments = InstrumentationRegistry.getArguments()
    private val token = arguments.getString("filesLab")
    private fun main(work: () -> Unit) = instrumentation.runOnMainSync(work)
    private fun until(done: () -> Boolean) = rule.waitUntil(30_000, done)
    private fun shot(name: String) {
        rule.waitForIdle(); Thread.sleep(600)
        File(context.filesDir, "files-$name.png").outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun picture(sky: Int): Bitmap = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888).also { b ->
        Canvas(b).run { drawColor(sky); drawCircle(860f, 260f, 120f, Paint().apply { color = Color.rgb(250, 220, 140) }); drawRect(0f, 640f, 1200f, 900f, Paint().apply { color = Color.rgb(50, 80, 60) }) }
    }
    @After fun close() { if (token != null) main { AgentStore.leave(chat = true); AgentStore.resetForTest(null) } }

    @Test fun filesGoWithAMessageAndAreShown() {
        assumeTrue(token != null)
        main {
            AgentStore.resetForTest(context); AgentStore.connect(context, StudioApi.debugLoopback("http://127.0.0.1:4298", token!!)); AgentStore.enter(chat = true)
        }
        until { AgentStore.view?.link == "live" }
        runBlocking { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { StudioApi.debugLoopback("http://127.0.0.1:4298", token!!).agentClear("assistant") } }
        until { AgentStore.history.messages.isEmpty() }
        rule.setContent { PiTheme(dark = arguments.getString("light") != "yes") { AgentScreen(PaddingValues(), covered = false, onOpenSessions = {}, onLeave = {}) } }
        shot("box")
        rule.onNodeWithTag("agent-attach").assertIsDisplayed().performClick()
        until { rule.onAllNodesWithText("Local Files").fetchSemanticsNodes().isNotEmpty() }
        assertEquals("he has no workspace", 0, rule.onAllNodesWithText("Workspace Files").fetchSemanticsNodes().size)
        shot("sheet")
        instrumentation.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
        until { rule.onAllNodesWithText("Local Files").fetchSemanticsNodes().isEmpty() }

        // A picture as the photo picker hands it over, and one in a format that no model reads.
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, "files-lab-${System.nanoTime()}.png"); put(MediaStore.Images.Media.MIME_TYPE, "image/png") })!!
        val bmp = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, "files-lab-${System.nanoTime()}.bmp"); put(MediaStore.Images.Media.MIME_TYPE, "image/bmp") })!!
        try {
            for (u in listOf(uri, bmp)) resolver.openOutputStream(u)!!.use { picture(if (u == uri) Color.rgb(70, 110, 170) else Color.rgb(150, 80, 90)).compress(Bitmap.CompressFormat.PNG, 100, it) }
            main { kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).run { launchAttach(uri); launchAttach(bmp) } }
            main { AgentStore.attach("A long report about the garden.pdf", 2_500_000) { ByteArray(2_500_000).inputStream() } }
            until { AgentStore.staged.size == 3 && AgentStore.staged.all { it.transfer == StagedFile.Transfer.Done } }
        } finally { resolver.delete(uri, null, null); resolver.delete(bmp, null, null) }
        assertTrue("nothing he could not read: ${AgentStore.staged.map { it.displayName }}", AgentStore.staged.none { it.displayName.endsWith(".bmp") })
        shot("staged")
        rule.onNodeWithTag("agent-send").performClick()
        until { rule.onAllNodesWithText("Got 3 files.").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(AgentStore.staged.isEmpty())
        until { AgentStore.outbox.isEmpty() }
        assertEquals(1, AgentStore.history.messages.count { it.mine })
        assertEquals(2, rule.onAllNodesWithTag("agent-picture").fetchSemanticsNodes().size)
        rule.onNodeWithText("A long report about the garden.pdf").assertIsDisplayed()
        Thread.sleep(1500); shot("sent")
        rule.onAllNodesWithTag("agent-picture").onFirst().performClick()
        Thread.sleep(1500); shot("viewer")
        instrumentation.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)

        // Taken out again before it is sent.
        main { AgentStore.attach("wrong.txt", 5) { "wrong".byteInputStream() } }
        until { AgentStore.staged.singleOrNull()?.stored != null }
        rule.onAllNodesWithContentDescription("Remove attachment wrong.txt").onFirst().performClick()
        until { AgentStore.staged.isEmpty() }
    }
    private fun kotlinx.coroutines.CoroutineScope.launchAttach(uri: android.net.Uri) { launch { attach(context, uri) } }
}
