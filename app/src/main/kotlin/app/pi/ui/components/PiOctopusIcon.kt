package app.pi.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** An octopus of our own on the grid of the other icons: 24 units, lines of 2 with round ends. */
internal val PiOctopusIcon: ImageVector by lazy {
    val lines = listOf(
        "M7 14.2A7 7 0 1 1 17 14.2" to 2f,
        "M7 14.2c0 1.9-1 3-2.5 3-1 0-1.7-.5-2-1.3" to 2f, "M17 14.2c0 1.9 1 3 2.5 3 1 0 1.7-.5 2-1.3" to 2f,
        "M10.3 15.5v2.2c0 1.9-1.1 3.3-2.8 3.3" to 2f, "M13.7 15.5v2.2c0 1.9 1.1 3.3 2.8 3.3" to 2f,
        "M9.6 9.8h.01M14.4 9.8h.01" to 2.4f,
    )
    ImageVector.Builder("octopus", 24.dp, 24.dp, 24f, 24f).apply {
        for ((path, width) in lines) addPath(addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }.build()
}
