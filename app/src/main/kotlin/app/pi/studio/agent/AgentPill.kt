package app.pi.studio.agent

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import app.pi.i18n.tr
import app.pi.studio.attention.AttentionKind
import app.pi.ui.components.COMPOSER_SHAPE
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.piFloatingCapsule
import app.pi.ui.screens.AttentionPill
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

// The agent in Sessions (openspec agent-pill-becomes-composer): a pill where his chat has its message box.
// While the drawer moves over his chat, the pill stays and becomes that box.

private val STAND = 62.dp
private val PEEP = 8.dp
/** Half way between the pill's edge and his name. */
private val MIDDLE = 32.5.dp
private val NAME = 65.dp
/** Room for the shadows of a layer that is partly transparent, which would else be cut off at its bounds. */
private val SHADOW = 24.dp

/** What the drawer, the pill and the message box know of each other. All of it is read while drawing or laying out. */
internal object AgentMorph {
    /** The drawer lies over the agent's chat, not another. */
    var overChat by mutableStateOf(false)
    /** The pill is part of what the drawer shows: not while searching, in Tree, or with the keyboard open. */
    var pillShown by mutableStateOf(false)
    /** The height of the pill at rest. */
    var pillHeight by mutableIntStateOf(0)
    /** Where the message box is, in the root. Null until his chat has been laid out. */
    var box by mutableStateOf<Rect?>(null)
    /** How far the drawer is open, less than 1 also while a back gesture peels it off. */
    var open: () -> Float = { 1f }

    val running: Boolean get() = overChat && pillShown && pillHeight > 0 && open() < 1f
}

/** The space the pill takes at the bottom of the list, with the system's bar beneath it. */
@Composable
internal fun agentPillSpace(bottomInset: Dp): Dp = with(androidx.compose.ui.platform.LocalDensity.current) { maxOf(AgentMorph.pillHeight.toDp(), 54.dp) } + PiSpacing.composerBottomGap + bottomInset

/** Who he is, what he last said or is doing, and whether he wants something. Anywhere on it opens his chat. */
@Composable
internal fun AgentPillRow(agent: AgentSummary, bottomInset: Dp, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    DisposableEffect(Unit) { AgentMorph.pillShown = true; onDispose { AgentMorph.pillShown = false } }
    Layout(
        modifier = modifier.fillMaxWidth()
            .padding(start = PiSpacing.composerPageMargin, end = PiSpacing.composerPageMargin, bottom = PiSpacing.composerBottomGap + bottomInset)
            .graphicsLayer { alpha = if (AgentMorph.running) 0f else 1f }
            .onSizeChanged { AgentMorph.pillHeight = it.height }
            .semantics(mergeDescendants = true) { }.testTag("agent-session"),
        // He is over the surface, not in it: that is clipped to its shape, and his head is above it.
        content = {
            Box(Modifier.piFloatingCapsule(shape = COMPOSER_SHAPE, lifted = true).piClickable(role = Role.Button, pressedScale = 1f, haptic = PiHaptic.Click, onClick = onOpen))
            PillContent(agent)
        },
    ) { (surface, words), constraints ->
        val content = words.measure(constraints.copy(minHeight = 0))
        val pill = surface.measure(Constraints.fixed(content.width, content.height))
        layout(content.width, content.height) { pill.place(0, 0); content.place(0, 0) }
    }
}

/** Drawn over the drawer while it moves over his chat: the pill at one end, exactly the message box at the other. */
@Composable
internal fun AgentPillMorph(agent: AgentSummary, bottomInset: Dp) {
    if (!AgentMorph.running) return
    Layout(
        modifier = Modifier.fillMaxSize().clearAndSetSemantics { },
        content = {
            Box(Modifier.graphicsLayer { alpha = (AgentMorph.open() / 0.34f).coerceIn(0f, 1f) }.padding(SHADOW).piFloatingCapsule(shape = COMPOSER_SHAPE, lifted = true))
            Box(Modifier.graphicsLayer { alpha = ((1f - AgentMorph.open()) / 0.66f).coerceIn(0f, 1f) }.padding(SHADOW)) {
                // Its words come when his are gone, so that the two are never read together.
                MessageBoxPicture(agent.name) { ((1f - AgentMorph.open() - 0.48f) / 0.4f).coerceIn(0f, 1f) }
            }
            Box(Modifier.graphicsLayer { alpha = (1f - (1f - AgentMorph.open()) * 2.1f).coerceIn(0f, 1f) }.padding(top = SHADOW)) { PillContent(agent) }
        },
    ) { layers, constraints ->
        val margin = PiSpacing.composerPageMargin.toPx()
        val lower = constraints.maxHeight - (PiSpacing.composerBottomGap + bottomInset).toPx()
        val pill = Rect(Offset(margin, lower - AgentMorph.pillHeight), Offset(constraints.maxWidth - margin, lower))
        val box = AgentMorph.box ?: pill
        val way = 1f - AgentMorph.open().coerceIn(0f, 1f)
        val left = lerp(pill.left, box.left, way).roundToInt(); val top = lerp(pill.top, box.top, way).roundToInt()
        val width = lerp(pill.width, box.width, way).roundToInt(); val height = lerp(pill.height, box.height, way).roundToInt()
        val around = SHADOW.roundToPx()
        val surfaces = layers.take(2).map { it.measure(Constraints.fixed(width + 2 * around, height + 2 * around)) }
        val words = layers[2].measure(Constraints.fixed(width, AgentMorph.pillHeight + around))
        layout(constraints.maxWidth, constraints.maxHeight) {
            surfaces.forEach { it.place(left - around, top - around) }
            words.place(left, top + height - words.height)
        }
    }
}

@Composable
private fun PillContent(agent: AgentSummary) {
    val palette = PiTheme.palette; val scheme = MaterialTheme.colorScheme
    val down = when {
        !AgentStore.heard -> tr("连不上电脑", "Can’t reach the Mac")
        agent.link == "signed_out" -> tr("请在电脑上重新登录", "Sign in again on the Mac")
        agent.link == "unreachable" && agent.chat != null -> tr("没有运行", "Isn’t running")
        agent.link == "unreachable" -> tr("连不上 Rakazo", "Can’t reach Rakazo")
        else -> null
    }
    // The connection is down for a moment whenever the app comes back.
    var lasting by remember { mutableStateOf(false) }
    LaunchedEffect(down != null) { lasting = false; if (down != null) { delay(2_000); lasting = true } }
    val trouble = down.takeIf { lasting }
    val wish = AttentionKind.entries.firstOrNull { it.wire == agent.attention?.kind }?.takeIf { it != AttentionKind.Done && trouble == null }
    val working = agent.mood == "working" && trouble == null && wish == null
    // What he is doing is only in the live view.
    if (working) DisposableEffect(Unit) { AgentStore.enter(); onDispose { AgentStore.leave() } }
    val said = trouble ?: if (working) AgentRules.activity(AgentStore.view?.activity)
        else agent.attention?.text?.ifBlank { null } ?: agent.preview.ifBlank { tr("还没有消息", "No messages yet") }

    Layout(content = {
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = NAME, end = 18.dp, top = 6.dp, bottom = 6.dp).testTag("agent-pill-words"), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(agent.name, Modifier.weight(1f, fill = false), style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (wish != null) AttentionPill(wish)
                        else if (agent.unread && trouble == null) {
                            val new = tr("新消息", "New message")
                            Box(Modifier.size(7.dp).clip(CircleShape).background(palette.accent).semantics { contentDescription = new }.testTag("agent-unread"))
                        }
                    }
                    if (working) Text(tr("现在", "now"), style = PiType.label, color = palette.accent, maxLines = 1)
                    else if (agent.at > 0 && trouble == null) Text(agentTime(agent.at), style = PiType.label, color = palette.muted, maxLines = 1, softWrap = false)
                }
                Text(said, Modifier.testTag("agent-said"), style = PiType.body, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (trouble != null) palette.warning else if (wish != null || working || agent.unread) scheme.onSurface else palette.muted)
            }
        }
        AgentCharacter(
            when {
                trouble != null || agent.mood == "failed" -> AgentPose.Sad
                agent.mood == "needs_you" -> AgentPose.Ask
                agent.mood == "working" -> AgentPose.Work
                agent.unread -> AgentPose.Greet
                else -> AgentPose.Idle
            },
            scale = 0.7f, disc = false, dimmed = trouble != null, stand = STAND,
        )
    }) { (words, him), constraints ->
        val row = words.measure(constraints.copy(minHeight = 0))
        val body = him.measure(Constraints())
        layout(row.width, row.height) {
            row.place(0, 0)
            // With large text he grows to stay above the pill's edge. Without artwork the icon is inside it.
            val grown = ((row.height + PEEP.toPx()) / STAND.toPx()).coerceAtLeast(1f)
            val x = MIDDLE.roundToPx() - body.width / 2
            if (AgentArtwork.sprite == null) body.place(x, (row.height - body.height) / 2)
            else body.placeWithLayer(x, row.height - body.height) { transformOrigin = TransformOrigin(0.5f, 1f); scaleX = grown; scaleY = grown }
        }
    }
}
