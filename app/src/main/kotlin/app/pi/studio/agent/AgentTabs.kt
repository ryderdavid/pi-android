package app.pi.studio.agent

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.studio.feed.FeedStore
import app.pi.studio.team.TeamRules
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiTab
import app.pi.ui.components.PiTabBar
import app.pi.ui.components.PiType
import app.pi.ui.components.piTabBarHeight
import app.pi.ui.theme.PiTheme

/** The three places of his part of the app (openspec assistant-team D6). */
internal enum class AgentTab { Chat, Team, Feed }

internal object AgentTabs {
    var tab by mutableStateOf(AgentTab.Chat)
    /** Only what the Mac can do. Alone, his chat needs no bar. */
    val offered: List<AgentTab> get() = buildList {
        add(AgentTab.Chat)
        if (AgentStore.crew.team) add(AgentTab.Team)
        if (FeedStore.offered) add(AgentTab.Feed)
    }
    val shown: AgentTab get() = tab.takeIf { it in offered } ?: AgentTab.Chat
}

/** The bar stands below and has taken the space of the system's own. */
internal val LocalAgentBar = staticCompositionLocalOf { false }

/**
 * One tab with the bar below it. The keyboard covers the bar: what is in [content] keeps clear of whichever of them is higher.
 * [bar]: false while something of its own fills the screen.
 */
@Composable
internal fun AgentTabFrame(bar: Boolean = true, content: @Composable () -> Unit) {
    val offered = AgentTabs.offered; val shown = AgentTabs.shown
    val stands = bar && offered.size > 1
    val taken = if (stands) piTabBarHeight() + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.fillMaxSize().padding(bottom = taken).consumeWindowInsets(PaddingValues(bottom = taken))) {
            CompositionLocalProvider(LocalAgentBar provides stands, content = content)
        }
        if (stands) {
            val name = AgentStore.view?.name?.ifBlank { null } ?: AgentStore.summary?.name.orEmpty()
            PiTabBar(offered.map { t ->
                when (t) {
                    AgentTab.Chat -> PiTab("chat", TeamRules.short(name, "", ""), dot = shown != t && AgentStore.summary?.unread == true) { AgentCharacter(AgentPose.Idle, scale = 0.4f, disc = false, stand = 28.dp, still = true) }
                    AgentTab.Team -> PiTab("team", tr("团队", "Team"), PiIcons.Users)
                    AgentTab.Feed -> PiTab("feed", tr("信息流", "Feed"), PiIcons.Newspaper, dot = shown != t && FeedStore.fresh)
                }
            }, offered.indexOf(shown), { AgentTabs.tab = offered[it] }, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** The top of a tab that is not his chat: the way to Sessions, what this is, and one thing to do. */
@Composable
internal fun AgentTabHeader(title: String, line: String?, onSessions: () -> Unit, back: Boolean = false, action: (@Composable () -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically,
) {
    RoundButton(if (back) PiIcons.ArrowBack else null, if (back) tr("返回", "Back") else tr("会话", "Sessions"), onClick = onSessions)
    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
        Text(title, Modifier.semantics { heading() }, style = PiType.screenTitle, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (line != null) Text(line, style = PiType.caption, color = PiTheme.palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (action != null) action() else Spacer(Modifier.size(48.dp))
}
