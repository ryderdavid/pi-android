package app.pi.studio

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.protocol.UserMessage
import app.pi.studio.chat.engineLive
import app.pi.studio.chat.filesNotReady
import app.pi.studio.chat.sendingTo
import app.pi.ui.PiSessionViewModel
import app.pi.ui.StagedFile
import app.pi.ui.screens.displayNameOf
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * openspec upload-attachments 3.2, against `pi-remote-daemon/scripts/idea-lab.ts`. Opt-in
 * (`-e ideaLab yes`), paired as for `StudioMoveTest`. Files are shared into the real composer. With
 * `-e cut yes` the connection to the daemon must break once during the second, larger file.
 */
@RunWith(AndroidJUnit4::class)
class StudioAttachmentLiveTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private lateinit var vm: PiSessionViewModel
    private val sendButton = SemanticsMatcher("Send button") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Send" }
    private val made = mutableListOf<Uri>()

    private fun document(name: String, size: Int): Pair<Uri, String> {
        val bytes = ByteArray(size).also { java.util.Random(size.toLong()).nextBytes(it) }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, name); put(MediaStore.Downloads.MIME_TYPE, "application/zip") })!!
        context.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
        made += uri
        return uri to MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun share(uri: Uri) = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, uri)

    private fun until(what: String, ms: Long = 60_000, test: () -> Boolean) {
        // Not a sleeping loop: the test clock draws frames only while the rule is waiting.
        try { rule.waitUntil(ms) { test() } } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            throw AssertionError("Timed out: $what; files=${vm.composerDraft.files.value} notices=${vm.state.value.notices.map { it.message }}", e)
        }
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        File(context.getExternalFilesDir(null), "$name.png").outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val file: StagedFile? get() = vm.composerDraft.files.value.singleOrNull()
    private fun said() = vm.state.value.transcript.filterIsInstance<UserMessage>().map { it.text }

    @Test fun sharedFilesReachTheMacAndADroppedOneCanBeRetried() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("ideaLab") == "yes")
        try {
            val (small, smallHash) = document("Plan notes (1).zip", 700_000)
            // Not `use`: a share relaunches this singleTask activity with another intent, which the scenario cannot follow to its end.
            ActivityScenario.launch(MainActivity::class.java).let { scenario ->
                scenario.onActivity { vm = ViewModelProvider(it)[PiSessionViewModel::class.java] }
                until("attached") { vm.state.value.engineLive() && vm.state.value.meta.sessionId != null }
                val offer = { uri: Uri -> scenario.onActivity { it.startActivity(share(uri).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)) } }
                offer(small)
                until("small file sent") { file?.transfer == StagedFile.Transfer.Done }
                shot("attach-1-arrived")
                val first = file!!.relativePath
                assertTrue(first, first.startsWith("/") && first.endsWith("/" + displayNameOf(context, small)))
                rule.onNode(sendButton).performClick()
                until("message") { said().any { first in it } }
                assertTrue(vm.composerDraft.files.value.isEmpty())
                Log.i("AttachLive", "RESULT $smallHash $first")

                val (big, bigHash) = document("Big one.zip", 24_000_000)
                val before = said().size
                offer(big)
                until("progress") { ((file?.transfer as? StagedFile.Transfer.Sending)?.fraction ?: 0f) > 0.02f }
                shot("attach-2-sending")
                rule.onNode(sendButton).performClick()
                rule.waitForIdle()
                assertEquals("nothing is sent while its file is on the way", before, said().size)
                assertTrue(vm.state.value.notices.any { "still on its way" in it.message })
                if (args.getString("cut") == "yes") {
                    until("dropped") { file?.transfer is StagedFile.Transfer.Failed }
                    shot("attach-3-failed")
                    assertEquals(StagedFile.Transfer.Failed(StagedFile.Reason.Connection), file!!.transfer)
                    rule.onNodeWithText("Didn't reach your Mac. Tap to retry").performClick()
                }
                until("big file sent") { file?.transfer == StagedFile.Transfer.Done }
                assertEquals(null, filesNotReady(vm.composerDraft.files.value, vm.sendingTo()))
                val second = file!!.relativePath
                until("idle again") { vm.state.value.engineLive() }
                rule.onNode(sendButton).performClick()
                until("second message") { said().any { second in it } }
                assertEquals(0, rule.onAllNodesWithText("Big one.zip").fetchSemanticsNodes().size)
                Log.i("AttachLive", "RESULT $bigHash $second")
                scenario.onActivity { it.finish() }
            }
        } finally { made.forEach { context.contentResolver.delete(it, null, null) } }
    }
}
