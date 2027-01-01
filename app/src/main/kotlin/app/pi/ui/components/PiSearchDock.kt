package app.pi.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import app.pi.i18n.tr
import app.pi.ui.screens.CHAT_WIDEST
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/**
 * The search of a page, as the `dock` of its [PiFloatingPage]: where the other pages have their message box, and made of its
 * parts (openspec feed-search-bar, artifacts-search-bar). [below]: what the keyboard or the system's bar takes under the page.
 * The field has the tag [tag], the box "[tag]-box" and its cross "[tag]-clear".
 */
@Composable
internal fun PiSearchDock(words: String, onWords: (String) -> Unit, hint: String, below: Dp, tag: String) {
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    Box(
        Modifier.piDockBox().padding(horizontal = PiSpacing.composerPageMargin).padding(bottom = below + PiSpacing.composerBottomGap).fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        PiComposerShell(focused = focused, busy = false, modifier = Modifier.widthIn(max = CHAT_WIDEST).testTag("$tag-box")) {
            Box(Modifier.piComposerCrown(focused = focused)) {
                PiComposerField(
                    words, onWords, hint, Modifier.testTag(tag).semantics { contentDescription = hint }, maxLines = 1, onFocus = { focused = it },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    leading = { Box(Modifier.size(PiSpacing.composerSendSize), contentAlignment = Alignment.Center) { PiIcon(PiIcons.Search, size = PiIconSize.Tile, tint = PiTheme.palette.muted, contentDescription = null) } },
                ) {
                    if (words.isNotEmpty()) PiIconSquareButton(PiIcons.Close, tr("清空搜索", "Clear search"), { onWords("") }, Modifier.testTag("$tag-clear"), tint = PiTheme.palette.muted, size = PiSpacing.composerSendSize)
                }
            }
        }
    }
}
