package app.pi.studio.agent

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.pi.ui.components.PiIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** How tall the character stands when there is no artwork to say so. */
private val NEUTRAL_HEIGHT = 66.dp

/**
 * The character. At [scale] 1 every artwork pixel covers exactly one screen pixel. With Android's animations
 * off he holds one still pose per state. Without artwork a neutral icon takes his place, in the same space.
 * With [stand] his body is that tall instead, and his feet are on the lower edge of what he is given.
 * [who]: one of his specialists, drawn as tall as he is; one without a character of its own looks like him. [still]: a picture that does not move.
 */
@Composable
internal fun AgentCharacter(pose: AgentPose, modifier: Modifier = Modifier, scale: Float = 1f, disc: Boolean = true, dimmed: Boolean = false, stand: Dp? = null, who: String? = null, still: Boolean = false) {
    val context = LocalContext.current
    val own = who?.let { AgentStore.crew.member(it)?.artwork ?: app.pi.studio.team.TeamStore.look(it) }
    val name = who.takeIf { own != null }
    val version = own ?: AgentStore.view?.artwork ?: AgentStore.summary?.artwork ?: app.pi.ui.navigation.AppTabs.artwork.takeIf { AgentStore.view == null && AgentStore.summary == null }
    val sprite = AgentArtwork.of(name)
    LaunchedEffect(name, version, AgentStore.heard, sprite == null) { AgentArtwork.load(context, AgentStore.artworkSource(), version, name) }
    // A pose that plays once is finished even if its reason is gone meanwhile: opening the chat marks it read
    // at once, often before the artwork has been read from the cache, and he should still wave.
    var held by remember { mutableStateOf(pose) }
    var once by remember { mutableStateOf(pose.once) }
    LaunchedEffect(pose, once) {
        if (pose != AgentPose.Idle && pose != held) { held = pose; once = pose.once } else if (pose == AgentPose.Idle && !once) held = pose
    }
    LaunchedEffect(sprite == null, once) { if (sprite == null && once) { delay(4_000); once = false } }
    val stance = if (sprite == null || name == null) AgentStance.his else AgentStance.of(sprite.rules.cell.height, sprite.body.count(), sprite.breadth)
    // What his size is at this place. A specialist is measured by it and not by its own.
    val drawn = if (sprite != null && stand != null) with(LocalDensity.current) { stand.toPx() } / (if (name == null) sprite.body.count().toFloat() else sprite.rules.cell.height * AgentStance.TALL) else scale
    val ground = if (sprite != null && stand != null) with(LocalDensity.current) { ((sprite.rules.cell.height - 1 - sprite.body.last) * drawn).toDp() } else 0.dp
    val height = if (sprite == null) NEUTRAL_HEIGHT * scale else with(LocalDensity.current) { (sprite.rules.cell.height * drawn).roundToInt().toDp() }
    val width = if (sprite == null) height else with(LocalDensity.current) { (sprite.rules.cell.width * drawn).roundToInt().toDp() }
    Box(
        modifier.offset(y = ground).size(width, height).testTag("agent-character").semantics { stateDescription = pose.wire },
        contentAlignment = Alignment.Center,
    ) {
        if (disc) {
            // The lower edge stays in the same proportion above the feet.
            val round = height * 0.76f * stance.circle
            val low = if (sprite == null || name == null) height * 0.82f else height * ((sprite.body.last + 1f) / sprite.rules.cell.height - 0.15f * stance.circle)
            Disc(round, Modifier.align(Alignment.TopCenter).offset(y = low - round))
        }
        if (sprite == null) {
            if (!disc) Disc(height * 0.86f, Modifier)
            Icon(PiIcons.Bot, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (dimmed) 0.6f else 1f),
                modifier = Modifier.testTag("agent-neutral").then(if (disc) Modifier.align(Alignment.TopCenter).offset(y = height * 0.23f) else Modifier).size(height * 0.42f))
        } else {
            val shown = rememberFrame(sprite, if (still) pose else held, still) { once = false }
            Canvas(Modifier.size(width, height).clearAndSetSemantics { }) {
                val image = shown ?: return@Canvas
                // Larger from the feet up, which stay where they are.
                val to = IntSize((size.width * stance.grow).roundToInt(), (size.height * stance.grow).roundToInt())
                val feet = size.height * (sprite.body.last + 1) / sprite.rules.cell.height
                val at = IntOffset(((size.width - to.width) / 2).roundToInt(), (feet * (1 - stance.grow)).roundToInt())
                val exact = image.width == to.width && image.height == to.height
                drawImage(image, dstOffset = at, dstSize = to, colorFilter = if (dimmed) Faded else null,
                    filterQuality = if (exact) FilterQuality.None else FilterQuality.Medium)
            }
        }
    }
}

/** Out of reach. Paler rather than transparent, because he may stand in front of something. */
private val Faded = ColorFilter.colorMatrix(ColorMatrix().apply {
    setToSaturation(0.25f)
    for (row in 0..2) { for (column in 0..2) this[row, column] *= 0.84f; this[row, 4] = 36f }
})

@Composable
private fun Disc(size: Dp, modifier: Modifier) {
    Box(modifier.size(size).testTag("agent-disc").clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest))
}

/** Plays [pose]. After one that plays once he goes on idling, and [onPlayed] is called. */
@Composable
private fun rememberFrame(sprite: AgentSprite, pose: AgentPose, still: Boolean, onPlayed: () -> Unit): ImageBitmap? {
    var shown by remember(sprite) { mutableStateOf(sprite.rules.pose(AgentPose.Idle)?.let { it.frames[it.still] }?.let(sprite::ready)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(sprite, pose, still) {
        var now = (if (still) sprite.still(pose) else sprite.rules.pose(pose)) ?: return@LaunchedEffect
        if (!withContext(Dispatchers.IO) { sprite.prepare(now) }) return@LaunchedEffect onPlayed()
        shown = sprite.ready(now.frames[now.still]) ?: shown
        if (still) return@LaunchedEffect
        // One that plays once goes on with this.
        if (!now.loop) withContext(Dispatchers.IO) { sprite.prepare(sprite.rules.pose(AgentPose.Idle)!!) }
        val idle = sprite.rules.pose(AgentPose.Idle)!!
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Read each time the screen comes back, because the owner may have switched animations off meanwhile.
            if (!ValueAnimator.areAnimatorsEnabled()) {
                val still = sprite.rules.pose(pose)!!
                shown = sprite.ready(still.frames[still.still]) ?: shown
                if (pose.once) { delay(2_000); onPlayed() }
                return@repeatOnLifecycle
            }
            while (true) {
                for (frame in now.frames) {
                    val image = sprite.ready(frame) ?: return@repeatOnLifecycle
                    if (shown !== image) shown = image
                    delay(frame[2].toLong())
                }
                if (!now.loop) { now = idle; onPlayed() }
                else if (now.frames.size == 1) return@repeatOnLifecycle
            }
        }
    }
    return shown
}
