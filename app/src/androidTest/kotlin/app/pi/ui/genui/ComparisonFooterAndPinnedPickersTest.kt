package app.pi.ui.genui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.protocol.PiResponses
import app.pi.runtime.WorkspaceStore
import app.pi.studio.PinnedFoldersStore
import app.pi.studio.localFolderPinKey
import app.pi.ui.chat.ModelPickerSheet
import app.pi.ui.models.PinnedModelsStore
import app.pi.ui.screens.WorkspaceRootSheet
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** On-device UI verification for openspec pinned-picker-favorites. */
@RunWith(AndroidJUnit4::class)
class ComparisonFooterAndPinnedPickersTest {
    @get:Rule val rule = createComposeRule()

    @Test fun comparisonFooterGivesNoteFullWidthBelowRecommendationAndCitations() {
        val note = "rho is the closest all-in-one equivalent; the others cover individual dot behaviors."
        val block = GenBlock.Comparison(
            title = "Closest Pi packages to a ChatGPT dot",
            columns = listOf("@rhobot-dev/rho", "pi-coder-v2", "pi-heartbeat"),
            rows = listOf(
                GenBlock.Comparison.Row("Runs when Pi is closed", listOf("yes", "yes", "no")),
                GenBlock.Comparison.Row("Scope", listOf("Always-on operator", "Single extension", "Cron only")),
            ),
            recommended = 0,
            note = note,
            sources = listOf(3, 4, 5, 6),
        )

        rule.setContent {
            PiTheme(dark = false) {
                Box(Modifier.width(360.dp).padding(12.dp)) {
                    GenComparisonBlock(block = block, modifier = Modifier, expanded = false)
                }
            }
        }

        val recNode = rule.onNodeWithText("Recommended · @rhobot-dev/rho")
        val noteNode = rule.onNodeWithText(note)
        recNode.assertIsDisplayed()
        noteNode.assertIsDisplayed()
        rule.onNodeWithText("3").assertIsDisplayed()
        rule.onNodeWithText("6").assertIsDisplayed()

        val recBounds = recNode.getUnclippedBoundsInRoot()
        val noteBounds = noteNode.getUnclippedBoundsInRoot()
        val noteWidth = noteBounds.right - noteBounds.left
        assertTrue("Expected note to sit below recommendation row (recBottom=${recBounds.bottom}, noteTop=${noteBounds.top})",
            noteBounds.top >= recBounds.bottom)
        assertTrue("Expected full-width note (> 240dp on 360dp container), got $noteWidth",
            noteWidth > 240.dp)
    }

    @Test fun pinnedModelsAreTilesAboveSearchAndHoldingOneUnpinsIt() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        PinnedModelsStore.ensureLoaded(ctx)
        for (key in PinnedModelsStore.keys.toList()) {
            val parts = key.split("/", limit = 2)
            if (parts.size == 2) PinnedModelsStore.unpin(ctx, parts[0], parts[1])
            else PinnedModelsStore.unpin(ctx, null, key)
        }

        val models = listOf(
            fakeModel(id = "claude-sonnet-4", name = "Claude Sonnet 4", provider = "anthropic", rank = 1),
            fakeModel(id = "gpt-5", name = "GPT-5", provider = "openai", rank = 2),
        )
        var picks = 0

        rule.setContent {
            PiTheme(dark = false) {
                ModelPickerSheet(
                    models = models,
                    current = models.first(),
                    busy = false,
                    onPick = { _, _ -> picks++ },
                    onRefresh = {},
                    onDismiss = {},
                )
            }
        }

        val tiles = { rule.onAllNodesWithTag("pinned-tile") }
        tiles().assertCountEquals(0)
        rule.onAllNodesWithContentDescription("Pin")[1].performClick()
        rule.waitForIdle()
        assertEquals("Pinning a model must not select it", 0, picks)
        tiles().assertCountEquals(1)[0].assertIsDisplayed()
        val search = rule.onNode(hasSetTextAction())
        assertTrue("The tiles stand above search", tiles()[0].getUnclippedBoundsInRoot().bottom <= search.getUnclippedBoundsInRoot().top)

        // Search covers the tiles; the field keeps the keyboard, also when nothing matches.
        search.performClick()
        search.performTextInput("zzz")
        rule.waitForIdle()
        tiles().assertCountEquals(0)
        rule.onNode(hasSetTextAction()).assertIsFocused()
        rule.onNode(hasSetTextAction()).performTextClearance()
        rule.waitForIdle()
        tiles().assertCountEquals(0)
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        rule.waitUntil(5_000) { tiles().fetchSemanticsNodes().size == 1 }
        tiles().assertCountEquals(1)[0].assertIsDisplayed()

        tiles()[0].performTouchInput { longClick() }
        rule.waitForIdle()
        assertEquals("Holding a tile must not select it", 0, picks)
        rule.onNodeWithText("Unpin").performClick()
        rule.waitForIdle()
        tiles().assertCountEquals(0)
        rule.onAllNodesWithText("GPT-5").assertCountEquals(1)
        assertEquals(0, picks)
    }

    @Test fun folderPickerPinToggleShowsAndRemovesPinnedSectionWithoutSwitching() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        PinnedFoldersStore.ensureLoaded(ctx)
        for (key in PinnedFoldersStore.keys.toList()) {
            PinnedFoldersStore.unpin(ctx, key)
        }

        val entries = listOf(
            WorkspaceStore.Entry(
                name = "default",
                host = java.io.File("/tmp/default"),
                guestPath = "/root/workspaces/default",
                isCurrent = true,
                label = "Default",
            ),
            WorkspaceStore.Entry(
                name = "alpha",
                host = java.io.File("/tmp/alpha"),
                guestPath = "/root/workspaces/alpha",
                isCurrent = false,
                label = "Alpha Repo",
            ),
            WorkspaceStore.Entry(
                name = "beta",
                host = java.io.File("/tmp/beta"),
                guestPath = "/root/workspaces/beta",
                isCurrent = false,
                label = "Beta Repo",
            ),
        )
        var picked = 0

        rule.setContent {
            PiTheme(dark = false) {
                WorkspaceRootSheet(
                    entries = entries,
                    trust = emptyMap(),
                    onClose = {},
                    onPick = { picked++ },
                    onNew = {},
                    onPickExternal = {},
                    onMenu = {},
                )
            }
        }

        rule.onAllNodesWithText("Pinned").assertCountEquals(0)
        // Index 0 = current (Default), 1 = Alpha Repo, 2 = Beta Repo
        rule.onAllNodesWithContentDescription("Pin")[2].performClick()
        rule.waitForIdle()

        assertEquals("Pinning a folder must not switch to it", 0, picked)
        assertTrue(PinnedFoldersStore.isPinned(localFolderPinKey("beta")))
        rule.onNodeWithText("Pinned").assertIsDisplayed()
        rule.onAllNodesWithText("Beta Repo").assertCountEquals(2)

        rule.onAllNodesWithContentDescription("Unpin")[0].performClick()
        rule.waitForIdle()

        rule.onAllNodesWithText("Pinned").assertCountEquals(0)
        rule.onAllNodesWithText("Beta Repo").assertCountEquals(1)
    }

    private fun fakeModel(id: String, name: String, provider: String, rank: Int) = PiResponses.ModelInfo(
        id = id,
        name = name,
        provider = provider,
        api = null,
        baseUrl = null,
        reasoning = true,
        acceptsImages = true,
        contextWindow = 200_000L,
        maxTokens = 8_192L,
        inputCost = null,
        outputCost = null,
        cacheReadCost = null,
        cacheWriteCost = null,
        rank = rank,
    )
}
