package app.pi.ui.navigation

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import app.pi.i18n.tr
import app.pi.studio.agent.AgentStore
import app.pi.studio.agent.StudioCoding
import app.pi.studio.attention.AttentionRules
import app.pi.studio.attention.StudioAttention
import app.pi.studio.feed.FeedStore
import app.pi.studio.made.MadeStore
import app.pi.studio.research.ResearchStore
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiTab
import app.pi.ui.components.PiTabBar
import app.pi.ui.components.PiTabRail
import app.pi.ui.components.PiTabRailWidth
import app.pi.ui.components.piTabBarHeight
import app.pi.studio.StudioSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The places of the app (openspec app-tabs). */
internal enum class AppTab { Agents, Artifacts, Research, Feed, Coding }

/** Which of them there are and where the owner is. Main thread only. */
internal object AppTabs {
    private const val PREFS = "pi_app_tabs.v1"
    /** Where he is while he is not in Coding. */
    var place by mutableStateOf(AppTab.Agents)
    /** Counts taps on the tab that is open: it goes to its beginning. */
    var again by mutableIntStateOf(0); private set
    fun begin() { again++ }
    /** A message to look for in the assistant's chat, such as where a thing was made. */
    var seek by mutableStateOf<String?>(null)

    /** There was an assistant the last time, so that the bar does not come late. */
    private var had by mutableStateOf(false)
    val assistant: Boolean get() = AgentStore.summary != null || AgentStore.view != null || had
    /** Only what there is. Coding alone needs no bar. */
    val offered: List<AppTab> get() = buildList {
        if (assistant) {
            add(AppTab.Agents)
            // What is not known yet is taken to be there.
            val here = AgentStore.view?.onPi ?: AgentStore.summary?.onPi ?: true
            if (here && (AgentStore.view == null || MadeStore.offered)) add(AppTab.Artifacts)
        }
        if (ResearchStore.offered) add(AppTab.Research)
        if (assistant && (AgentStore.view?.onPi ?: AgentStore.summary?.onPi ?: true)) add(AppTab.Feed)
        add(AppTab.Coding)
    }

    private val fills = mutableStateListOf<() -> Boolean>()
    /** Something fills the screen by itself. */
    val filled: Boolean get() = fills.any { it() }
    internal fun fill(by: () -> Boolean): () -> Unit { fills += by; return { fills -= by } }

    /** How he was the last time, for as long as the Mac has not said how he is. */
    var name by mutableStateOf(""); private set
    var artwork by mutableStateOf<String?>(null); private set

    fun start(context: Context) {
        val p = prefs(context)
        ResearchStore.start(context)
        had = p.getBoolean("assistant", false); name = p.getString("name", "").orEmpty(); artwork = p.getString("artwork", null)
        if (had) AgentStore.prepare(context)
    }
    fun looks(context: Context, name: String, artwork: String?) {
        if (name.isBlank() || name == this.name && artwork == this.artwork) return
        this.name = name; this.artwork = artwork
        prefs(context).edit { putString("name", name); putString("artwork", artwork) }
    }
    fun know(context: Context, there: Boolean) { if (had != there) { had = there; prefs(context).edit { putBoolean("assistant", there) } } }
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** Remembers whether there is an assistant, and has the feed's dot ready. */
@Composable
internal fun AppTabsFollow(context: Context, tab: AppTab) {
    val there = AgentStore.summary != null || AgentStore.view != null
    val heard = AgentStore.heard; val connected = AgentStore.artworkSource() != null
    LaunchedEffect(there, heard, connected) {
        if (there) AppTabs.know(context, true)
        // The Mac says that there is none, which can look like this for a moment. Out of reach it says nothing: then he is still there.
        else if (connected && heard) { delay(4_000); AppTabs.know(context, false) }
        // The app works without a Mac.
        else if (!connected && !withContext(Dispatchers.IO) { StudioSettings(context).remote }) AppTabs.know(context, false)
    }
    val name = AgentStore.view?.name ?: AgentStore.summary?.name; val artwork = AgentStore.view?.artwork ?: AgentStore.summary?.artwork
    LaunchedEffect(name, artwork) { if (name != null) AppTabs.looks(context, name, artwork) }
    LaunchedEffect(FeedStore.offered, tab) { if (FeedStore.offered) FeedStore.load(context) }
}

/** The bar stands below and has taken the space of the system's own. */
internal val LocalTabBar = staticCompositionLocalOf { false }
/** They stand at the side, and the system's own bar has nothing behind it but the page. */
internal val LocalTabsAtSide = staticCompositionLocalOf { false }

/** What the keyboard or the system's bar takes at the bottom of a page that reads it itself, without what the tab bar has taken. */
@Composable
internal fun spaceBelowPage(): Dp {
    val below = WindowInsets.navigationBars.union(WindowInsets.ime).asPaddingValues().calculateBottomPadding()
    return if (LocalTabBar.current) (below - tabBarSpace()).coerceAtLeast(0.dp) else below
}
@Composable
internal fun tabBarSpace(): Dp = piTabBarHeight() + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** While [now] holds, this fills the screen and there is no bar. It has to read its states itself, so that nothing jumps for a frame. */
@Composable
internal fun FillsTheScreen(now: () -> Boolean = { true }) {
    val latest by rememberUpdatedState(now)
    DisposableEffect(Unit) { val leave = AppTabs.fill { latest() }; onDispose { leave() } }
}

/** Unfolded and wider than high, with two panes left beside them, the tabs stand at the side (openspec add-research-tab D9). */
internal fun tabsAtSide(widthDp: Int, heightDp: Int, smallestDp: Int): Boolean =
    smallestDp >= 600 && widthDp > heightDp && widthDp - PiTabRailWidth.value.toInt() >= 600

/** For what is drawn with the tabs themselves, such as the menu of one. Beside them a page has less room, and [LocalTabsAtSide]. */
@Composable
internal fun tabsStandAtSide(): Boolean = LocalConfiguration.current.let { tabsAtSide(it.screenWidthDp, it.screenHeightDp, it.smallestScreenWidthDp) }

/**
 * The app above its bar (D1), or beside it. The keyboard covers the bar: what is in [content] keeps clear of whichever of them is higher.
 * [hidden]: something of the app's own fills the screen.
 */
@Composable
internal fun AppTabFrame(tab: AppTab, onTab: (AppTab) -> Unit, hidden: Boolean = false,
    codingMenu: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
    content: @Composable () -> Unit) {
    val offered = AppTabs.offered
    val window = LocalConfiguration.current
    val wide = tabsStandAtSide()
    val stands = offered.size > 1 && !hidden && !AppTabs.filled
    val side = stands && wide
    val taken = if (stands && !side) tabBarSpace() else 0.dp
    val left = if (side) PiTabRailWidth else 0.dp
    // What is beside the tabs measures itself by the screen, so it is told its own room.
    val room = remember(window, side) { if (!side) window else Configuration(window).apply { screenWidthDp = window.screenWidthDp - PiTabRailWidth.value.toInt() } }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().padding(start = left, bottom = taken).consumeWindowInsets(PaddingValues(start = left, bottom = taken))) {
            CompositionLocalProvider(LocalTabBar provides (stands && !side), LocalTabsAtSide provides side, LocalConfiguration provides room, content = content)
        }
        if (stands) {
            val agent = AgentStore.summary
            val asks = agent != null && (agent.unread || agent.attention != null)
            // His own wishes and the answers of Research are at their own places.
            val waits = StudioAttention.shown.any { it.id != agent?.id?.let(AttentionRules::agentKey) && !ResearchStore.owns(it.workspaceId) } || StudioCoding.rows.any { it.waits }
            val tabs = offered.map { t ->
                when (t) {
                    AppTab.Agents -> PiTab("agents", tr("助手", "Agents"), PiIcons.Octopus, dot = tab != t && asks)
                    AppTab.Artifacts -> PiTab("artifacts", tr("作品", "Artifacts"), PiIcons.LayoutGrid)
                    AppTab.Research -> PiTab("research", tr("研究", "Research"), PiIcons.BookOpen, dot = tab != t && StudioAttention.shown.any { ResearchStore.owns(it.workspaceId) })
                    AppTab.Feed -> PiTab("feed", tr("信息流", "Feed"), PiIcons.Newspaper, dot = tab != t && FeedStore.fresh)
                    AppTab.Coding -> PiTab("coding", tr("编程", "Coding"), PiIcons.Pi, dot = tab != t && waits,
                        menuLabel = tr("最近的会话", "Recent sessions"), menu = codingMenu)
                }
            }
            if (side) PiTabRail(tabs, offered.indexOf(tab), { onTab(offered[it]) }, Modifier.align(Alignment.CenterStart))
            else PiTabBar(tabs, offered.indexOf(tab), { onTab(offered[it]) }, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** What the list of chats is to the chat (D3, D5). */
internal enum class ChatListPlace { /** A panel over the chat. */ Panel, /** The page before it. */ Page, /** Beside it. */ Beside }
internal val LocalChatListPlace = staticCompositionLocalOf { ChatListPlace.Panel }
