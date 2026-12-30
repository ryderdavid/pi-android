package app.pi.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.studio.builds.BranchWhy
import app.pi.studio.builds.Build
import app.pi.studio.builds.BuildChat
import app.pi.studio.builds.BuildProject
import app.pi.studio.builds.BuildState
import app.pi.studio.builds.ReadyWork
import app.pi.studio.builds.UnfinishedWork
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiLineMini
import app.pi.ui.components.PiLineStop
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiStopState
import app.pi.ui.components.PiTick
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.piLineBelow
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.delay

/**
 * What the Mac is building and what waits behind it, on top of the Sessions drawer
 * (openspec show-builds-in-line). With nothing in line it says what was built last (openspec keep-builds-card). One line per project, the first one out on top. A build that lacks one before it
 * hangs on a dashed line, and its chat can be asked to add it. Below the line: finished work in no build yet, which
 * the owner ticks and sends as one build (openspec send-ready-builds).
 */
@Composable
internal fun BuildsCard(
    builds: List<Build>,
    asking: Set<String>,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onOpen: (String, BuildChat) -> Unit,
    onAsk: (Build) -> Unit,
    ready: List<ReadyWork> = emptyList(),
    ticked: Set<String> = emptySet(),
    sending: Set<String> = emptySet(),
    onTick: (String) -> Unit = {},
    onSend: (List<String>) -> Unit = {},
    known: List<BuildProject> = emptyList(),
) {
    // Projects with something in line come first.
    val projects = (builds.map { it.project } + ready.map { it.project } + known.map { it.project }).distinct().map { p -> p to builds.filter { it.project == p } }
    val idle = builds.isEmpty() && ready.isEmpty()
    val unfinished = known.sumOf { it.unfinished.size }
    val settle = known.sumOf { p -> p.unfinished.count { it.why?.open == true } }
    val lacking = builds.count { it.lacks.isNotEmpty() && !it.merging }
    DrawerFoldCard(
        icon = PiIcons.Layers,
        title = tr("构建", "Builds"),
        count = if (builds.isEmpty()) "" else "${builds.size}",
        collapsed = collapsed,
        foldLabel = tr("收起构建", "Collapse builds"),
        unfoldLabel = tr("展开构建", "Expand builds"),
        onToggle = onToggle,
        cardTag = BuildTags.CARD,
        headerTag = BuildTags.HEADER,
        headline = known.maxByOrNull { it.at }?.takeIf { idle && collapsed }?.let(::lastBuild),
        afterCount = {
            if (collapsed) {
                val each = if (projects.size > 1) 3 else 5
                projects.filter { it.second.isNotEmpty() }.take(2).forEach { (_, line) ->
                    val first = line.take(each)
                    PiLineMini(first.map(::stopOf), first.map(::cutOff), Modifier.testTag(BuildTags.MINI))
                }
            }
        },
        headerEnd = {
            if (collapsed && lacking > 0) {
                SlimChip(SlimRowChip.Warning(tr("$lacking 个缺少构建", if (lacking == 1) "1 lacks a build" else "$lacking lack a build")), Modifier.testTag(BuildTags.WARNING))
            } else if (collapsed && ready.isNotEmpty()) {
                SlimChip(SlimRowChip.Note(tr("${ready.size} 项就绪", "${ready.size} ready")), Modifier.testTag(BuildTags.READY))
            } else if (collapsed && idle && settle > 0) {
                SlimChip(SlimRowChip.Warning(tr("$settle 项待处理", "$settle to settle")), Modifier.testTag(BuildTags.SETTLE))
            } else if (collapsed && idle && unfinished > 0) {
                SlimChip(SlimRowChip.Note(tr("$unfinished 项未完成", "$unfinished unfinished")), Modifier.testTag(BuildTags.UNFINISHED))
            }
        },
    ) {
        val colors = slimGroupColors()
        projects.forEachIndexed { index, (project, line) ->
            Column(
                Modifier
                    .fillMaxWidth()
                    // The header is the card's first segment.
                    .slimGroupSegment(PiCardGroupPosition.of(index + 1, projects.size + 1), colors.container, colors.border, colors.divider)
                    .padding(top = 10.dp, bottom = 6.dp),
            ) {
                Row(
                    Modifier.padding(start = 12.dp, end = 13.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PiIcon(icon = PiIcons.FolderOpen, size = PiIconSize.Inline, tint = PiTheme.palette.muted, contentDescription = null)
                    Text(project, style = PiType.chipLabel.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                line.forEachIndexed { i, build ->
                    BuildRow(build, number = i + 1, next = line.getOrNull(i + 1), asking = build.id in asking, onOpen = onOpen, onAsk = onAsk)
                }
                val waiting = ready.filter { it.project == project }
                if (waiting.isNotEmpty()) ReadySection(waiting, inLine = line.size, ticked, sending, onTick, onOpen, onSend)
                known.firstOrNull { it.project == project }?.let { own ->
                    if (line.isEmpty() && waiting.isEmpty()) {
                        Text(tr("${lastBuild(own)}，没有等待中的构建", "${lastBuild(own)}, nothing waiting"), Modifier.padding(start = 12.dp, end = 13.dp, bottom = 4.dp), style = PiType.caption, color = PiTheme.palette.muted)
                    }
                    if (own.unfinished.isNotEmpty()) UnfinishedSection(own.unfinished, onOpen)
                }
            }
        }
    }
}

private fun lastBuild(known: BuildProject) = relativeTime(known.at).let { tr("上次构建 ${known.last} · $it", "Last build ${known.last} · $it") }

/** What is not on main yet, so in no build either. */
@Composable
private fun UnfinishedSection(work: List<UnfinishedWork>, onOpen: (String, BuildChat) -> Unit) {
    val palette = PiTheme.palette
    HorizontalDivider(Modifier.padding(top = 6.dp), thickness = PiSpacing.hairlineThin, color = slimGroupColors().divider)
    Text(
        tr("尚未进入 main", "Not on main yet"), Modifier.padding(start = 12.dp, end = 13.dp, top = 10.dp),
        style = PiType.chipLabel.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
    )
    work.forEach { item ->
        val chat = item.chat?.takeIf { it.workspaceId != null }
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (chat == null) Modifier else Modifier.piClickable(onClickLabel = tr("打开会话", "Open chat"), pressedScale = 1f, haptic = PiHaptic.None) { onOpen(item.name, chat) })
                .testTag(BuildTags.LEFT)
                .heightIn(min = 48.dp)
                .padding(start = 12.dp, end = 13.dp, top = 4.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(item.name, style = PiType.body.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // A question to him is there to be read.
            Text(whyLine(item), style = PiType.caption, color = palette.muted, maxLines = if (item.why?.kind == BranchWhy.Kind.Owner) 6 else 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Why it is not on main, its first words standing out. Without that, how much there is. */
@Composable
private fun whyLine(item: UnfinishedWork): AnnotatedString {
    val much = listOfNotNull(
        item.commits.takeIf { it > 0 }?.let { tr("$it 个提交", if (it == 1) "1 commit" else "$it commits") },
        item.files.takeIf { it > 0 }?.let { tr("$it 个文件未提交", if (it == 1) "1 file not committed" else "$it files not committed") },
    ).joinToString(" · ")
    val why = item.why ?: return AnnotatedString(much)
    val issues = why.issues.joinToString(", ")
    val (first, rest) = when (why.kind) {
        BranchWhy.Kind.Free -> tr("现在可以合并", "Can land now") to tr(" · $issues 已完成", " · $issues " + if (why.issues.size == 1) "is done" else "are done")
        BranchWhy.Kind.None -> tr("未说明原因", "No reason given") to " · $much"
        BranchWhy.Kind.Owner -> tr("等你决定：", "Waits for you:") to " ${why.text}"
        BranchWhy.Kind.Waits -> tr("等待 $issues", "Waits for $issues") to if (why.text.isEmpty()) "" else " · ${why.text}"
        BranchWhy.Kind.Unfinished -> tr("未完成：", "Unfinished:") to " ${why.text}"
    }
    val color = when (why.kind) { BranchWhy.Kind.Free -> PiTheme.palette.accent; BranchWhy.Kind.None -> PiTheme.palette.warning; else -> MaterialTheme.colorScheme.onSurface }
    return buildAnnotatedString { withStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold)) { append(first) }; append(rest) }
}

@Composable
private fun ReadySection(
    work: List<ReadyWork>, inLine: Int, ticked: Set<String>, sending: Set<String>,
    onTick: (String) -> Unit, onOpen: (String, BuildChat) -> Unit, onSend: (List<String>) -> Unit,
) {
    val palette = PiTheme.palette
    if (inLine > 0) HorizontalDivider(Modifier.padding(top = 6.dp), thickness = PiSpacing.hairlineThin, color = slimGroupColors().divider)
    Row(Modifier.padding(start = 12.dp, end = 13.dp, top = if (inLine > 0) 10.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(tr("可以构建", "Ready to build"), style = PiType.chipLabel.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Text(tr("${work.size} 项，尚未进入构建", "${work.size}, in no build yet"), style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    work.forEach { item ->
        val chat = item.chat?.takeIf { it.workspaceId != null }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Its circle stands below the circles of the line. Without a chat nobody could be told to build it, so there is none.
            if (chat == null) Spacer(Modifier.width(12.dp))
            else PiTick(item.id in ticked, tr("选择 ${item.name}", "Pick ${item.name}"), { onTick(item.id) }, Modifier.padding(start = 1.dp).testTag(BuildTags.TICK), enabled = item.id !in sending)
            Column(
                Modifier
                    .weight(1f)
                    .then(if (chat == null) Modifier else Modifier.piClickable(onClickLabel = tr("打开会话", "Open chat"), pressedScale = 1f, haptic = PiHaptic.None) { onOpen(item.name, chat) })
                    .testTag(BuildTags.WORK)
                    .heightIn(min = 52.dp)
                    .padding(end = 13.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(item.name, style = PiType.body.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (item.commits == 0 && chat == null) tr("已在 main 上，随下一个构建发出", "On main, goes out with the next build")
                    else if (item.commits == 0) tr("已在 main 上", "On main")
                    else tr("还需合并 · ${item.commits} 个提交", "Still has to be merged · ${item.commits} " + if (item.commits == 1) "commit" else "commits"),
                    style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    val picked = work.filter { it.id in ticked }
    if (picked.isEmpty()) return
    val busy = picked.any { it.id in sending }
    Row(
        Modifier.padding(start = 49.dp, end = 13.dp, top = 4.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PiPrimaryButton(
            label = when {
                busy -> tr("正在送出…", "Sending…")
                picked.size == 1 -> tr("构建这一项", "Build this one")
                else -> tr("构建这 ${picked.size} 项", "Build these ${picked.size}")
            },
            onClick = { onSend(picked.map { it.id }) }, modifier = Modifier.testTag(BuildTags.SEND), enabled = !busy, compact = true, glow = false,
        )
        val place = if (inLine > 0) tr("排在前面 $inLine 个之后", "after the $inLine in line") else tr("马上开始", "right away")
        Text(
            tr("包含 main 上的全部内容，$place", "With everything on main, $place"),
            Modifier.weight(1f), style = PiType.caption, color = palette.muted, maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun stopOf(build: Build) = when {
    build.state == BuildState.Building -> PiStopState.Now
    build.merging -> PiStopState.Joining
    build.lacks.isNotEmpty() -> PiStopState.Broken
    else -> PiStopState.Waiting
}

/** Only what it lacks of the line itself breaks the line; what went out is no longer in it. */
private fun cutOff(build: Build) = !build.merging && build.lacks.any { !it.shipped }

@Composable
private fun BuildRow(build: Build, number: Int, next: Build?, asking: Boolean, onOpen: (String, BuildChat) -> Unit, onAsk: (Build) -> Unit) {
    val palette = PiTheme.palette
    val chat = build.chat
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (chat == null) Modifier
                else Modifier.piClickable(onClickLabel = tr("打开会话", "Open chat"), pressedScale = 1f, haptic = PiHaptic.None) { onOpen(build.name, chat) },
            )
            .testTag(BuildTags.ROW)
            .padding(start = 12.dp, end = 13.dp)
            .heightIn(min = 48.dp)
            .then(if (next == null) Modifier else Modifier.piLineBelow(broken = cutOff(next)))
            .padding(bottom = if (next == null) 6.dp else 14.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        PiLineStop(stopOf(build), number)
        Column(Modifier.weight(1f).padding(top = 2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    build.name, Modifier.weight(1f), style = PiType.body.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (build.state == BuildState.Building && build.startedAt != null) {
                    Text(buildAge(build.startedAt), style = PiType.caption, color = palette.muted, maxLines = 1, softWrap = false)
                }
            }
            Text(
                listOfNotNull(if (build.merging) tr("正在合并前面的构建", "Merging the builds ahead") else stateLabel(build.state), build.branch.takeIf { it != build.name }).joinToString(" · "),
                style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (chat == null) Text(tr("在会话之外启动", "Started outside a chat"), style = PiType.caption, color = palette.muted, maxLines = 1)
            if (build.merging) Unit
            else if (build.lacks.isNotEmpty()) {
                val names = build.lacks.map { it.name }
                BuildNote(PiIcons.Warning, tr("缺少 ${names.joinToString("、")}", "Lacks ${names.joinToString(" and ")}"), palette.warning, palette.warning, BuildTags.LACKS)
            } else if (number > 1) {
                val ahead = number - 1
                BuildNote(
                    PiIcons.Check,
                    if (ahead == 1) tr("已包含前面的构建", "Contains the build ahead") else tr("已包含前面的 $ahead 个构建", if (ahead == 2) "Contains both builds ahead" else "Contains all $ahead builds ahead"),
                    palette.success, palette.muted, BuildTags.CONTAINS,
                )
            }
            if (build.askable && !build.merging) {
                PiPrimaryButton(
                    label = when {
                        build.asked -> tr("已通知该会话", "Asked")
                        asking -> tr("正在通知…", "Asking…")
                        else -> tr("让该会话补上", "Ask this chat to add it")
                    },
                    onClick = { onAsk(build) },
                    modifier = Modifier.padding(top = 8.dp).testTag(BuildTags.ASK),
                    enabled = !asking && !build.asked,
                    compact = true,
                    glow = false,
                )
            }
        }
    }
}

@Composable
private fun BuildNote(icon: ImageVector, text: String, tint: Color, ink: Color, tag: String) = Row(
    Modifier.padding(top = 3.dp).testTag(tag),
    horizontalArrangement = Arrangement.spacedBy(5.dp),
) {
    PiIcon(icon = icon, modifier = Modifier.padding(top = 1.dp), size = PiIconSize.Inline, tint = tint, contentDescription = null)
    Text(text, style = PiType.caption, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

internal fun stateLabel(state: BuildState) = when (state) {
    BuildState.Building -> tr("正在构建", "Building")
    BuildState.Ready -> tr("等待构建", "Waiting to build")
    BuildState.Working -> tr("仍在进行中", "Still being worked on")
}

/** How long it has been building, counted on while it is on screen. */
@Composable
private fun buildAge(since: Long): String {
    val minutes by produceState(minutesSince(since), since) {
        while (true) {
            delay(15_000)
            value = minutesSince(since)
        }
    }
    return if (minutes < 1) tr("刚刚", "now") else tr("$minutes 分钟", "$minutes min")
}
private fun minutesSince(at: Long) = ((System.currentTimeMillis() - at) / 60_000).coerceAtLeast(0)

internal object BuildTags {
    const val CARD = "builds-card"
    const val HEADER = "builds-header"
    const val MINI = "builds-mini"
    const val WARNING = "builds-warning"
    const val ROW = "builds-row"
    const val LACKS = "builds-lacks"
    const val CONTAINS = "builds-contains"
    const val ASK = "builds-ask"
    const val READY = "builds-ready"
    const val WORK = "builds-work"
    const val UNFINISHED = "builds-unfinished"
    const val SETTLE = "builds-settle"
    const val LEFT = "builds-left"
    const val TICK = "builds-tick"
    const val SEND = "builds-send"
}
