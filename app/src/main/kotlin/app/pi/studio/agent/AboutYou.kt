package app.pi.studio.agent

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.*
import app.pi.ui.screens.readBounded
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable internal data class ProfileSource(val id: String, val name: String)
@Serializable internal data class ProfileRef(val source: String, val start: Int, val end: Int)
@Serializable internal data class ProfileClaim(
    val id: String, val text: String, val kind: String, val basis: String, val period: String,
    val confidence: String, val horizon: String, val refs: List<ProfileRef> = emptyList(), val muted: Boolean = false, val query: String = "",
)
@Serializable internal data class AboutState(
    val revision: Int = 0, val model: String = "", val available: Boolean = false, val sharing: Map<String, Boolean> = emptyMap(),
    val claims: List<ProfileClaim> = emptyList(), val sources: List<ProfileSource> = emptyList(), val status: String = "",
    val retry: Boolean = false, val done: Int = 0, val total: Int = 0, val file: String = "", val page: Int = 0, val count: Int = 0,
)

private fun documents(resolver: ContentResolver, uris: List<Uri>) = buildJsonArray {
    require(uris.size in 1..12)
    var remaining = 3 * 1024 * 1024
    for (uri in uris) {
        require(uri.scheme == "content")
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: error("name")
        require(name.substringAfterLast('.').lowercase() in setOf("txt", "md"))
        val limit = minOf(remaining, 1024 * 1024)
        val bytes = resolver.openInputStream(uri)?.use { readBounded(it, limit) } ?: error("read")
        require(bytes.size in 1..limit)
        remaining -= bytes.size
        val text = bytes.decodeToString(throwOnInvalidSequence = true)
        require(text.isNotBlank() && '\u0000' !in text)
        add(buildJsonObject { put("name", name); put("text", text) })
    }
}

@Composable
internal fun AboutYouSheet(onDismiss: () -> Unit) = PiSheet(onDismiss, fullHeight = true) {
    val api = AgentStore.artworkSource()
    val whom = AgentStore.whom
    val resolver = LocalContext.current.contentResolver
    key(api, whom) {
        val scope = rememberCoroutineScope()
        var state by remember { mutableStateOf<AboutState?>(null) }
        var problem by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        fun send(request: JsonObject, files: List<Uri> = emptyList()) {
            if (busy) return
            val previous = state
            busy = true
            problem = null
            scope.launch {
                try {
                    val next = withContext(Dispatchers.IO) {
                        val body = buildJsonObject {
                            previous?.let { put("revision", it.revision); put("page", it.page) }
                            request.forEach { (k, v) -> put(k, v) }
                            if (files.isNotEmpty()) {
                                put("files", documents(resolver, files))
                                put("model", previous?.model.orEmpty())
                            }
                        }
                        requireNotNull(api).agentAbout(body, whom)["value"]?.jsonObject ?: error("unavailable")
                    }
                    problem = when (next["problem"]?.jsonPrimitive?.content) {
                        "duplicate" -> tr("这些文件已经导入。", "These files have already been imported.")
                        "large" -> tr("请分批导入。", "Choose fewer files at once.")
                        else -> null
                    }
                    if (problem == null) state = AgentJson.decodeFromJsonElement<AboutState>(next)
                } catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) {
                    problem = if (files.isNotEmpty()) tr("未能导入。请选择 UTF-8 文本文件，每个最多 1 MB，合计最多 3 MB。", "Import failed. Choose UTF-8 .md or .txt files, up to 1 MB each and 3 MB total.")
                    else tr("无法读取或保存，请重新加载。", "Couldn’t load or save. Reload to check the current profile.")
                } finally { busy = false }
            }
        }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) send(buildJsonObject { put("op", "import") }, uris)
        }
        fun load() = send(buildJsonObject { put("op", "load") })
        LaunchedEffect(Unit) { load() }
        LaunchedEffect(state?.status, busy, problem) {
            if (state?.status == "working" && !busy && problem == null) { delay(2000); load() }
        }
        AboutContent(state, busy, problem, { picker.launch(arrayOf("*/*")) }) { send(it) }
    }
}

private fun label(key: String): String = when (key) {
    "interest" -> tr("兴趣", "Interest")
    "goal" -> tr("目标", "Goal")
    "preference" -> tr("偏好", "Preference")
    "hold" -> tr("暂不采用", "Hold")
    "connection" -> tr("可能的关联", "Possible connection")
    "inferred" -> tr("推测", "Inferred")
    "observed" -> tr("观察", "Observed")
    "stated" -> tr("曾提及", "Reported")
    "owner" -> tr("你写的", "Your words")
    "durable" -> tr("长期", "Long term")
    "temporary" -> tr("暂时", "Temporary")
    "recent" -> tr("近期", "Recent")
    "high" -> tr("可信度高", "High confidence")
    "medium" -> tr("可信度中等", "Medium confidence")
    "low" -> tr("可信度低", "Low confidence")
    else -> tr("未知", "Unknown")
}

@Composable
private fun Note(text: String) = Text(text, style = PiType.caption, color = PiTheme.palette.muted)

@Composable
internal fun AboutContent(state: AboutState?, busy: Boolean, problem: String?, pick: () -> Unit, send: (JsonObject) -> Unit) {
    val review = state?.status == "review"
    var selected by remember(state?.revision, review) { mutableStateOf(setOf<String>()) }
    var editing by remember(state?.revision, state?.page, review) { mutableStateOf<String?>(null) }
    var removing by remember(state?.revision, state?.page, review) { mutableStateOf<String?>(null) }
    val scopes: @Composable (List<Pair<String, String>>) -> Unit = { choices ->
        PiCardGroup {
            for ((id, title) in choices) item(key = id, contentPadding = PaddingValues(0.dp)) {
                PiSwitchRow(title, null, state?.sharing?.get(id) == true, { on ->
                    if (!busy) send(buildJsonObject { put("op", "scope"); put("scope", id); put("on", on) })
                }, Modifier.testTag("about-$id"), enabled = !busy)
            }
        }
    }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(state?.page, state?.status) { scroll.scrollTo(0) }
    fun request(op: String, id: String? = null, extra: JsonObjectBuilder.() -> Unit = {}) {
        if (!busy) send(buildJsonObject { put("op", op); id?.let { put("id", it) }; extra() })
    }
    Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(PiSpacing.unit).testTag("about-you"),
        verticalArrangement = Arrangement.spacedBy(PiSpacing.blockGap)) {
        Text(tr("关于你", "About you"), style = PiType.screenTitle, color = PiTheme.palette.text)
        if (problem != null) {
            Text(problem, style = PiType.caption, color = PiTheme.palette.warning)
            PiTextAction(tr("重新加载", "Reload"), { request("load") })
        }
        if (busy && state != null && state.status != "working") PiSpinner()
        if (state == null) {
            if (problem == null) PiSpinner()
            return@Column
        }
        if (state.status.isNotEmpty()) {
            when (state.status) {
                "working" -> {
                    Note(tr("正在阅读 ${state.file} · ${state.done}/${state.total}", "Reading ${state.file} · ${state.done}/${state.total}"))
                    PiSpinner()
                }
                "failed" -> {
                    Note(tr("无法完成 ${state.file}，未保存。", "Couldn’t finish ${state.file}. Nothing saved."))
                    if (state.retry) PiTextAction(tr("重试此文件", "Retry this file"), { request("retry") { put("model", state.model) } }, enabled = !busy)
                    else Note(tr("请分批导入。", "Discard and import fewer files at a time."))
                }
                else -> {
                    Note(tr("找到 ${state.count} 条。只保存你选择的内容，推测可能有误。", "${state.count} found. Only selected items will be saved. Check guesses and conflicts first."))
                    PiPrimaryButton(tr("保存所选（${selected.size}）", "Save selected (${selected.size})"), {
                        request("save") { put("ids", JsonArray(selected.map { JsonPrimitive(it) })) }
                    }, enabled = selected.isNotEmpty() && !busy, compact = true)
                }
            }
            PiTextAction(tr("放弃本次导入", "Discard import"), { request("cancel") }, enabled = !busy)
            if (!review) return@Column
        } else {
            Note(tr("选择助手导出的 Markdown 或文本文件。所选文字会交给 ${state.model} 提取建议，可能在云端处理。保存前可审核。", "Choose .md or .txt exports. ${state.model} will read the text and suggest what to remember. Processing may happen in the cloud. Review before saving."))
            PiPrimaryButton(tr("选择文件", "Choose files"), pick, Modifier.testTag("about-import"), enabled = !busy && state.available, compact = true, leadingIcon = PiIcons.Upload)
            Note(tr("最多 12 个文件，每个 1 MB，合计 3 MB。", "Up to 12 files, 1 MB each and 3 MB total."))
            if (!state.available) Note(tr("请先切换到你的常用模型。", "Switch to your usual model to import."))
            PiTextAction(tr("自己添加", "Add in your own words"), { editing = "new" })
            if (editing == "new") Editor(null, busy, { editing = null }) { text, query ->
                request("add") { put("text", text); put("query", query) }
            }
            Section(tr("谁可以使用", "Who can use this"))
            scopes(listOf("assistant" to tr("助手", "Assistant"), "team" to tr("相关的团队成员", "Relevant specialists"), "feed" to tr("信息流", "Feed")))
            Section(tr("辅助发现", "Learn from recent questions"))
            Note(tr("让模型在更新信息流时参考近期问题。仅在 Mac 内存中保留最多 14 天。新搜索主题需你批准。", "The feed model can use new questions kept in Mac memory for up to 14 days. You approve new public search topics."))
            scopes(listOf("research" to tr("研究", "Research"), "conversations" to tr("助手与编程对话", "Assistant and coding chats")))
            if (state.sources.isNotEmpty()) Section(tr("已导入的文件", "Imported sources"))
            state.sources.forEach { source ->
                Note(source.name)
                Remove(source.id == removing, { removing = source.id }, { removing = null }) { request("removeSource", source.id) }
            }
        }
        Section(if (review) tr("请审核", "Review") else tr("已记住 · ${state.count}", "Remembered · ${state.count}"))
        if (state.count == 0) Note(tr("暂无内容。", "Nothing here yet."))
        state.claims.forEach { c ->
            key(c.id) {
                PiDivider()
                Note(listOf(label(c.kind), label(c.basis), label(c.confidence), label(c.horizon), c.period.takeUnless { it == "unknown" }).filterNotNull().joinToString(" · "))
                if (review) PiSwitchRow(c.text, null, c.id in selected, { selected = if (it) selected + c.id else selected - c.id }, Modifier.testTag("review-${c.id}"), enabled = !busy)
                else Text(c.text, style = PiType.body, color = PiTheme.palette.text)
                for (ref in c.refs) state.sources.find { it.id == ref.source }?.let { Note("${it.name} · ${ref.start}–${ref.end}") }
                if (c.query.isNotEmpty()) Note(tr("公开搜索：${c.query}", "Public search: ${c.query}"))
                if (review) {
                    if (editing == c.id) Editor(c, busy, { editing = null }) { text, query ->
                        request("correct", c.id) { put("text", text); put("query", query) }
                        editing = null
                    } else PiTextAction(tr("修改建议", "Correct suggestion"), { editing = c.id })
                } else {
                    if (editing == c.id) Editor(c, busy, { editing = null }) { text, query ->
                        request("edit", c.id) { put("text", text); put("query", query) }
                    } else {
                        Row {
                            PiTextAction(tr("编辑", "Edit"), { editing = c.id })
                            PiTextAction(if (c.muted) tr("恢复", "Unmute") else tr("静音", "Mute"), { request("mute", c.id) { put("on", !c.muted) } }, enabled = !busy)
                            if (removing != c.id) PiTextAction(tr("忘记", "Forget"), { removing = c.id })
                        }
                        if (removing == c.id) Remove(true, {}, { removing = null }) { request("forget", c.id) }
                    }
                }
            }
        }
        if (state.count > 25) Row {
            PiTextAction(tr("上一页", "Previous"), { request("load") { put("page", state.page - 1) } }, enabled = !busy && state.page > 0)
            PiTextAction(tr("下一页", "Next"), { request("load") { put("page", state.page + 1) } }, enabled = !busy && (state.page + 1) * 25 < state.count)
        }
        if (review && selected.isNotEmpty()) PiTextAction(tr("回到顶部保存", "Back to save"), { scope.launch { scroll.scrollTo(0) } })
    }
}

@Composable private fun Section(title: String) = Text(title, style = PiType.sectionTitle, color = PiTheme.palette.text)

@Composable private fun Remove(ask: Boolean, start: () -> Unit, cancel: () -> Unit, confirm: () -> Unit) {
    if (!ask) PiTextAction(tr("移除来源", "Remove source"), start)
    else {
        Note(tr("不再使用仅由它支持的信息。已有对话不会更改。", "Stop using information supported only by this. Past chats won’t change."))
        Row { PiTextAction(tr("确认移除", "Remove"), confirm); PiTextAction(tr("取消", "Cancel"), cancel) }
    }
}

@Composable private fun Editor(c: ProfileClaim?, busy: Boolean, cancel: () -> Unit, save: (String, String) -> Unit) {
    var text by remember(c) { mutableStateOf(c?.text.orEmpty()) }
    var query by remember(c) { mutableStateOf(c?.query.orEmpty()) }
    PiTextField(text, { text = it.take(300) }, Modifier.testTag("about-words"), label = tr("你希望助手记住什么？", "What should Pi remember?"), singleLine = false, maxLines = 5)
    if (c?.kind != "hold") PiTextField(query, { query = it.take(80) }, label = tr("可公开搜索的关键词（选填）", "Public search words (optional)"), supporting = tr("仅此字段可以发给搜索服务。", "Only these words may be sent to a search service."))
    Row {
        PiPrimaryButton(tr("保存", "Save"), { save(text, query) }, enabled = text.isNotBlank() && !busy, compact = true)
        PiTextAction(tr("取消", "Cancel"), cancel)
    }
}
