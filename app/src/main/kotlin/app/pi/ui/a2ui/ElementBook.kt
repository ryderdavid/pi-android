package app.pi.ui.a2ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.i18n.tr
import app.pi.protocol.a2ui.A2uiElements
import app.pi.ui.components.PiCardGroup
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.StateChip
import app.pi.ui.theme.StateTone
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** What the Mac knows of one of the assistant's own cards, and of what the owner likes (openspec assistant-made-elements D13). */
internal data class ElementAbout(val name: String, val purpose: String, val current: Int, val versions: List<Version>, val rev: Int, val canUndoStyle: Boolean, val lines: List<Line>) {
    /** [words]: what the owner said for it. [why]: the assistant's reason, if he did not ask. */
    data class Version(val version: Int, val from: Int, val words: String?, val why: String?)
    data class Line(val id: String, val line: String, val words: String?)

    companion object {
        private fun JsonElement?.int(key: String) = ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.intOrNull
        private fun JsonElement?.list(key: String) = ((this as? JsonObject)?.get(key) as? JsonArray).orEmpty()

        fun read(o: JsonElement?): ElementAbout? {
            val versions = o.list("versions").mapNotNull { v -> v.int("version")?.let { Version(it, v.int("from") ?: 0, v.str("words"), v.str("why")) } }.sortedByDescending { it.version }
            val style = (o as? JsonObject)?.get("style")
            return ElementAbout(
                o.str("name") ?: return null, o.str("purpose").orEmpty(), o.int("current") ?: return null, versions, style.int("rev") ?: 0, style.bool("undo") == true,
                style.list("lines").mapNotNull { l -> Line(l.str("id") ?: return@mapNotNull null, l.str("line") ?: return@mapNotNull null, l.str("words")) },
            )
        }

        /** "WeekAgenda" as words. */
        fun title(name: String) = name.replace(Regex("(?<=[a-z0-9])(?=[A-Z])"), " ").lowercase().replaceFirstChar { it.uppercase() }
    }
}

/** The state of each element as last heard. Main thread only. */
@Stable
internal class ElementBook(private val call: suspend (String, JsonObject) -> A2uiSessionStore.CallOutcome) {
    val known = mutableStateMapOf<String, ElementAbout>()
    /** Why the last change was not made. */
    var problem by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
        private set

    /** A package that does not know the question gives no answer, and then nothing is offered. */
    suspend fun read(name: String) { (call("elementAbout", args("name" to JsonPrimitive(name))) as? A2uiSessionStore.CallOutcome.Value)?.let { take(it.value) } }

    suspend fun use(about: ElementAbout, version: Int) = change("elementUse", args("name" to JsonPrimitive(about.name), "version" to JsonPrimitive(version), "base" to JsonPrimitive(about.current)), about.name)

    suspend fun style(about: ElementAbout, act: String, id: String? = null, line: String? = null) = change(
        "elementStyle", args("name" to JsonPrimitive(about.name), "act" to JsonPrimitive(act), "id" to id?.let(::JsonPrimitive), "line" to line?.let(::JsonPrimitive), "rev" to JsonPrimitive(about.rev)), about.name,
    )

    private suspend fun change(what: String, args: JsonObject, name: String): Boolean {
        if (busy) return false
        busy = true; problem = null
        try {
            return when (val out = call(what, args)) {
                is A2uiSessionStore.CallOutcome.Value -> { take(out.value); true }
                is A2uiSessionStore.CallOutcome.Failed -> {
                    problem = if (out.unreachable) tr("Mac 没有回应。", "The Mac did not answer.") else out.message ?: out.reason
                    // It may have been changed elsewhere: show what holds now.
                    read(name)
                    false
                }
            }
        } finally { busy = false }
    }

    private fun take(value: JsonElement?) {
        val about = ElementAbout.read(value) ?: return
        known[about.name] = about
        // The lines are one list for all cards.
        for ((name, other) in known.toMap()) if (name != about.name) known[name] = other.copy(rev = about.rev, canUndoStyle = about.canUndoStyle, lines = about.lines)
    }
    private fun args(vararg pairs: Pair<String, JsonElement?>) = JsonObject(pairs.mapNotNull { (k, v) -> v?.let { k to it } }.toMap())
}

/** One card in the chat. [before]: the version of the card before it, if this is the newest of its kind and differs. */
@Stable
internal class ElementCard(val book: ElementBook, val name: String, val version: Int, val before: Int?) { val about: ElementAbout? get() = book.known[name] }

/** Name and version of each card of the assistant in the chat, oldest first. */
internal fun elementCards(store: A2uiSessionStore, view: A2uiStoreView): List<Triple<String, String, Int>> = view.fold.rootTypes.mapNotNull { (id, type) ->
    if (type != A2uiElements.FRAME || id in view.fold.deleted) return@mapNotNull null
    val root = store.renderer.state.surfaces[id]?.root?.properties ?: return@mapNotNull null
    if (root["live"] == JsonPrimitive(true)) return@mapNotNull null // no saved definition or version lookup
    Triple(id, (root["name"] as? JsonPrimitive)?.content ?: return@mapNotNull null, (root["version"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null)
}

/** The version of the card before [surfaceId], when that one is the newest of its element and was made differently. */
internal fun changedFrom(cards: List<Triple<String, String, Int>>, surfaceId: String): Int? {
    val me = cards.firstOrNull { it.first == surfaceId } ?: return null
    val same = cards.filter { it.second == me.second }
    return if (same.last() == me) same.getOrNull(same.size - 2)?.third?.takeIf { it != me.third } else null
}

/** [quiet]: connected, and he is not at work. What he changed is then asked for once more. */
@Composable
internal fun rememberElementCard(store: A2uiSessionStore, surfaceId: String, quiet: Boolean): ElementCard? {
    val view = store.view.collectAsStateWithLifecycle()
    val card by remember(store, surfaceId) {
        derivedStateOf { elementCards(store, view.value).let { all -> all.firstOrNull { it.first == surfaceId }?.let { (_, name, version) -> Triple(name, version, changedFrom(all, surfaceId)) } } }
    }
    val (name, version, before) = card ?: return null
    LaunchedEffect(store, name, quiet) { if (quiet) store.elements.read(name) }
    return remember(store, name, version, before) { ElementCard(store.elements, name, version, before) }
}

/** "Week agenda, version 2" with Undo, under the first card that was made in a new way. */
@Composable
internal fun ElementVersionLine(card: ElementCard, live: Boolean) {
    val about = card.about ?: return
    val before = card.before ?: return
    val scope = rememberCoroutineScope()
    val now = about.current == card.version
    val title = ElementAbout.title(card.name)
    Row(Modifier.fillMaxWidth().padding(start = PiSpacing.small).testTag("element-version"), verticalAlignment = Alignment.CenterVertically) {
        Text(
            card.book.problem ?: if (now) tr("$title，第 ${card.version} 版", "$title, version ${card.version}") else tr("$title 现在用第 ${about.current} 版", "$title uses version ${about.current} now"),
            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = PiType.caption, color = PiTheme.palette.muted,
        )
        PiTextAction(if (now) tr("撤销", "Undo") else tr("用第 ${card.version} 版", "Use version ${card.version}"), { scope.launch { card.book.use(about, if (now) before else card.version) } }, Modifier.testTag("element-undo"), enabled = live && !card.book.busy)
    }
}

/** The versions of a card, and what the owner likes in all of them. */
@Composable
internal fun ElementSheet(card: ElementCard, live: Boolean, onDismiss: () -> Unit) {
    val about = card.about ?: return
    val book = card.book
    val scope = rememberCoroutineScope()
    val palette = PiTheme.palette
    val able = live && !book.busy
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var text by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { book.problem = null }
    PiSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = PiSpacing.unit).padding(top = PiSpacing.inner, bottom = PiSpacing.unit).testTag("element-sheet"), verticalArrangement = Arrangement.spacedBy(PiSpacing.inner)) {
            Text(ElementAbout.title(about.name), Modifier.semantics { heading() }, style = PiType.sectionTitle, color = palette.text)
            Text(tr("由你的助理制作。${about.purpose}", "Made by your assistant. ${about.purpose}"), style = PiType.caption, color = palette.muted)
            book.problem?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = PiType.caption, color = palette.error) }
            PiCardGroup {
                for (v in about.versions) item(key = "v${v.version}") {
                    SheetRow(
                        tr("第 ${v.version} 版", "Version ${v.version}"),
                        v.words?.let { tr("你说：“$it”", "You said: “$it”") } ?: v.why ?: if (v.from == 0) tr("最初的版本", "The first one") else null,
                    ) {
                        if (v.version == about.current) StateChip(tr("使用中", "In use"), StateTone.Accent, dot = true)
                        else PiTextAction(tr("用这个", "Use this"), { scope.launch { book.use(about, v.version) } }, Modifier.testTag("use-${v.version}"), enabled = able)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("你喜欢的样子", "What you like"), Modifier.weight(1f).semantics { heading() }, style = PiType.rowTitle, color = palette.text)
                if (about.canUndoStyle) PiTextAction(tr("撤销上次改动", "Undo last change"), { editing = null; scope.launch { book.style(about, "undo") } }, Modifier.testTag("style-undo"), enabled = able)
            }
            if (about.lines.isEmpty()) Text(tr("还没有。告诉他你对所有卡片的喜好，他会记在这里。", "Nothing yet. Tell him what you like in all cards, and he keeps it here."), style = PiType.caption, color = palette.muted)
            else PiCardGroup {
                for (l in about.lines) item(key = l.id) {
                    if (editing == l.id) Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
                        PiTextField(text, { text = it.take(MAX_LINE) }, Modifier.fillMaxWidth().testTag("style-text"), singleLine = false, maxLines = 4)
                        Row {
                            PiTextAction(tr("保存", "Save"), { scope.launch { if (book.style(about, "change", l.id, text.trim())) editing = null } }, Modifier.testTag("style-save"), enabled = able && text.isNotBlank())
                            PiTextAction(tr("取消", "Cancel"), { editing = null }, tone = palette.muted)
                        }
                    } else Column {
                        SheetRow(l.line, l.words?.let { tr("你说：“$it”", "You said: “$it”") }) {}
                        Row {
                            PiTextAction(tr("修改", "Edit"), { text = l.line; editing = l.id }, Modifier.testTag("style-edit-${l.id}"), enabled = able)
                            PiTextAction(tr("删除", "Remove"), { scope.launch { book.style(about, "remove", l.id) } }, Modifier.testTag("style-remove-${l.id}"), enabled = able, tone = palette.muted)
                        }
                    }
                }
            }
            Text(tr("新的卡片照此制作，已有的消息不变。", "New cards follow this. Messages you already have stay as they are."), style = PiType.caption, color = palette.muted)
        }
    }
}
private const val MAX_LINE = 120

@Composable
private fun SheetRow(title: String, detail: String?, end: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
    Column(Modifier.weight(1f)) {
        Text(title, style = PiType.rowTitle, color = PiTheme.palette.text)
        detail?.let { Text(it, style = PiType.caption, color = PiTheme.palette.muted) }
    }
    end()
}
