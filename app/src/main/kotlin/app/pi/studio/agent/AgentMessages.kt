package app.pi.studio.agent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.a2ui.A2uiReceiptRow
import app.pi.ui.a2ui.LocalA2uiItemKey
import app.pi.studio.attention.AttentionKind
import app.pi.studio.attention.ChatAttention
import app.pi.studio.attention.StudioAttention
import app.pi.studio.library.sessionRecordKey
import app.pi.studio.voice.listenAction
import app.pi.ui.chat.MessageAction
import app.pi.ui.chat.MessageActionTarget
import app.pi.ui.chat.MessageRole
import app.pi.ui.components.PiApprovalButtons
import app.pi.ui.components.PiApprovalPart
import app.pi.ui.components.PiApprovalText
import app.pi.ui.components.PiRequestCard
import app.pi.ui.components.PiFoldingApproval
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiDivider
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSecondaryButton
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.piInteractiveSurface
import app.pi.ui.components.piSurface
import app.pi.ui.render.FoldedText
import app.pi.ui.render.LocalFlowHandOver
import app.pi.ui.render.PiFoldedText
import app.pi.ui.render.PiMarkdownText
import app.pi.ui.render.STREAMING_CURSOR
import app.pi.ui.render.TextReveal
import app.pi.ui.render.flowingMarkdown
import app.pi.ui.render.rememberFlowingText
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/** What lies in a bubble and can be pressed. */
@Composable
private fun controlFill() = if (PiTheme.isDark) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer

/** The same bubble the main chat draws for the owner, turned to the speaker. */
@Composable
internal fun Modifier.bubble(owner: Boolean = false): Modifier = piSurface(
    depth = PiDepth.Flat,
    shape = if (owner) PiShapes.bubbleOwner else PiShapes.bubbleAgent,
    containerColor = if (owner) PiTheme.palette.userMessageBg else MaterialTheme.colorScheme.surfaceContainerLow,
    borderColor = PiTheme.palette.borderMuted.copy(alpha = 0.42f),
    borderWidth = PiSpacing.hairlineThin,
)

/** One message of the agent or the owner, drawn part by part. */
@Composable
internal fun AgentMessageView(message: AgentMessage, busy: Boolean, onAnswer: (AgentBlock, String, (AgentStore.AnswerResult) -> Unit) -> Unit, onOpenRakazo: () -> Unit,
    onOpenComputer: (() -> Unit)? = null, onPi: Boolean = false, onOpenCrew: (String) -> Unit = {}, /** The line above says already from whom this is. */ named: Boolean = false) {
    Column(
        Modifier.fillMaxWidth().testTag("agent-message:" + message.id),
        // Who has the work stands close below his words.
        verticalArrangement = Arrangement.spacedBy(if (message.blocks.any { (it.kind == "crew" && !it.report) || it.kind == "session" }) PiSpacing.small else PiSpacing.gutter),
        horizontalAlignment = if (message.mine) Alignment.End else Alignment.Start,
    ) {
        val files = message.blocks.filter { it.kind == "file" && it.file.isNotEmpty() }
        message.blocks.forEachIndexed { index, block -> when (block.kind) {
            "file" -> if (block === files.firstOrNull()) AgentFilesView(files.map(AgentFile::of))
            "text" -> if (message.mine) OwnerBubble(CardReport.shown(block.text)) else CompositionLocalProvider(LocalA2uiItemKey provides cardKey(message, index)) { AgentText(block.text, key = message.id.takeIf { onPi && !it.startsWith("said:") }) }
            "receipt" -> receiptOf(message, index, block)?.let { A2uiReceiptRow(it) }
            // What he wrote while working. The tools he used are his business (openspec share-composer-parts D7).
            "steps" -> for (note in block.notes) Text(note, Modifier.padding(horizontal = 14.dp), style = PiType.caption, color = PiTheme.palette.muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
            "question" -> QuestionCard(message, block, busy, onAnswer)
            "approval" -> ApprovalCard(block, busy, onAnswer)
            "note" -> NoteLine(block)
            "turn" -> TurnLine(block)
            "session" -> CodingLine(message, block)
            "crew" -> if (!(named && block.report)) CrewRow(block, onOpenCrew)
            "brief" -> BriefCard(block.text)
            else -> if (block.type == "computer" && onOpenComputer != null) ComputerCard(block, onOpenComputer) else UnsupportedRow(block, onOpenRakazo.takeIf { !onPi })
        } }
        // Somebody else's card in this chat: what is pressed is a message to the one he talks with here (openspec amend-crew-instructions D9).
        val name = LocalAgentTalk.current.name
        if (name != null && message.blocks.any { it.kind == "crew" && it.report } && message.blocks.any { it.kind == "text" && AgentRules.asksToPress(it.text) })
            Text(tr("在这张卡片上的选择会发给$name。", "What you tap on this card goes to $name."), Modifier.padding(horizontal = PiSpacing.pageHorizontal).testTag("tap-goes-to"), style = PiType.caption, color = PiTheme.palette.muted)
    }
}

/** His words in bubbles, and each card between them at full width, as the main chat draws it. */
@Composable
internal fun AgentText(text: String, streaming: Boolean = false, /** Set when it can be read aloud. */ key: String? = null) {
    // It flows in as in the main chat, and the finished message goes on where the one being written was (openspec calm-streaming-text).
    val flowing = rememberFlowingText(if (streaming) "writing" else text, text, streaming, LocalFlowHandOver.current)
    val shown = flowing.text; val writing = flowing.writing
    val parts = remember(shown, writing) { AgentRules.parts(shown, writing) }
    if (parts.isEmpty() && writing) AgentBubble { PiMarkdownText(STREAMING_CURSOR, streaming = true) }
    parts.forEachIndexed { i, part ->
        val growing = writing && i == parts.lastIndex
        if (part.card) {
            val drawn = @Composable { Box(Modifier.fillMaxWidth().testTag("agent-card")) { PiMarkdownText(part.text, streaming = growing) } }
            // [key]: a finished message of his Pi session.
            if (key != null) AgentCard(part.text, drawn) else drawn()
        }
        else {
            val words = @Composable {
                Copyable(part.all, listen = key?.let { listenAction(if (i == 0) it else "$it:$i", part.all) }) {
                    PiFoldedText(FoldedText.Part(part.text, part.full)) { words, full ->
                        val last = growing && full == (part.full != null)
                        val flow = flowing.flow?.takeIf { last }
                        PiMarkdownText(if (flow != null) flowingMarkdown(words, flow) else words, streaming = last,
                            reveal = flow?.let { TextReveal(it, shown.trimEnd('\n').length - words.length) })
                    }
                }
            }
            // Under a card his words stand by themselves: a bubble there would be one frame too many.
            if (part.under) Box(Modifier.fillMaxWidth().padding(horizontal = PiSpacing.small)) { words() } else AgentBubble { words() }
        }
    }
}

/** Press and hold for the same sheet as in every other chat, with what makes sense outside a Pi session: copy all, or select. */
@Composable
private fun Copyable(text: String, mine: Boolean = false, listen: MessageAction? = null, content: @Composable () -> Unit) {
    val role = if (mine) MessageRole.User else MessageRole.Assistant
    val name = LocalAgentTalk.current.name
    MessageActionTarget(null, role, text, title = if (mine || name == null) role.title else tr("${name}的消息", "Message from $name"), extra = listen, content = content)
}

@Composable
internal fun AgentBubble(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth(0.88f)) {
        Box(modifier.bubble().padding(horizontal = 14.dp, vertical = 10.dp)) { content() }
    }
}

@Composable
internal fun OwnerBubble(text: String, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    Box(Modifier.fillMaxWidth(0.88f), contentAlignment = Alignment.CenterEnd) {
        Copyable(text, mine = true) {
            Text(text, modifier.bubble(owner = true).padding(horizontal = 14.dp, vertical = 10.dp),
                style = PiType.prose, color = palette.userMessageText)
        }
    }
}

@Composable
private fun QuestionCard(message: AgentMessage, block: AgentBlock, busy: Boolean, onAnswer: (AgentBlock, String, (AgentStore.AnswerResult) -> Unit) -> Unit) {
    var notice by remember(block) { mutableStateOf<String?>(null) }
    AgentBubble {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (block.text.isNotBlank()) Copyable(block.text) { PiMarkdownText(block.text) }
            if (block.detail.isNotBlank()) Text(block.detail, style = PiType.caption, color = PiTheme.palette.muted)
            for (option in block.options) {
                val chosen = block.state == "answered" && block.answer == option.label
                Row(
                    Modifier.fillMaxWidth()
                        .alpha(if (block.pending || chosen) 1f else 0.5f)
                        .piInteractiveSurface(depth = PiDepth.Flat, shape = PiShapes.cardInner, containerColor = controlFill(),
                            enabled = block.pending && !busy, role = Role.Button, haptic = PiHaptic.Click) {
                            onAnswer(block, option.id) { notice = noticeOf(it) }
                        }
                        .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("agent-option:" + option.id),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(option.label, Modifier.weight(1f), style = PiType.prose.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface)
                    if (chosen) Icon(PiIcons.Check, tr("你的选择", "Your choice"), Modifier.size(18.dp), tint = PiTheme.palette.accent)
                }
            }
            val state = when {
                notice != null -> notice
                block.pending && block.options.isEmpty() -> tr("在下方输入回答。", "Answer in the message box below.")
                block.state == "answered" && block.options.none { it.label == block.answer } && block.answer.isNotBlank() -> tr("你的回答：", "You answered: ") + block.answer
                block.state == "expired" -> tr("已过期，无法再回答。", "Expired. It can’t be answered any more.")
                block.state == "inactive" -> tr("已不再等待回答。", "No longer waiting for an answer.")
                else -> null
            }
            if (state != null) Text(state, style = PiType.caption, color = PiTheme.palette.muted)
        }
    }
}

/** What an action will do, the two answers that apply to it alone, and for an ordinary tool a lasting one. */
@Composable
private fun ApprovalCard(block: AgentBlock, busy: Boolean, onAnswer: (AgentBlock, String, (AgentStore.AnswerResult) -> Unit) -> Unit) {
    // Kept with the effect, so a notice never carries over to a card that changed.
    var notice by remember(block.effectId, block.state) { mutableStateOf<String?>(null) }
    val palette = PiTheme.palette
    // Work handed over: the line below says the rest (openspec quiet-coding-handoffs).
    if (block.state == "approved" && block.standing?.scope == "project") return Text(
        if (block.always) tr("已在 ${block.standing.site} 中始终允许。发送“/coding ask ${block.standing.site}”即可再次询问。", "Always allowed in ${block.standing.site}. Send “/coding ask ${block.standing.site}” to be asked again.") else tr("你已同意交给编程。", "You let him hand this to Coding."),
        Modifier.padding(horizontal = PiSpacing.pageHorizontal).testTag("agent-approval-state"), style = PiType.caption, color = palette.muted,
    )
    block.request?.let { request ->
        val surface = Modifier.fillMaxWidth().testTag("agent-approval:" + block.effectId).bubble().padding(horizontal = PiSpacing.gutter).padding(top = PiSpacing.pageHorizontal, bottom = PiSpacing.gutter)
        return PiRequestCard(block.effectId, block.title, request, block.state, !busy, surface, notice, always = block.always, onAlways = { onAnswer(block, "always") { notice = noticeOf(it) } }) { yes, left -> onAnswer(block.copy(left = left), if (yes) "allow" else "deny") { notice = noticeOf(it) } }
    }
    Column(
        Modifier.fillMaxWidth().bubble().padding(horizontal = if (block.folded != null) PiSpacing.gutter else PiSpacing.pageHorizontal, vertical = PiSpacing.pageHorizontal).testTag("agent-approval:" + block.effectId),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val answers: @Composable ColumnScope.() -> Unit = {
            if (block.pending) {
                val lasting = block.standing?.takeIf { it.known }?.let { standing -> when (standing.scope) {
                    "site" -> tr("始终允许此网站", "Always allow this site")
                    "tools" -> tr("始终允许这些工具", "Always allow these tools")
                    "project" -> tr("在 ${standing.site} 中始终允许", "Always in ${standing.site}")
                    else -> tr("始终允许此工具", "Always allow this tool")
                } }
                fun give(answer: String) = onAnswer(block, answer) { notice = noticeOf(it) }
                // For good comes first here: he is asked once for a project, and then not again.
                if (lasting != null && block.standing?.scope == "project") PiApprovalButtons(lasting, block.denyLabel.ifBlank { tr("拒绝", "Refuse") }, !busy, { give("always") }, { give("deny") }, block.approveLabel.ifBlank { tr("仅这一次", "This time") }, { give("allow") })
                else PiApprovalButtons(block.approveLabel.ifBlank { tr("批准", "Approve") }, block.denyLabel.ifBlank { tr("拒绝", "Refuse") }, !busy, { give("allow") }, { give("deny") }, lasting, { give("always") })
                notice?.let { Text(it, style = PiType.caption, color = palette.warning) }
            } else Text(
                when (block.state) {
                    "approved" -> if (block.always) when (block.standing?.scope) {
                        "site" -> tr("已批准，以后始终允许 ${block.standing.site}。", "Approved. ${block.standing.site} is always allowed now.")
                        "tools" -> tr("已批准，以后始终允许这些工具。", "Approved. These tools are always allowed now.")
                        else -> tr("已批准，以后始终允许此工具。", "Approved. This tool is always allowed now.")
                    } else tr("已批准", "Approved")
                    "denied" -> tr("已拒绝，未执行。", "Refused. Nothing was done.")
                    "expired" -> tr("已过期，未执行。", "Expired. Nothing was done.")
                    else -> tr("已不再等待批准，未执行。", "No longer waiting. Nothing was done.")
                },
                Modifier.testTag("agent-approval-state"), style = PiType.chipLabel,
                color = if (block.state == "approved") palette.success else palette.muted,
            )
            if (block.always) Text(tr("可在 Rakazo 的“设置 › Approvals”中撤销。", "Undo it in Rakazo, under Settings, Approvals."), style = PiType.caption, color = palette.muted)
        }
        val folded = block.folded
        if (folded != null) PiFoldingApproval(folded.name, folded.place, folded.summary, folded.note, folded.parts.map { PiApprovalPart(it.title, it.hint, it.text, it.exact, it.open) }, answers)
        else {
            PiApprovalText(block.title, block.facts.map { it.label to it.value }, block.body, block.code)
            answers()
        }
    }
}

/** What he needs the owner to do on his screen, and the way there (openspec agent-live-view). */
@Composable
private fun ComputerCard(block: AgentBlock, onOpen: () -> Unit) = Column(
    Modifier.fillMaxWidth().bubble().padding(horizontal = 14.dp, vertical = 14.dp).testTag("agent-computer-card"), verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    Text(if (block.waiting) tr("他需要你操作他的电脑", "He needs you on his computer") else tr("他的电脑", "His computer"),
        Modifier.semantics { heading() }, style = PiType.sectionTitle, color = MaterialTheme.colorScheme.onSurface)
    if (block.label.isNotBlank()) SelectionContainer { Text(block.label, style = PiType.body, color = MaterialTheme.colorScheme.onSurface) }
    if (block.waiting) PiPrimaryButton(tr("打开他的画面", "Open his screen"), onOpen, Modifier.fillMaxWidth().padding(top = 2.dp).testTag("agent-computer-open"))
    else Text(tr("已不再等待你。", "No longer waiting for you."), style = PiType.chipLabel, color = PiTheme.palette.muted)
}

private fun noticeOf(result: AgentStore.AnswerResult): String? = when (result) {
    AgentStore.AnswerResult.Applied -> null
    // The card is still open, so it is not what was answered: say so before the owner taps again.
    AgentStore.AnswerResult.TooLate -> tr("内容已变化，请重新查看后再决定。", "This changed. Read it again before you decide.")
    AgentStore.AnswerResult.Failed -> tr("没有送达，请重试。", "That didn’t get through. Try again.")
}

@Composable
private fun UnsupportedRow(block: AgentBlock, onOpenRakazo: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth(0.88f)
            .then(if (onOpenRakazo == null) Modifier.bubble() else Modifier.piInteractiveSurface(depth = PiDepth.Flat, shape = PiShapes.bubbleAgent, containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                borderColor = PiTheme.palette.borderMuted.copy(alpha = 0.42f), role = Role.Button, onClickLabel = tr("在 Rakazo 中打开", "Open in Rakazo"), haptic = PiHaptic.Click, onClick = onOpenRakazo))
            .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 10.dp).testTag("agent-unsupported"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(unsupportedLabel(block), style = PiType.rowTitle, color = MaterialTheme.colorScheme.onSurface)
            Text(if (onOpenRakazo != null) tr("在 Rakazo 中打开", "Open in Rakazo") else tr("手机上无法回答", "Can’t be answered on the phone"), style = PiType.caption, color = PiTheme.palette.muted)
        }
        if (onOpenRakazo != null) Icon(PiIcons.OpenInNew, null, Modifier.size(18.dp), tint = if (block.waiting) PiTheme.palette.accent else PiTheme.palette.muted)
    }
}

/** From here on somebody else speaks (openspec one-room). [who]: empty for the assistant. */
@Composable
internal fun SpeakerLine(who: String, words: String, tag: String, action: String? = null, onAction: () -> Unit = {}) {
    val name = if (who.isEmpty()) LocalAgentTalk.current.name.orEmpty() else AgentStore.crew.member(who)?.name.orEmpty()
    Row(Modifier.fillMaxWidth().testTag(tag), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
        Figure(who.ifEmpty { null }, if (who.isEmpty()) "finished" else "done", moves = false, tall = FigureSize.Line)
        Text(androidx.compose.ui.text.buildAnnotatedString {
            pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)); append(name); pop(); append(" $words")
        }, Modifier.weight(1f), style = PiType.caption, color = PiTheme.palette.muted)
        // It is pressed on more than the line's own height.
        if (action != null) Box(Modifier.height(FigureSize.Line), contentAlignment = Alignment.Center) { PiTextAction(action, onAction, Modifier.requiredHeight(PiSpacing.tapTarget).testTag("$tag-action")) }
    }
}
@Composable
private fun TurnLine(block: AgentBlock) {
    val back = block.keep?.let { to -> AgentStore.crew.thread(to)?.let { AgentStore.crew.member(it.who)?.name } ?: LocalAgentTalk.current.name }
    SpeakerLine(block.who, when (block.why) {
        "answered" -> tr("有了答案", "has an answer"); "asks" -> tr("有个问题", "has a question"); "took" -> tr("接了过去", "took this"); "back" -> tr("回来了", "is back with you"); else -> tr("在和你说话", "is with you")
    }, "turn:" + block.why, back?.let { tr("留给${TeamIconRules.short(it)}", "Keep with ${TeamIconRules.short(it)}") }, AgentStore::keepWith)
}

@Composable
private fun NoteLine(block: AgentBlock) {
    val failed = block.note == "failed"
    val text = when {
        failed && block.text.isNotBlank() -> tr("没有完成：", "That didn’t work: ") + block.text
        failed -> tr("没有完成。", "That didn’t work.")
        else -> tr("已停止", "Stopped")
    }
    val line = @Composable {
        Text(text, Modifier.fillMaxWidth().padding(horizontal = 14.dp).testTag("agent-note:" + block.note), style = PiType.caption,
            color = if (failed) PiTheme.palette.warning else PiTheme.palette.muted, textAlign = if (failed) TextAlign.Start else TextAlign.Center)
    }
    if (failed) Copyable(text, content = line) else line()
}

/** When something was said: the time alone today, with the day otherwise. */
@Composable
internal fun agentTime(at: Long, dayWord: Boolean = false): String {
    val context = LocalContext.current
    val time = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(at))
    if (android.text.format.DateUtils.isToday(at)) return if (dayWord) tr("今天 ", "Today ") + time else time
    val near = kotlin.math.abs(at - System.currentTimeMillis()) < 6 * 86_400_000L
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(app.pi.i18n.PiLocale.currentResources().configuration.locales[0], if (near) "EEE" else "MMMd")
    val day = java.text.SimpleDateFormat(pattern, app.pi.i18n.PiLocale.currentResources().configuration.locales[0]).format(java.util.Date(at))
    return "$day $time"
}
@Composable
internal fun AgentTimeLine(at: Long) = Text(
    agentTime(at, dayWord = true), Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
    style = PiType.caption, color = PiTheme.palette.muted, textAlign = TextAlign.Center,
)

/** A message that is still only on this phone. */
@Composable
internal fun OutgoingMessage(item: AgentOutgoing, reachable: Boolean, onPi: Boolean = false, onDiscard: () -> Unit) {
    Column(Modifier.fillMaxWidth().testTag("agent-outgoing"), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val waiting = Modifier.alpha(if (item.seq == null) 0.75f else 1f)
        if (item.text.isNotBlank()) OwnerBubble(CardReport.shown(item.text), waiting)
        if (item.files.isNotEmpty()) AgentFilesView(item.files, waiting)
        val state = when {
            item.refused && onPi -> tr("没有被接受。点按删除。", "Not sent: it wasn’t accepted. Tap to remove.")
            item.refused -> tr("Rakazo 没有接受。点按删除。", "Not sent: Rakazo didn’t accept it. Tap to remove.")
            item.seq == null && !AgentStore.heard -> tr("尚未发送。电脑恢复连接后会自动发送。", "Not sent yet. It goes when the Mac is back.")
            item.seq == null && !reachable && onPi -> item.to?.let { AgentStore.crew.thread(it)?.who }.let { who -> tr("尚未发送。恢复运行后会自动发送。", "Not sent yet. It goes when ${Spoken.of(AgentStore.crew.member(who.orEmpty())?.pronouns).isRunning} again.") }
            item.seq == null && !reachable -> tr("尚未发送。Rakazo 恢复连接后会自动发送。", "Not sent yet. It goes when Rakazo is back.")
            else -> null
        }
        if (state != null) Text(state, Modifier.then(if (item.refused) Modifier.piClickable(role = Role.Button, onClick = onDiscard) else Modifier)
            .padding(horizontal = 4.dp, vertical = 2.dp).testTag("agent-unsent"), style = PiType.caption, color = PiTheme.palette.warning)
    }
}
