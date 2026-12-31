package app.pi.studio.agent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiDialog
import app.pi.ui.components.PiDialogAction
import app.pi.ui.components.PiDialogActions
import app.pi.ui.components.PiDialogBody
import app.pi.ui.components.PiDialogTitle
import app.pi.ui.components.PiDivider
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.piInteractiveSurface
import app.pi.ui.render.PiMarkdownText
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiTheme
import java.util.Calendar
import java.util.Date
import kotlinx.coroutines.delay

private enum class Detail { CheckIns, Work, Notes }

/** The agent's page: what needs a yes, what is next, what he knows (openspec add-agent-chat, agent-page). */
@Composable
internal fun AgentPagePanel(waiting: List<AgentMessage>, wide: Boolean, onOpenCard: (AgentMessage) -> Unit, onOpenRakazo: (String) -> Unit, onCleared: () -> Unit, modifier: Modifier = Modifier, onOpenComputer: (() -> Unit)? = null, onOpenCrew: (String) -> Unit = {}, onTeam: (() -> Unit)? = null) {
    val view = AgentStore.view
    // Read again whenever something happened in the conversation, but not for every word of it.
    LaunchedEffect(view?.messages?.lastOrNull()?.id, view?.mood, view?.link, AgentStore.heard) {
        delay(if (AgentStore.page == null) 0 else 600)
        AgentStore.loadPage()
    }
    val page = AgentStore.page
    // His Pi session has no list of open work, no files outside his computer and no settings in Rakazo. A row without a source is left out.
    val onPi = view?.onPi == true
    val none = if (page == null && !AgentStore.pageFailed) "…" else tr("暂时读不到", "Unavailable")
    // About the agent it was opened for, and gone when another takes his place.
    val whom = AgentStore.whom
    var detail by rememberSaveable(whom) { mutableStateOf<Detail?>(null) }
    var clearing by rememberSaveable(whom) { mutableStateOf(false) }
    var about by rememberSaveable(whom) { mutableStateOf(false) }
    var choosing by rememberSaveable(whom) { mutableStateOf(false) }
    Column(modifier.verticalScroll(rememberScrollState()).testTag("agent-page"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (message in waiting) NeedRow(message) { onOpenCard(message) }
        if (AgentStore.crew.members.isNotEmpty()) { CrewOnPage(onOpenCrew, onTeam); PiDivider() }
        Column {
            val next = page?.checkIns?.firstOrNull { it.nextAt != null }?.nextAt
            PageRow(PiIcons.Schedule, tr("下次主动查看", "Next check-in"), when {
                page?.checkIns == null -> none
                next == null -> tr("没有安排", "None planned")
                else -> clock(next)
            }, "check-ins") { detail = Detail.CheckIns }
            if (!onPi) PageRow(PiIcons.List, tr("进行中的事", "Open work"), page?.work?.size?.let {
                if (it == 0) tr("没有", "Nothing open") else tr("$it 件", if (it == 1) "1 thing" else "$it things")
            } ?: none, "work") { detail = Detail.Work }
        }
        PiDivider()
        Column {
            PageRow(PiIcons.FileText, tr("他知道的事", "What he knows"), page?.notes?.size?.let {
                if (it == 0) tr("还没有", "Nothing yet") else tr("$it 条笔记", if (it == 1) "1 note" else "$it notes")
            } ?: none, "notes") { detail = Detail.Notes }
            if (onPi && page?.about == true) PageRow(PiIcons.EditNote, tr("关于你", "About you"), tr("导入和管理", "Import and manage"), "about") { about = true }
            if (!onPi) PageRow(PiIcons.Folder, tr("他做的文件", "Files he made"), page?.files?.let {
                val n = it.count.toString() + if (it.more) "+" else ""
                if (it.count == 0) tr("还没有", "None yet") else tr("$n 个文件", if (it.count == 1) "1 file" else "$n files")
            } ?: none, "files", outside = true) { onOpenRakazo("files") }
            PageRow(PiIcons.Monitor, tr("他的电脑", "His computer"), when (page?.computer) {
                null -> none
                "running" -> tr("已唤醒", "Awake")
                "booting" -> tr("正在启动", "Starting")
                "suspended", "stopped" -> tr("休眠中", "Asleep")
                else -> tr("有问题", "Has a problem")
            }, "computer", outside = onOpenComputer == null && !onPi, onClick = onOpenComputer ?: { onOpenRakazo("chat") }.takeIf { !onPi })
        }
        PiDivider()
        Column {
            view?.model?.let { m -> PageRow(PiIcons.Memory, tr("用什么思考", "Thinks with"), m.always?.let { tr("${it.name}，云端", "${it.name}, cloud") } ?: tr("${m.here}，这台 Mac", "${m.here}, this Mac"), "model") { AgentStore.forgetModelFailure(); choosing = true } }
            PageRow(PiIcons.Verified, tr("行动之前", "Before he acts"), when (page?.approvals) {
                "ask" -> tr("总是先问", "Always asks")
                "auto" -> tr("不确定时先问", "Asks when unsure")
                "never" -> tr("不会先问", "Doesn’t ask")
                else -> none
            }, "approvals", outside = !onPi, onClick = { onOpenRakazo("chat") }.takeIf { !onPi })
            if (!onPi || page?.hours != null) PageRow(PiIcons.Bell, tr("可以打扰我", "Can interrupt me"), page?.hours?.let { h ->
                tr("${hour(h.from)} 至 ${hour(h.to)}", "${hour(h.from)} to ${hour(h.to)}")
            } ?: none, "hours", note = tr("写在他的指示里，应用不会强制执行。", "From his instructions. The app doesn’t enforce it."), outside = !onPi, onClick = { onOpenRakazo("chat") }.takeIf { !onPi })
        }
        if (view?.canClear == true) {
            PiDivider()
            PageRow(PiIcons.Delete, tr("清空对话", "Clear chat"), "", "clear") { clearing = true }
        }
        // The live connection knows first; the page may have been read before Rakazo was updated.
        val version = view?.version ?: page?.version
        if (version != null && !version.tested) Text(
            tr("此版本的 Rakazo（${version.name}）未经本应用测试，部分内容可能显示不正确。", "This app wasn’t tested with this version of Rakazo (${version.name}). Some things may not show correctly."),
            Modifier.padding(horizontal = 6.dp, vertical = 4.dp).testTag("agent-untested"), style = PiType.caption, color = PiTheme.palette.warning,
        )
        if (wide && !onPi) PageRow(PiIcons.OpenInNew, tr("其余都在 Rakazo 中", "Everything else in Rakazo"), "", "rakazo", quiet = true) { onOpenRakazo("chat") }
    }
    if (about && onPi) AboutYouSheet { about = false }
    if (clearing) ClearDialog(view?.name.orEmpty(), onPi, onDismiss = { clearing = false }) { clearing = false; onCleared() }
    if (choosing) view?.model?.let { m -> AgentModelSheet(m, AgentStore.modelFailed, onDismiss = { choosing = false }) { AgentStore.useModel(it) { choosing = false } } }
    when (detail) {
        Detail.CheckIns -> DetailSheet(tr("主动查看", "Check-ins"), page?.checkIns, tr("没有安排。", "None planned."), { detail = null }) { c ->
            Entry(c.name, c.nextAt?.let { tr("下次：", "Next: ") + clock(it) } ?: tr("有事发生时才运行", "Runs when something happens"))
        }
        Detail.Work -> DetailSheet(tr("进行中的事", "Open work"), page?.work, tr("没有进行中的事。", "Nothing is open."), { detail = null }) { w ->
            Entry(if (w.parked) w.title + tr("（已搁置）", " (parked)") else w.title, w.notes)
        }
        Detail.Notes -> DetailSheet(tr("他知道的事", "What he knows"), page?.notes, tr("还没有笔记。", "He hasn’t kept any notes yet."), { detail = null }) { n ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(n.title, Modifier.semantics { heading() }, style = PiType.sectionTitle, color = MaterialTheme.colorScheme.onSurface)
                PiMarkdownText(n.content)
            }
        }
        null -> Unit
    }
}

/** Asks before the conversation is deleted, and stays open if that did not work. */
@Composable
private fun ClearDialog(name: String, onPi: Boolean, onDismiss: () -> Unit, onCleared: () -> Unit) {
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    PiDialog(onDismissRequest = onDismiss, modifier = Modifier.testTag("agent-clear")) {
        PiDialogTitle(tr("清空对话？", "Clear chat?"), glyph = "!", glyphTone = PiTheme.palette.error)
        PiDialogBody(if (onPi) tr(
            "所有消息都会从这里消失，$name 不再记得说过什么，正在进行的回答也会停止。旧对话作为文件留在你的 Mac 上。$name 会保留他的笔记、指示和定期查看。",
            "All messages leave this chat, $name no longer knows what was said, and an answer in progress stops. The old conversation stays as a file on your Mac. $name keeps his notes, instructions and check-ins.",
        ) else tr(
            "这里和 Rakazo 中的所有消息都会永久删除，正在进行的回答也会停止。$name 会保留他的笔记、文件、指示和定期查看。",
            "All messages are permanently deleted, here and in Rakazo, and an answer in progress stops. $name keeps his notes, files, instructions and check-ins.",
        ))
        if (failed) PiDialogBody(tr("没有清空。请检查连接后重试。", "The chat was not cleared. Check the connection and try again."), Modifier.testTag("agent-clear-failed"))
        PiDialogActions {
            PiDialogAction(label = tr("取消", "Cancel"), primary = false, onClick = onDismiss)
            PiDialogAction(label = if (busy) tr("正在清空…", "Clearing…") else tr("清空", "Clear"), primary = true, enabled = !busy, tone = PiTheme.palette.error,
                modifier = Modifier.testTag("agent-clear-confirm"), onClick = {
                    busy = true; failed = false
                    AgentStore.clear { done -> busy = false; if (done) onCleared() else failed = true }
                })
        }
    }
}

@Composable
private fun NeedRow(message: AgentMessage, onClick: () -> Unit) {
    val palette = PiTheme.palette
    val block = message.blocks.firstOrNull { it.pending || it.waiting } ?: return
    Row(
        Modifier.fillMaxWidth()
            .piInteractiveSurface(depth = PiDepth.Flat, shape = PiShapes.card, containerColor = palette.accent.copy(alpha = if (PiTheme.isDark) 0.16f else 0.12f),
                role = Role.Button, haptic = PiHaptic.Click, onClick = onClick)
            .heightIn(min = 56.dp).padding(start = 16.dp, end = 12.dp, top = 9.dp, bottom = 9.dp).testTag("agent-need"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(block.title.ifBlank { block.text.ifBlank { unsupportedLabel(block) } }, style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val since = agentTime(message.at)
            Text(if (block.kind == "approval") tr("$since 起等你同意", "Waiting for your yes since $since") else tr("$since 起等你回答", "Waiting for your answer since $since"),
                style = PiType.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(PiIcons.ChevronRight, null, Modifier.size(20.dp), tint = palette.accent)
    }
}

@Composable
private fun PageRow(icon: ImageVector, title: String, value: String, tag: String, note: String? = null, outside: Boolean = false, quiet: Boolean = false, onClick: (() -> Unit)?) {
    val palette = PiTheme.palette
    Row(
        Modifier.fillMaxWidth().clip(PiShapes.cardInner)
            .then(if (onClick == null) Modifier else Modifier.piClickable(role = Role.Button, onClickLabel = if (outside) tr("在 Rakazo 中打开", "Open in Rakazo") else null, haptic = PiHaptic.Click, onClick = onClick))
            .heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 4.dp).testTag("agent-row:$tag"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, Modifier.size(21.dp), tint = palette.muted)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, Modifier.weight(1f), style = PiType.prose, color = if (quiet) palette.muted else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (value.isNotEmpty()) Text(value, style = PiType.body, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (note != null) Text(note, style = PiType.caption, color = palette.muted)
        }
    }
}

@Composable
internal fun <T> DetailSheet(title: String, rows: List<T>?, empty: String, onDismiss: () -> Unit, row: @Composable (T) -> Unit) {
    PiSheet(onDismiss = onDismiss) {
        Text(title, Modifier.padding(horizontal = 18.dp, vertical = 10.dp).semantics { heading() }, style = PiType.sectionTitle, color = MaterialTheme.colorScheme.onSurface)
        if (rows.isNullOrEmpty()) Text(if (rows == null) tr("暂时读不到。", "This can’t be read right now.") else empty,
            Modifier.padding(horizontal = 18.dp).padding(bottom = 24.dp), style = PiType.body, color = PiTheme.palette.muted)
        else LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 18.dp).testTag("agent-detail"), verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) { items(rows) { row(it) } }
    }
}

@Composable
private fun Entry(title: String, detail: String) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(title, style = PiType.rowTitle, color = MaterialTheme.colorScheme.onSurface)
    if (detail.isNotBlank()) Text(detail, style = PiType.body, color = PiTheme.palette.muted)
}

@Composable
private fun clock(at: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = at }
    val noon = c.get(Calendar.HOUR_OF_DAY) == 12 && c.get(Calendar.MINUTE) == 0
    return if (noon && android.text.format.DateUtils.isToday(at)) tr("中午", "Noon") else agentTime(at)
}
/** "21:30" in the phone's own way of writing a time. */
@Composable
private fun hour(raw: String): String {
    val (h, m) = raw.split(':').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 } ?: return raw
    val at = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m) }.time
    return android.text.format.DateFormat.getTimeFormat(LocalContext.current).format(Date(at.time))
}
