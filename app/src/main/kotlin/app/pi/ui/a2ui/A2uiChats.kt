package app.pi.ui.a2ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.pi.i18n.PiLocale
import app.pi.i18n.tr
import app.pi.session.SessionSummary
import app.pi.studio.SCRATCH_WORKSPACE
import app.pi.studio.agent.StudioPlace
import app.pi.studio.agent.StudioPlaces
import app.pi.studio.attention.AttentionKind
import app.pi.studio.attention.StudioAttention
import app.pi.studio.chat.ChatJumps
import app.pi.studio.chat.LocalStudioCanvas
import app.pi.studio.library.SessionLibrarySync
import app.pi.studio.projectLabel
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiTactile
import app.pi.ui.components.PiType
import app.pi.ui.screens.ArchivedSessionsStore
import app.pi.ui.screens.SlimRowContext
import app.pi.ui.screens.SlimRowProject
import app.pi.ui.screens.SlimRowTrailing
import app.pi.ui.screens.SlimSessionRow
import app.pi.ui.screens.archiveReasonLabel
import app.pi.ui.screens.classifySessionArchive
import app.pi.ui.screens.slimAgeLabel
import app.pi.ui.screens.slimGroupColors
import app.pi.ui.screens.slimGroupSegment
import app.pi.ui.screens.slimRowChips
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import dev.ynagai.a2ui.compose.A2uiComponentScope
import dev.ynagai.a2ui.compose.ComponentRenderer
import java.io.File
import java.util.UUID
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Other chats of the owner, as the rows they have in Sessions (openspec chat-cards, board `chat-cards`). The card holds
 * only their ids: what they are called and how they are doing is read from the Mac while it is on screen.
 */
internal object A2uiChats {
    const val MOST = 6
    val renderers: Map<String, ComponentRenderer> = mapOf("Chats" to ComponentRenderer { s, m -> A2Chats(s, m) })

    /** One chat of a card. [file] is null when it does not exist (any more). */
    data class Chat(
        val id: String, val file: String?, val workspaceId: String = "", val cwd: String = "", val name: String? = null, val first: String = "",
        val at: Long = 0, val working: Boolean = false, val attention: AttentionKind? = null, val left: Int? = null, val note: String = "",
    ) {
        fun row() = SessionSummary(
            file = File(file.orEmpty()), id = id, cwd = cwd, cwdShort = cwd, pathShort = file.orEmpty(), startedAt = at, lastActivityAt = at,
            name = name, firstMessage = first, messageCount = 0, parentSession = null,
        )
    }

    fun parse(answer: JsonElement?): List<Chat>? = ((answer as? JsonObject)?.get("chats") as? JsonArray)?.mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        fun text(key: String) = (o[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
        val attention = o["attention"] as? JsonObject
        Chat(
            text("id") ?: return@mapNotNull null, text("file"), text("workspaceId").orEmpty(), text("cwd").orEmpty(), text("name"), text("firstMessage").orEmpty(),
            (o["activeAt"] as? JsonPrimitive)?.doubleOrNull?.toLong() ?: 0L, text("state") == "working",
            (attention?.get("kind") as? JsonPrimitive)?.contentOrNull?.let { wire -> AttentionKind.entries.firstOrNull { it.wire == wire } },
            (attention?.get("left") as? JsonPrimitive)?.intOrNull, text("note").orEmpty(),
        )
    }
}

private const val LOOK_AGAIN_MS = 5_000L

@Composable
private fun A2Chats(scope: A2uiComponentScope, modifier: Modifier) {
    val ids = remember(scope.component) { (scope.component.properties["ids"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.distinct().take(A2uiChats.MOST) }
    if (ids.isEmpty()) return
    val env = LocalA2uiEnv.current
    val store = env?.agent
    // Kept while the row is scrolled away, so that it comes back at its height.
    var answer by rememberSaveable(scope.surfaceId) { mutableStateOf<String?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val chats = remember(answer) { answer?.let { runCatching { A2uiChats.parse(Json.parseToJsonElement(it)) }.getOrNull() } }
    var old by remember { mutableStateOf(false) }
    val attention = StudioAttention.shown
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(ids, env?.connected, attention, lifecycle) {
        if (store == null || env.connected != true) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val out = store.call(scope.surfaceId, UUID.randomUUID().toString(), "chatsLoad", JsonObject(mapOf("ids" to JsonArray(ids.map(::JsonPrimitive)))))
                now = System.currentTimeMillis()
                (out as? A2uiSessionStore.CallOutcome.Value)?.value?.let { answer = it.toString(); old = false }
                // A chat that still runs in an older Mac service cannot say: it will not learn it either.
                if ((out as? A2uiSessionStore.CallOutcome.Failed)?.unreachable == false) { old = true; awaitCancellation() }
                delay(LOOK_AGAIN_MS)
            }
        }
    }
    val context = LocalContext.current
    LaunchedEffect(context) { ArchivedSessionsStore.ensureLoaded(context) }
    val inCodingChat = LocalStudioCanvas.current != null
    val view = LocalView.current
    val wait = if (old) tr("你的 Mac 需要更新，才能显示这个会话。", "Your Mac needs an update to show this chat.") else if (env?.connected == true) tr("正在读取这个会话…", "Looking up this chat…") else tr("连接到你的 Mac 后显示。", "Shows once your Mac is connected.")
    ChatRows(ids, chats, wait, now, modifier) { place ->
        PiTactile.click(view)
        if (inCodingChat) ChatJumps.open(place, scope.surfaceId) else StudioPlaces.show(place)
    }
}

/** The rows of a card. [wait]: what stands in the place of a chat that is not known yet. */
@Composable
internal fun ChatRows(ids: List<String>, chats: List<A2uiChats.Chat>?, wait: String, now: Long, modifier: Modifier = Modifier, onOpen: (StudioPlace) -> Unit) {
    Column(modifier.fillMaxWidth().testTag("chats-card")) {
        ids.forEachIndexed { index, id ->
            val chat = chats?.firstOrNull { it.id == id }
            val position = PiCardGroupPosition.of(index, ids.size)
            when {
                chat == null -> ChatLine(wait, position)
                chat.file == null -> ChatLine(tr("这个会话已经不在了。", "This chat isn’t there any more."), position, "chats-gone")
                else -> ChatRow(chat, position, now) { onOpen(StudioPlace(StudioPlaces.SESSION, chat.row().displayName, chat.workspaceId, chat.file)) }
            }
        }
    }
}

@Composable
private fun ChatRow(chat: A2uiChats.Chat, position: PiCardGroupPosition, now: Long, onOpen: () -> Unit) {
    val row = remember(chat) { chat.row() }
    // The phone knows first what he has just looked at.
    val live = StudioAttention.shown.firstOrNull { it.id == chat.id }
    val scratch = chat.workspaceId == SCRATCH_WORKSPACE
    val project = if (chat.workspaceId.isEmpty()) SlimRowProject(chat.cwd.substringAfterLast('/'), unavailable = true) else SlimRowProject(projectLabel(chat.workspaceId), scratch)
    val archived = classifySessionArchive(
        summary = row, isCurrent = false, isRunning = chat.working, isPinned = chat.id in SessionLibrarySync.record?.pins.orEmpty(),
        projectArchived = !scratch && ArchivedSessionsStore.isProjectArchived(chat.cwd), archivedSessionKeys = ArchivedSessionsStore.archivedSessionKeys,
        autoArchiveDays = ArchivedSessionsStore.autoArchiveDays, keepNamed = ArchivedSessionsStore.autoArchiveKeepNamed, nowMs = now,
    )
    SlimSessionRow(
        title = row.displayName,
        ageText = slimAgeLabel(now - chat.at, PiLocale.isZh),
        countText = "",
        chips = slimRowChips(
            SlimRowContext.Recent, project, running = chat.working, archiveLabel = archived?.let(::archiveReasonLabel),
            attention = live?.kind ?: chat.attention, left = live?.left ?: chat.left,
        ),
        trailing = SlimRowTrailing.Open,
        onOpen = onOpen,
        onLongPress = null,
        onTrailing = onOpen,
        position = position,
        note = live?.text?.takeIf { it.isNotBlank() } ?: chat.note,
    )
}

/** A line in place of a chat that cannot be shown. */
@Composable
private fun ChatLine(text: String, position: PiCardGroupPosition, tag: String = "chats-line") {
    val colors = slimGroupColors()
    Box(
        Modifier.fillMaxWidth().testTag(tag).slimGroupSegment(position, colors.container, colors.border, colors.divider).padding(horizontal = PiSpacing.cardPadding, vertical = PiSpacing.pageHorizontal),
        contentAlignment = Alignment.CenterStart,
    ) { Text(text, style = PiType.caption, color = PiTheme.palette.muted) }
}

private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()
