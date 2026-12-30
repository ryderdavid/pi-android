package app.pi.studio.agent

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.pi.i18n.tr
import app.pi.ui.components.PiChatEdge
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiMenu
import app.pi.ui.components.PiMenuItem
import app.pi.ui.components.PiMenuPlacement
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn

/** Somebody who has something for the owner: an answer, or a question. */
internal data class CrewNews(val who: String, val thread: String, val asks: Boolean)

/** Who stands at the top, who is in the Team icon, and who comes out of it (openspec mocks-are-specs D7). Nothing here draws. */
internal object TeamIconRules {
    /** An old question must not stand there for ever. The team and the assistant's page still show it. */
    private const val ASKS_MS = 24 * 3600_000L

    /** One for each, in the order in which the work began. Whoever asks is last, next to the icon. Not [with], whom the owner sees already. */
    fun news(crew: AgentCrew, with: String, now: Long): List<CrewNews> = crew.threads.asReversed()
        .filter { t -> t.who != with && crew.member(t.who) != null && (t.waits || t.state == "needs_owner" && now - t.at < ASKS_MS) }
        .groupBy { it.who }.values.map { own -> own.firstOrNull { it.state == "needs_owner" } ?: own.last() }
        .map { CrewNews(it.who, it.id, it.state == "needs_owner") }.sortedBy { it.asks }

    /** Those who work behind the icon. */
    fun busy(crew: AgentCrew, with: String): List<CrewThread> = crew.threads.filter { it.state == "running" && it.who != with }.distinctBy { it.who }

    /** The list: who asks, who has an answer, whom the owner is with, the assistant (empty), who works, and the rest. */
    fun order(crew: AgentCrew, with: String, news: List<CrewNews>): List<String> {
        val busy = busy(crew, with).map { it.who }
        val there = listOf("") + crew.members.filter { m -> !m.off || m.id == with || news.any { it.who == m.id } }.map { it.id }
        return there.sortedBy { who -> val n = news.firstOrNull { it.who == who }; when { n?.asks == true -> 0; n != null -> 1; who == with -> 2; who.isEmpty() -> 3; who in busy -> 4; else -> 5 } }
    }

    /**
     * How far each covers the one before. However many there are and however narrow the screen or the pane is, they stay clear of
     * the figure in the middle of [width].
     */
    fun overlap(many: Int, width: Dp): Dp = if (many < 2) 0.dp else {
        val room = width / 2 - FIGURE_HALF - POP_END - PiSpacing.inline
        POP - minOf(POP - 10.dp, ((room - POP) / (many - 1)).coerceAtLeast(6.dp))
    }

    private val TITLE = Regex("""^(?:Cpt|Capt|Captain|Prof|Professor|Dr|Mr|Mrs|Ms)\.?\s+(?=\S)""", RegexOption.IGNORE_CASE)
    fun short(name: String) = name.trim().replace(TITLE, "")
}

/** The circle of one who comes out of the icon, and where the last of them ends. */
private val POP = 36.dp
private val POP_END = 50.dp
/** Half of the circle behind the figure in the middle. */
private val FIGURE_HALF = 28.dp
/** [Figure]'s circle is as wide as its place, which is 42 for a figure of 44. */
private val POP_FIGURE = POP * (44f / 42f)
private val MENU_FIGURE = PiSpacing.menuFigure * (44f / 42f)
/** The assistant at the top left: a circle as large as the Team button, and where its middle is from the left and from the top of the header. */
private val CORNER = PiSpacing.chatTopBarAction
private val CORNER_X = 50.dp
private val CORNER_Y = PiSpacing.tapTarget / 2
private val CORNER_FIGURE = CORNER * (44f / 42f)
/** [Figure]'s place is 50 high where it is 42 wide. */
private val CORNER_FEET = CORNER * (50f / 42f)
/** The circle in [AgentCharacter], as a share of its height: how wide it is and where its middle is. */
private const val DISC = 0.76f
private const val DISC_MIDDLE = 0.44f
private const val MOVE_MS = 350
private const val FADE_MS = 220
private const val POP_MS = 380
private const val DONE_MS = 60_000L

/**
 * The top of the assistant's chat, over the conversation. Only the one that the owner is with stands in the middle, where the
 * assistant stands alone. The assistant then waits at the top left, and everybody else is in the Team icon. [small]: there is little room, so the figure stands in its plate.
 */
@Composable
internal fun AgentTop(
    plate: AgentPlate, name: String, pose: AgentPose, small: Boolean, crew: AgentCrew = AgentStore.crew, /** Who has the word, or null if nobody else can have it. */ room: AgentRoom? = AgentStore.room,
    onHim: (() -> Unit)?, onOpen: (String) -> Unit, onTeam: (() -> Unit)?, /** Gives a conversation or somebody the word; empty is the assistant. */ onTurn: (String) -> Unit = AgentStore::turnTo,
    /** The assistant's own state. While somebody else has the word, [plate] and [pose] say how that one stands. */ own: String = AgentStore.summary?.mood.orEmpty(),
) = Box {
    val density = LocalDensity.current
    val trouble = plate.tone == AgentPlate.Tone.Trouble
    // If he cannot be reached, that comes first, and it is his plate that says so.
    val with = room?.who?.takeIf { !trouble && crew.member(it) != null }.orEmpty()
    var tall by remember { mutableStateOf(0.dp) }; var width by remember { mutableStateOf(0.dp) }
    PiChatEdge(tall, MaterialTheme.colorScheme.background)
    Box(Modifier.fillMaxWidth().onSizeChanged { tall = with(density) { it.height.toDp() }; width = with(density) { it.width.toDp() } }.windowInsetsPadding(WindowInsets.statusBars).padding(top = PiSpacing.tiny, bottom = if (small) 20.dp else 34.dp)) {
        val moves = remember(with) { ValueAnimator.areAnimatorsEnabled() }
        val away = with(density) { IntOffset(158.dp.roundToPx(), -(18.dp.roundToPx())) }
        // 0: the assistant stands in the middle. 1: he waits at the top left.
        val aside = animateFloatAsState(if (with.isEmpty()) 0f else 1f, if (moves) tween(MOVE_MS, easing = PiMotion.emphasized) else snap(), label = "assistant-aside")
        var plateWidth by remember { mutableStateOf(0.dp) }
        // Whoever comes steps out of the icon, and whoever goes returns to it. The assistant walks by himself, so of him only the plate fades.
        AnimatedContent(with, Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter, label = "agent-top", transitionSpec = {
            if (!moves) fadeIn(tween(0)) togetherWith fadeOut(tween(0)) using SizeTransform(clip = false)
            else (if (targetState.isEmpty()) fadeIn(tween(FADE_MS)) else fadeIn(tween(FADE_MS)) + slideIn(tween(MOVE_MS, easing = PiMotion.emphasized)) { away } + scaleIn(tween(MOVE_MS, easing = PiMotion.emphasized), 0.4f)) togetherWith
                (if (initialState.isEmpty()) fadeOut(tween(FADE_MS)) else fadeOut(tween(FADE_MS)) + slideOut(tween(MOVE_MS, easing = PiMotion.emphasized)) { away } + scaleOut(tween(MOVE_MS, easing = PiMotion.emphasized), 0.4f)) using SizeTransform(clip = false)
        }) { who ->
            val thread = crew.threads.firstOrNull { it.id == room?.thread && it.who == who }
            val shown = crew.member(who)?.name ?: name
            val ownPlate = if (who.isEmpty()) plate else AgentPlate(shown, if (thread?.state == "running") AgentPlate.Tone.Busy else AgentPlate.Tone.Name)
            val stands = when { who.isEmpty() -> pose; thread?.state == "finished" && System.currentTimeMillis() - thread.at < DONE_MS -> AgentPose.Done; else -> crewPose(thread?.state.orEmpty()) }
            val press: (() -> Unit)? = if (who.isEmpty()) onHim else thread?.let { { onOpen(it.id) } }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                val him = Modifier.piClickable(enabled = press != null, role = Role.Button, haptic = PiHaptic.Click, indication = null, pressedScale = PiMotion.pressScale,
                    onClickLabel = tr("打开${shown}的页面", "Open $shown’s page"), onClick = { press?.invoke() }).testTag("agent-who").semantics { if (who.isNotEmpty() && thread != null) stateDescription = crewWords(thread.state, thread.activity) }
                // While he walks he is drawn once, by AtTheTopLeft.
                val figure = if (who.isEmpty()) Modifier.graphicsLayer { alpha = if (aside.value == 0f) 1f else 0f } else Modifier
                val place = if (who.isEmpty()) Modifier.onSizeChanged { plateWidth = with(density) { it.width.toDp() } }.then(him) else him
                if (small) AgentPill(ownPlate, stands, trouble && who.isEmpty(), place, who = who.ifEmpty { null }, figure = figure)
                else StandingOnPlate(ownPlate, stands, trouble && who.isEmpty(), place, who = who.ifEmpty { null }, figure = figure)
            }
        }
        val tall = characterHeight()
        AtTheTopLeft(name, own, waits = with.isNotEmpty(), aside, middle = {
            if (small) Middle(width / 2 - plateWidth / 2 + PillFigure, PillFeet - CORNER_FEET + CORNER / 2, 1f)
            else Middle(width / 2, tall * DISC_MIDDLE, tall * DISC / CORNER)
        }) { onTurn("") }
        if (onTeam != null) TeamIcon(crew, name, with, width, room != null, onOpen, onTeam, onTurn)
    }
}

/** Where the middle of his circle is while he stands in the middle of the header, and how large he is there compared with the top left. */
private class Middle(val x: Dp, val y: Dp, val scale: Float)

/** The assistant while somebody else has the word (board captain-top-left, c): one tap brings him back. On the way he is this same figure. */
@Composable
private fun BoxScope.AtTheTopLeft(name: String, /** As the Mac says it. */ mood: String, waits: Boolean, aside: State<Float>, middle: () -> Middle, onBack: () -> Unit) {
    val busy = mood == "working"
    val there by remember(aside) { derivedStateOf { aside.value > 0f } }
    if (!there && !waits) return
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        Modifier.align(Alignment.TopStart).size(CORNER_X + CORNER / 2, PiSpacing.tapTarget).zIndex(1f)
            .piClickable(enabled = waits, role = Role.Button, haptic = PiHaptic.Click, indication = null, pressedScale = PiMotion.pressScale, onClick = onBack)
            .testTag("back-to-assistant").semantics { contentDescription = tr("回到${name}", "Back to $name"); if (busy) stateDescription = tr("正在工作", "Working") },
    ) {
        Box(Modifier.align(Alignment.CenterStart).offset(x = PiSpacing.tiny * 2).graphicsLayer { alpha = aside.value }) { PiIcon(PiIcons.ChevronLeft, size = PiIconSize.Tile, tint = MaterialTheme.colorScheme.onSurface) }
        Box(Modifier.offset(x = CORNER_X - CORNER / 2, y = CORNER_Y - CORNER / 2).wrapContentSize(Alignment.TopStart, unbounded = true).graphicsLayer {
            val left = 1 - aside.value; val m = middle(); val scale = 1 + (m.scale - 1) * left
            alpha = if (left == 1f) 0f else 1f
            transformOrigin = TransformOrigin(0.5f, CORNER / 2 / CORNER_FEET); scaleX = scale; scaleY = scale
            translationX = (m.x - CORNER_X).toPx() * left * (if (rtl) -1 else 1); translationY = (m.y - CORNER_Y).toPx() * left
        }) {
            Figure(null, if (mood == "needs_you") "needs_owner" else "finished", moves = false, tall = CORNER_FIGURE)
        }
        if (busy) Box(Modifier.offset(x = CORNER_X - CORNER / 2, y = CORNER_Y - CORNER / 2).size(CORNER).graphicsLayer { alpha = if (aside.value == 1f) 1f else 0f }, contentAlignment = Alignment.Center) {
            PiSpinner(Modifier.wrapContentSize(unbounded = true).testTag("assistant-busy"), size = CORNER + 2.dp, strokeWidth = 2.dp, around = true)
        }
    }
}

/** Everybody else. Whoever has something for the owner comes out and stands beside it. */
@Composable
private fun BoxScope.TeamIcon(crew: AgentCrew, captain: String, with: String, /** Of the header. */ width: Dp, /** A tap can give somebody the word. */ talks: Boolean, onOpen: (String) -> Unit, onTeam: () -> Unit, onTurn: (String) -> Unit) {
    val news = remember(crew, with) { TeamIconRules.news(crew, with, System.currentTimeMillis()) }
    val busy = TeamIconRules.busy(crew, with)
    var open by rememberSaveable { mutableStateOf(false) }
    val take: (CrewNews) -> Unit = { if (talks) onTurn(it.thread) else onOpen(it.thread) }
    fun nameOf(who: String) = if (who.isEmpty()) captain else crew.member(who)?.name.orEmpty()
    fun says(n: CrewNews) = if (n.asks) tr("需要你", "needs you") else tr("有了答案", "has an answer")

    if (news.isNotEmpty()) Row(
        Modifier.align(Alignment.TopEnd).padding(end = POP_END).height(PiSpacing.tapTarget).widthIn(min = PiSpacing.tapTarget).zIndex(1f)
            .piClickable(role = Role.Button, haptic = PiHaptic.Click, indication = null, pressedScale = PiMotion.pressScale) { news.singleOrNull()?.let(take) ?: run { open = true } }
            .testTag("crew-news").semantics { role = Role.Button; contentDescription = news.joinToString { nameOf(it.who) + " " + says(it) } },
        horizontalArrangement = Arrangement.spacedBy(-TeamIconRules.overlap(news.size, width), Alignment.End), verticalAlignment = Alignment.CenterVertically,
    ) { news.forEachIndexed { i, n -> key(n.who) { Popped(n, Modifier.zIndex((news.size - i).toFloat())) } } }

    Box(Modifier.align(Alignment.TopEnd).padding(end = PiSpacing.cardPadding)) {
        RoundButton(PiIcons.Users, if (busy.isEmpty()) tr("团队", "Team") else tr("团队，${busy.size} 位在工作", "Team, ${busy.size} at work"), tag = "agent-team") { if (talks && crew.members.isNotEmpty()) open = true else onTeam() }
        if (busy.isNotEmpty()) PiSpinner(Modifier.align(Alignment.Center).testTag("crew-busy"), size = PiSpacing.chatTopBarAction + 2.dp, strokeWidth = 2.dp, around = true)
        PiMenu(open, { open = false }, TeamIconRules.order(crew, with, news).map { who ->
            val n = news.firstOrNull { it.who == who }; val at = busy.firstOrNull { it.who == who }
            val words = n?.let(::says) ?: at?.let { crewWords(it.state, it.activity).replaceFirstChar(Char::lowercase) }
            PiMenuItem(nameOf(who) + if (words == null) "" else " · $words", selected = who == with, tag = "team-menu:" + who.ifEmpty { "assistant" },
                figure = { Figure(who.ifEmpty { null }, "finished", moves = false, tall = MENU_FIGURE) }) { open = false; if (who != with) n?.let(take) ?: onTurn(who) }
        } + PiMenuItem(tr("打开团队", "Open the team"), icon = PiIcons.Users, dividerBefore = true, tag = "team-menu:team") { open = false; onTeam() }, PiMenuPlacement.Below, alignEnd = true)
    }
}

@Composable
private fun Popped(n: CrewNews, modifier: Modifier) {
    val palette = PiTheme.palette; val page = MaterialTheme.colorScheme.background
    val out = remember { Animatable(if (ValueAnimator.areAnimatorsEnabled()) 0f else 1f) }
    LaunchedEffect(Unit) { out.animateTo(1f, tween(POP_MS, easing = PiMotion.popOut)) }
    val from = with(LocalDensity.current) { 30.dp.toPx() }
    Box(modifier.graphicsLayer { val t = out.value; alpha = t.coerceIn(0f, 1f); translationX = from * (1 - t); scaleX = 0.3f + 0.7f * t; scaleY = scaleX }.size(POP).testTag("crew-news:" + n.who)) {
        // The page shows between two of them.
        Box(Modifier.align(Alignment.Center).size(POP + 4.dp).clip(CircleShape).background(page))
        // His feet reach below the circle. Without this his place would be squeezed into it, and he would stand too high.
        Box(Modifier.wrapContentSize(Alignment.TopCenter, unbounded = true)) { Figure(n.who, if (n.asks) "needs_owner" else "done", moves = false, tall = POP_FIGURE) }
        if (n.asks) Box(Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-6).dp).size(20.dp).clip(CircleShape).background(page).padding(PiSpacing.tiny).clip(CircleShape).background(palette.warning), contentAlignment = Alignment.Center) {
            Text("!", style = PiType.chipLabel.copy(fontWeight = FontWeight.Bold), color = palette.contrastOn(palette.warning))
        }
    }
}
