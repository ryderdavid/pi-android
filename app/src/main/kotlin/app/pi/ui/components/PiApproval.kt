package app.pi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.bridge.LocalPiPicturesStay
import app.pi.i18n.tr
import app.pi.ui.render.PiMarkdownText
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

// An approval as a card in a conversation: the assistant's chat and the coding chats draw it from these parts.

/** What is asked: a title, labelled facts, and the text it is about. */
@Composable
internal fun PiApprovalText(title: String, facts: List<Pair<String, String>>, body: String, code: Boolean, /** Longer than this many lines, [body] is unfolded by a press. */ foldAfter: Int = Int.MAX_VALUE) {
    val palette = PiTheme.palette
    Text(title, Modifier.semantics { heading() }, style = PiType.sectionTitle, color = MaterialTheme.colorScheme.onSurface)
    // One column for the labels, as wide as the longest needs at the owner's text size.
    val labels = (facts.maxOfOrNull { it.first.length } ?: 0).let { (it * 8).coerceIn(44, 110).dp * LocalDensity.current.fontScale }
    if (facts.isNotEmpty()) SelectionContainer { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for ((label, value) in facts) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, Modifier.width(labels), style = PiType.body, color = palette.muted)
            Text(value, Modifier.weight(1f), style = PiType.body, color = MaterialTheme.colorScheme.onSurface)
        }
    } }
    if (body.isBlank()) return
    if (facts.isNotEmpty()) PiDivider()
    var open by rememberSaveable(body) { mutableStateOf(false) }
    val lines = body.lines()
    val folded = !open && lines.size > foldAfter
    SelectionContainer { Text(if (folded) lines.take(foldAfter).joinToString("\n") else body, style = if (code) PiType.mono else PiType.body, color = MaterialTheme.colorScheme.onSurface) }
    // What is approved can always be read in full.
    if (folded) PiTextAction(tr("显示其余 ${lines.size - foldAfter} 行", "Show ${lines.size - foldAfter} more lines"), { open = true }, Modifier.heightIn(min = 48.dp).testTag("approval-unfold"))
}

/** A part of what is asked, folded until it is pressed. [hint] says what is in it. [exact] text is drawn letter for letter. */
internal data class PiApprovalPart(val title: String, val hint: String, val text: String, val exact: Boolean = false, val open: Boolean = false)

/**
 * A long approval that takes less than a screen (openspec short-handoff-card): what he gets, the answers, and everything
 * else in parts that unfold in place below them, so that the answers never move. [answers] draws the buttons, or what became of it.
 * The tint of an open part reaches [PiSpacing.inline] further than the words, so the card around it leaves that much less.
 */
@Composable
internal fun ColumnScope.PiFoldingApproval(name: String, place: String, summary: String, note: String, parts: List<PiApprovalPart>, answers: @Composable ColumnScope.() -> Unit) {
    val palette = PiTheme.palette; val ink = MaterialTheme.colorScheme.onSurface
    Column(Modifier.padding(horizontal = PiSpacing.inline), verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
        Column {
            Text(name, Modifier.semantics { heading() }, style = PiType.sectionTitle, color = ink)
            if (place.isNotBlank()) Text(place, style = PiType.caption, color = palette.muted)
        }
        if (summary.isNotBlank()) Text(summary, Modifier.testTag("approval-summary"), style = PiType.prose, color = ink)
        if (note.isNotBlank()) Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            Icon(PiIcons.Info, null, Modifier.padding(top = PiSpacing.tiny).size(16.dp), tint = palette.muted)
            Text(note, style = PiType.caption, color = palette.muted)
        }
        answers()
    }
    PiDivider(Modifier.padding(top = PiSpacing.small))
    Column { for (part in parts) PartOf(part) }
}

@Composable
internal fun PartOf(part: PiApprovalPart) {
    val palette = PiTheme.palette
    var open by rememberSaveable(part.title, part.text.hashCode()) { mutableStateOf(part.open) }
    val state = if (open) tr("已展开", "Expanded") else tr("已收起", "Collapsed")
    Column(Modifier.fillMaxWidth().clip(PiShapes.cardInner).then(if (open) Modifier.background(palette.accent.copy(alpha = 0.10f)) else Modifier)) {
        Row(
            Modifier.fillMaxWidth().piClickable(role = Role.Button, haptic = PiHaptic.Tick) { open = !open }.semantics { stateDescription = state }
                .heightIn(min = 52.dp).padding(horizontal = PiSpacing.inline, vertical = PiSpacing.gutter).testTag("approval-part:" + part.title),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner),
        ) {
            Column(Modifier.weight(1f)) {
                Text(part.title, style = PiType.body.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                if (!open && part.hint.isNotBlank()) Text(part.hint, style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(if (open) PiIcons.ExpandLess else PiIcons.ExpandMore, null, Modifier.size(18.dp), tint = palette.muted)
        }
        if (open) Box(Modifier.fillMaxWidth().padding(start = PiSpacing.inline, end = PiSpacing.inline, bottom = PiSpacing.cardPadding).testTag("approval-text:" + part.title)) {
            SelectionContainer {
                if (part.exact) Text(part.text, style = PiType.mono, color = MaterialTheme.colorScheme.onSurface)
                else CompositionLocalProvider(LocalPiPicturesStay provides true) { PiMarkdownText(part.text) }
            }
        }
    }
}

/** The two answers, and apart from them, so that it is not pressed by mistake, one that lasts. */
@Composable
internal fun PiApprovalButtons(approve: String, refuse: String, enabled: Boolean, onApprove: () -> Unit, onRefuse: () -> Unit, lasting: String? = null, onLasting: () -> Unit = {}, tag: String = "agent", /** Of the button that does it: for what cannot be undone. */ tone: Color? = null, tall: Boolean = false, refusable: Boolean = enabled) {
    val quiet = if (PiTheme.isDark) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer
    Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline), modifier = Modifier.padding(top = if (tall) 0.dp else 2.dp)) {
        PiPrimaryButton(approve, onApprove, Modifier.weight(1f).testTag("$tag-approve"), enabled = enabled, tone = tone, tall = tall)
        PiSecondaryButton(refuse, onRefuse, Modifier.weight(1f).testTag("$tag-refuse"), enabled = refusable, tall = tall, containerColor = quiet)
    }
    if (lasting != null) PiSecondaryButton(lasting, onLasting, Modifier.fillMaxWidth().padding(top = if (tall) 0.dp else 4.dp).testTag("$tag-always"), enabled = enabled, tall = tall, containerColor = quiet)
}
