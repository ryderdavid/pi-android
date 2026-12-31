package app.pi.ui.genui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiCard
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiIcons
import app.pi.ui.components.StepLabelCenter
import app.pi.ui.components.stepLabel
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSecondaryButton
import app.pi.ui.components.PiTactile
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn

/** `R-Blocks`' steps: done in success, the active one in accent and bold, the rest muted. */
@Composable
internal fun GenStepsBlock(block: GenBlock.Steps, modifier: Modifier) {
    val palette = PiTheme.palette
    val done = block.items.count { it.state == GenBlock.Steps.State.Done }
    val total = block.items.size
    GenBlockCard(
        glyph = GenGlyphs.Steps,
        name = block.title ?: tr("步骤", "Steps"),
        meta = tr("$done / $total", "$done of $total"),
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            block.items.forEach { item ->
                val (icon, tint, label) = when (item.state) {
                    GenBlock.Steps.State.Done -> Triple(PiIcons.CheckCircle, palette.success, tr("已完成", "done"))
                    GenBlock.Steps.State.Active -> Triple(GenGlyphs.StepActive, palette.accent, tr("进行中", "in progress"))
                    GenBlock.Steps.State.Todo -> Triple(GenGlyphs.StepTodo, palette.muted, tr("未开始", "to do"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = tint,
                        modifier = Modifier.alignBy { it.measuredHeight / 2 }.size(GenGlyphSize),
                    )
                    Column(Modifier.weight(1f).alignBy(StepLabelCenter)) {
                        Text(
                            text = item.label,
                            modifier = Modifier.stepLabel(),
                            style = PiType.body.copy(
                                fontWeight = if (item.state == GenBlock.Steps.State.Active) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = if (item.state == GenBlock.Steps.State.Todo) palette.muted else palette.text,
                        )
                        item.detail?.let {
                            Text(text = it, style = PiType.caption, color = palette.muted)
                        }
                    }
                }
            }
        }
    }
}

/**
 * `C-Visuals`' choice. A tap selects; "Send" sends the chosen label(s), joined with
 * ", ", as an ordinary user message through [GenUiHost.reply], so the transcript stays
 * the record. Read-only when the host cannot reply; once sent, the options lock and
 * the chosen ones stay marked: the conversation tells it ([GenUiHost.answers]), also in a new row or after a restart.
 */
@Composable
internal fun GenChoiceBlock(block: GenBlock.Choice, modifier: Modifier) {
    if (block.yesNo) return GenYesNoBlock(block, modifier)
    val palette = PiTheme.palette
    val host = LocalGenUiHost.current
    val view = LocalView.current
    // Saved as "0,2": a plain string survives the row leaving and re-entering the list.
    var selectedKey by rememberSaveable(block) { mutableStateOf("") }
    var pressed by rememberSaveable(block) { mutableStateOf(false) }
    val said = host.answers?.get(block)
    val told = remember(block, said) { said?.let(block::pickedIn).orEmpty() }
    val sent = pressed || told.isNotEmpty()
    val selected: Set<Int> = told.ifEmpty { selectedKey.split(',').mapNotNull { it.toIntOrNull() }.toSet() }
    val interactive = host.canReply && !sent
    val pictures = block.options.any { it.image != null }

    fun toggle(index: Int) {
        val next = when {
            !block.multi -> setOf(index)
            index in selected -> selected - index
            else -> selected + index
        }
        selectedKey = next.sorted().joinToString(",")
    }

    val footer: (@Composable RowScope.() -> Unit)? = when {
        sent -> ({
            Icon(
                imageVector = PiIcons.Check,
                contentDescription = null,
                tint = palette.success,
                modifier = Modifier.size(GenGlyphSize),
            )
            GenFooterText(tr("已作为你的回复发送", "Sent as your reply"), Modifier.weight(1f))
        })
        interactive -> ({
            GenFooterText(tr("将作为你的回复发送", "Sends as your reply"), Modifier.weight(1f))
            PiPrimaryButton(
                label = tr("发送", "Send"),
                compact = true,
                enabled = selected.isNotEmpty(),
                onClick = {
                    val labels = block.options.filterIndexed { i, _ -> i in selected }.map { it.label }
                    if (labels.isNotEmpty() && host.canReply) {
                        pressed = true
                        host.reply(labels.joinToString(", "))
                    }
                },
            )
        })
        else -> null
    }

    GenBlockCard(
        glyph = GenGlyphs.Choice,
        name = block.title ?: tr("选择", "Choice"),
        meta = if (block.multi) tr("可多选", "pick any") else tr("选一项", "pick one"),
        modifier = modifier,
        footer = footer,
    ) {
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            block.options.forEachIndexed { index, option ->
                val isSelected = index in selected
                val onTap = {
                    PiTactile.tick(view)
                    toggle(index)
                }
                val selection = if (block.multi) {
                    Modifier.toggleable(
                        value = isSelected,
                        enabled = interactive,
                        role = Role.Checkbox,
                        onValueChange = { onTap() },
                    )
                } else {
                    Modifier.selectable(
                        selected = isSelected,
                        enabled = interactive,
                        role = Role.RadioButton,
                        onClick = onTap,
                    )
                }
                if (pictures) {
                    GenPictureOption(
                        option.label, option.detail, option.fact, option.image, isSelected,
                        Modifier.graphicsLayer { alpha = if (sent && !isSelected) GEN_LOCKED_ALPHA else 1f }.then(selection),
                    ) { if (block.multi) GenCheckMark(isSelected) else GenRadioMark(isSelected) }
                    return@forEachIndexed
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = GenTouchTarget)
                        .graphicsLayer { alpha = if (sent && !isSelected) GEN_LOCKED_ALPHA else 1f }
                        .clip(PiShapes.cardInner)
                        .background(if (isSelected) palette.selectedBg else palette.pageBg)
                        .border(
                            width = if (isSelected) PiSpacing.hairline else PiSpacing.hairlineThin,
                            color = if (isSelected) palette.accent else MaterialTheme.colorScheme.outlineVariant,
                            shape = PiShapes.cardInner,
                        )
                        .then(selection)
                        .padding(horizontal = PiSpacing.cardPadding, vertical = PiSpacing.inner),
                    horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (block.multi) GenCheckMark(isSelected) else GenRadioMark(isSelected)
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = option.label,
                            style = PiType.body.copy(fontWeight = FontWeight.Medium),
                            color = palette.text,
                        )
                        option.detail?.let {
                            Text(text = it, style = PiType.caption, color = palette.muted)
                        }
                        option.fact?.let { Text(text = it, style = PiType.chipLabel, color = palette.accent) }
                    }
                }
            }
        }
    }
}

/**
 * A yes or no question (openspec yes-no-card): the whole question and both answers side by side. One tap sends
 * the answer as the owner's message. Any reply locks the card, as the conversation tells it ([GenUiHost.answers]).
 */
@Composable
private fun GenYesNoBlock(block: GenBlock.Choice, modifier: Modifier) {
    val palette = PiTheme.palette
    val host = LocalGenUiHost.current
    var sent by rememberSaveable(block) { mutableStateOf<String?>(null) }
    val answers = host.answers
    val reply = answers?.get(block) ?: sent

    PiCard(
        modifier = modifier.fillMaxWidth(),
        depth = PiDepth.Card,
        shape = PiShapes.card,
        containerColor = palette.cardBg,
        borderWidth = PiSpacing.hairlineThin,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(PiSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(PiSpacing.inner),
        ) {
            block.title?.let {
                Text(text = it, style = PiType.body.copy(fontWeight = FontWeight.SemiBold), color = palette.text)
            }
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = GenTouchTarget),
                horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (reply != null) {
                    val picked = block.options.firstOrNull { it.label.equals(reply.trim().trimEnd('.', '!', '。', '！'), ignoreCase = true) }?.label
                    Icon(
                        imageVector = PiIcons.Check,
                        contentDescription = null,
                        tint = palette.success,
                        modifier = Modifier.size(GenGlyphSize),
                    )
                    GenFooterText(
                        if (picked != null) tr("你的回答：$picked", "You answered: $picked") else tr("已在对话中回复", "Answered in the chat"),
                        Modifier.weight(1f),
                    )
                } else {
                    val enabled = host.canReply && answers != null
                    fun send(label: String) {
                        if (sent != null || !host.canReply) return
                        sent = label
                        host.reply(label)
                    }
                    val (yes, no) = block.options.map { it.label }
                    PiPrimaryButton(label = yes, onClick = { send(yes) }, modifier = Modifier.weight(1f), enabled = enabled)
                    PiSecondaryButton(label = no, onClick = { send(no) }, modifier = Modifier.weight(1f), enabled = enabled)
                }
            }
        }
    }
}

/** `.rad`: an 18dp ring, 1.5dp `dim`; selected, a 5dp accent ring. */
@Composable
internal fun GenRadioMark(selected: Boolean) {
    val palette = PiTheme.palette
    Box(
        Modifier
            .size(GenMarkSize)
            .border(
                width = if (selected) 5.dp else 1.5.dp,
                color = if (selected) palette.accent else palette.dim,
                shape = CircleShape,
            ),
    )
}

/** The multi-select twin of [GenRadioMark]: a tag-radius square that fills with the accent. */
@Composable
internal fun GenCheckMark(selected: Boolean) {
    val palette = PiTheme.palette
    Box(
        modifier = Modifier
            .size(GenMarkSize)
            .clip(PiShapes.tag)
            .background(if (selected) palette.accent else palette.pageBg)
            .border(
                width = 1.5.dp,
                color = if (selected) palette.accent else palette.dim,
                shape = PiShapes.tag,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = PiIcons.Check,
                contentDescription = null,
                tint = palette.contrastOn(palette.accent),
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

private const val GEN_LOCKED_ALPHA = 0.5f
private val GenMarkSize = 18.dp
