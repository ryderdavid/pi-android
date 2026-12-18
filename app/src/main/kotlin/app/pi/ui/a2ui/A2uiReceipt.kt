package app.pi.ui.a2ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.i18n.tr
import app.pi.protocol.HookMessage
import app.pi.protocol.a2ui.A2uiActions
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiTactile
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/**
 * The `a2ui.action` receipt (D6), drawn natively from the `custom_message` entry itself:
 * one line in the owner's lane with what was answered, and Change while the answer can
 * still be replaced. A replaced receipt stays, struck through, so history reads true.
 */
@Composable
fun A2uiReceiptRow(item: HookMessage, modifier: Modifier = Modifier) {
    val receipt = remember(item.key, item.details) { A2uiActions.receipt(item.key, item.details) }
    val palette = PiTheme.palette
    val handle = LocalA2uiStore.current
    val store = remember(handle) { handle?.invoke() }
    val view = store?.view?.collectAsStateWithLifecycle()?.value
    val text = receipt?.summary ?: item.markdown.removePrefix("A2UI action: ").take(A2uiActions.MAX_SUMMARY)
    val replaced = receipt != null && view != null && receipt.id in view.receipts.superseded
    val changeable = receipt != null && store != null && view != null && view.canChange(store, receipt) &&
        store.changing[receipt.surfaceId] == null
    val connected = store?.connected?.collectAsStateWithLifecycle()?.value == true
    val viewRef = LocalView.current
    val description = if (replaced) tr("已替换的回答：$text", "Replaced answer: $text") else tr("你的回答：$text", "Your answer: $text")
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = PiSpacing.tiny),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (changeable && connected) {
            PiTextAction(
                label = tr("修改", "Change"),
                onClick = {
                    PiTactile.tick(viewRef)
                    store?.reopen(receipt!!)
                },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
        Row(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(PiShapes.chip)
                .background(if (replaced) palette.pageBg else palette.userMessageBg)
                .padding(horizontal = 14.dp, vertical = PiSpacing.inline)
                .semantics(mergeDescendants = true) { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = if (replaced) PiIcons.Replay else PiIcons.Check,
                contentDescription = null,
                tint = if (replaced) palette.dim else palette.success,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = text,
                style = PiType.body.copy(textDecoration = if (replaced) TextDecoration.LineThrough else null),
                color = if (replaced) palette.dim else palette.userMessageText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (replaced) Text(tr("已替换", "Replaced"), style = PiType.caption, color = palette.dim)
        }
    }
}
