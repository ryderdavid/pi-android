package app.pi.ui.a2ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.i18n.tr
import app.pi.ui.PiTopBarIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.genui.GenHeaderButton
import app.pi.ui.screens.CardLine
import app.pi.ui.screens.LocalCardLine
import app.pi.ui.screens.LocalChatUnder
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** What the strip says for a moment, in the place of its line. */
internal enum class StripNote { Noted, NotSaved }

/** How he judges one graphic: the tap, the optional line, and what is said for a moment. Shared by the strip and the title line. */
@Stable
internal class GraphicJudge(val verdicts: GraphicVerdicts, val key: String, private val scope: CoroutineScope, private val focus: FocusManager, private val openState: MutableState<Boolean>, private val wordsState: MutableState<String>) {
    val mark = verdicts.of(key)
    var open by openState
    var words by wordsState
    var writing by mutableStateOf(false)
    var wrote by mutableStateOf(false)
    /** Counts taps, so that each one starts the time again. */
    var taps by mutableIntStateOf(0); private set
    var note by mutableStateOf<StripNote?>(null)

    /** False while it says that the Mac did not keep the verdict. */
    val saved: Boolean get() = note != StripNote.NotSaved

    fun close() { open = false; focus.clearFocus() }
    private fun rate(liked: Boolean?, said: String? = null) {
        scope.launch { if (!verdicts.rate(key, liked, said)) { close(); note = StripNote.NotSaved } else if (said != null) note = StripNote.Noted }
    }
    fun tap(up: Boolean) {
        val next = if (mark.liked == up) null else up
        taps++; wrote = false; words = ""; note = null
        if (next == null) close() else open = true
        rate(next)
    }
    fun send() { val said = words.trim(); close(); if (said.isNotEmpty()) rate(mark.liked, said) }
    val says: String? @Composable get() = when (note) {
        StripNote.Noted -> tr("谢谢，已记下", "Thanks, noted")
        StripNote.NotSaved -> tr("没有保存：连不上你的 Mac", "Not saved: no connection to your Mac")
        null -> null
    }
}

@Composable
internal fun rememberGraphicJudge(verdicts: GraphicVerdicts, key: String): GraphicJudge {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val open = rememberSaveable(key) { mutableStateOf(false) }
    val words = rememberSaveable(key) { mutableStateOf("") }
    val judge = remember(verdicts, key) { GraphicJudge(verdicts, key, scope, focus, open, words) }
    LaunchedEffect(judge, judge.open, judge.writing, judge.words.isBlank(), judge.taps) { if (judge.open && !judge.writing && judge.words.isBlank()) { delay(if (judge.wrote) LEFT_MS else IGNORED_MS); judge.open = false } }
    LaunchedEffect(judge, judge.note) { if (judge.note != null) { delay(if (judge.note == StripNote.NotSaved) NOT_SAVED_MS else NOTED_MS); judge.note = null } }
    return judge
}

/** His two thumbs. None before the Mac has said that it keeps them. [small]: in a title line. */
@Composable
internal fun GraphicThumbs(judge: GraphicJudge, small: Boolean = false) {
    if (judge.mark.known) for (up in listOf(true, false)) {
        val on = judge.mark.liked == up
        val name = if (up) tr("我喜欢这张图", "I like this graphic") else tr("我不喜欢这张图", "I don’t like this graphic")
        val icon = if (up) (if (on) PiIcons.ThumbsUpOn else PiIcons.ThumbsUp) else if (on) PiIcons.ThumbsDownOn else PiIcons.ThumbsDown
        val tint = if (on) PiTheme.palette.accent else PiTheme.palette.muted
        Box(Modifier.testTag(if (up) "thumb-up" else "thumb-down").semantics { selected = on }) {
            if (small) GenHeaderButton(icon, name, { judge.tap(up) }, tint, Modifier.width(GenThumbWidth)) else PiTopBarIcon({ judge.tap(up) }, name, icon, tint = tint, size = PiIconSize.Row)
        }
    }
}

/** The optional line, which opens with a tap on a thumb and closes by itself. [bring]: what has to be seen with it, as high as [height]. */
@Composable
internal fun GraphicWhy(judge: GraphicJudge, bring: BringIntoViewRequester, height: () -> IntSize, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    // The line stands above the message box, which lies over the list, also when the keyboard lifts it. And above the round
    // button that leads to the end, which would lie on its arrow.
    val under by rememberUpdatedState(LocalChatUnder.current)
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(judge, judge.open) {
        if (judge.open) snapshotFlow { under() to keyboard.getBottom(density) }.collectLatest {
            delay(OPENING_MS)
            bring.bringIntoView(Rect(0f, 0f, height().width.toFloat(), height().height + under() + with(density) { PiSpacing.tapTarget.toPx() }))
        }
    }
    val tell by rememberUpdatedState(LocalCardLine.current)
    // Only the card whose line is open says so, and only it takes that back.
    LaunchedEffect(judge, judge.open) {
        if (judge.open) try { snapshotFlow { judge.writing }.collect { tell(if (it) CardLine.Writing else CardLine.Open) } } finally { tell(CardLine.Shut) }
    }
    AnimatedVisibility(judge.open, modifier, enter = PiMotion.expandFold(), exit = PiMotion.collapseFold()) {
        val ask = if (judge.mark.liked == false) tr("哪里不喜欢？（可选）", "What didn’t you like? (optional)") else tr("喜欢哪里？（可选）", "What did you like? (optional)")
        Row(Modifier.fillMaxWidth().padding(start = PiSpacing.cardPadding, bottom = PiSpacing.inline).testTag("why"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
            PiTextField(judge.words, { judge.words = it.take(GraphicVerdicts.WORDS) }, Modifier.weight(1f).testTag("why-text").semantics { contentDescription = ask }, placeholder = ask, minHeight = PiSpacing.tapTarget - PiSpacing.inline,
                shape = PiShapes.chip, textStyle = PiType.body, containerColor = palette.cardBg, quiet = true, onFocus = { judge.writing = it; if (!it) judge.wrote = true },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { judge.send() }))
            Box(Modifier.testTag("why-go")) {
                if (judge.words.isBlank()) PiTopBarIcon({ judge.close() }, tr("关闭", "Close"), PiIcons.Close, tint = palette.muted, size = PiIconSize.Row) else PiTopBarIcon({ judge.send() }, tr("发送", "Send"), PiIcons.Send, tint = palette.accent, size = PiIconSize.Row)
            }
        }
    }
}

/** The colour of the strip, and of the line that opens in a card without one. */
@Composable
internal fun graphicShade() = lerp(PiTheme.palette.cardBg, PiTheme.palette.text, SHADE)

/**
 * The line under a graphic (openspec graphics-library D1, D2; board graphics-thumbs revision 5): a shade deeper than its card,
 * with [says], his two thumbs once the Mac keeps them, and [button]. A tap is the whole verdict; the optional line below it
 * closes by itself.
 */
@Composable
internal fun GraphicStrip(says: String, verdicts: GraphicVerdicts? = null, key: String? = null, button: @Composable () -> Unit = {}) {
    val palette = PiTheme.palette
    val judge = if (verdicts != null && key != null) rememberGraphicJudge(verdicts, key) else null
    val bring = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    Column(Modifier.fillMaxWidth().background(graphicShade()).onSizeChanged { size = it }.bringIntoViewRequester(bring).testTag("graphic-strip")) {
        Row(Modifier.fillMaxWidth().heightIn(min = PiSpacing.tapTarget).padding(start = PiSpacing.cardPadding), verticalAlignment = Alignment.CenterVertically) {
            Text(judge?.says ?: says, Modifier.weight(1f).padding(vertical = PiSpacing.small).testTag("page-foot").semantics { liveRegion = LiveRegionMode.Polite }, style = PiType.caption,
                color = if (judge?.note == StripNote.NotSaved) palette.warning else palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (judge != null) GraphicThumbs(judge)
            button()
        }
        if (judge != null) GraphicWhy(judge, bring, { size })
    }
}

/**
 * A graphic that the app draws itself, in any chat (openspec graphics-library D19; board thumbs-elsewhere, a). Its card shows the
 * thumbs in its title line. Of several cards in one surface only the first does, since they are judged together.
 */
@Stable
internal class JudgedGraphic(val key: String, val verdicts: GraphicVerdicts) {
    private var card: Any? = null
    fun takenBy(one: Any): Boolean { if (card == null) card = one; return card === one }
    fun left(one: Any) { if (card === one) card = null }
}
internal val LocalJudgedGraphic = compositionLocalOf<JudgedGraphic?> { null }

/** [content] draws the graphic that the Mac finds in the chat as [name]: the text of a block, or `a2ui:` and the id of a surface. Null: it is none to judge. */
@Composable
internal fun Judged(name: String?, content: @Composable () -> Unit) {
    val handle = LocalA2uiStore.current
    if (name == null || handle == null) return content()
    val store = remember(handle) { handle() }
    val connected by store.connected.collectAsStateWithLifecycle()
    val graphic = remember(store, name) { JudgedGraphic(GraphicVerdicts.key(name), store.verdicts) }
    LaunchedEffect(graphic, connected) { if (connected) graphic.verdicts.load(graphic.key, null) }
    CompositionLocalProvider(LocalJudgedGraphic provides graphic, content = content)
}

/** In a title line: as high as its other button, and narrower, so that the title keeps its room. */
private val GenThumbWidth = 38.dp
/** How much of the text's colour the strip has over its card. */
private const val SHADE = 0.06f
/** The line has its height by then. */
private const val OPENING_MS = 260L
private const val IGNORED_MS = 6000L
private const val LEFT_MS = 2000L
private const val NOTED_MS = 2200L
private const val NOT_SAVED_MS = 4000L
