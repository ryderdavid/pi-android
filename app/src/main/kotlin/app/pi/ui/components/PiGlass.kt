package app.pi.ui.components

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlin.math.roundToInt

// See-through ceramic for controls that float over a page the app did not draw (openspec space-screen-glass D1).
// Not for the chat: there, blur would cost frames while text scrolls (see PiEdgeScrim).

/** What lies behind the glass. */
@Stable
class PiGlassGround internal constructor(internal val layer: GraphicsLayer, internal val soft: GraphicsLayer, val blurs: Boolean) {
    internal var origin by mutableStateOf(Offset.Zero)
}

/**
 * Whether this phone draws the blur fast enough. Watched while a page moves under the glass; once it was too slow, all
 * glass is clear and more solid until the app starts again.
 */
@Stable
object PiGlassPace {
    var blurs by mutableStateOf(true); internal set
    /** For tests that look at the blur on a slow machine. */
    internal var watched = true
    private const val FRAMES = 48
    /** Halfway between one and two frames at 60 Hz. */
    private const val SLOW_MS = 24f

    internal fun tooSlow(ms: List<Float>): Boolean = ms.size >= FRAMES && ms.sorted()[ms.size / 2] > SLOW_MS

    /** Watches [window] until it goes away. [moving]: only then is the time of a frame of interest. */
    @Composable
    internal fun Watch(window: Window?, moving: () -> Boolean) {
        val now by rememberUpdatedState(moving)
        DisposableEffect(window, blurs) {
            if (window == null || !blurs || !watched) return@DisposableEffect onDispose { }
            val times = ArrayDeque<Float>()
            val listener = Window.OnFrameMetricsAvailableListener { _, m, _ ->
                if (now() && m.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 0L) {
                    times.addLast(m.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000f)
                    if (times.size > FRAMES) times.removeFirst()
                    if (tooSlow(times)) blurs = false
                }
            }
            window.addOnFrameMetricsAvailableListener(listener, Handler(Looper.getMainLooper()))
            onDispose { runCatching { window.removeOnFrameMetricsAvailableListener(listener) } }
        }
    }
}

@Composable
fun rememberPiGlassGround(blur: Boolean = PiGlassPace.blurs): PiGlassGround {
    val layer = rememberGraphicsLayer()
    val soft = rememberGraphicsLayer()
    return remember(layer, soft, blur) { PiGlassGround(layer, soft, blur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) }
}

/**
 * Draws as before, and lets glass above it see the same. The blurred copy is as large as the ground, and one for all
 * glass: a web page paints only what its last drawing showed, so a copy of the part under the glass leaves the rest blank.
 */
fun Modifier.piGlassGround(ground: PiGlassGround): Modifier = if (!ground.blurs) this else this
    .onGloballyPositioned { ground.origin = it.positionInWindow() }
    .drawWithContent {
        ground.layer.record { this@drawWithContent.drawContent() }
        val radius = BLUR.toPx()
        ground.soft.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
        ground.soft.record { drawLayer(ground.layer) }
        drawLayer(ground.layer)
    }

/**
 * How much of the ceramic's own colour is in the glass. Text on it needs more, whatever the page is like below, and stands
 * in `palette.text`: a muted one is lost over a bright page in a dark theme. [Panel] is for fields and quieter text.
 */
enum class PiGlassBody(internal val blurred: Float, internal val clear: Float) { Button(0.40f, 0.80f), Text(0.66f, 0.90f), Panel(0.90f, 0.96f) }

/** A surface of glass over [ground], with the shadow, sheen and rim of the app's floating capsules. */
@Composable
fun Modifier.piGlass(ground: PiGlassGround, shape: Shape, body: PiGlassBody = PiGlassBody.Button, drawBorder: Boolean = true): Modifier =
    piGlass(ground, shape, if (ground.blurs) body.blurred else body.clear, drawBorder)

/** The same with a body of its own, such as one between two of [PiGlassBody]. */
@Composable
internal fun Modifier.piGlass(ground: PiGlassGround, shape: Shape, solid: Float, drawBorder: Boolean = true): Modifier {
    val isDark = PiTheme.isDark
    var at by remember { mutableStateOf(Offset.Zero) }
    return this
        .piFloatingCapsuleShadow(shape, isDark, if (isDark) 0.9f else 0.86f)
        .then(
            if (!ground.blurs) Modifier else Modifier.clip(shape).onGloballyPositioned { at = it.positionInWindow() }.drawBehind {
                translate(ground.origin.x - at.x, ground.origin.y - at.y) { drawLayer(ground.soft) }
            },
        )
        .piCeramicSurface(shape, drawBorder = drawBorder, topHighlightAlpha = if (isDark) 0.24f else 0.98f, surfaceAlpha = solid)
}
private val BLUR = 9.dp

/** A round button of glass. */
@Composable
fun PiGlassButton(ground: PiGlassGround, icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = PiSpacing.chatTopBarAction) {
    Box(
        modifier.size(maxOf(size, 48.dp)).piClickable(role = Role.Button, haptic = PiHaptic.Tick, indication = null, pressedScale = PiMotion.pressScale, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(size).piGlass(ground, CircleShape), contentAlignment = Alignment.Center) { PiIcon(icon, size = PiIconSize.Tile, tint = PiTheme.palette.text) }
    }
}

/**
 * A message box of glass that folds into a round button at its right end and back (openspec space-screen-glass D8).
 * [field] is always there at full width; while [folded] it can't be seen, touched or read out. [onHeight]: the height of the open box.
 */
@Composable
internal fun PiFoldingComposer(
    folded: Boolean, focused: Boolean, ground: PiGlassGround, icon: ImageVector, label: String, onUnfold: () -> Unit, modifier: Modifier = Modifier,
    onHeight: (Int) -> Unit = {}, field: @Composable () -> Unit,
) {
    val way = animateFloatAsState(if (folded) 1f else 0f, PiMotion.tweenStandard(), label = "composerFold")
    // The glass of a button is clearer than that of a box with words.
    val solid by remember(ground) {
        val (words, button) = if (ground.blurs) PiGlassBody.Text.blurred to PiGlassBody.Button.blurred else PiGlassBody.Text.clear to PiGlassBody.Button.clear
        // In steps, so that the surface is not made anew for every frame.
        derivedStateOf { lerp(words, button, (way.value * 6).roundToInt() / 6f) }
    }
    val full = remember { intArrayOf(0) }
    val press = if (!folded) Modifier else Modifier.piClickable(role = Role.Button, haptic = PiHaptic.Tick, indication = null, pressedScale = PiMotion.pressScale, onClick = onUnfold)
        .semantics { contentDescription = label }
    PiComposerShell(
        focused = focused, busy = false, glass = ground, glassBody = solid,
        // First, so that what names or presses the surface has its present size.
        modifier = Modifier.layout { box, room ->
            full[0] = room.maxWidth
            val width = lerp(room.maxWidth, FOLDED.roundToPx(), way.value)
            val placed = box.measure(room.copy(minWidth = width, maxWidth = width))
            layout(room.maxWidth, placed.height) { placed.place(room.maxWidth - width, 0) }
        }.then(modifier).then(press),
    ) {
        Box(
            Modifier.then(if (folded) Modifier.clearAndSetSemantics { } else Modifier).layout { words, _ ->
                val placed = words.measure(Constraints.fixedWidth(full[0]))
                onHeight(placed.height)
                val small = FOLDED.roundToPx()
                val height = lerp(placed.height, small, way.value)
                layout(lerp(full[0], small, way.value), height) { placed.placeWithLayer(0, (height - placed.height) / 2) { alpha = (1f - way.value * 2f).coerceIn(0f, 1f) } }
            },
        ) { field() }
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.requiredSize(FOLDED).graphicsLayer { alpha = (way.value * 2f - 1f).coerceIn(0f, 1f) }, contentAlignment = Alignment.Center) {
                PiIcon(icon, size = PiIconSize.Tile, tint = PiTheme.palette.text)
            }
        }
    }
}
/** Twice the corner of the box: a circle. */
private val FOLDED = COMPOSER_RADIUS * 2
