package app.pi.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.i18n.tr
import app.pi.protocol.PiImage
import app.pi.studio.SCRATCH_WORKSPACE
import app.pi.studio.chat.holdForFiles
import app.pi.ui.NavRequest
import app.pi.ui.PiSessionViewModel
import app.pi.ui.StartChoice
import app.pi.ui.blocks.PiImageViewer
import app.pi.ui.chat.ModelPickerSheet
import app.pi.ui.chat.ThinkingPickerSheet
import app.pi.ui.chat.composePromptWithFiles
import app.pi.ui.components.PiComposerAttachButton
import app.pi.ui.components.PiComposerSendButton
import app.pi.ui.components.PiComposerShell
import app.pi.ui.components.PiComposerText
import app.pi.ui.components.PiDockWords
import app.pi.ui.components.PiMenu
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiMenuItem
import app.pi.ui.components.PiMenuPlacement
import app.pi.ui.components.PiQuietPill
import app.pi.ui.components.composerHintColor
import app.pi.ui.components.composerTextStyleOf
import app.pi.ui.components.piComposerCrown
import app.pi.ui.models.ModelNames
import app.pi.ui.models.ModelPill
import app.pi.settings.readString
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** What the bar shows of itself while it moves into the chat. */
@Immutable
internal data class StartBarLook(val project: String, val text: String, val model: ModelPill?, val effort: String, val thinks: Boolean, val idea: Boolean?)

private enum class StartSheet { Model, Effort, Idea, Attach }

/** What the bar needs of the app's state, which changes with every word of an answer. */
private data class StartFacts(val meta: PiSessionViewModel.EngineMeta, val models: List<app.pi.protocol.PiResponses.ModelInfo>, val busy: Boolean, val idea: Boolean?)
private fun PiSessionViewModel.UiState.startFacts() = StartFacts(meta, models, busy != null, ext.ideaMode)

/**
 * At the bottom of the list (openspec start-bar): "Start something new in" and a project. Tapped, it is a small composer for
 * a chat that does not exist yet. [onSend] says whether the chat began.
 */
@Composable
internal fun StartBar(
    session: PiSessionViewModel,
    project: SessionGroup?,
    projects: List<SessionGroup>,
    mac: app.pi.remote.StudioApi?,
    onProject: (SessionGroup) -> Unit,
    onSend: (String, List<PiImage>, StartChoice) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val facts by remember(session) { session.state.map { it.startFacts() }.distinctUntilChanged() }.collectAsStateWithLifecycle(session.state.value.startFacts())
    var text by session.startDraft.text
    var pictures by session.startDraft.attachments
    var files by session.startDraft.files
    var choice by session.startChoice

    // Pi's default for new chats, where it can be told; the model on screen otherwise.
    val usual = remember(facts.models, facts.meta.model) {
        val store = session.settingsStore
        val id = store.readString("defaultModel"); val provider = store.readString("defaultProvider")
        facts.models.firstOrNull { it.id == id && it.provider == provider } ?: facts.meta.model
    }
    val model = choice.model ?: usual
    val levels = model?.supportedThinkingLevels?.ifEmpty { null } ?: facts.meta.thinkingLevels
    val effort = choice.effort ?: remember(facts.meta.thinkingLevel) { session.settingsStore.readString("defaultThinkingLevel") }?.takeIf { levels.isEmpty() || it in levels } ?: facts.meta.thinkingLevel
    val thinks = model?.reasoning == true || levels.size > 1
    val idea = if (facts.idea == null) null else choice.idea ?: (project?.workspaceId == SCRATCH_WORKSPACE)
    val pill = remember(model, facts.models) { model?.let { ModelNames.pill(it.provider, it.id, it.name, facts.models) } }

    var focused by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<StartSheet?>(null) }
    var picking by remember { mutableStateOf(false) }
    var taking by remember { mutableIntStateOf(0) }
    var folders by remember(mac) { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var viewed by remember { mutableStateOf<Int?>(null) }
    val empty = text.isBlank() && pictures.isEmpty() && files.isEmpty() && taking == 0
    // Something of its own is in front of it, and it goes on afterwards.
    var away by remember { mutableStateOf(false) }
    val open = focused || !empty || away
    val opened by animateFloatAsState(if (open) 1f else 0f, PiMotion.standard(), label = "startBar")

    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val field = remember { FocusRequester() }
    val window = LocalWindowInfo.current
    var resumed by remember { mutableIntStateOf(0) }
    fun resume() { resumed++ }
    LaunchedEffect(resumed) {
        if (resumed == 0 || folders) return@LaunchedEffect
        snapshotFlow { window.isWindowFocused }.first { it }
        if (picking) return@LaunchedEffect
        runCatching { field.requestFocus() }; keyboard?.show()
        withTimeoutOrNull(800) { snapshotFlow { ime.getBottom(density) > 0 }.first { it } }
        away = false
    }
    // The keyboard is gone, not only on its way back from a sheet, and nothing was written: back to the one line.
    val idle by rememberUpdatedState(empty && !away)
    LaunchedEffect(Unit) {
        var up = false
        snapshotFlow { ime.getBottom(density) > 0 }.collectLatest { now -> if (now) up = true else if (up) { delay(250); up = false; if (idle) focus.clearFocus() } }
    }
    fun show(next: StartSheet) { away = true; sheet = next }
    fun close() { sheet = null; if (!picking) resume() }

    fun take(uris: List<Uri>) {
        picking = false; resume()
        if (uris.isEmpty()) return
        taking++
        scope.launch { try { session.takeAttachments(context, uris, session.startDraft, session.startUploads, model) } finally { taking-- } }
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(AttachmentBudget.MAX_PI_SIZED_IMAGES.coerceAtLeast(2))) { take(it) }
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { take(it) }

    var bar by remember { mutableStateOf(Rect.Zero) }
    var words by remember { mutableStateOf(Offset.Zero) }
    fun send() {
        if (session.holdForFiles(files)) return
        val sent = files
        StartHandover.begin(StartBarLook(project?.label.orEmpty(), text, pill, effort, thinks, idea), bar, words)
        if (!onSend(composePromptWithFiles(text.trim(), sent.map { it.relativePath }), pictures, choice)) return StartHandover.end()
        session.startUploads.sent(sent)
        session.startDraft.clear(); choice = StartChoice()
        focus.clearFocus()
    }

    Column(modifier.graphicsLayer { alpha = if (StartHandover.covers) 0f else 1f }) {
        PiDockWords(shown = pictures.isNotEmpty() || files.isNotEmpty() || taking > 0) {
            ComposerAttachments(
                attachments = pictures, onAttachments = { pictures = it }, stagedFiles = files,
                onRemoveStagedFile = { i -> files.getOrNull(i)?.let { f -> files = files - f; session.startUploads.discard(listOf(f)); f.hostPath?.let { java.io.File(it).delete() } } },
                onRetryStagedFile = { f -> f.uploadId?.let(session.startUploads::retry) },
                processingAttachmentsCount = taking, showNonVisionWarning = model?.acceptsImages == false,
                onPreviewAttachment = { viewed = it; away = true },
                onClearAllAttachments = { val all = files; pictures = emptyList(); files = emptyList(); session.startUploads.discard(all); all.forEach { f -> f.hostPath?.let { java.io.File(it).delete() } } },
            )
        }
        val says = if (project == null) tr("开始新的对话", "Start something new") else tr("在 ${project.label} 中开始新的对话", "Start something new in ${project.label}")
        // The menu belongs to the whole bar, so that it stands above it.
        Box(Modifier.padding(start = PiSpacing.composerPageMargin, end = PiSpacing.composerPageMargin, bottom = PiSpacing.composerBottomGap)) {
        PiComposerShell(focused = focused, busy = false, modifier = Modifier.onGloballyPositioned { bar = it.boundsInRoot() }.testTag("sessions-entry")) {
            StartBarBody(
                opened = { opened }, closing = { 0f }, modifier = Modifier.piComposerCrown(focused = focused),
                phrase = { StartPhrase(project != null) },
                project = {
                    if (project != null) {
                        val tells = tr("在 ${project.label} 中开始，点按更改", "Starts in ${project.label}. Tap to change")
                        PiQuietPill(project.label, Modifier.semantics { contentDescription = tells }.testTag("sessions-entry-project"), enabled = mac != null || projects.size > 1) { away = open; choosing = true }
                    }
                },
                model = {
                    UnifiedModelThinkingCapsule(
                        model = pill, thinkingLevel = effort, thinkingSupported = thinks,
                        onOpenModel = { session.refreshModels(); show(StartSheet.Model) }, onCycleModel = { session.refreshModels(); show(StartSheet.Model) },
                        onCycleThinking = { if (levels.isNotEmpty()) choice = choice.copy(effort = levels[(levels.indexOf(effort) + 1) % levels.size], keepEffort = false) },
                        onPickThinking = { show(StartSheet.Effort) },
                    )
                },
                idea = { if (idea != null) IdeaModeChip(on = idea, onToggle = { choice = choice.copy(idea = !idea) }, onInfo = { show(StartSheet.Idea) }) },
                field = {
                    PiComposerText(text, { text = it }, tr("发消息给 pi…", "Message pi…"),
                        Modifier.focusRequester(field).onGloballyPositioned { words = it.positionInRoot() }.testTag("sessions-entry-field").semantics { contentDescription = says }, onFocus = { focused = it })
                },
                attach = { PiComposerAttachButton(tr("添加图片或文件", "Attach image or file"), { show(StartSheet.Attach) }, Modifier.testTag("sessions-entry-attach")) },
                send = { PiComposerSendButton(ready = !empty && taking == 0 && project != null, label = tr("开始新对话", "Start a new chat"), onSend = ::send, modifier = Modifier.testTag("sessions-entry-send")) },
            )
        }
        if (project != null) {
            val add = if (mac == null) emptyList() else listOf(PiMenuItem(tr("新建项目…", "New project…"), icon = PiIcons.Add) { folders = true })
            PiMenu(choosing, { choosing = false; if (away) resume() }, add + projects.mapIndexed { i, p ->
                PiMenuItem(p.label, selected = projectKeyOf(p) == projectKeyOf(project), dividerBefore = i == 0 && add.isNotEmpty()) { choosing = false; onProject(p); if (away) resume() }
            }, PiMenuPlacement.Above, Modifier.testTag("sessions-projects"))
        }
        }
    }

    if (folders && mac != null) {
        MacProjectPicker(mac::folderLevel, mac::useFolder, onDismiss = {
            folders = false
            if (away) resume()
        }) { folder, entries ->
            app.pi.studio.StudioProjects.update(mac.host, entries)
            onProject(SessionGroup(folder.path, folder.name.substringAfterLast('/'), emptyList(), current = false, workspaceId = folder.id))
            folders = false
            resume()
        }
    }
    when (sheet) {
        StartSheet.Model -> ModelPickerSheet(
            models = facts.models, current = model, busy = facts.busy,
            onPick = { m, keep -> choice = choice.copy(model = m, keepModel = keep, effort = choice.effort?.takeIf { it in m.supportedThinkingLevels }); close() },
            onRefresh = { session.refreshModelsCatalog() }, onDismiss = ::close,
            onManageProviders = { session.requestNav(NavRequest.SettingsFocus("hub:models")) },
            scopedModelCount = facts.meta.scopedModelCount, onManageScopedModels = { session.requestNav(NavRequest.SettingsFocus("hub:scoped-models")) },
        )
        StartSheet.Effort -> ThinkingPickerSheet(levels = levels, current = effort, onPick = { level, keep -> choice = choice.copy(effort = level, keepEffort = keep) }, onDismiss = ::close)
        StartSheet.Idea -> IdeaModeSheet(on = idea == true, onToggle = { choice = choice.copy(idea = it) }, onDismiss = ::close)
        StartSheet.Attach -> {
            val copied = remember { copiedPicture(context) }
            AttachmentPickerSheet(
                hasClipboardImage = copied != null, stagedCount = pictures.size, maxPerMessage = model?.inputLimits?.images?.maxPerMessage,
                onPickPhotos = { picking = true; away = true; photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                onPickFiles = { picking = true; away = true; documents.launch(arrayOf("*/*")) },
                onPasteClipboardImage = { copiedPicture(context)?.let { take(listOf(it)) } },
                onInsertMention = null, onDismiss = ::close,
            )
        }
        null -> Unit
    }
    viewed?.let { i -> if (i in pictures.indices) PiImageViewer(pictures, i, onDismiss = { viewed = null; resume() }, onMessage = { session.notifyUser(it) }) }
}

private fun copiedPicture(context: Context): Uri? {
    val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip ?: return null
    return (0 until clip.itemCount).firstNotNullOfOrNull { i -> clip.getItemAt(i)?.uri?.takeIf { context.contentResolver.getType(it).orEmpty().startsWith("image/") } }
}

@Composable
private fun StartPhrase(named: Boolean) = Text(
    if (named) tr("开始新的对话，项目", "Start something new in") else tr("开始新的对话", "Start something new"),
    // The field under it says the same.
    Modifier.clearAndSetSemantics { }, style = composerTextStyleOf(PiTheme.text.prose), color = composerHintColor(), maxLines = 1, overflow = TextOverflow.Ellipsis,
)

/** The bar between the list and the chat, above both. */
@Composable
internal fun StartHandoverLayer() {
    val look = StartHandover.look ?: return
    StartHandover.Run()
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().clearAndSetSemantics { }.onGloballyPositioned { origin = it.positionInRoot() }) {
        PiComposerShell(
            focused = false, busy = false,
            modifier = Modifier.layout { measurable, _ ->
                val at = StartHandover.bar
                val placed = measurable.measure(Constraints.fixed(at.width.roundToInt(), at.height.roundToInt()))
                layout(placed.width, placed.height) { placed.place((at.left - origin.x).roundToInt(), (at.top - origin.y).roundToInt()) }
            }.graphicsLayer { alpha = 1f - ((StartHandover.progress - 0.6f) / 0.35f).coerceIn(0f, 1f) },
        ) {
            StartBarBody(
                opened = { 1f }, closing = { StartHandover.progress }, modifier = Modifier.fillMaxHeight().piComposerCrown(focused = false),
                phrase = { }, project = { PiQuietPill(look.project, ring = { StartHandover.progress / 0.6f }) { } },
                model = { UnifiedModelThinkingCapsule(look.model, look.effort, look.thinks, {}, {}, {}, {}) },
                idea = { if (look.idea != null) IdeaModeChip(look.idea, {}, {}) },
                field = { PiComposerText(look.text, {}, "", enabled = false) },
                attach = { PiComposerAttachButton("", { }) },
                send = { PiComposerSendButton(ready = true, label = "", onSend = { }) },
            )
        }
    }
}

/**
 * Places the parts of the bar between its two shapes: one line ([opened] 0) and a small composer (1). [closing] is how far it
 * is on its way into the chat: the project shrinks to the ring in its corner, the paperclip makes room, the words are gone.
 */
@Composable
private fun StartBarBody(
    opened: () -> Float,
    closing: () -> Float,
    phrase: @Composable () -> Unit,
    project: @Composable () -> Unit,
    model: @Composable () -> Unit,
    idea: @Composable () -> Unit,
    field: @Composable () -> Unit,
    attach: @Composable () -> Unit,
    send: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) = Layout(contents = listOf(phrase, project, model, idea, field, attach, send), modifier = modifier) { parts, constraints ->
    val o = opened().coerceIn(0f, 1f)
    val c = (closing() / 0.6f).coerceIn(0f, 1f)
    val shown = ((o - 0.35f) / 0.65f).coerceIn(0f, 1f)
    val w = constraints.maxWidth
    val any = Constraints()
    fun px(dp: Int) = dp.dp.roundToPx()
    val go = parts[6].first().measure(any)
    val clip = parts[5].first().measure(any)
    val capsule = parts[2].first().measure(Constraints(maxWidth = (w * 0.6f).roundToInt()))
    val bulb = parts[3].firstOrNull()?.measure(any)
    val named = parts[1].firstOrNull()
    val natural = named?.maxIntrinsicWidth(Constraints.Infinity) ?: 0
    val restEnd = w - px(8) - go.width - px(8)
    val says = parts[0].firstOrNull()?.measure(Constraints(maxWidth = (restEnd - px(16) - px(8) - minOf(natural, px(130))).coerceAtLeast(0)))
    val restX = px(16) + (says?.width ?: 0) + px(8)
    val openEnd = w - px(10)
    val openRoom = openEnd - px(12) - capsule.width - px(6) - (bulb?.width ?: 0) - px(8)
    val fullWidth = lerp(minOf(natural, restEnd - restX), minOf(natural, openRoom), o).coerceAtLeast(px(16))
    val pill = named?.let { p ->
        val width = lerp(fullWidth, px(16), c)
        if (c > 0f) p.measure(Constraints.fixed(width, lerp(px(28), px(16), c))) else p.measure(Constraints.fixedWidth(width))
    }
    val words = parts[4].first().measure(Constraints.fixedWidth(w - px(28)))
    val row = maxOf(capsule.height, bulb?.height ?: 0, if (c > 0f) px(28) else pill?.height ?: 0)
    val restHeight = go.height + px(14)
    val openHeight = px(10) + row + px(2) + words.height + px(2) + go.height + px(9)
    val h = if (constraints.hasFixedHeight) constraints.maxHeight else lerp(restHeight, openHeight, o)
    layout(w, h) {
        fun inRow(height: Int) = px(10) + (row - height) / 2
        words.placeWithLayer(px(16), lerp((restHeight - words.height) / 2, px(10) + row + px(2), o)) { alpha = shown * (1f - c * 2f).coerceIn(0f, 1f) }
        says?.placeWithLayer(px(16), (restHeight - says.height) / 2) { alpha = (1f - o * 2.5f).coerceIn(0f, 1f) }
        if (o > 0f) {
            capsule.placeWithLayer(px(12), inRow(capsule.height)) { alpha = shown }
            bulb?.placeWithLayer(px(12) + capsule.width + px(6), inRow(bulb.height)) { alpha = shown }
            clip.placeWithLayer(px(8) + (px(170) * c).roundToInt(), h - px(9) - clip.height) { alpha = shown }
        }
        pill?.place(lerp(restX, openEnd - (px(4) * c).roundToInt() - pill.width, o), lerp((restHeight - pill.height) / 2, inRow(pill.height), o))
        go.place(w - lerp(px(8), px(10), o) - go.width, h - lerp(px(7), px(9), o) - go.height)
    }
}
