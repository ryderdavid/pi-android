package app.pi.studio.agent

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import app.pi.i18n.tr
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn
import kotlinx.coroutines.delay

/** One of his specialists beside him (openspec crew-in-the-row), and the conversation that a tap opens. */
internal data class CrewSpot(val who: String, val thread: String, val state: String, val activity: String? = null)

/** Who stands beside him, and where. Nothing here draws. */
internal object CrewRowRules {
    const val MOST = 4
    private const val FRESH_MS = 5 * 60_000L
    /** An old question must not hold the row for ever. The team and his page still show it. */
    private const val WAITS_MS = 24 * 3600_000L

    /** [crew] lists the newest conversation first. In the order in which the work began, so that nobody changes places while they work. */
    fun spots(crew: AgentCrew, now: Long, /** Who has the word stays, however long ago it worked. */ holder: String = ""): List<CrewSpot> = crew.threads.asReversed()
        .filter { t -> crew.member(t.who) != null && (t.id == holder || t.waits || when (t.state) { "running" -> true; "needs_owner" -> now - t.at < WAITS_MS; "finished", "failed" -> now - t.at < FRESH_MS; else -> false }) }
        .groupBy { it.who }.values.map { own -> own.minWith(compareBy<CrewThread> { if (it.id == holder) -1 else rank(it.state) }.thenByDescending { it.at }) }
        .map { CrewSpot(it.who, it.id, it.state, it.activity) }.sortedBy { if (it.state == "needs_owner") 0 else 1 }
    private fun rank(state: String) = when (state) { "needs_owner" -> 0; "running" -> 1; "failed" -> 2; else -> 3 }

    val EDGE = 36.dp
    /** From one middle to the next. */
    fun step(width: Dp): Dp = minOf(84.dp, (width - EDGE * 2) / 5)
    /** The middle of the first of [people]: centred, but never closer to Team than a step. */
    fun first(width: Dp, people: Int, team: Boolean): Dp {
        val step = step(width); val span = step * (people - 1)
        val last = if (team) width - EDGE - step else width - EDGE
        return minOf(width / 2 - span / 2, last - span)
    }
    private val TITLE = Regex("""^(?:Cpt|Capt|Captain|Prof|Professor|Dr|Mr|Mrs|Ms)\.?\s+(?=\S)""", RegexOption.IGNORE_CASE)
    fun short(name: String) = name.trim().replace(TITLE, "")
}

/** Who is there now. It looks again by itself, because some leave after a while. */
@Composable
internal fun rememberCrewSpots(crew: AgentCrew = AgentStore.crew, holder: String = ""): List<CrewSpot> {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val spots = remember(crew, now, holder) { CrewRowRules.spots(crew, maxOf(now, System.currentTimeMillis()), holder) }
    LaunchedEffect(crew, spots.isEmpty()) { now = System.currentTimeMillis(); while (spots.isNotEmpty()) { delay(15_000); now = System.currentTimeMillis() } }
    return spots
}

private val STAND = 56.dp
private val SMALL_STAND = 34.dp
private val SMALL_FEET = 45.dp

/**
 * The top of his chat. Alone he is large, with his plate. With [spots] he is one of the row: everybody stands on the line
 * on which his feet were, at equal distances. [small]: there is little room, so the figures are small and have no names.
 */
@Composable
internal fun CrewHeader(
    plate: AgentPlate, name: String, pose: AgentPose, dimmed: Boolean, spots: List<CrewSpot>, small: Boolean, modifier: Modifier = Modifier,
    crew: AgentCrew = AgentStore.crew, /** Who has the word, or null if nobody can have it. */ room: AgentRoom? = null, onHim: (() -> Unit)?, onOpen: (String) -> Unit, onTeam: (() -> Unit)?,
) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val palette = PiTheme.palette; val density = LocalDensity.current
    val together = spots.isNotEmpty() && plate.tone != AgentPlate.Tone.Trouble
    // Whoever has the word is always among those that are seen.
    val shown = if (!together) emptyList() else spots.take(CrewRowRules.MOST).let { near -> val held = spots.firstOrNull { it.thread == room?.thread }; if (held == null || held in near) near else near.dropLast(1) + held }
    val moves = remember(together, shown.size) { ValueAnimator.areAnimatorsEnabled() }
    val time = if (moves) MOVE_MS else 0
    val sprite = AgentArtwork.sprite
    val tall = characterHeight()
    /** Where his feet are when he is large. */
    val large = if (sprite == null) tall * 0.82f else tall * ((sprite.body.last + 1f) / sprite.rules.cell.height)
    val own = if (sprite == null) STAND else with(density) { sprite.body.count().toDp() }
    val feet = if (small) SMALL_FEET else large
    val stand = if (small) SMALL_STAND else STAND
    val step = CrewRowRules.step(maxWidth)
    val first = CrewRowRules.first(maxWidth, shown.size + 1, onTeam != null)
    val gathered by animateFloatAsState(if (together) 1f else 0f, if (moves) tween(time, easing = PiMotion.emphasized) else snap(), label = "crew-row")
    val his by animateDpAsState(if (together) first else maxWidth / 2, if (moves) tween(time, easing = PiMotion.emphasized) else snap(), label = "crew-him")

    Box(Modifier.fillMaxWidth().height(crewHeaderHeight(small)))
    for (member in crew.members) key(member.id) {
        val at = shown.indexOfFirst { it.who == member.id }
        // Whoever leaves stays as he was until he is gone.
        var spot by remember { mutableStateOf<CrewSpot?>(null) }
        var place by remember { mutableStateOf(maxWidth) }
        if (at >= 0) { spot = shown[at]; place = first + step * (at + 1) }
        val x by animateDpAsState(place, if (moves) tween(time, easing = PiMotion.emphasized) else snap(), label = "crew-place")
        AnimatedVisibility(at >= 0, Modifier.offset(x = x - step / 2),
            enter = if (moves) fadeIn(tween(time)) + scaleIn(tween(time), 0.6f) else fadeIn(snap()), exit = if (moves) fadeOut(tween(time)) + scaleOut(tween(time), 0.6f) else fadeOut(snap())) {
            spot?.let { s ->
                val label = if (member.name == name) member.role else CrewRowRules.short(member.name)
                Person(label, step, feet, small, Modifier.testTag("crew-spot:" + s.who), said = "${member.name}, ${crewWords(s.state, s.activity)}", chosen = room?.thread == s.thread, tone = when (s.state) { "needs_owner", "failed" -> palette.warning; else -> null },
                    mark = when (s.state) { "needs_owner", "failed" -> palette.warning; "finished" -> palette.success.takeIf { room?.thread != s.thread }; else -> null }, done = s.state == "finished", click = { onOpen(s.thread) }) {
                    AgentCharacter(if (s.state == "finished") AgentPose.Done else crewPose(s.state), stand = stand, who = s.who)
                }
            }
        }
    }
    // Last, so that he is in front while they come from beside him.
    if (small && !together) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) { AgentPill(plate, pose, dimmed, Modifier.him(name, onHim)) }
    else if (small || gathered > 0.5f) Box(Modifier.offset(x = his - step / 2)) {
        Person(CrewRowRules.short(name), step, feet, small, Modifier.testTag("agent-who"), said = "$name, ${plate.text}", strong = true, chosen = room != null && room.thread.isEmpty(), tone = palette.accent.takeIf { plate.tone == AgentPlate.Tone.Busy }, click = onHim) {
            AgentCharacter(pose, dimmed = dimmed, stand = if (small) stand else lerp(own, stand, gathered), scale = 0.85f)
        }
    } else Box(Modifier.offset(x = his - maxWidth / 2).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        StandingOnPlate(plate, pose, dimmed, Modifier.him(name, onHim))
    }
    val more = if (together) spots.size - shown.size else 0
    if (onTeam != null) Box(Modifier.offset(x = maxWidth - CrewRowRules.EDGE - 32.dp)) {
        Person(tr("团队", "Team"), 64.dp, feet, small, Modifier.testTag("agent-team"), said = if (more > 0) tr("团队，另有 $more 位在工作", "Team, $more more at work") else tr("团队", "Team"), tone = palette.muted, click = onTeam) {
            // The circle that the others have behind them, only as a line.
            Box(Modifier.padding(bottom = stand * 0.18f).size(stand * 0.95f).border(PiSpacing.hairline, MaterialTheme.colorScheme.outline, CircleShape), contentAlignment = Alignment.Center) {
                if (more > 0) Text("+$more", style = PiType.rowTitle, color = palette.muted, maxLines = 1) else Icon(PiIcons.Users, null, Modifier.size(if (small) 18.dp else 22.dp), tint = palette.muted)
            }
        }
    }
}
private const val MOVE_MS = 350
/** The same with and without a row, so that the conversation below never jumps. */
@Composable
internal fun crewHeaderHeight(small: Boolean) = if (small) 48.dp else characterHeight() * 0.945f + 32.dp

@Composable
private fun Modifier.him(name: String, onHim: (() -> Unit)?) = piClickable(enabled = onHim != null, role = Role.Button, haptic = PiHaptic.Click, indication = null, pressedScale = PiMotion.pressScale,
    onClickLabel = tr("打开${name}的页面", "Open $name’s page"), onClick = { onHim?.invoke() }).testTag("agent-who")

/** A figure with its feet on [feet], and its name below. The whole of it is pressed. */
@Composable
private fun Person(label: String, width: Dp, feet: Dp, small: Boolean, modifier: Modifier, said: String, strong: Boolean = false, /** It has the word. */ chosen: Boolean = false, tone: Color? = null, mark: Color? = null, done: Boolean = false, click: (() -> Unit)?, figure: @Composable () -> Unit) {
    val palette = PiTheme.palette; val density = LocalDensity.current
    // Names have a fixed place, so they grow only as far as they fit. Who it is can also be seen, and is read out whole.
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.08f))) {
    Box(modifier.width(width).piClickable(enabled = click != null, role = Role.Button, haptic = PiHaptic.Click, indication = null, pressedScale = PiMotion.pressScale) { click?.invoke() }
        .clearAndSetSemantics { contentDescription = said; role = Role.Button; selected = chosen; if (click != null) onClick { click(); true } }) {
        Box(Modifier.fillMaxWidth().height(if (small) maxOf(feet, 48.dp) else feet)) {
            // Around the circle behind it, which all have at the same place, and behind the figure.
            if (chosen) (if (small) 34.dp else 56.dp).let { tall -> Box(Modifier.align(Alignment.TopCenter).offset(y = feet - tall * 1.165f).size(tall * 1.07f).border(2.5.dp, palette.accent, CircleShape).testTag("has-the-word")) }
            // A figure's margins are wider than its place.
            Box(Modifier.align(Alignment.TopCenter).height(feet).wrapContentSize(Alignment.BottomCenter, unbounded = true)) { figure() }
            if (mark != null) Box(Modifier.align(Alignment.TopCenter).offset(x = if (small) 14.dp else 20.dp, y = feet - (if (small) 34.dp else 58.dp)).size(if (small) 15.dp else 18.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background).padding(1.5.dp).clip(CircleShape).background(mark), contentAlignment = Alignment.Center) {
                if (done) Icon(PiIcons.Check, null, Modifier.size(if (small) 9.dp else 11.dp), tint = palette.contrastOn(mark)) else Text("!", style = PiType.chipLabel.copy(fontWeight = FontWeight.Bold), color = palette.contrastOn(mark))
            }
        }
        if (!small) Text(label, Modifier.align(Alignment.TopCenter).padding(top = feet + PiSpacing.small), style = PiType.caption.copy(fontWeight = if (strong || chosen) FontWeight.SemiBold else FontWeight.Medium), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            color = tone ?: palette.accent.takeIf { chosen } ?: MaterialTheme.colorScheme.onSurface)
    }
    }
}
