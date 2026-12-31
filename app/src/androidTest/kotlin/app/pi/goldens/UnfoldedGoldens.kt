package app.pi.goldens

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import app.pi.studio.agent.belowPage
import app.pi.ui.navigation.AppTab
import app.pi.ui.navigation.AppTabFrame
import app.pi.ui.navigation.ChatListPlace
import app.pi.ui.navigation.LocalChatListPlace
import app.pi.ui.screens.ChatScreen
import app.pi.ui.screens.SessionsScreen
import app.pi.ui.screens.SessionsView
import app.pi.ui.theme.PiPaneDivider
import app.pi.ui.theme.piListPaneWidth

/** The list beside the chat, as PiRoot places them on an unfolded phone. */
@Composable private fun Stage.Beside(view: SessionsView) = AppTabFrame(AppTab.Coding, {}) {
    val window = LocalConfiguration.current; val list = piListPaneWidth()
    fun of(width: Int) = Configuration(window).apply { screenWidthDp = width }
    Row(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalChatListPlace provides ChatListPlace.Beside) {
            Box(Modifier.width(list).fillMaxHeight()) { CompositionLocalProvider(LocalConfiguration provides of(list.value.toInt())) { SessionsScreen(belowPage(WindowInsets.statusBars.asPaddingValues().calculateTopPadding()), vm, {}, {}, view) } }
            PiPaneDivider()
            CompositionLocalProvider(LocalConfiguration provides of(window.screenWidthDp - list.value.toInt())) { ChatScreen(belowPage(WindowInsets.statusBars.asPaddingValues().calculateTopPadding()), vm, {}, {}, {}) }
        }
    }
}

/** The screens that look different on an unfolded phone. `tools/goldens.mjs` gives the display that size for this area. */
internal fun unfolded(): List<Golden> {
    fun again(golden: Golden, name: String = golden.id.substringAfter('/'), content: @Composable Stage.() -> Unit = golden.content) = Golden("unfolded/$name", golden.title + ", unfolded", false, golden.before, golden.then, content)
    val all = listOf(agents(), artifacts(), research(), feed(), coding(), chat(), chatSheets(), files(), settings()).flatten().associateBy { it.id }
    fun of(id: String) = all.getValue(id)
    return listOf(
        again(of("agents/chat-crew"), "agents"), again(of("agents/team")), again(of("agents/member")), again(of("artifacts/gallery")), again(of("feed/stream"), "feed"),
        again(of("research/answer"), "research"), Golden("unfolded/research-alone", "An answer without the list, unfolded", false, of("research/answer").before, { press("research-list-button") }, of("research/answer").content),
        Golden("unfolded/coding", "Sessions beside the chat", false, { of("coding/sessions").before(this); onMain { vm.put(TALK) { it.copy(workspace = READER_ON_MAC) } } }) { Beside(SessionsView.List) },
        Golden("unfolded/coding-empty", "Sessions beside a new chat", false, { of("coding/sessions").before(this); onMain { vm.put(emptyList()) { it.copy(workspace = READER_ON_MAC) } } }) { Beside(SessionsView.List) },
        again(of("coding/changes")), again(of("coding/change")),
        again(of("chat/conversation"), "chat"), again(of("chat/side"), "chat-side") { InCoding { ChatScreen(belowPage(WindowInsets.statusBars.asPaddingValues().calculateTopPadding()), vm, {}, {}, {}) } },
        Golden("unfolded/chat-canvas", "A plan beside its chat, unfolded", false, of("chat/brief").before, { settle(600); press("Open in canvas") }) { InCoding { ChatScreen(belowPage(WindowInsets.statusBars.asPaddingValues().calculateTopPadding()), vm, {}, {}, {}) } },
        again(of("files/text"), "files"), again(of("settings/home"), "settings"), again(of("settings/models"), "settings-models"),
    )
}
