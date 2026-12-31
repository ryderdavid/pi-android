package app.pi.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pi.ui.theme.PiContrast
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn

// The parts every message box is made of (openspec share-composer-parts): the main composer and the agent's.

private const val PULSE_MS = 1500
private const val PULSE_MIN = 0.42f
internal val COMPOSER_RADIUS = 26.dp
/** The outline of every message box. */
internal val COMPOSER_SHAPE = RoundedCornerShape(COMPOSER_RADIUS)

/** The draft's text style: the transcript prose face at Normal weight with a 1.52× leading. */
internal fun composerTextStyleOf(prose: TextStyle): TextStyle = prose.copy(
    fontWeight = FontWeight.Normal,
    lineHeight = (prose.fontSize.value * 1.52f).sp,
)

/** The colour of a hint in an empty message box. */
@Composable
internal fun composerHintColor(): Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.64f)

/**
 * The floating surface of a message box, with its shadow and its rim. Nothing falls below it, where the keyboard is. [busy] makes the rim breathe while
 * nothing is being typed. [tone] recolours it for a special mode, such as Bash.
 */
@Composable
internal fun PiComposerShell(
    focused: Boolean,
    busy: Boolean,
    modifier: Modifier = Modifier,
    tone: Color? = null,
    /** See-through, over a page (openspec space-screen-glass). */
    glass: PiGlassGround? = null,
    glassBody: Float = if (glass?.blurs == false) PiGlassBody.Text.clear else PiGlassBody.Text.blurred,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = PiTheme.palette
    val isDark = PiTheme.isDark
    val shape = COMPOSER_SHAPE
    // 边框遵循当前主题的 border / borderMuted（Bash 模式下切为语义绿 bashMode），
    // 避免非 off 思考档位的固定色相覆盖用户在主题工坊或自定义主题中选定的配色。
    val borderColor by animateColorAsState(
        targetValue = when {
            tone != null -> tone
            focused -> palette.accent
            busy -> lerp(palette.borderMuted, palette.border, 0.82f)
            else -> lerp(palette.borderMuted, palette.border, 0.35f)
        },
        animationSpec = PiMotion.quick(),
        label = "composerBorderColor",
    )
    val borderWidth by animateDpAsState(
        targetValue = when {
            tone != null -> 1.25.dp
            focused || busy -> 1.dp
            else -> 0.75.dp
        },
        animationSpec = PiMotion.quick(),
        label = "composerBorderWidth",
    )
    // 仅在流式输出且未聚焦时启动呼吸动画，且只传 State 到绘制阶段读取：空闲零开销、流式零重组。
    val pulseState: State<Float>? = if (busy && !focused && ValueAnimator.areAnimatorsEnabled()) {
        rememberInfiniteTransition(label = "composerPulse").animateFloat(
            initialValue = 1f,
            targetValue = PULSE_MIN,
            animationSpec = infiniteRepeatable(animation = tween(PULSE_MS, easing = PiMotion.emphasized), repeatMode = RepeatMode.Reverse),
            label = "composerPulseAlpha",
        )
    } else {
        null
    }
    val idleAlpha = when {
        tone != null -> 0.85f
        focused -> 0.70f
        busy -> 0.82f
        else -> 1f
    }
    // Light themes share the header capsule's surface: mixing in white bleaches the paper tint.
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val fill = remember(base, isDark) { if (isDark) lerp(base, Color.White, 0.025f) else base }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (glass != null) Modifier.piGlass(glass, shape, glassBody, drawBorder = false) else
                Modifier.piUpwardShadow(shape = shape, isDark = isDark).piCeramicSurface(
                shape = shape,
                containerColor = fill,
                drawBorder = false,
                topHighlightAlpha = if (isDark) (if (focused) 0.30f else 0.24f) else 0.98f,
                surfaceAlpha = if (isDark) 0.99f else 0.995f,
            ),
            ),
    ) {
        content()
        // 独立边框叠加层：将 60/120Hz 流式呼吸动画与外层阴影、BasicTextField 完全隔离，且零逐帧 Brush 分配。
        val baseRimAlpha = (borderColor.alpha * idleAlpha).coerceIn(0.24f, 1f)
        val baseRim = borderColor.copy(alpha = baseRimAlpha)
        val rimTop = when {
            tone != null -> lerp(tone, Color.White, if (isDark) 0.28f else 0.36f).copy(alpha = baseRimAlpha)
            focused -> baseRim
            else -> lerp(baseRim, Color.White, if (isDark) 0.34f else 0.48f)
        }
        val rimBottom = if (focused && tone == null) {
            lerp(palette.borderMuted, palette.accent, 0.6f).copy(alpha = baseRimAlpha)
        } else if (isDark) {
            lerp(baseRim, Color.Black, 0.24f)
        } else {
            lerp(baseRim, Color.Black, if (focused || tone != null) 0.08f else 0.14f)
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithCache {
                    val strokePx = borderWidth.coerceAtLeast(0.85.dp).toPx()
                    val half = strokePx / 2f
                    val radiusPx = (COMPOSER_RADIUS.toPx() - half).coerceAtLeast(0f)
                    val rectTopLeft = Offset(half, half)
                    val rectSize = Size((size.width - strokePx).coerceAtLeast(0f), (size.height - strokePx).coerceAtLeast(0f))
                    val corner = CornerRadius(radiusPx, radiusPx)
                    val stroke = Stroke(width = strokePx)
                    val rimBrush = if (focused) {
                        Brush.verticalGradient(
                            0.00f to rimTop,
                            0.40f to if (tone == null) lerp(rimTop, rimBottom, 0.4f) else baseRim,
                            1.00f to rimBottom,
                            startY = 0f,
                            endY = size.height.coerceAtLeast(1f),
                        )
                    } else {
                        SolidColor(baseRim)
                    }
                    onDrawBehind {
                        val factor = pulseState?.value ?: 1f
                        drawRoundRect(brush = rimBrush, topLeft = rectTopLeft, size = rectSize, cornerRadius = corner,
                            alpha = factor.coerceIn(0.24f, 1f), style = stroke)
                    }
                },
        )
    }
}

/** The light that falls on the top of a message box, down to [reach] of its height. */
@Composable
internal fun Modifier.piComposerCrown(focused: Boolean, tone: Color? = null, reach: Float = 0.36f): Modifier {
    val palette = PiTheme.palette
    val isDark = PiTheme.isDark
    val paperSheen = remember(palette.pageBg) { PiContrast.mixOklab(Color.White, palette.pageBg, 0.30f).copy(alpha = 0.55f) }
    val tint = when {
        tone != null -> tone.copy(alpha = if (isDark) 0.09f else 0.06f)
        focused -> palette.accent.copy(alpha = if (isDark) 0.07f else 0.045f)
        isDark -> Color.White.copy(alpha = 0.045f)
        else -> paperSheen
    }
    // 柔和顶部釉面天光反射：缓存在 drawWithCache 中，零逐帧对象分配
    return this.drawWithCache {
        val brush = Brush.verticalGradient(0.00f to tint, reach to Color.Transparent, startY = 0f, endY = size.height.coerceAtLeast(1f))
        onDrawBehind { drawRect(brush = brush) }
    }
}

/** The flat disc under a round button that is there but not lit, such as Send with nothing to send. */
@Composable
internal fun Modifier.piQuietDisc(fill: Color = quietFill(PiTheme.isDark)): Modifier {
    val isDark = PiTheme.isDark
    val rim = remember(isDark) {
        val edge = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.10f)
        Brush.verticalGradient(listOf(edge, edge.copy(alpha = edge.alpha * 0.5f)))
    }
    return clip(CircleShape).background(fill).border(0.65.dp, rim, CircleShape)
}

private fun quietFill(isDark: Boolean) = if (isDark) Color.White.copy(alpha = 0.065f) else Color.Black.copy(alpha = 0.055f)

/** What a screen reader, or another app that looks for the button, finds it by. A picture of the box has no name. */
private fun Modifier.named(label: String) = if (label.isEmpty()) this else semantics { contentDescription = label }

/** The round Send button. [ready]: there is something to send. */
@Composable
internal fun PiComposerSendButton(
    ready: Boolean,
    label: String,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    tone: Color = PiTheme.palette.accent,
    glyph: @Composable (Color) -> Unit = { PiSendArrowGlyph(it) },
) {
    val palette = PiTheme.palette
    val isDark = PiTheme.isDark
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            pressed && ready -> PiMotion.pressScaleStrong
            ready -> 1f
            else -> PiMotion.pressScale
        },
        animationSpec = PiMotion.quick(),
        label = "sendScale",
    )
    val fill by animateColorAsState(
        targetValue = if (ready) tone else quietFill(isDark),
        animationSpec = PiMotion.quick(),
        label = "sendBtnBg",
    )
    Box(
        modifier = modifier
            .size(PiSpacing.composerSendSize)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (ready) Modifier.piAccentOrb(fill) else Modifier.piQuietDisc(fill))
            .named(label)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = ready,
                role = Role.Button,
                onClickLabel = label,
                onClick = {
                    PiTactile.confirm(view)
                    onSend()
                },
            ),
        contentAlignment = Alignment.Center,
    ) { glyph(if (ready) palette.contrastOn(tone) else palette.muted.copy(alpha = 0.54f)) }
}

/** The round Stop button, with a ring that turns in [ringColor] while there is work. */
@Composable
internal fun PiComposerStopButton(
    label: String,
    ringColor: Color,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = PiTheme.palette
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) PiMotion.pressScaleStrong else 1f,
        animationSpec = PiMotion.press(),
        label = "stopScale",
    )
    Box(
        modifier = modifier
            .size(PiSpacing.composerSendSize)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .named(label)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = label,
                onClick = {
                    PiTactile.reject(view)
                    onStop()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        PiSpinner(size = PiSpacing.composerSendSize, strokeWidth = 1.5.dp, color = ringColor.copy(alpha = 0.72f))
        // Drawn, not clipped: a shape in here is a node of its own to Android, which then splits the name from the button.
        val disc = palette.text
        Box(Modifier.size(32.dp).drawBehind { drawCircle(disc) }, contentAlignment = Alignment.Center) {
            PiStopSquareGlyph(color = palette.pageBg)
        }
    }
}

@Composable
internal fun PiSendArrowGlyph(color: Color) {
    Canvas(modifier = Modifier.size(PiSpacing.composerSendIcon)) {
        val stroke = 1.9.dp.toPx()
        val cx = size.width * 0.5f
        val top = 2.6.dp.toPx()
        val bottom = size.height - 2.6.dp.toPx()
        val wing = 4.2.dp.toPx()
        drawLine(color = color, start = Offset(cx, bottom), end = Offset(cx, top), strokeWidth = stroke, cap = StrokeCap.Round)
        val head = Path().apply {
            moveTo(cx - wing, top + wing)
            lineTo(cx, top)
            lineTo(cx + wing, top + wing)
        }
        drawPath(head, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun PiStopSquareGlyph(color: Color) {
    Canvas(modifier = Modifier.size(11.dp)) {
        val r = 2.dp.toPx()
        drawRoundRect(color = color, topLeft = Offset.Zero, size = size, cornerRadius = CornerRadius(r, r))
    }
}

/**
 * The text of a plain message box, with its hint. One line is centred on [button] beside it, whatever the
 * typeface and text size; more lines grow upwards from it.
 */
@Composable
internal fun PiComposerField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    maxLines: Int = 7,
    onFocus: (Boolean) -> Unit = {},
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    /** A round control before the text, as tall as [button]. */
    leading: (@Composable () -> Unit)? = null,
    button: @Composable () -> Unit,
) {
    var lines by remember { mutableIntStateOf(1) }
    Row(
        Modifier.fillMaxWidth().padding(start = if (leading == null) 16.dp else PiSpacing.composerChipSendGap, end = PiSpacing.composerChipSendGap, top = 7.dp, bottom = 7.dp),
        verticalAlignment = if (lines > 1) Alignment.Bottom else Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PiSpacing.composerChipSendGap),
    ) {
        leading?.invoke()
        PiComposerText(value, onValueChange, hint, modifier.weight(1f), maxLines, onFocus, enabled, keyboardOptions, keyboardActions, onLines = { lines = it })
        button()
    }
}

/** Only the text of a message box and its hint, for a box that places its own controls. */
@Composable
internal fun PiComposerText(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    maxLines: Int = 7,
    onFocus: (Boolean) -> Unit = {},
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    onLines: (Int) -> Unit = {},
) {
    val style = composerTextStyleOf(PiTheme.text.prose).copy(color = MaterialTheme.colorScheme.onSurface)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        modifier = modifier.onFocusChanged { onFocus(it.isFocused) },
        textStyle = style,
        maxLines = maxLines,
        cursorBrush = SolidColor(PiTheme.palette.accent),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        onTextLayout = { onLines(it.lineCount) },
        decorationBox = { inner ->
            Box(Modifier.heightIn(min = PiSpacing.composerSendSize).padding(vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(hint, style = style, color = composerHintColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                inner()
            }
        },
    )
}

/** The paperclip of a message box. */
@Composable
internal fun PiComposerAttachButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) = Box(
    modifier.size(PiSpacing.composerSendSize).clip(CircleShape).piClickable(role = Role.Button, haptic = PiHaptic.Tick, pressedScale = PiMotion.pressScale, onClick = onClick)
        .semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) { PiIcon(PiIcons.Attach, size = PiIconSize.Tile, tint = PiTheme.palette.muted) }

/**
 * A word in a sentence that can be changed by tapping it. [ring] closes it up, from 0 to 1, into a thin ring as wide as
 * the caller makes it (openspec start-bar D3).
 */
@Composable
internal fun PiQuietPill(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, ring: () -> Float = { 0f }, /** Before the text. */ leading: (@Composable () -> Unit)? = null, /** Says that it opens something, where there is room for it. */ arrow: Boolean = enabled, onClick: () -> Unit) {
    val palette = PiTheme.palette
    val ground = if (PiTheme.isDark) Color.White else Color.Black
    val line = palette.muted
    Row(
        modifier.heightIn(min = if (ring() > 0f) 0.dp else 28.dp).clip(CircleShape).drawBehind {
            val r = ring()
            drawRect(ground, alpha = 0.07f * (1f - r))
            val pen = 1.8.dp.toPx()
            if (r > 0f) drawRoundRect(line, Offset(pen / 2, pen / 2), Size(size.width - pen, size.height - pen), CornerRadius(size.height / 2), Stroke(pen), alpha = 0.32f * r)
        }.then(if (enabled) Modifier.piClickable(role = Role.Button, haptic = PiHaptic.Tick, pressedScale = PiMotion.pressScale, onClick = onClick) else Modifier)
            .graphicsLayer { alpha = (1f - ring() * 2f).coerceIn(0f, 1f) }
            .padding(start = 11.dp, end = if (arrow) 8.dp else 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        leading?.invoke()
        Text(text, Modifier.weight(1f, fill = false), style = PiType.chipLabel, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (arrow) PiIcon(PiIcons.ChevronDown, size = PiIconSize.Inline, tint = palette.muted)
    }
}
