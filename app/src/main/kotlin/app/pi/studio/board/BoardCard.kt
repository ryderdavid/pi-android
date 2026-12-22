package app.pi.studio.board

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.studio.activeStudio
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.genui.GenBlock
import app.pi.ui.genui.GenBlockCard
import app.pi.ui.genui.LocalGenUiHost
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import com.composables.icons.lucide.LayoutDashboard
import com.composables.icons.lucide.Lucide

private val StripHeight = 196.dp
private val ThumbHeight = 172

/** Board files for the connected computer, or null when there is none. */
@Composable
internal fun rememberBoardFiles(path: String): BoardFiles? {
    val link = activeStudio() ?: return null
    return remember(link, path) { BoardFiles(link.api.workspace(link.workspace), link.workspace, path) }
}

internal fun boardProblemText(problem: BoardProblem?): String = when (problem) {
    null -> tr("连接电脑后才能查看", "Connect to your computer to see this")
    BoardProblem.NotRendered -> tr("电脑上还没有这块设计板的画面", "This board hasn't been drawn on your computer")
    BoardProblem.Unreachable -> tr("读不到电脑上的文件", "Couldn't reach your computer")
    BoardProblem.Unreadable -> tr("这块设计板的文件无法读取", "This board's files can't be read")
}

/** A board in the conversation. Its height never changes, whatever has loaded. */
@Composable
internal fun BoardCard(block: GenBlock.Board, modifier: Modifier = Modifier) {
    val host = LocalGenUiHost.current
    BoardCardContent(block, rememberBoardFiles(block.path), modifier, host::openBoard)
}

@Composable
internal fun BoardCardContent(block: GenBlock.Board, files: BoardFiles?, modifier: Modifier = Modifier, onOpen: (String) -> Unit) {
    val palette = PiTheme.palette
    var attempt by remember { mutableIntStateOf(0) }
    var board by remember(files) { mutableStateOf<DesignBoard?>(null) }
    var problem by remember(files) { mutableStateOf<BoardProblem?>(null) }
    LaunchedEffect(files, attempt) {
        problem = null
        try { board = files?.board() } catch (e: BoardException) { problem = e.problem }
    }
    val shown = board
    val failed = files == null || problem != null
    GenBlockCard(
        glyph = Lucide.LayoutDashboard,
        name = shown?.title ?: block.title ?: block.path.substringAfterLast('/'),
        meta = shown?.let { fidelityLabel(it) },
        modifier = modifier,
        contentPadding = PaddingValues(0.dp),
        footer = {
            Text(
                text = when {
                    failed -> boardProblemText(problem)
                    shown == null -> tr("正在读取…", "Loading…")
                    else -> boardCount(shown)
                },
                modifier = Modifier.weight(1f), style = PiType.caption, color = palette.muted,
            )
            if (failed && files != null) PiTextAction(tr("重试", "Retry"), { attempt++ })
            else PiPrimaryButton(tr("打开设计板", "Open board"), { onOpen(block.path) }, enabled = shown != null, compact = true, glossy = true)
        },
    ) {
        Box(Modifier.fillMaxWidth().height(StripHeight).background(MaterialTheme.colorScheme.surfaceContainer).clipToBounds(), contentAlignment = Alignment.CenterStart) {
            if (shown != null && files != null) {
                Row(
                    // Wider than the card on purpose: the last screen is cut by the edge, which says there is more.
                    Modifier.wrapContentWidth(Alignment.Start, unbounded = true).padding(PiSpacing.cardPadding),
                    horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding),
                ) {
                    remember(shown) { cardScreens(shown) }.forEach { s -> Thumb(files, s) }
                }
            } else if (!failed) PiSpinner(Modifier.align(Alignment.Center))
        }
    }
}

@Composable
private fun Thumb(files: BoardFiles, screen: BoardScreen) {
    val image by produceState<Bitmap?>(null, files, screen.preview) { value = screen.preview?.let { files.image(it) } }
    val shape = RoundedCornerShape(7.dp)
    Box(
        Modifier.requiredWidth((ThumbHeight * screen.width / screen.height).coerceIn(48, 300).dp).height(ThumbHeight.dp)
            .clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(PiSpacing.hairlineThin, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        image?.let { Image(it.asImageBitmap(), contentDescription = screen.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter) }
    }
}

/** The same screen from each direction first, so the card already compares them. */
internal fun cardScreens(board: DesignBoard, max: Int = 5): List<BoardScreen> {
    val byDirection = board.directions.map { d -> board.screensOf(d.id).filter { it.preview != null } }
    return (0 until (byDirection.maxOfOrNull { it.size } ?: 0)).flatMap { i -> byDirection.mapNotNull { it.getOrNull(i) } }.take(max)
}

internal fun fidelityLabel(board: DesignBoard): String =
    if (board.recreation) tr("重绘，非真实界面", "Recreation") else tr("概念", "Concept")

private fun boardCount(board: DesignBoard): String {
    val s = board.screens.size
    val d = board.directions.size
    return if (d == 1) tr("$s 个画面", if (s == 1) "1 screen" else "$s screens") else tr("$s 个画面，$d 个方向", "$s screens, $d directions")
}
