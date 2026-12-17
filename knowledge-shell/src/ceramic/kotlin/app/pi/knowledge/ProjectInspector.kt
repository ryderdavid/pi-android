package app.pi.knowledge

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.Text
import app.pi.ui.components.*
import app.pi.ui.theme.*
import app.pi.i18n.tr
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.text.font.FontWeight
import app.pi.remote.RemoteTailscaleTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

@Composable
internal fun ProjectInspector(
    link: RemoteTailscaleTransport,
    open: Boolean = false,
    consumed: () -> Unit = {},
) {
    var show by rememberSaveable(link.workspace) { mutableStateOf(false) }
    LaunchedEffect(open) {
        if (open) {
            show = true
            consumed()
        }
    }
    PiIconSquareButton(PiIcons.Tree, tr("项目状态", "Project status"), { show = true })
    if (!show) return

    var result by remember(link) { mutableStateOf<JsonObject?>(null) }
    var failed by remember(link) { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(link, refresh) {
        while (true) {
            try {
                result = withContext(Dispatchers.IO) {
                    link.api.control("project", buildJsonObject { put("id", link.workspace) })
                }
                failed = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            }
            delay(45_000)
        }
    }
    val palette = PiTheme.palette
    PiSheet(onDismiss = { show = false }) {
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f, fill = false).padding(horizontal = PiSpacing.pageHorizontal),
            contentPadding = PaddingValues(bottom = PiSpacing.scrollBottom),
            verticalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(projectLabel(link.workspace), Modifier.weight(1f), style = PiType.screenTitle, color = palette.text)
                    PiIconSquareButton(PiIcons.Refresh, tr("刷新", "Refresh"), { refresh++ })
                }
                if (failed) Text(tr("无法刷新项目状态。", "Couldn’t refresh project status."),
                    style = PiType.caption, color = palette.error)
                if (result == null && !failed) PiSpinner()
            }
            val doc = result ?: return@LazyColumn
            val proposals = doc.rows("proposals")
            val issues = doc.rows("work")
            val status = issues.associate { it.str("id") to it.str("status") }
            (doc["git"] as? JsonObject)?.let { git -> item { RevisionSummary(git) } }
            item {
                PiSectionHeader("OpenSpec", count = proposals.size.toString())
                if (proposals.isEmpty()) Text(
                    if (doc["proposals"] is JsonNull) tr("无法访问 OpenSpec 目录。", "No accessible OpenSpec folder.")
                    else tr("没有进行中的变更。", "No active changes."), style = PiType.body, color = palette.muted,
                )
            }
            items(proposals) { row ->
                Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.composerChipGap)) {
                    Text(row.str("name"), fontWeight = FontWeight.SemiBold, style = PiType.rowTitle, color = palette.text)
                    Text(row.str("summary"), style = PiType.body, color = palette.text)
                }
            }
            item {
                PiDivider(Modifier.padding(bottom = PiSpacing.blockGap))
                val active = issues.filter { it.str("status") == "in_progress" }
                PiSectionHeader("Beads", count = issues.size.toString(), aside = {
                    Text(active.size.toString() + tr(" 项进行中", " in progress"),
                        style = PiType.caption, color = palette.muted)
                })
                val unassigned = tr("未分配", "Unassigned")
                active.groupBy { it.str("owner").ifBlank { unassigned } }.forEach { (owner, rows) ->
                    Text(owner + " · " + rows.joinToString(", ") { it.str("id") }, style = PiType.caption, color = palette.text)
                }
                if (issues.isEmpty()) Text(
                    if (doc["work"] is JsonNull) tr("无法访问此项目的任务板。", "No accessible board for this project.")
                    else tr("暂无任务。", "No issues."), style = PiType.body, color = palette.muted,
                )
            }
            items(issues, key = { it.str("id") }) { row -> IssueCard(row, status) }
            item {
                Text(tr("上次读取时间 ", "Last read ") + formatTime(doc.str("refreshedAt")),
                    style = PiType.label, color = palette.muted)
            }
        }
    }
}

@Composable
private fun RevisionSummary(git: JsonObject) {
    val palette = PiTheme.palette
    Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.composerChipGap)) {
        Text(git.str("branch").ifBlank { "HEAD" } + " · " + git.str("head"), style = PiType.code, color = palette.text)
        (git["progress"] as? JsonObject)?.let { p ->
            Text(p.str("base") + " · " + p.str("ahead") + tr(" 个领先提交", " ahead") +
                " · " + p.str("behind") + tr(" 个落后提交", " behind"), style = PiType.body, color = palette.text)
        }
        val tags = (git["recentTags"] as? JsonArray).orEmpty().joinToString(" · ") { it.jsonPrimitive.content }
        Text(tr("已合并标签 · ", "Merged tags · ") + git.str("releaseCount") + (if (tags.isBlank()) "" else " · $tags"),
            style = PiType.caption, color = palette.muted)
        PiDivider(Modifier.padding(top = PiSpacing.blockGap))
    }
}

@Composable
private fun IssueCard(row: JsonObject, status: Map<String, String>) {
    val palette = PiTheme.palette
    val metadata = listOf(row.str("id"), row.str("status").replace('_', ' '), row.str("owner"))
        .filter(String::isNotBlank).joinToString(" · ")
    PiCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(PiSpacing.cardPadding)) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.composerChipGap)) {
            Text(row.str("title"), fontWeight = FontWeight.SemiBold, style = PiType.rowTitle, color = palette.text)
            Text(metadata, style = PiType.caption, color = palette.text)
            if (row.str("updated").isNotEmpty()) Text(tr("更新于 ", "Updated ") + formatTime(row.str("updated")),
                style = PiType.label, color = palette.muted)
            for (blocker in (row["blockers"] as? JsonArray).orEmpty()) {
                val id = blocker.jsonPrimitive.content
                val resolved = status[id] == "closed"
                Text((if (resolved) tr("已完成的依赖 · ", "Completed dependency · ") else tr("依赖 · ", "Depends on · ")) + id,
                    style = PiType.caption, color = if (resolved) palette.muted else palette.accent)
            }
        }
    }
}

internal fun projectLabel(workspace: String): String =
    workspace.removePrefix("repo:").removePrefix("worktree:").replace(":", " / ")

private fun formatTime(value: String): String = runCatching {
    java.time.OffsetDateTime.parse(value).atZoneSameInstant(java.time.ZoneId.systemDefault())
        .format(java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.SHORT))
}.getOrDefault(value)
