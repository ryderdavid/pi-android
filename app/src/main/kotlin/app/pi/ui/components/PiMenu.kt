package app.pi.ui.components

import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Box
import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.ProvidePiUiScale

/** Where a [PiMenu] opens relative to its anchor. [Side]: to the right of it, for the tabs at the side; it begins as high as they do and moves up until it fits. */
enum class PiMenuPlacement { Above, Below, Side }

/** One row of a [PiMenu]. [onSelect] is last, so that a row can be written `PiMenuItem("…") { … }`. */
data class PiMenuItem(
    val label: String,
    /** Before the label. Only rows with one keep room for it. */
    val icon: ImageVector? = null,
    /** The current choice, or a switch that is on. */
    val selected: Boolean = false,
    /** Deletes or takes away something. */
    val destructive: Boolean = false,
    /** Draw a line above this row. */
    val dividerBefore: Boolean = false,
    val enabled: Boolean = true,
    /** In the place of [icon], such as somebody's picture. The rows of a menu with one keep [PiSpacing.menuFigure] for it. */
    val figure: (@Composable () -> Unit)? = null,
    val tag: String? = null,
    /** A line under the label that says what it does. */
    val about: String? = null,
    /** At the end of the row, in the place of the check. */
    val aside: String? = null,
    /** How many wait behind it, as a filled number. */
    val count: Int = 0,
    /** It leads to more. */
    val leads: Boolean = false,
    val onSelect: () -> Unit,
)

/**
 * The app's small menu (openspec shared-menu). Its anchor is the layout it is written in: it stands clear of all of it,
 * on the side of [placement] unless only the other one has room. A menu longer than the room scrolls, and opens
 * with the selected row in view.
 */
@Composable
fun PiMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    items: List<PiMenuItem>,
    placement: PiMenuPlacement,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
) {
    if (!expanded || items.isEmpty()) return
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }
    val density = LocalDensity.current
    val safe = WindowInsets.safeDrawing
    val top = safe.getTop(density)
    val bottom = safe.getBottom(density)
    val place = remember(placement, alignEnd, top, bottom, density) {
        with(density) { BesideAnchor(placement, alignEnd, PiSpacing.blockGap.roundToPx(), top, bottom) }
    }
    val scroll = rememberScrollState()
    var chosen by remember { mutableStateOf<IntRange?>(null) }
    val margin = with(density) { PiSpacing.tapTarget.roundToPx() }
    LaunchedEffect(chosen, scroll.viewportSize, scroll.maxValue) {
        val row = chosen ?: return@LaunchedEffect
        if (scroll.viewportSize == 0 || scroll.maxValue == Int.MAX_VALUE) return@LaunchedEffect
        scroll.scrollTo(scrollToShow(row.first, row.last, scroll.value, scroll.viewportSize, scroll.maxValue, margin))
    }
    val room = if (place.room == Int.MAX_VALUE) Dp.Unspecified else with(density) { place.room.toDp() }
    PiPopoverAt(
        place, onDismiss, maxHeight = room, scroll = scroll,
        modifier = modifier.widthIn(PiSpacing.menuMinWidth, PiSpacing.menuMaxWidth).width(IntrinsicSize.Max),
    ) {
        val figures = items.any { it.figure != null }
        items.forEach { item ->
            if (item.dividerBefore) PiMenuLine()
            PiMenuRow(
                item, onDismiss, figures,
                if (item.selected) Modifier.onPlaced { val y = it.positionInParent().y.toInt(); chosen = y..(y + it.size.height) } else Modifier,
            )
        }
    }
}

/** Between the groups of a menu. */
@Composable
internal fun PiMenuLine() = HorizontalDivider(
    Modifier.padding(horizontal = PiSpacing.unit, vertical = PiSpacing.gutter),
    // The outline colours are made for the page and vanish on this lighter surface in the dark.
    thickness = PiSpacing.hairlineThin, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
)

/** A [PiMenu] with content of its own beside its rows: it stands beside the layout it is written in, and the keyboard goes while it is open. */
@Composable
internal fun PiMenuPanel(
    onDismiss: () -> Unit,
    placement: PiMenuPlacement,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focusManager.clearFocus(force = true); keyboardController?.hide() }
    val density = LocalDensity.current
    val safe = WindowInsets.safeDrawing
    val top = safe.getTop(density); val bottom = safe.getBottom(density)
    val place = remember(placement, alignEnd, top, bottom, density) { with(density) { BesideAnchor(placement, alignEnd, PiSpacing.blockGap.roundToPx(), top, bottom) } }
    val room = if (place.room == Int.MAX_VALUE) Dp.Unspecified else with(density) { place.room.toDp() }
    PiPopoverAt(place, onDismiss, modifier, room, rememberScrollState(), content)
}

/** The floating surface of a [PiMenu], for other content. [below]: from the top of its anchor. */
@Composable
fun PiPopover(
    onDismiss: () -> Unit,
    below: Dp,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
    maxHeight: Dp = Dp.Unspecified,
    content: @Composable ColumnScope.() -> Unit,
) {
    val offset = with(LocalDensity.current) { below.roundToPx() }
    val place = remember(offset, alignEnd) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
                IntOffset(if (alignEnd) anchorBounds.right - popupContentSize.width else anchorBounds.left, anchorBounds.top + offset)
        }
    }
    PiPopoverAt(place, onDismiss, modifier, maxHeight, rememberScrollState(), content)
}

/** Next to its anchor and inside the window. [room] is the height on the side it stands on, once that is known. */
internal class BesideAnchor(
    private val placement: PiMenuPlacement,
    private val alignEnd: Boolean,
    private val gap: Int,
    private val top: Int,
    private val bottom: Int,
) : PopupPositionProvider {
    var room by mutableIntStateOf(Int.MAX_VALUE)
        private set

    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        if (placement == PiMenuPlacement.Side) {
            room = (windowSize.height - top - bottom - 2 * gap).coerceAtLeast(0)
            val low = maxOf(top + gap, windowSize.height - bottom - gap - minOf(popupContentSize.height, room))
            return IntOffset((anchorBounds.right + gap).coerceAtMost(maxOf(gap, windowSize.width - popupContentSize.width - gap)), anchorBounds.top.coerceIn(top + gap, low))
        }
        val over = (anchorBounds.top - top - 2 * gap).coerceAtLeast(0)
        val under = (windowSize.height - bottom - anchorBounds.bottom - 2 * gap).coerceAtLeast(0)
        val wanted = if (placement == PiMenuPlacement.Above) over else under
        val turned = popupContentSize.height > wanted && maxOf(over, under) > wanted
        val above = (placement == PiMenuPlacement.Above) != turned
        room = if (above) over else under
        val height = minOf(popupContentSize.height, room)
        val x = if (alignEnd) anchorBounds.right - popupContentSize.width else anchorBounds.left
        return IntOffset(
            x.coerceIn(gap, maxOf(gap, windowSize.width - popupContentSize.width - gap)),
            if (above) anchorBounds.top - gap - height else anchorBounds.bottom + gap,
        )
    }
}

@Composable
private fun PiPopoverAt(
    place: PopupPositionProvider,
    onDismiss: () -> Unit,
    modifier: Modifier,
    maxHeight: Dp,
    scroll: ScrollState,
    content: @Composable ColumnScope.() -> Unit,
) {
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    Popup(popupPositionProvider = place, onDismissRequest = { currentOnDismiss() }, properties = PopupProperties(focusable = true)) {
        ProvidePiUiScale {
            val animEnabled = remember { ValueAnimator.areAnimatorsEnabled() }
            // Start visibly above 0f and snap to 1f in finally so a focusable Popup window
            // can never stay invisible while trapping taps or focus.
            val enterAlpha = remember { Animatable(if (animEnabled) 0.2f else 1f) }
            LaunchedEffect(Unit) {
                if (animEnabled) {
                    try {
                        enterAlpha.animateTo(1f, PiMotion.snap())
                    } finally {
                        enterAlpha.snapTo(1f)
                    }
                }
            }
            Column(
                modifier = modifier
                    .graphicsLayer {
                        alpha = enterAlpha.value
                        val scale = 0.96f + 0.04f * enterAlpha.value
                        scaleX = scale
                        scaleY = scale
                    }
                    .heightIn(max = maxHeight)
                    .piSurface(depth = PiDepth.Floating, shape = PiShapes.menu, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                    .piScrollEdgeFadeVertical(scroll)
                    .verticalScroll(scroll)
                    .padding(vertical = PiSpacing.gutter),
                content = content,
            )
        }
    }
}

/** A row that also says what it is about and what stands behind it. */
private val TWO_LINES = 52.dp

/** Keep the full label and body line boxes in project rows, including at larger font scales. */
internal val menuLineHeight = androidx.compose.ui.text.style.LineHeightStyle(
    alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
    trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
)

@Composable
internal fun PiMenuRow(item: PiMenuItem, onDismiss: () -> Unit, /** Some row of this menu has one. */ figures: Boolean = false, modifier: Modifier = Modifier,
    project: String? = null,
) {
    val palette = PiTheme.palette
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val ground = MaterialTheme.colorScheme.surfaceContainerHigh
    val ink = when {
        item.destructive -> palette.error
        item.selected -> palette.accent
        else -> palette.text
    }
    val quiet = if (item.destructive || item.selected) ink else palette.muted
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PiSpacing.gutter)
            .graphicsLayer { alpha = if (item.enabled) 1f else 0.45f }
            .clip(PiShapes.menuRow)
            .background(
                when {
                    pressed && item.enabled -> MaterialTheme.colorScheme.surfaceContainerHighest
                    // As strong as a selected PiChip.
                    item.selected -> palette.accent.copy(alpha = if (PiTheme.isDark) 0.18f else 0.13f).compositeOver(ground)
                    else -> Color.Transparent
                },
            )
            .clickable(enabled = item.enabled, interactionSource = interaction, indication = null, role = Role.Button) {
                PiTactile.tick(view)
                onDismiss()
                item.onSelect()
            }
            .then(if (item.tag != null) Modifier.testTag(item.tag) else Modifier)
            .semantics { if (project != null || item.selected) selected = item.selected }
            .heightIn(min = if (project != null) PiSpacing.tapTarget + PiSpacing.inline else if (item.about != null && item.aside != null) TWO_LINES else PiSpacing.tapTarget)
            .padding(horizontal = PiSpacing.cardPadding, vertical = PiSpacing.gutter),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (project != null) PiSpacing.inline else PiSpacing.cardPadding),
    ) {
        if (figures) Box(Modifier.width(PiSpacing.menuFigure), contentAlignment = Alignment.Center) {
            item.figure?.invoke() ?: item.icon?.let { PiIcon(it, size = PiIconSize.Control, tint = quiet) }
        } else if (item.icon != null) PiIcon(item.icon, size = PiIconSize.Control, tint = quiet)
        Column(Modifier.weight(1f)) {
            Text(
                text = item.label,
                style = if (project != null) PiType.body.copy(lineHeightStyle = menuLineHeight) else MaterialTheme.typography.bodyMedium,
                fontWeight = if (project != null || item.selected || item.about != null) FontWeight.Medium else null,
                color = if (project != null) palette.text else ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (project != null) Row(
                Modifier.padding(top = PiSpacing.tiny), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PiSpacing.small),
            ) {
                PiIcon(PiIcons.Folder, size = PiIconSize.Inline, tint = palette.muted)
                Text(project, style = PiType.label.copy(lineHeightStyle = menuLineHeight, fontWeight = FontWeight.Normal), color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (item.about != null) Text(item.about, style = PiType.caption, color = palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (project != null && item.selected) PiIcon(PiIcons.Check, size = PiIconSize.Inline, tint = ink)
        PiCount(item.count)
        if (item.leads) PiIcon(PiIcons.ChevronRight, size = PiIconSize.Control, tint = quiet)
        else if (item.aside != null) Text(item.aside, style = if (project != null) PiType.label else PiType.caption, color = palette.muted, maxLines = 1)
        else if (item.selected) PiIcon(PiIcons.Check, size = PiIconSize.Control, tint = ink)
    }
}
