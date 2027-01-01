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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import app.pi.i18n.tr
import app.pi.ui.PiTopBarIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.screens.LocalChatUnder
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** What the strip says for a moment, in the place of its line. */
private enum class StripNote { Noted, NotSaved }

/**
 * The line under a graphic (openspec graphics-library D1, D2; board graphics-thumbs revision 5): a shade deeper than its card,
 * with [says], his two thumbs once the Mac keeps them, and [button]. A tap is the whole verdict; the optional line below it
 * closes by itself.
 */
@Composable
internal fun GraphicStrip(says: String, verdicts: GraphicVerdicts? = null, key: String? = null, button: @Composable () -> Unit = {}) {
    val palette = PiTheme.palette
    val mark = if (verdicts != null && key != null) verdicts.of(key) else null
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var open by rememberSaveable(key) { mutableStateOf(false) }
    var words by rememberSaveable(key) { mutableStateOf("") }
    var writing by remember { mutableStateOf(false) }
    var wrote by remember { mutableStateOf(false) }
    // Counts taps, so that each one starts the time again.
    var taps by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf<StripNote?>(null) }
    val bring = remember { BringIntoViewRequester() }

    fun close() { open = false; focus.clearFocus() }
    fun rate(liked: Boolean?, said: String? = null) {
        val to = verdicts ?: return
        scope.launch { if (!to.rate(key!!, liked, said)) { close(); note = StripNote.NotSaved } else if (said != null) note = StripNote.Noted }
    }
    fun tap(up: Boolean) {
        val next = if (mark?.liked == up) null else up
        taps++; wrote = false; words = ""; note = null
        if (next == null) close() else open = true
        rate(next)
    }
    fun send() { val said = words.trim(); close(); if (said.isNotEmpty()) rate(mark?.liked, said) }

    LaunchedEffect(open, writing, words.isBlank(), taps) { if (open && !writing && words.isBlank()) { delay(if (wrote) LEFT_MS else IGNORED_MS); open = false } }
    LaunchedEffect(note) { if (note != null) { delay(if (note == StripNote.NotSaved) NOT_SAVED_MS else NOTED_MS); note = null } }
    // The line stands above the message box, which lies over the list, also when the keyboard lifts it. And above the round
    // button that leads to the end, which would lie on its arrow.
    val under by rememberUpdatedState(LocalChatUnder.current)
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(open) {
        if (open) snapshotFlow { under() to keyboard.getBottom(density) }.collectLatest {
            delay(OPENING_MS)
            bring.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + under() + with(density) { PiSpacing.tapTarget.toPx() }))
        }
    }

    Column(Modifier.fillMaxWidth().background(lerp(palette.cardBg, palette.text, SHADE)).onSizeChanged { size = it }.bringIntoViewRequester(bring).testTag("graphic-strip")) {
        Row(Modifier.fillMaxWidth().heightIn(min = PiSpacing.tapTarget).padding(start = PiSpacing.cardPadding), verticalAlignment = Alignment.CenterVertically) {
            val line = when (note) {
                StripNote.Noted -> tr("谢谢，已记下", "Thanks, noted")
                StripNote.NotSaved -> tr("没有保存：连不上你的 Mac", "Not saved: no connection to your Mac")
                null -> says
            }
            Text(line, Modifier.weight(1f).padding(vertical = PiSpacing.small).testTag("page-foot").semantics { liveRegion = LiveRegionMode.Polite }, style = PiType.caption,
                color = if (note == StripNote.NotSaved) palette.warning else palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (mark?.known == true) for (up in listOf(true, false)) {
                val on = mark.liked == up
                Box(Modifier.testTag(if (up) "thumb-up" else "thumb-down").semantics { selected = on }) {
                    PiTopBarIcon({ tap(up) }, if (up) tr("我喜欢这张图", "I like this graphic") else tr("我不喜欢这张图", "I don’t like this graphic"),
                        if (up) (if (on) PiIcons.ThumbsUpOn else PiIcons.ThumbsUp) else if (on) PiIcons.ThumbsDownOn else PiIcons.ThumbsDown, tint = if (on) palette.accent else palette.muted, size = PiIconSize.Row)
                }
            }
            button()
        }
        if (mark != null) AnimatedVisibility(open, enter = PiMotion.expandFold(), exit = PiMotion.collapseFold()) {
            val ask = if (mark.liked == false) tr("哪里不喜欢？（可选）", "What didn’t you like? (optional)") else tr("喜欢哪里？（可选）", "What did you like? (optional)")
            Row(Modifier.fillMaxWidth().padding(start = PiSpacing.cardPadding, bottom = PiSpacing.inline).testTag("why"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
                PiTextField(words, { words = it.take(GraphicVerdicts.WORDS) }, Modifier.weight(1f).testTag("why-text").semantics { contentDescription = ask }, placeholder = ask, minHeight = PiSpacing.tapTarget - PiSpacing.inline,
                    shape = PiShapes.chip, textStyle = PiType.body, containerColor = palette.cardBg, quiet = true, onFocus = { writing = it; if (!it) wrote = true },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() }))
                Box(Modifier.testTag("why-go")) {
                    if (words.isBlank()) PiTopBarIcon({ close() }, tr("关闭", "Close"), PiIcons.Close, tint = palette.muted, size = PiIconSize.Row) else PiTopBarIcon({ send() }, tr("发送", "Send"), PiIcons.Send, tint = palette.accent, size = PiIconSize.Row)
                }
            }
        }
    }
}

/** How much of the text's colour the strip has over its card. */
private const val SHADE = 0.06f
/** The line has its height by then. */
private const val OPENING_MS = 260L
private const val IGNORED_MS = 6000L
private const val LEFT_MS = 2000L
private const val NOTED_MS = 2200L
private const val NOT_SAVED_MS = 4000L
