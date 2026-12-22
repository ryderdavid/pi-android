package app.pi.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The pieces of the empty-chat welcome, top to bottom. [gap] is the space above a piece when another
 * one is shown over it; the piece with the lowest [keep] is left out first.
 */
internal enum class WelcomePiece(val gap: Dp, val keep: Int) {
    Emblem(0.dp, 1),
    Greeting(20.dp, 2),
    Folder(18.dp, 3),
    Quick(12.dp, 0),
}

internal fun Modifier.welcomePiece(piece: WelcomePiece): Modifier = layoutId(piece)

/**
 * Indices of the pieces to show: whole pieces are left out, lowest [WelcomePiece.keep] first, until
 * the rest fits in [available] pixels. [heights] is parallel to [pieces].
 */
internal fun fittingWelcomePieces(
    pieces: List<WelcomePiece>,
    heights: List<Int>,
    available: Int,
    gapPx: (WelcomePiece) -> Int,
): List<Int> {
    val shown = pieces.indices.toMutableList()
    fun total() = shown.withIndex().sumOf { (order, i) -> heights[i] + if (order == 0) 0 else gapPx(pieces[i]) }
    while (shown.isNotEmpty() && total() > available) shown.remove(shown.minBy { pieces[it].keep })
    return shown
}

/**
 * Centres the welcome's pieces and shows each one whole or not at all (openspec
 * welcome-never-squashed). A Column hands late children only the height that is left, which
 * flattened the emblem and crushed the folder row whenever the keyboard or attachments were up.
 */
@Composable
internal fun WelcomePieces(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val loose = Constraints(maxWidth = constraints.maxWidth)
        val known = measurables.filter { it.layoutId is WelcomePiece }
        val pieces = known.map { it.layoutId as WelcomePiece }
        val placeables = known.map { it.measure(loose) }
        val gapPx = { piece: WelcomePiece -> piece.gap.roundToPx() }
        val shown = fittingWelcomePieces(pieces, placeables.map { it.height }, constraints.maxHeight, gapPx)
        val content = shown.withIndex().sumOf { (order, i) ->
            placeables[i].height + if (order == 0) 0 else gapPx(pieces[i])
        }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else placeables.maxOfOrNull { it.width } ?: 0
        val height = if (constraints.hasBoundedHeight) constraints.maxHeight else content
        layout(width, height) {
            var y = (height - content) / 2
            shown.forEachIndexed { order, i ->
                if (order > 0) y += gapPx(pieces[i])
                placeables[i].placeRelative((width - placeables[i].width) / 2, y)
                y += placeables[i].height
            }
        }
    }
}
