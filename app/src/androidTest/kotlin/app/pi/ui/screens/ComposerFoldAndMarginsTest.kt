package app.pi.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pi.protocol.AssistantText
import app.pi.protocol.UserMessage
import app.pi.ui.blocks.AssistantTextBlock
import app.pi.ui.blocks.UserMessageBlock
import app.pi.ui.models.ModelPill
import app.pi.ui.theme.ChatTextMargins
import app.pi.ui.theme.LocalChatTextMarginDp
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** On-device verification for openspec chat-composer-fold-and-margins (tasks 1.2, 2.3, 3.2). */
@RunWith(AndroidJUnit4::class)
class ComposerFoldAndMarginsTest {
    @get:Rule val rule = createComposeRule()

    @Test fun foldedComposerIsCompactSingleRowAndReExpandsOnTapWithLiveStop() {
        var folded by mutableStateOf(false)
        var streaming by mutableStateOf(false)
        var stops = 0
        val draft = "Draft preview survives folding"

        rule.setContent {
            PiTheme(dark = false) {
                Composer(
                    draft = draft,
                    onDraftChange = {},
                    thinkingLevel = "off",
                    streaming = streaming,
                    canFollowUp = false,
                    canSteer = false,
                    model = ModelPill("gemini-4-neon", "gemini-4-neon", "anthropic"),
                    onOpenModel = {},
                    onCycleModel = {},
                    onCycleThinking = {},
                    onPickThinking = {},
                    onOpenPalette = {},
                    onOpenBash = {},
                    onOpenBashExcluded = {},
                    onOpenMention = {},
                    onPickAttachment = {},
                    contextUsage = null,
                    onOpenContext = {},
                    canClear = true,
                    onClear = {},
                    onSteer = {},
                    onFollowUp = {},
                    onSend = {},
                    onStop = { stops++ },
                    folded = folded,
                    stagedAttachmentCount = 2,
                    onExpand = { folded = false },
                )
            }
        }

        val expandedBounds = rule.onNodeWithTag("composer-expanded").assertIsDisplayed().getUnclippedBoundsInRoot()
        val expandedHeight = expandedBounds.bottom - expandedBounds.top

        // Fold down to single row; verify significantly shorter and preserves draft preview + attachment badge.
        folded = true
        streaming = true
        rule.waitForIdle()
        val foldedBounds = rule.onNodeWithTag("composer-folded-bar").assertIsDisplayed().getUnclippedBoundsInRoot()
        val foldedHeight = foldedBounds.bottom - foldedBounds.top
        assertTrue(
            "Folded height ($foldedHeight) should be much shorter than expanded ($expandedHeight)",
            foldedHeight < expandedHeight - 40.dp && foldedHeight <= 68.dp,
        )
        rule.onNodeWithText(draft).assertIsDisplayed()
        rule.onNodeWithText("2").assertIsDisplayed()

        // Live Stop button works while folded without forcing expansion.
        rule.onNodeWithContentDescription("Stop generating").performClick()
        rule.waitForIdle()
        assertEquals(1, stops)
        assertTrue(folded)

        // Tapping the folded bar re-expands the full composer and immediately focuses the input.
        rule.onNodeWithTag("composer-folded-bar").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("composer-expanded").assertIsDisplayed()
        rule.onNodeWithTag("composer-input").assertIsFocused()
    }

    @Test fun chatTextMarginInsetsAssistantProseWithoutMovingUserBubble() {
        var textMargin by mutableStateOf(ChatTextMargins.marginDpOf("14"))
        val userItem = UserMessage(key = "u1", ts = 0L, text = "Keep this bubble at 14 dp")
        val assistantItem = AssistantText(key = "a1", ts = 0L, text = "Adjust margins on assistant prose only.", streaming = false)

        rule.setContent {
            PiTheme(dark = false) {
                CompositionLocalProvider(LocalChatTextMarginDp provides textMargin) {
                    Column(Modifier.fillMaxWidth()) {
                        UserMessageBlock(
                            item = userItem,
                            modifier = Modifier
                                .padding(horizontal = PiSpacing.pageHorizontal)
                                .testTag("user-bubble-row"),
                        )
                        AssistantTextBlock(
                            item = assistantItem,
                            modifier = Modifier
                                .padding(horizontal = textMargin)
                                .testTag("assistant-prose-row"),
                        )
                    }
                }
            }
        }

        val defaultUser = rule.onNodeWithTag("user-bubble-row").getUnclippedBoundsInRoot()
        val defaultAssistant = rule.onNodeWithTag("assistant-prose-row").getUnclippedBoundsInRoot()
        assertEquals(defaultUser.left.value, defaultAssistant.left.value, 1.5f)
        assertEquals(defaultUser.right.value, defaultAssistant.right.value, 1.5f)

        textMargin = ChatTextMargins.marginDpOf("32")
        rule.waitForIdle()
        val wideUser = rule.onNodeWithTag("user-bubble-row").getUnclippedBoundsInRoot()
        val wideAssistant = rule.onNodeWithTag("assistant-prose-row").getUnclippedBoundsInRoot()
        // User bubble stays anchored at 14 dp.
        assertEquals(defaultUser.left.value, wideUser.left.value, 1.0f)
        assertEquals(defaultUser.right.value, wideUser.right.value, 1.0f)
        // Assistant prose insets by +18 dp on both sides (14 -> 32 dp).
        assertEquals(defaultAssistant.left.value + 18f, wideAssistant.left.value, 1.5f)
        assertEquals(defaultAssistant.right.value - 18f, wideAssistant.right.value, 1.5f)
    }
}
