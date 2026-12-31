package app.pi.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout

/** Propagates through a Column, so a detail below the label cannot move the marker. */
internal val StepLabelCenter = HorizontalAlignmentLine(::minOf)

/** PiType trims both ends. Subtract the extra lines' baseline span to get one line. */
internal fun Modifier.stepLabel() = layout { measurable, constraints ->
    val label = measurable.measure(constraints)
    val span = label[LastBaseline] - label[FirstBaseline]
    layout(label.width, label.height, mapOf(StepLabelCenter to (label.height - span) / 2)) {
        label.placeRelative(0, 0)
    }
}
