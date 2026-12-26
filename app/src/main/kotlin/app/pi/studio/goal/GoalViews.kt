package app.pi.studio.goal

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.host.ExtPanel
import app.pi.i18n.tr
import app.pi.protocol.HookMessage
import app.pi.studio.chat.StudioCanvasHeader
import app.pi.studio.chat.rememberSheetClose
import app.pi.ui.blocks.BlockColumn
import app.pi.ui.blocks.ProseText
import app.pi.ui.blocks.SelectableContent
import app.pi.ui.blocks.ToolActionMenu
import app.pi.ui.blocks.formatClock
import app.pi.ui.components.PiCard
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiDivider
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSecondaryButton
import app.pi.ui.components.PiSegmentedControl
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.components.piInteractiveSurface
import app.pi.ui.extension.chromeText
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.delay

private val EDGE = 18.dp
private val TOUCH = 48.dp
/** The padding inside a PiTextAction, taken back so that its words line up with the text above. */
private val ACTION_INSET = 10.dp
private const val CLAMP = 4

// ------------------------------------------------------------------------------- words

internal fun goalTime(ms: Long): String {
    val m = (ms / GoalRules.MINUTE).coerceAtLeast(0)
    return when {
        m < 1 -> tr("不到 1 分钟", "under a minute")
        m < 60 -> tr("$m 分钟", "$m min")
        m % 60 == 0L -> tr("${m / 60} 小时", "${m / 60} h")
        else -> tr("${m / 60} 小时 ${m % 60} 分", "${m / 60} h ${m % 60} min")
    }
}

private fun checkState(view: GoalView): String = when (val n = view.goal.turns) {
    0 -> if (view.lastCheck == null) tr("还没检查", "not checked yet") else tr("还没达成", "not met yet")
    1 -> tr("检查了 1 次，还没达成", "checked once, not met yet")
    else -> tr("检查了 $n 次，还没达成", "checked $n times, not met yet")
}

@Composable
private fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(10_000); now = System.currentTimeMillis() } }
    return now
}

/** What the extension's own line adds (D3). */
@Composable
internal fun rememberGoalLive(goals: GoalStore, widgets: List<ExtPanel>): GoalLive {
    val line = widgets.firstOrNull { it.key == GoalRules.TYPE }?.lines?.firstOrNull() ?: goals.line
    return remember(line) { GoalRules.live(line?.let(::chromeText)) }
}

/** Between a run, its check and the next run Pi is idle for a moment. That is not worth saying. */
@Composable
private fun settled(phase: GoalPhase): GoalPhase {
    var shown by remember { mutableStateOf(phase) }
    LaunchedEffect(phase) { if (phase == GoalPhase.Waiting && shown != phase) delay(2_000); shown = phase }
    return if (phase == GoalPhase.Waiting) shown else phase
}

// ------------------------------------------------------------------------------- the line

/** The goal above the message box, in the place of the extension's terminal line. */
@Composable
internal fun GoalLine(view: GoalView, live: GoalLive, streaming: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    val phase = settled(GoalRules.phase(view, live, streaming))
    val paused = phase == GoalPhase.Paused
    val goal = remember(view.goal.text) { view.goal.text.replace(Regex("\\s+"), " ") }
    val time = goalTime(rememberNow() - view.goal.since)
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = PiSpacing.composerPageMargin)
            .padding(bottom = 6.dp)
            .piInteractiveSurface(
                depth = PiDepth.Card,
                shape = PiShapes.card,
                containerColor = if (paused) lerp(palette.cardBg, palette.warning, 0.13f) else palette.cardBg,
                borderColor = if (paused) palette.warning.copy(alpha = 0.45f) else palette.borderMuted.copy(alpha = 0.60f),
                role = Role.Button,
                onClickLabel = tr("打开目标", "Open the goal"),
                onClick = onOpen,
            )
            .heightIn(min = 52.dp)
            .padding(start = 14.dp, end = 12.dp, top = 7.dp, bottom = 7.dp)
            .testTag("goal-line"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        PiIcon(if (paused) PiIcons.PauseCircle else PiIcons.Goal, size = PiIconSize.Control, tint = if (paused) palette.warning else palette.accent)
        Column(Modifier.weight(1f)) {
            Text(
                if (paused) tr("目标暂停了，需要你", "Goal paused, needs you") else goal,
                style = PiType.rowTitle, color = if (paused) palette.warning else palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                when (phase) {
                    GoalPhase.Paused -> goal
                    GoalPhase.Checking -> tr("$time，正在检查", "$time, checking it now")
                    GoalPhase.Waiting -> tr("$time，等你写下一条", "$time, waiting for you to write")
                    GoalPhase.Working -> checkState(view).let { tr("$time，$it", "$time, $it") }
                },
                style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        PiIcon(PiIcons.ChevronRight, size = PiIconSize.Inline, tint = palette.muted)
    }
}

// ------------------------------------------------------------------------------- the sheet

@Composable
internal fun GoalSheet(goals: GoalStore, live: GoalLive, streaming: Boolean) {
    val page = goals.page ?: return
    PiSheet(onDismiss = goals::close, resetKey = page) {
        val close = rememberSheetClose(goals::close)
        val view = goals.view
        if (page == GoalStore.Page.Goal && view != null) {
            GoalPage(view, live, streaming, close, goals::edit, goals::stop, goals::carryOn)
        } else {
            BackHandler(enabled = view != null) { goals.back() }
            GoalForm(goals, editing = view != null, close)
        }
    }
}

@Composable
internal fun ColumnScope.GoalPage(
    view: GoalView, live: GoalLive, streaming: Boolean,
    onClose: () -> Unit, onEdit: () -> Unit, onStop: () -> Unit, onCarryOn: () -> Unit,
) {
    val palette = PiTheme.palette
    val goal = view.goal
    val phase = settled(GoalRules.phase(view, live, streaming))
    StudioCanvasHeader(
        tr("目标", "Goal"), Modifier.padding(start = EDGE, end = 4.dp, top = 2.dp),
        subtitle = when (phase) {
            GoalPhase.Working -> tr("Pi 正在做", "Pi is working on it")
            GoalPhase.Checking -> tr("正在检查是否达成", "Checking whether it is met")
            GoalPhase.Paused -> tr("暂停了，需要你", "Paused, needs you")
            GoalPhase.Waiting -> tr("你发下一条消息后继续", "Carries on after your next message")
        },
        onClose = onClose,
    )
    Column(
        Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = EDGE, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        GoalText(goal.text, Modifier.testTag("goal-text"))
        view.lastCheck?.let { check ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (check.message.news == GoalNews.Paused) tr("暂停的原因", "Why it paused") else tr("上次检查：还没达成", "Last check: not met yet"),
                        Modifier.weight(1f), style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = palette.text,
                    )
                    if (check.at > 0) Text(formatClock(check.at), style = PiType.caption, color = palette.muted)
                }
                SelectionContainer { Text(check.message.text, style = PiType.body, color = palette.text) }
            }
        }
        Column {
            PiDivider()
            Fact(tr("检查", "Checks"), tr("${goal.turns}/${goal.maxTurns} 次", "${goal.turns} of ${goal.maxTurns}"))
            val cost = maxOf(goal.cost, live.cost ?: 0.0)
            if (cost > 0 || goal.maxCost != null) {
                val limit = goal.maxCost?.let { tr("，上限 ${GoalRules.dollars(it)}", " of ${GoalRules.dollars(it)}") }.orEmpty()
                val check = view.lastCheckCost?.let { tr("，上次检查 ${GoalRules.dollars(it)}", ", last check ${GoalRules.dollars(it)}") }.orEmpty()
                Fact(tr("费用", "Cost"), GoalRules.dollars(cost) + limit + check)
            }
            val time = goalTime(rememberNow() - goal.since)
            Fact(tr("时间", "Time"), goal.maxTime?.let { tr("$time，上限 ${goalTime(it)}", "$time of ${goalTime(it)}") } ?: tr("$time，没有上限", "$time, no limit"))
        }
    }
    Column(Modifier.fillMaxWidth().padding(start = EDGE, end = EDGE, top = 8.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (phase == GoalPhase.Paused || phase == GoalPhase.Waiting) {
            PiPrimaryButton(tr("继续", "Carry on"), onCarryOn, Modifier.fillMaxWidth().heightIn(min = TOUCH).testTag("goal-carry-on"))
        } else if (phase == GoalPhase.Working) {
            Text(tr("停止目标后，Pi 会做完这一轮。", "If you stop it, Pi still finishes this turn."), style = PiType.caption, color = palette.muted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PiSecondaryButton(tr("修改目标", "Edit goal"), onEdit, Modifier.weight(1f).heightIn(min = TOUCH).testTag("goal-edit"))
            PiSecondaryButton(tr("停止目标", "Stop goal"), onStop, Modifier.weight(1f).heightIn(min = TOUCH).testTag("goal-stop"), tone = palette.error)
        }
    }
}

@Composable
private fun Fact(name: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(name, style = PiType.body, color = PiTheme.palette.muted)
        Text(value, Modifier.weight(1f), style = PiType.body.copy(textAlign = TextAlign.End), color = PiTheme.palette.text)
    }
    PiDivider()
}

/** A goal can be a page long: its first lines, and the rest on request. */
@Composable
private fun GoalText(text: String, modifier: Modifier = Modifier, inCard: Boolean = false) {
    var whole by rememberSaveable(text) { mutableStateOf(false) }
    var cut by remember(text) { mutableStateOf(false) }
    Column(modifier) {
        SelectionContainer {
            Text(
                // In a preview an empty line would leave a row with nothing but the ellipsis.
                if (whole) text else remember(text) { text.replace(Regex("\\n\\s*\\n"), "\n") },
                style = if (inCard) PiTheme.text.prose.copy(fontFamily = PiTheme.typography.proseFontFamily(), fontWeight = FontWeight.Normal) else PiType.body,
                color = PiTheme.palette.text, maxLines = if (whole) Int.MAX_VALUE else CLAMP,
                overflow = TextOverflow.Ellipsis, onTextLayout = { if (!whole) cut = it.hasVisualOverflow },
            )
        }
        if (cut || whole) {
            PiTextAction(
                if (whole) tr("收起", "Show less") else tr("显示完整目标", "Show the whole goal"), { whole = !whole },
                Modifier.offset(x = -ACTION_INSET).heightIn(min = TOUCH).testTag("goal-whole"),
            )
        } else if (inCard) {
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
internal fun ColumnScope.GoalForm(goals: GoalStore, editing: Boolean, onClose: () -> Unit) {
    val palette = PiTheme.palette
    StudioCanvasHeader(
        if (editing) tr("修改目标", "Edit goal") else tr("设定目标", "Set a goal"),
        Modifier.padding(start = if (editing) 4.dp else EDGE, end = 4.dp, top = 2.dp),
        subtitle = tr("检查通过之前，Pi 会一直做下去", "Pi keeps working until a check says it’s met"),
        onBack = if (editing) goals::back else null, backLabel = tr("返回目标", "Back to the goal"), onClose = onClose,
    )
    Column(
        Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = EDGE, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PiTextField(
            goals.draft, { goals.draft = it }, Modifier.testTag("goal-field"), label = tr("做完时应该是什么样？", "What should be true at the end?"),
            placeholder = tr("例如：所有测试通过，应用已装到我的手机上", "For example: all tests pass and the app is on my phone"),
            singleLine = false, maxLines = 10, minHeight = 118.dp,
        )
        Limit(tr("花到多少停下", "Stop at a cost"), COSTS, goals.maxCost, GoalRules::dollarsShort) { goals.maxCost = it }
        Limit(tr("多久后停下", "Stop after a time"), TIMES, goals.maxTime, ::hours) { goals.maxTime = it }
        val checks = goals.view?.goal?.maxTurns ?: GoalRules.DEFAULT_CHECKS
        Text(
            tr("检查 $checks 次仍未达成也会停下。", "It also stops after $checks checks that don’t pass.") +
                if (editing) tr("修改后，检查次数、费用和时间重新计算。", " Changing the goal starts checks, cost and time again.") else "",
            style = PiType.caption, color = palette.muted,
        )
    }
    PiPrimaryButton(
        if (editing) tr("用新目标重新开始", "Start with this goal") else tr("开始", "Start goal"), goals::start,
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 14.dp).heightIn(min = TOUCH).testTag("goal-start"),
        enabled = goals.draft.isNotBlank(),
    )
}

private val COSTS = listOf(5.0, 10.0, 25.0)
private val TIMES = listOf(GoalRules.HOUR, 4 * GoalRules.HOUR, 8 * GoalRules.HOUR)
private fun GoalRules.dollarsShort(n: Double) = "$" + plain(n)
private fun hours(ms: Long) = if (ms % GoalRules.HOUR == 0L) "${ms / GoalRules.HOUR} h" else "${ms / GoalRules.MINUTE} min"

/** [offered], and [chosen] when it was set to something else before. */
@Composable
private fun <T : Comparable<T>> Limit(label: String, offered: List<T>, chosen: T?, name: (T) -> String, onChoose: (T?) -> Unit) {
    val values = remember(chosen) { (offered + listOfNotNull(chosen)).distinct().sorted() }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = PiType.rowTitle, color = PiTheme.palette.text)
        PiSegmentedControl(
            listOf(NONE to tr("不限", "No limit")) + values.map { it.toString() to name(it) },
            chosen?.toString() ?: NONE, { picked -> onChoose(values.firstOrNull { it.toString() == picked }) }, Modifier.fillMaxWidth(),
        )
    }
}
private const val NONE = "none"

// ------------------------------------------------------------------------------- the chat

/** A message of the goal in the chat. */
@Composable
internal fun GoalCard(item: HookMessage, message: GoalMessage, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    val goals = LocalGoals.current
    val facts = goals?.facts?.get(item.key)
    val (title, icon, tone) = when (message.news) {
        GoalNews.Set -> Triple(tr("目标", "Goal"), PiIcons.Goal, palette.accent)
        GoalNews.Unmet -> Triple(tr("目标还没达成", "Goal not met yet"), PiIcons.Goal, palette.accent)
        GoalNews.Near -> Triple(tr("目标快到上限了", "Goal close to its limit"), PiIcons.Goal, palette.warning)
        GoalNews.Paused -> Triple(tr("目标暂停了，需要你", "Goal paused, needs you"), PiIcons.PauseCircle, palette.warning)
        GoalNews.Stopped -> Triple(tr("目标停止了，没有达成", "Goal stopped without being met"), PiIcons.PauseCircle, palette.warning)
        GoalNews.Met -> Triple(tr("目标达成", "Goal met"), PiIcons.CheckCircle, palette.success)
    }
    val text = when (message.news) {
        GoalNews.Near -> tr("Pi 收到了收尾的要求：提交工作，写下结果和剩下的事。已用 ${message.text}。", "Pi was told to wrap up: commit the work, and write down the results and what is left. Used so far: ${message.text}.")
        GoalNews.Stopped -> tr("到了 ${message.text}。", "It reached ${message.text}.")
        else -> message.text
    }
    val over = message.news == GoalNews.Met || message.news == GoalNews.Stopped
    ToolActionMenu(command = null, output = text, fullOutputPath = null) {
        BlockColumn(modifier.testTag("goal-card")) {
            SelectableContent {
                PiCard(Modifier.fillMaxWidth(), depth = PiDepth.Flat, containerColor = palette.cardBg, contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        PiIcon(icon, size = PiIconSize.Control, tint = tone)
                        Text(title, Modifier.weight(1f), style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = palette.text)
                        val aside = when {
                            over && facts != null && facts.checks > 0 -> goalTime(facts.tookMs).let { took ->
                                if (facts.checks == 1) tr("$took，检查 1 次", "$took, 1 check") else tr("$took，检查 ${facts.checks} 次", "$took, ${facts.checks} checks")
                            }
                            item.ts > 0 -> formatClock(item.ts)
                            else -> null
                        }
                        aside?.let { Text(it, style = PiType.caption, color = palette.muted) }
                    }
                    if (message.news == GoalNews.Set) GoalText(text, Modifier.padding(top = 6.dp), inCard = true)
                    else if (text.isNotEmpty()) ProseText(text, Modifier.padding(top = 6.dp, bottom = if (over && !facts?.goal.isNullOrEmpty()) 0.dp else 12.dp))
                    if (over && !facts?.goal.isNullOrEmpty()) PastGoal(facts!!.goal)
                    if (message.news == GoalNews.Paused && goals != null) PausedActions(goals, item.key)
                }
            }
        }
    }
}

@Composable
private fun PastGoal(text: String) {
    var shown by rememberSaveable(text) { mutableStateOf(false) }
    PiTextAction(
        if (shown) tr("收起目标", "Hide the goal") else tr("显示目标", "Show the goal"), { shown = !shown },
        Modifier.offset(x = -ACTION_INSET).heightIn(min = TOUCH).testTag("goal-show"),
    )
    if (shown) ProseText(text, Modifier.padding(bottom = 12.dp), color = PiTheme.palette.muted)
}

/** Only the newest message, while the goal still waits. */
@Composable
private fun PausedActions(goals: GoalStore, key: String) {
    if (goals.pausedKey != key || goals.view?.paused != true || goals.working) return
    Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PiPrimaryButton(tr("继续", "Carry on"), goals::carryOn, Modifier.weight(1f).heightIn(min = TOUCH).testTag("goal-card-carry-on"))
        PiSecondaryButton(tr("停止目标", "Stop goal"), goals::stop, Modifier.weight(1f).heightIn(min = TOUCH).testTag("goal-card-stop"), tone = PiTheme.palette.error)
    }
}
