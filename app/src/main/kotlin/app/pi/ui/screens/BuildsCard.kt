package app.pi.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.studio.builds.Build
import app.pi.studio.builds.BuildChat
import app.pi.studio.builds.BuildState
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiLineMini
import app.pi.ui.components.PiLineStop
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiStopState
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.piLineBelow
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.delay

/**
 * What the Mac is building and what waits behind it, on top of the Sessions drawer while there is any
 * (openspec show-builds-in-line). One line per project, the first one out on top. A build that lacks one before it
 * hangs on a dashed line, and its chat can be asked to add it.
 */
@Composable
internal fun BuildsCard(
    builds: List<Build>,
    asking: Set<String>,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onOpen: (Build, BuildChat) -> Unit,
    onAsk: (Build) -> Unit,
) {
    val projects = builds.groupBy { it.project }.toList()
    val lacking = builds.count { it.lacks.isNotEmpty() }
    DrawerFoldCard(
        icon = PiIcons.Layers,
        title = tr("构建", "Builds"),
        count = "${builds.size}",
        collapsed = collapsed,
        foldLabel = tr("收起构建", "Collapse builds"),
        unfoldLabel = tr("展开构建", "Expand builds"),
        onToggle = onToggle,
        cardTag = BuildTags.CARD,
        headerTag = BuildTags.HEADER,
        afterCount = {
            if (collapsed) {
                val each = if (projects.size > 1) 3 else 5
                projects.take(2).forEach { (_, line) ->
                    val first = line.take(each)
                    PiLineMini(first.map(::stopOf), first.map(::cutOff), Modifier.testTag(BuildTags.MINI))
                }
            }
        },
        headerEnd = {
            if (collapsed && lacking > 0) {
                SlimChip(SlimRowChip.Warning(tr("$lacking 个缺少构建", if (lacking == 1) "1 lacks a build" else "$lacking lack a build")), Modifier.testTag(BuildTags.WARNING))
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
            }
        }
    }
}

private fun stopOf(build: Build) = when {
    build.state == BuildState.Building -> PiStopState.Now
    build.lacks.isNotEmpty() -> PiStopState.Broken
    else -> PiStopState.Waiting
}

/** Only what it lacks of the line itself breaks the line; what went out is no longer in it. */
private fun cutOff(build: Build) = build.lacks.any { !it.shipped }

@Composable
private fun BuildRow(build: Build, number: Int, next: Build?, asking: Boolean, onOpen: (Build, BuildChat) -> Unit, onAsk: (Build) -> Unit) {
    val palette = PiTheme.palette
    val chat = build.chat
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (chat == null) Modifier
                else Modifier.piClickable(onClickLabel = tr("打开会话", "Open chat"), pressedScale = 1f, haptic = PiHaptic.None) { onOpen(build, chat) },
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
                listOfNotNull(stateLabel(build.state, chat != null), build.branch.takeIf { it != build.name }).joinToString(" · "),
                style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (chat == null) Text(tr("在会话之外启动", "Started outside a chat"), style = PiType.caption, color = palette.muted, maxLines = 1)
            if (build.lacks.isNotEmpty()) {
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
            if (build.askable) {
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

private fun stateLabel(state: BuildState, asks: Boolean) = when (state) {
    BuildState.Building -> tr("正在构建", "Building")
    BuildState.Ready -> if (asks) tr("就绪，等你同意", "Ready, needs your yes") else tr("等待中", "Waiting")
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
}
