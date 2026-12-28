package app.pi.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.settings.PiSettingsMetrics
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiTheme

/**
 * A section on top of the Sessions drawer (openspec fold-needs-attention D1): one rounded card at the
 * page margin whose first segment is its header. Tapping the header folds [rows] away.
 * They draw their own segments below the header.
 */
@Composable
internal fun DrawerFoldCard(
    icon: ImageVector,
    title: String,
    count: String,
    collapsed: Boolean,
    foldLabel: String,
    unfoldLabel: String,
    onToggle: () -> Unit,
    cardTag: String,
    headerTag: String,
    /** What the header says in the space after the count, such as the latest chat of a folded card. */
    headline: String? = null,
    /** Right after the count, such as the small line of folded builds. */
    afterCount: @Composable RowScope.() -> Unit = {},
    /** Before the chevron. */
    headerEnd: @Composable RowScope.() -> Unit = {},
    rows: @Composable () -> Unit,
) {
    val open = remember { MutableTransitionState(!collapsed) }
    open.targetState = !collapsed
    // The header keeps its square lower corners until the last row is gone.
    val alone = !open.currentState && !open.targetState
    val angle by animateFloatAsState(if (collapsed) 0f else 180f, PiMotion.tweenQuick(), label = "fold-chevron")
    val palette = PiTheme.palette
    val colors = slimGroupColors()
    val state = if (collapsed) tr("已收起", "Folded") else tr("已展开", "Unfolded")

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PiSettingsMetrics.pageHorizontal)
            .padding(bottom = 12.dp)
            .clip(RoundedCornerShape(SLIM_GROUP_RADIUS))
            .testTag(cardTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .slimGroupSegment(
                    position = if (alone) PiCardGroupPosition.Single else PiCardGroupPosition.Top,
                    container = colors.container,
                    border = colors.border,
                    divider = colors.divider,
                )
                .piClickable(
                    onClickLabel = if (collapsed) unfoldLabel else foldLabel,
                    pressedScale = 1f,
                    haptic = PiHaptic.None,
                    onClick = onToggle,
                )
                .heightIn(min = 48.dp)
                // The chevron is centred over the rows' trailing controls.
                .padding(start = 12.dp, end = 13.dp)
                .semantics(mergeDescendants = true) { heading(); stateDescription = state }
                .testTag(headerTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PiIcon(icon = icon, size = PiIconSize.Inline, tint = palette.muted, contentDescription = null)
            Text(
                text = title,
                style = PiType.body.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = count,
                style = PiType.monoSmall.copy(fontFeatureSettings = "tnum"),
                color = palette.muted,
                maxLines = 1,
            )
            afterCount()
            Text(
                text = headline.orEmpty(),
                modifier = Modifier.weight(1f),
                style = PiType.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            headerEnd()
            PiIcon(
                icon = PiIcons.ChevronDown,
                modifier = Modifier.graphicsLayer { rotationZ = angle },
                size = PiIconSize.Inline,
                tint = palette.muted,
                contentDescription = null,
            )
        }
        AnimatedVisibility(
            visibleState = open,
            enter = expandVertically(PiMotion.tweenStandard()) + fadeIn(PiMotion.tweenQuick()),
            exit = shrinkVertically(PiMotion.tweenStandard()) + fadeOut(PiMotion.tweenQuick()),
        ) {
            Column { rows() }
        }
    }
}
