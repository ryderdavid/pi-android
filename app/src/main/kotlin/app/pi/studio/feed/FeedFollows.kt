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
import app.pi.i18n.tr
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
                PiSwitchRow(i.name, i.from, i.on, { FeedStore.interest(i.id, it) }, Modifier.weight(1f).testTag("feed-interest-" + i.id))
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
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = PiSpacing.unit).padding(bottom = PiSpacing.unit).testTag("feed-follows"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(tr("关注的内容", "What it follows"), Modifier.semantics { heading() }, style = PiType.screenTitle, color = PiTheme.palette.text)
        FeedStore.problem?.let { Text(it, style = PiType.caption, color = PiTheme.palette.warning) }
        var words by remember(state.brief) { mutableStateOf(state.brief) }
        PiTextField(words, { words = it.take(1_000) }, Modifier.testTag("feed-brief"), label = tr("用你自己的话", "In your words"), singleLine = false, maxLines = 6)
        if (words.isNotBlank() && words != state.brief) PiPrimaryButton(tr("保存", "Save"), { FeedStore.brief(words.trim()) }, compact = true)

        Part(tr("关注", "Interests"))
        FeedInterests(state, removable = true)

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
            Modifier.offset(x = (-8).dp).testTag("feed-now"), enabled = state.working == null && state.interests.any { it.on },
        )
    }
}

@Composable
private fun Part(title: String) = Text(title, Modifier.padding(top = 10.dp).semantics { heading() }, style = PiType.sectionTitle, color = PiTheme.palette.text)
