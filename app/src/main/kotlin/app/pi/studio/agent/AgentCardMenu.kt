package app.pi.studio.agent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.protocol.a2ui.A2uiElements
import app.pi.protocol.a2ui.A2uiFenceScan
import app.pi.ui.a2ui.ElementSheet
import app.pi.ui.a2ui.ElementVersionLine
import app.pi.ui.a2ui.rememberElementCard
import app.pi.ui.components.PiIconSquareButton
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiMenu
import app.pi.ui.components.PiMenuItem
import app.pi.ui.components.PiMenuPlacement
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** What the owner reports about a card (openspec assistant-fixes-himself D11). */
internal object CardReport {
    /** What stands between these is a file to the Mac, and so never taken for the owner's words. */
    private const val OPEN = "\n\n<file name=\"card-report.json\">\n"
    private const val CLOSE = "\n</file>"
    private const val SOURCE = 4000
    private const val DATA = 2500

    data class Card(val type: String, val id: String?, val surfaceId: String?)

    /** [text]: the card as it stands in his message, with its fence. */
    fun card(text: String): Card {
        val kind = text.trimStart().trimStart('`', '~').substringBefore('\n').trim().lowercase()
        val body = body(text)
        if (kind != "a2ui") return Card((parse(body)?.get("type") as? JsonPrimitive)?.contentOrNull ?: kind, null, null)
        val surface = A2uiFenceScan.createdSurfaceIds(body).firstOrNull()
        val root = body.lineSequence().firstNotNullOfOrNull { line ->
            ((parse(line)?.get("createSurface") as? JsonObject)?.get("components") as? JsonArray)?.firstOrNull { ((it as? JsonObject)?.get("id") as? JsonPrimitive)?.contentOrNull == "root" } as? JsonObject
        }
        return Card((root?.get("component") as? JsonPrimitive)?.contentOrNull ?: kind, (root?.get("routine") as? JsonPrimitive)?.contentOrNull ?: surface, surface)
    }
    private fun body(text: String) = text.trim().lines().let { l -> l.drop(1).let { if (it.lastOrNull()?.trim()?.all { c -> c == '`' || c == '~' } == true) it.dropLast(1) else it } }.joinToString("\n")
    private fun parse(line: String): JsonObject? = runCatching { AgentJson.parseToJsonElement(line) as? JsonObject }.getOrNull()

    fun message(words: String, text: String, error: String?, data: String?): String {
        val card = card(text)
        val report = buildJsonObject {
            put("type", card.type); card.id?.let { put("id", it) }; card.surfaceId?.let { put("surfaceId", it) }
            error?.let { put("error", it.take(600)) }
            put("card", body(text).take(SOURCE)); data?.let { put("data", it.take(DATA)) }
        }
        // Nothing in the card can end the block.
        return words.trim() + OPEN + report.toString().replace("<", "\\u003c") + CLOSE
    }
    /** What the owner sees of such a message. */
    fun shown(text: String): String = if (text.endsWith(CLOSE)) text.substringBefore(OPEN) else text
}

/** A card of his with its menu: to change what it shows, where it can be changed, and to say that it is broken. */
@Composable
internal fun AgentCard(text: String, content: @Composable () -> Unit) {
    val card = remember(text) { CardReport.card(text) }
    var menu by remember { mutableStateOf(false) }
    var reporting by rememberSaveable { mutableStateOf(false) }
    var about by rememberSaveable { mutableStateOf(false) }
    val talk = LocalAgentTalk.current
    val store = talk.surfaces
    val editor = card.surfaceId?.let { store.editors[it] }
    val element = card.surfaceId?.takeIf { card.type == A2uiElements.FRAME }?.let { rememberElementCard(store, it, talk.live && !talk.busy) }
    Column(Modifier.fillMaxWidth()) {
        content()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { if (element != null) ElementVersionLine(element, talk.live) }
            Box {
            PiIconSquareButton(PiIcons.MoreHorizontal, tr("卡片选项", "Card options"), { menu = true }, Modifier.testTag("card-menu"), tint = PiTheme.palette.muted, size = 48.dp)
            PiMenu(menu, { menu = false }, buildList {
                if (editor == false) add(PiMenuItem(tr("编辑", "Edit"), icon = PiIcons.Edit) { menu = false; store.editors[card.surfaceId] = true })
                if (element?.about != null) add(PiMenuItem(tr("关于这张卡片", "About this card"), icon = PiIcons.Info) { menu = false; about = true })
                add(PiMenuItem(tr("有问题", "Something’s wrong"), icon = PiIcons.Flag) { menu = false; reporting = true })
            }, PiMenuPlacement.Below, alignEnd = true)
            }
        }
    }
    if (about && element != null) ElementSheet(element, talk.live) { about = false }
    if (reporting) ReportSheet({ reporting = false }) { words ->
        reporting = false
        val view = store.view.value
        val error = card.surfaceId?.let { id -> view.fold.failed[id] ?: view.fold.problems.values.flatten().firstOrNull { it.surfaceId == id } }?.describe()
        val data = card.surfaceId?.let { id -> store.renderer.state.surfaces[id]?.dataModel }?.toString()
        talk.say(CardReport.message(words, text, error, data))
    }
}

@Composable
private fun ReportSheet(onDismiss: () -> Unit, onSend: (String) -> Unit) {
    var words by rememberSaveable { mutableStateOf("") }
    PiSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(top = 10.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(PiSpacing.inner)) {
            Text(tr("这张卡片有什么问题？", "What’s wrong with this card?"), Modifier.semantics { heading() }, style = PiType.sectionTitle, color = MaterialTheme.colorScheme.onSurface)
            PiTextField(words, { words = it.take(1000) }, Modifier.fillMaxWidth().testTag("report-words"), placeholder = tr("例如：点“暂停”没有反应", "For example: Pause does nothing"), singleLine = false, maxLines = 6, minHeight = 88.dp)
            Text(tr("卡片的内容会一起发送给他。", "What the card shows is sent to him with it."), style = PiType.caption, color = PiTheme.palette.muted)
            PiPrimaryButton(tr("发送", "Send"), { onSend(words) }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("report-send"), enabled = words.isNotBlank())
        }
    }
}
