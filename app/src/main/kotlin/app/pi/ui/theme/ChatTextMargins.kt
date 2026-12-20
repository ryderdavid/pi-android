package app.pi.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Horizontal reading margin for containerless assistant prose on the chat screen
 * (`app.appearance.chatTextMargin`, openspec chat-composer-fold-and-margins D3).
 *
 * Applies only to `AssistantText` rows; user message bubbles, the floating compose
 * bubble, and tool/activity cards remain fixed at [PiSpacing.pageHorizontal] (14 dp).
 */
object ChatTextMargins {
    const val SETTING_KEY: String = "app.appearance.chatTextMargin"
    const val DEFAULT_DP: Int = 14
    val STOPS_DP: List<Int> = listOf(8, 14, 20, 26, 32)

    fun marginDpIntOf(raw: String?): Int {
        val parsed = raw?.trim()?.toIntOrNull() ?: return DEFAULT_DP
        return if (parsed in STOPS_DP) parsed else DEFAULT_DP
    }

    fun marginDpOf(raw: String?): Dp = marginDpIntOf(raw).dp
}

/**
 * Active horizontal margin (per side) applied to assistant prose rows on the chat screen.
 * Rich blocks inside assistant prose subtract `2 * LocalChatTextMarginDp.current` when
 * deriving deterministic widths from `screenWidthDp` without `BoxWithConstraints`.
 */
val LocalChatTextMarginDp = compositionLocalOf<Dp> { PiSpacing.pageHorizontal }
