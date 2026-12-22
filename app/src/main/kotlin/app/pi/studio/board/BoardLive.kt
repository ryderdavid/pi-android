package app.pi.studio.board

import android.view.View
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.pi.i18n.tr
import app.pi.ui.a2ui.A2uiCanvas
import app.pi.ui.a2ui.lockedDownWebView
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSlider
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.components.piSurface
import app.pi.ui.render.rich.svg.PiWebViewBootstrap
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlin.math.roundToInt

/** The page laid out at the design's own width, whatever the phone's, with every request refused. */
internal fun livePage(html: String, screen: BoardScreen): String {
    val head = "<meta http-equiv=\"Content-Security-Policy\" content=\"${A2uiCanvas.CSP}\">" +
        "<meta name=\"viewport\" content=\"width=${screen.width}\">"
    val plain = html.replace(Regex("<meta[^>]*name=[\"']viewport[\"'][^>]*>", RegexOption.IGNORE_CASE), "")
    val open = Regex("<head[^>]*>", RegexOption.IGNORE_CASE).find(plain) ?: return head + plain
    return plain.replaceRange(open.range, open.value + head)
}

/** One screen as a working page with its sliders. [onKeep] receives only the values that were moved. */
@Composable
internal fun BoardLive(files: BoardFiles, board: DesignBoard, screen: BoardScreen, modifier: Modifier, onKeep: (List<BoardNote>) -> Unit) {
    val palette = PiTheme.palette
    var html by remember(screen) { mutableStateOf<String?>(null) }
    var problem by remember(screen) { mutableStateOf<BoardProblem?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(screen, attempt) {
        problem = null
        try { html = livePage(files.page(screen), screen) } catch (e: BoardException) { problem = e.problem }
    }
    var web by remember { mutableStateOf<WebView?>(null) }
    var ready by remember(screen) { mutableStateOf(false) }
    val sliders = remember(board, screen) { board.tweaks.mapNotNull { t -> tweakValue(t, screen.values[t.cssVar])?.let { t to it } } }
    val moved = remember(screen) { mutableStateMapOf<String, Float>() }
    fun apply(t: BoardTweak, v: Float?) {
        // The variable name and unit are checked against fixed patterns when the manifest is read.
        web?.evaluateJavascript("document.documentElement.style." +
            if (v == null) "removeProperty('${t.cssVar}')" else "setProperty('${t.cssVar}','${cssNumber(v)}${t.unit}')", null)
    }
    Column(modifier) {
        Box(Modifier.fillMaxWidth().weight(1f).padding(PiSpacing.cardPadding), contentAlignment = Alignment.Center) {
            val page = html
            when {
                problem != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(boardProblemText(problem), style = PiType.body, color = palette.muted)
                    PiTextAction(tr("重试", "Retry"), { attempt++ })
                }
                page != null -> AndroidView(
                    modifier = Modifier.aspectRatio(screen.width.toFloat() / screen.height.coerceAtMost(screen.width * 3), matchHeightConstraintsFirst = true)
                        .clip(RoundedCornerShape(14.dp)),
                    factory = { context ->
                        PiWebViewBootstrap.ensureWholeDocumentDraw()
                        lockedDownWebView(context, onSubmit = {}, onLoaded = { ready = true }, onFailed = { problem = BoardProblem.Unreadable }).also {
                            it.settings.useWideViewPort = true
                            it.settings.loadWithOverviewMode = true
                            it.settings.textZoom = 100
                            it.settings.builtInZoomControls = true
                            it.settings.displayZoomControls = false
                            it.setBackgroundColor(palette.cardBg.toArgb())
                            it.visibility = View.INVISIBLE
                            it.loadDataWithBaseURL(null, page, "text/html", "utf-8", null)
                            web = it
                        }
                    },
                    update = { it.visibility = if (ready) View.VISIBLE else View.INVISIBLE },
                    onRelease = { web = null; it.destroy() },
                )
            }
            if (problem == null && !ready) PiSpinner()
        }
        if (sliders.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth().widthIn(max = 640.dp).align(Alignment.CenterHorizontally)
                    .piSurface(depth = PiDepth.Floating, shape = PiShapes.sheet, containerColor = palette.cardBg)
                    .navigationBarsPadding().padding(horizontal = 18.dp, vertical = PiSpacing.cardPadding),
                verticalArrangement = Arrangement.spacedBy(PiSpacing.blockGap),
            ) {
                Column(Modifier.heightIn(max = 230.dp).verticalScroll(rememberScrollState())) {
                    sliders.forEach { (t, start) ->
                        val value = moved[t.id] ?: start
                        val label = cssNumber(value) + t.unit.let { if (it.isEmpty() || it == "%") it else " $it" }
                        Row(Modifier.fillMaxWidth().padding(top = PiSpacing.blockGap)) {
                            Text(t.label, Modifier.weight(1f), style = PiType.rowTitle, color = palette.text)
                            Text(label, style = PiType.caption, color = palette.muted)
                        }
                        val move = { raw: Float ->
                            val v = (t.min + ((raw - t.min) / t.step).roundToInt() * t.step).coerceIn(t.min, t.max)
                            if (v != moved[t.id]) { moved[t.id] = v; apply(t, v) }
                        }
                        PiSlider(
                            value = value.coerceIn(t.min, t.max),
                            onValueChange = move,
                            valueRange = t.min..t.max, enabled = ready, thumbRadius = 12.dp, trackHeight = 6.dp,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics {
                                contentDescription = t.label
                                stateDescription = label
                                // PiSlider draws and drags only; this is what TalkBack moves.
                                progressBarRangeInfo = ProgressBarRangeInfo(value, t.min..t.max)
                                setProgress { move(it); true }
                            },
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    PiTextAction(tr("还原", "Reset"), { moved.clear(); sliders.forEach { (t, _) -> apply(t, null) } }, enabled = moved.isNotEmpty())
                    PiPrimaryButton(tr("加入反馈", "Add to feedback"), {
                        onKeep(sliders.mapNotNull { (t, start) ->
                            moved[t.id]?.takeIf { it != start }?.let { v ->
                                BoardNote(BoardNote.Kind.Tweak, screen.direction, target = t.cssVar, label = t.label, value = cssNumber(v) + t.unit, before = cssNumber(start) + t.unit)
                            }
                        })
                    }, enabled = moved.any { (id, v) -> sliders.any { it.first.id == id && it.second != v } }, glossy = true)
                }
            }
        }
    }
}
