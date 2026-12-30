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
 *
 * [notes] stand at the top over the full width and get what the folder row leaves free (openspec
 * notices-keep-the-welcome D2); the pieces share the rest, [margin] in from the sides.
 */
@Composable
internal fun WelcomePieces(
    modifier: Modifier = Modifier,
    margin: Dp = 0.dp,
    notes: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Layout(contents = listOf(notes, content), modifier = modifier) { (noteParts, parts), constraints ->
        val side = margin.roundToPx()
        val known = parts.filter { it.layoutId is WelcomePiece }
        val pieces = known.map { it.layoutId as WelcomePiece }
        val inner = if (constraints.hasBoundedWidth) (constraints.maxWidth - 2 * side).coerceAtLeast(0) else Constraints.Infinity
        val placeables = known.map { it.measure(Constraints(maxWidth = inner)) }
        val gapPx = { piece: WelcomePiece -> piece.gap.roundToPx() }
        val folder = pieces.indexOf(WelcomePiece.Folder)
        val kept = if (folder < 0) 0 else placeables[folder].height + gapPx(WelcomePiece.Folder)
        val noteRoom = if (constraints.hasBoundedHeight) (constraints.maxHeight - kept).coerceAtLeast(0) else Constraints.Infinity
        val said = noteParts.map { it.measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = noteRoom)) }
        // The pieces keep the folder row's gap from the notes, or are left out.
        val top = (said.maxOfOrNull { it.height } ?: 0).let { if (it == 0) 0 else it + gapPx(WelcomePiece.Folder) }
        val room = if (constraints.hasBoundedHeight) constraints.maxHeight - top else Constraints.Infinity
        val shown = fittingWelcomePieces(pieces, placeables.map { it.height }, room, gapPx)
        val content = shown.withIndex().sumOf { (order, i) ->
            placeables[i].height + if (order == 0) 0 else gapPx(pieces[i])
        }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else (placeables.maxOfOrNull { it.width } ?: 0) + 2 * side
        val height = if (constraints.hasBoundedHeight) constraints.maxHeight else top + content
        layout(width, height) {
            said.forEach { it.placeRelative(0, 0) }
            var y = top + (height - top - content) / 2
            shown.forEachIndexed { order, i ->
                if (order > 0) y += gapPx(pieces[i])
                placeables[i].placeRelative((width - placeables[i].width) / 2, y)
                y += placeables[i].height
            }
        }
    }
}
