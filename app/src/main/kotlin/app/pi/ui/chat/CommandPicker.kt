package app.pi.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.LocalPiSheetDismiss
import app.pi.ui.components.PiAutoFocus
import app.pi.ui.components.PiComposerField
import app.pi.ui.components.PiComposerSendButton
import app.pi.ui.components.PiComposerShell
import app.pi.ui.components.PiIconSquareButton
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/**
 * Every command, over the message box and up to the top of the screen, with the search above the keyboard
 * (openspec composer-slash-key). Opened by the `/` pill; typing a slash still lists commands above the box.
 */
@Composable
internal fun CommandPickerSheet(commands: List<PiSlashCommand>, onPick: (PiSlashCommand) -> Unit, onDismiss: () -> Unit) {
    PiSheet(onDismiss = onDismiss, fullHeight = true) {
        CommandPicker(commands, onPick, LocalPiSheetDismiss.current ?: onDismiss)
    }
}

@Composable
internal fun ColumnScope.CommandPicker(commands: List<PiSlashCommand>, onPick: (PiSlashCommand) -> Unit, onClose: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    val matches = remember(commands, query) { filterPalette(commands, query) }
    val closest = remember(commands, query) { closestCommand(commands, query) }
    val list = rememberLazyListState()
    // The list shows its headings too, one for each group up to the row.
    LaunchedEffect(matches, closest) {
        val at = matches.indexOfFirst { it === closest }
        list.scrollToItem(if (at <= 0) 0 else at + matches.take(at + 1).distinctBy { it.source }.size - 1)
    }
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomStart) {
        if (matches.isEmpty()) {
            Text(
                if (query.isBlank()) tr("没有可用命令", "No commands available") else tr("没有匹配「$query」的命令", "No commands matching \"$query\""),
                Modifier.padding(horizontal = PiSpacing.pageHorizontal, vertical = 14.dp), style = PiType.body, color = PiTheme.palette.muted,
            )
        } else {
            // Few matches stay by the search, where the thumb is.
            SlashCommandList(matches, onPick, Modifier.fillMaxWidth().testTag("command-list"), list, Arrangement.Bottom, closest)
        }
    }
    val hint = tr("搜索命令", "Search commands")
    val focus = remember { FocusRequester() }
    PiAutoFocus(focus)
    val take = { closest?.let(onPick); Unit }
    PiComposerShell(focused = focused, busy = false, modifier = Modifier.padding(start = PiSpacing.composerPageMargin, end = PiSpacing.composerPageMargin, top = 6.dp, bottom = 10.dp)) {
        PiComposerField(
            query, { query = it }, hint,
            Modifier.focusRequester(focus).testTag("command-search").semantics { contentDescription = hint },
            maxLines = 1, onFocus = { focused = it },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { take() }),
            leading = { PiIconSquareButton(PiIcons.Close, tr("关闭命令", "Close commands"), onClose, size = PiSpacing.composerSendSize) },
        ) {
            val label = closest?.let { tr("选择 ${it.invocation}", "Choose ${it.invocation}") } ?: tr("选择命令", "Choose a command")
            PiComposerSendButton(ready = closest != null, label = label, onSend = take, modifier = Modifier.testTag("command-take").semantics { contentDescription = label })
        }
    }
}
