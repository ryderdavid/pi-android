package app.pi.studio.chat

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.i18n.tr
import app.pi.studio.bench.SpecChat
import app.pi.ui.extension.ExtensionFooterStatusStrip
import app.pi.ui.genui.GenBlock
import app.pi.ui.genui.GenBriefBlock
import app.pi.ui.genui.GenUiHost
import app.pi.ui.genui.LocalGenUiHost
import app.pi.ui.theme.PiTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The brief card with its worker, and the pills of both directions (openspec link-handoff-chats). Pictures go to `files/handoff`. */
@RunWith(AndroidJUnit4::class)
class HandoffLinksUiTest {
    @get:Rule val rule = createComposeRule()

    private fun end(name: String, state: HandoffChatState, brief: String? = null) =
        HandoffChat(SpecChat("/s/2026_$name.jsonl", "repo:x", "/c", name, "", 1, 2), state, brief)

    @Test fun theCardAndThePillsOpenTheirChat() {
        val worker = end("Elements the assistant makes", HandoffChatState.Working, "b1")
        val origin = end("Assistant-made elements for the app and the Mac", HandoffChatState.Idle)
        val brief = GenBlock.Brief("Elements the assistant makes", "pi-studio-extensions", "add-assistant-elements", "New cards without an app update.",
            listOf("Lines format"), listOf("Add the package"), emptyList(), "b1")
        var links by mutableStateOf(HandoffLinks())
        var dark by mutableStateOf(true)
        var scale by mutableFloatStateOf(1f)
        val opened = mutableListOf<String>()
        var setUp = 0
        val host = object : GenUiHost {
            override val canReply = true
            override fun startInCode(brief: GenBlock.Brief) { setUp++ }
            override fun workerOf(brief: GenBlock.Brief) = links.workerFor(brief.fingerprint)?.let { it.forCard { opened += it.name } }
        }
        rule.setContent {
            PiTheme(dark = dark) {
                CompositionLocalProvider(LocalGenUiHost provides host, LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    Column(Modifier.width(380.dp).background(MaterialTheme.colorScheme.surface).padding(vertical = 16.dp).testTag("page"),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        GenBriefBlock(brief, Modifier.padding(horizontal = 12.dp), expanded = false)
                        if (links.any) ExtensionFooterStatusStrip(emptyList(), onHide = null, onOpenHub = {}, leading = { HandoffPills(links) { opened += it.name } })
                    }
                }
            }
        }
        rule.onNodeWithText(tr("设置变更", "Set up change")).performClick()
        assertEquals(1, setUp)
        links = HandoffLinks(source = origin, workers = listOf(worker))
        rule.onNodeWithText(tr("设置变更", "Set up change")).assertDoesNotExist()
        picture("dark")
        rule.onNodeWithText(tr("打开执行对话", "Open worker chat")).performClick()
        rule.onNodeWithText(tr("来自：${origin.name}", "From: ${origin.name}")).performClick()
        assertEquals(listOf(worker.name, origin.name), opened)
        links = HandoffLinks(workers = listOf(worker.copy(state = HandoffChatState.Waiting)))
        dark = false
        scale = 1.5f
        rule.onNodeWithText(tr("执行 · 等你处理：${worker.name}", "Worker · waiting for you: ${worker.name}")).performClick()
        assertEquals(3, opened.size)
        picture("light-large")
    }

    private fun picture(name: String) {
        rule.waitForIdle()
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "handoff").apply { mkdirs() }
        File(dir, "links-$name.png").outputStream().use {
            rule.onNodeWithTag("page").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
