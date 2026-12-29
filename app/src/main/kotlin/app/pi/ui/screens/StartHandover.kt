package app.pi.ui.screens

import android.animation.ValueAnimator
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import app.pi.ui.theme.PiMotion

/** The start bar on its way to the composer of the chat it began (openspec start-bar D3). Main thread only. */
internal object StartHandover {
    /** The bar as it was when Send was tapped, or null when nothing is moving. */
    var look by mutableStateOf<StartBarLook?>(null); private set
    var progress by mutableFloatStateOf(0f); private set
    private var from by mutableStateOf(Rect.Zero)
    private var words by mutableStateOf(Offset.Zero)
    var composer by mutableStateOf<Rect?>(null)
    val running get() = look != null
    /** The moving bar is on screen, so the one it came from can go. */
    val covers get() = running && progress > 0f
    /** Where the moving bar is, in the root. */
    val bar: Rect get() = lerp(from, composer ?: from, progress)

    fun begin(look: StartBarLook, bar: Rect, words: Offset) {
        if (!ValueAnimator.areAnimatorsEnabled() || bar.isEmpty) return
        from = bar; this.words = words; composer = null; progress = 0f; this.look = look
    }
    fun end() { look = null; progress = 0f }

    /** The first message comes out of the bar. Only drawn elsewhere: its row has its height at once. */
    @Composable
    fun Modifier.outOfTheBar(): Modifier {
        val at = remember { mutableStateOf<Offset?>(null) }
        return onGloballyPositioned { at.value = it.positionInRoot() }.graphicsLayer {
            val own = at.value
            if (own == null || !running) return@graphicsLayer
            translationX = (words.x - own.x) * (1f - progress)
            translationY = (words.y - own.y) * (1f - progress)
            alpha = (progress / 0.3f).coerceIn(0f, 1f)
        }
    }

    /** The chat's composer keeps to the moving bar, which covers it until both look the same. */
    fun Modifier.underTheBar(): Modifier = onGloballyPositioned { if (running) composer = it.boundsInRoot() }.graphicsLayer {
        val own = composer
        if (!running) return@graphicsLayer
        alpha = if (own == null || progress < 0.35f) 0f else 1f
        if (own != null) translationY = bar.top - own.top
    }

    @Composable
    fun Run() {
        val moving = look
        LaunchedEffect(moving) {
            if (moving == null) return@LaunchedEffect
            try { animate(0f, 1f, animationSpec = tween(460, easing = PiMotion.emphasized)) { v, _ -> progress = v } } finally { end() }
        }
    }
}
