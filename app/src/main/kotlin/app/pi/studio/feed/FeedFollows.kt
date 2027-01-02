package app.pi.studio.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import app.pi.i18n.tr
import app.pi.studio.agent.AboutYouSheet
import app.pi.ui.components.PiCardGroup
import app.pi.ui.components.PiIconSquareButton
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiSwitchRow
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

private val NONE = PaddingValues(0.dp)

/** His interests, each with its switch, and a field for one of his own. */
@Composable
internal fun FeedInterests(state: FeedState, removable: Boolean = false) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (state.interests.isNotEmpty()) PiCardGroup {
        for (i in state.interests) item(key = i.id, contentPadding = NONE) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val search = if (state.adaptive && i.query.isNotBlank() && i.query != i.name) tr("公开搜索：${i.query}", "Public search: ${i.query}") else null
                PiSwitchRow(i.name, listOfNotNull(i.from.takeIf(String::isNotBlank), search).joinToString("\n"), i.on, { FeedStore.interest(i.id, it) }, Modifier.weight(1f).testTag("feed-interest-" + i.id))
                if (removable) PiIconSquareButton(PiIcons.Close, tr("移除「${i.name}」", "Remove ${i.name}"), { FeedStore.remove(i.id) }, tint = PiTheme.palette.muted, size = PiSpacing.scrollArrowTap)
            }
        }
    }
    var own by rememberSaveable { mutableStateOf("") }
    fun add() { if (own.isNotBlank()) { FeedStore.add(own.trim()); own = "" } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
        PiTextField(
            own, { own = it.take(60) }, Modifier.weight(1f).testTag("feed-own"), placeholder = tr("添加关注", "Add an interest"),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }),
        )
        if (own.isNotBlank()) PiTextAction(tr("添加", "Add"), ::add)
    }
}

/** What the feed goes by: his words, the interests, what may be read, and when it is filled. */
@Composable
internal fun FeedFollowsSheet(state: FeedState, onDismiss: () -> Unit) = PiSheet(onDismiss, fullHeight = true) {
    val context = LocalContext.current
    var about by rememberSaveable { mutableStateOf(false) }
    if (about) AboutYouSheet { about = false; FeedStore.load(context) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = PiSpacing.unit).padding(bottom = PiSpacing.unit).testTag("feed-follows"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(tr("关注的内容", "What it follows"), Modifier.semantics { heading() }, style = PiType.screenTitle, color = PiTheme.palette.text)
        if (state.adaptive) PiTextAction(tr("关于你", "About you"), { about = true }, Modifier.offset(x = (-8).dp).testTag("feed-about"))
        FeedStore.problem?.let { Text(it, style = PiType.caption, color = PiTheme.palette.warning) }
        var words by remember(state.brief) { mutableStateOf(state.brief) }
        PiTextField(words, { words = it.take(1_000) }, Modifier.testTag("feed-brief"), label = tr("用你自己的话", "In your words"), singleLine = false, maxLines = 6)
        if (words.isNotBlank() && words != state.brief) PiPrimaryButton(tr("保存", "Save"), { FeedStore.brief(words.trim()) }, compact = true)

        Part(if (state.adaptive) tr("允许公开搜索的主题", "Public search topics") else tr("关注", "Interests"))
        FeedInterests(state, removable = true)

        if (state.suggestions.isNotEmpty()) {
            Part(tr("建议的公开搜索词", "Suggested public searches"))
            state.suggestions.forEach { suggestion ->
                val from = if (suggestion.source == "research") tr("研究", "Research") else tr("对话", "Chats")
                Text(suggestion.name, style = PiType.body, color = PiTheme.palette.text)
                Text(from + " · " + since(suggestion.at), style = PiType.caption, color = PiTheme.palette.muted)
                Row {
                    PiTextAction(tr("关注", "Follow"), { FeedStore.suggest(suggestion.name, true) })
                    PiTextAction(tr("不感兴趣", "Not for me"), { FeedStore.suggest(suggestion.name, false) })
                }
            }
        }
        Part(tr("可以读取", "What it may read"))
        PiCardGroup {
            item(contentPadding = NONE) { PiSwitchRow(tr("项目", "Projects"), tr("你在做的项目和对话的名称", "Names of your projects and chats"), state.reads.projects, { FeedStore.read("projects", it) }) }
            item(contentPadding = NONE) { PiSwitchRow(tr("笔记", "Notes"), tr("你告诉过助手的事", "What you told your assistants"), state.reads.notes, { FeedStore.read("notes", it) }) }
            item(contentPadding = NONE) { PiSwitchRow(tr("日历", "Calendar"), tr("接下来七天的标题", "Titles of the next seven days"), state.reads.calendar, { FeedStore.read("calendar", it) }) }
        }
        PiTextAction(
            if (state.working == "propose") tr("正在查找", "Looking") else tr("建议更多关注", "Suggest more interests"), FeedStore::propose,
            Modifier.offset(x = (-8).dp), enabled = state.working == null && (state.reads.projects || state.reads.notes || state.reads.calendar),
        )

        Part(tr("时间", "When"))
        PiCardGroup {
            item(contentPadding = NONE) {
                PiSwitchRow(tr("白天自动更新", "Fill it through the day"), tr("7、10、13、16 和 19 点，每次最多三条。不会发通知。", "At 7, 10, 13, 16 and 19, up to three stories each. It never notifies you."), state.on, FeedStore::switch, Modifier.testTag("feed-on"))
            }
        }
        PiTextAction(
            if (state.working == "fill") tr("正在查找", "Looking") else tr("现在更新", "Look for news now"), FeedStore::fill,
            Modifier.offset(x = (-8).dp).testTag("feed-now"), enabled = state.working == null && (state.canDiscover || state.interests.any { it.on }),
        )
        if (state.adaptive) {
            Part(tr("上次查找", "Last check"))
            val attempt = since(state.tried)
            val checked = since(state.filled)
            val added = since(state.lastNew)
            Text(tr("上次尝试：$attempt\n上次成功：$checked\n上次新增：$added", "Attempted: $attempt\nSucceeded: $checked\nNew item: $added"), style = PiType.body, color = PiTheme.palette.text)
            val outcome = state.outcome
            val failed = FeedStore.problem ?: state.error
            if (failed != null) Text(tr("未完成：$failed", "Couldn’t finish: $failed"), style = PiType.caption, color = PiTheme.palette.warning)
            else if (outcome != null) {
                val reason = when (outcome.reason) {
                    "added" -> tr("新增 ${outcome.count} 条", "${outcome.count} new")
                    "limit" -> tr("已达到上限", "Feed limit reached")
                    "duplicates" -> tr("已经看过", "Already seen")
                    "filtered" -> tr("没有足够可靠的新内容", "Nothing new could be verified")
                    "topics" -> tr("请先批准搜索词", "Waiting for approved search words")
                    else -> tr("没有搜索结果", "No results")
                }
                Text(tr("$reason · 搜索 ${outcome.searches} 次，结果 ${outcome.results} 条，失败 ${outcome.failed} 次", "$reason · ${outcome.searches} searches, ${outcome.results} results, ${outcome.failed} failed"), style = PiType.caption, color = PiTheme.palette.muted)
            }
        }
    }
}

private fun since(iso: String?): String {
    val time = FeedRules.millis(iso)
    if (time <= 0) return tr("暂无", "Never")
    val now = System.currentTimeMillis()
    if (now - time < 60_000) return tr("刚刚", "Just now")
    val ago = FeedRules.ago(time, now)
    return tr("${ago}前", "${ago} ago")
}

@Composable
private fun Part(title: String) = Text(title, Modifier.padding(top = 10.dp).semantics { heading() }, style = PiType.sectionTitle, color = PiTheme.palette.text)
