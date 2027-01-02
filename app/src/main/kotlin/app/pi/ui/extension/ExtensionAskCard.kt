package app.pi.ui.extension

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiApprovalButtons
import app.pi.ui.components.PiApprovalText
import app.pi.ui.components.PiCard
import app.pi.ui.components.PiRequestCard
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/**
 * A permission as a card in the conversation, like the assistant's (openspec assistant-fixes-himself D14). Only where there
 * is no conversation to put it in, [ExtensionDialogHost] still asks over the page.
 */
internal object ExtensionAsks {
    /** A conversation is on screen that draws them. */
    var inConversation by mutableStateOf(false)

    /** A menu or a field stays what it was. */
    fun shows(dialog: ExtensionDialog): Boolean = dialog.method == ExtensionDialogMethod.Confirm
}

@Composable
internal fun ExtensionAskCard(dialog: ExtensionDialog, backlog: Int, modifier: Modifier = Modifier, onAnswer: (String, ExtensionAnswer) -> Unit) {
    // A second press on the way out answers nothing.
    var answered by remember(dialog.id) { mutableStateOf(false) }
    fun give(yes: Boolean, left: List<String> = emptyList()) {
        if (answered) return
        answered = true
        onAnswer(dialog.id, ExtensionAnswer.Confirmed(yes, left))
    }
    PiCard(modifier.fillMaxWidth().testTag("ask-card")) {
        val request = dialog.request
        if (request != null) PiRequestCard(dialog.id, chromeText(dialog.title), request, "pending", !answered, Modifier.fillMaxWidth().padding(horizontal = PiSpacing.gutter).padding(top = PiSpacing.pageHorizontal), tag = "ask") { yes, left -> give(yes, left) }
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (request == null) {
                PiApprovalText(chromeText(dialog.title), emptyList(), chromeText(dialog.message.orEmpty()), code = false, foldAfter = 14)
                PiApprovalButtons(tr("批准", "Approve"), tr("拒绝", "Refuse"), !answered, { give(true) }, { give(false) }, tag = "ask")
            }
            val more = listOfNotNull(dialog.remainingSeconds()?.let { tr("$it 秒后自动拒绝", "Counts as no in $it s") }, backlog.takeIf { it > 0 }?.let { tr("之后还有 $it 个问题", "$it more after this") })
            if (more.isNotEmpty()) Text(more.joinToString(" · "), style = PiType.caption, color = PiTheme.palette.muted)
        }
    }
}
