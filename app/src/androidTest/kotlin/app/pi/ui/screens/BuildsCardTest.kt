package app.pi.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.studio.builds.BranchWhy
import app.pi.studio.builds.Build
import app.pi.studio.builds.BuildChat
import app.pi.studio.builds.BuildProject
import app.pi.studio.builds.BuildState
import app.pi.studio.builds.MissingBuild
import app.pi.studio.builds.ReadyWork
import app.pi.studio.builds.UnfinishedWork
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The Builds card on top of Sessions (openspec show-builds-in-line). Pictures go to files/builds. */
@RunWith(AndroidJUnit4::class)
class BuildsCardTest {
    @get:Rule val rule = createComposeRule()

    private fun build(id: String, state: BuildState, name: String, branch: String, vararg lacks: String, project: String = "pi-android", chat: Boolean = true, minutes: Int? = null, asked: Boolean = false) =
        Build(id, project, branch, state, name, if (chat) BuildChat("c-$id", "/s/2026_c-$id.jsonl", "repo:$project") else null,
            minutes?.let { System.currentTimeMillis() - it * 60_000L - 5_000 }, lacks.map { MissingBuild(it, false) }, asked)

    private val follow = build("1", BuildState.Building, "Following another copy", "follow-other-copy", minutes = 4)
    private val select = build("2", BuildState.Ready, "Block select and quotes", "block-select-and-quotes")
    private val crew = build("3", BuildState.Working, "Assistant crew: standing portraits", "assistant-crew")

    private var builds by mutableStateOf(emptyList<Build>())
    private var folded by mutableStateOf(false)
    private var asking by mutableStateOf(emptySet<String>())
    private val opened = mutableListOf<String>()
    private val asked = mutableListOf<String>()

    private fun show(line: List<Build>, dark: Boolean = false, width: Int = 412, fontScale: Float = 1f, fold: Boolean = false) {
        builds = line; folded = fold
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                PiTheme(dark = dark) {
                    Column(Modifier.width(width.dp).background(MaterialTheme.colorScheme.background).padding(vertical = 12.dp).testTag("page")) {
                        if (builds.isNotEmpty()) BuildsCard(builds, asking, folded, { folded = !folded }, { _, chat -> opened += chat.id }, { asked += it.id })
                    }
                }
            }
        }
    }
    /** openspec send-ready-builds, board builds-ready b. */
    private fun work(id: String, name: String, commits: Int = 0) = ReadyWork(id, "pi-android", name, commits, BuildChat("c-$id", "/s/2026_c-$id.jsonl", "repo:pi-android"))
    private val files = work("f", "Files for the assistant")
    private val quotes = work("q", "Block select and quotes")
    private val spaces = work("s", "Spaces show inline in the timeline", commits = 1)

    private fun showReady(line: List<Build>, dark: Boolean, width: Int = 412, fontScale: Float = 1f): MutableList<List<String>> {
        builds = line; folded = false
        val sent = mutableListOf<List<String>>()
        rule.setContent {
            var ticked by androidx.compose.runtime.remember { mutableStateOf(emptySet<String>()) }
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                PiTheme(dark = dark) {
                    Column(Modifier.width(width.dp).background(MaterialTheme.colorScheme.background).padding(vertical = 12.dp).testTag("page")) {
                        BuildsCard(builds, emptySet(), folded, { folded = !folded }, { _, chat -> opened += chat.id }, {}, listOf(files, quotes, spaces), ticked, asking,
                            { id -> ticked = if (id in ticked) ticked - id else ticked + id }, { sent += it })
                    }
                }
            }
        }
        return sent
    }

    @Test fun readyWorkIsTickedAndSentAsOne() {
        val sent = showReady(listOf(follow, select), dark = false)
        text("3, in no build yet").assertIsDisplayed()
        text("Still has to be merged · 1 commit").assertIsDisplayed()
        rule.onNodeWithTag(BuildTags.SEND).assertDoesNotExist()
        val ticks = rule.onAllNodesWithTag(BuildTags.TICK)
        ticks[0].performClick()
        text("Build this one").assertIsDisplayed(); text("With everything on main, after the 2 in line").assertIsDisplayed()
        ticks[1].performClick()
        text("With everything on main, after the 2 in line").assertIsDisplayed()
        picture("ready-light")
        rule.onNodeWithText("Build these 2").performClick()
        rule.runOnIdle { assertEquals(listOf(listOf("f", "q")), sent); assertEquals(emptyList<String>(), opened); asking = setOf("f", "q") }
        text("Sending…").assertIsDisplayed(); rule.onNodeWithTag(BuildTags.SEND).assertIsNotEnabled()
        text("Spaces show inline in the timeline").performClick()
        rule.runOnIdle { assertEquals(listOf("c-s"), opened) }

        // In line and taking in what is ahead: no warning. Its chat stops without it: the warning is there.
        val joined = build("4", BuildState.Working, "Files for the assistant, Block select and quotes", "release/both", "Following another copy").copy(merging = true)
        rule.runOnIdle { asking = emptySet(); builds = listOf(follow, select, joined) }
        text("Merging the builds ahead · release/both").assertIsDisplayed()
        rule.onNodeWithTag(BuildTags.LACKS, useUnmergedTree = true).assertDoesNotExist()
        picture("ready-merging")
        rule.runOnIdle { builds = listOf(follow, select, joined.copy(merging = false)) }
        rule.onNodeWithTag(BuildTags.LACKS, useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag(BuildTags.ASK).assertHasClickAction()
    }

    @Test fun readyWorkAloneAndFolded() {
        showReady(emptyList(), dark = true)
        rule.onAllNodesWithTag(BuildTags.TICK)[0].performClick()
        text("With everything on main, right away").assertIsDisplayed()
        picture("ready-alone")
        rule.onNodeWithTag(BuildTags.HEADER).performClick()
        rule.waitForIdle()
        text("3 ready").assertIsDisplayed()
        rule.runOnIdle { builds = listOf(follow) }
        rule.onNodeWithTag(BuildTags.MINI, useUnmergedTree = true).assertIsDisplayed()
        picture("ready-folded")
    }

    @Test fun readyWorkOnANarrowScreenWithLargeText() {
        showReady(listOf(follow), dark = false, width = 340, fontScale = 1.3f)
        rule.onAllNodesWithTag(BuildTags.TICK)[0].performClick(); rule.onAllNodesWithTag(BuildTags.TICK)[1].performClick()
        text("Build these 2").assertIsDisplayed()
        picture("ready-narrow")
    }

    /** openspec keep-builds-card. */
    private fun showIdle(dark: Boolean, width: Int = 412, fontScale: Float = 1f, work: List<UnfinishedWork>? = null) {
        folded = true
        val left = work ?: listOf(UnfinishedWork("One short, live card for coding session notices", 1, 2, BuildChat("c-l", "/s/2026_c-l.jsonl", "worktree:pi-android:live")), UnfinishedWork("feat/add-agent-chat", 0, 4, null))
        val known = listOf(BuildProject("pi-android", "121", System.currentTimeMillis() - 72 * 60_000L, left))
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                PiTheme(dark = dark) {
                    Column(Modifier.width(width.dp).background(MaterialTheme.colorScheme.background).padding(vertical = 12.dp).testTag("page")) {
                        BuildsCard(builds, emptySet(), folded, { folded = !folded }, { _, chat -> opened += chat.id }, {}, known = known)
                    }
                }
            }
        }
    }

    @Test fun withNothingInLineItSaysWhatWasBuiltAndWhatIsUnfinished() {
        showIdle(dark = false)
        text("Last build 121 · 1h ago").assertIsDisplayed(); text("2 unfinished").assertIsDisplayed()
        picture("idle-folded")
        rule.onNodeWithTag(BuildTags.HEADER).performClick()
        rule.waitForIdle()
        text("Last build 121 · 1h ago, nothing waiting").assertIsDisplayed()
        text("Not on main yet").assertIsDisplayed()
        text("1 commit · 2 files not committed").assertIsDisplayed(); text("4 files not committed").assertIsDisplayed()
        val left = rule.onAllNodesWithTag(BuildTags.LEFT, useUnmergedTree = true)
        left[1].assertHasNoClickAction()
        left[0].performClick()
        rule.runOnIdle { assertEquals(listOf("c-l"), opened) }
        picture("idle-open")
        // Something is building: it comes first, and what is unfinished stays below it.
        rule.runOnIdle { builds = listOf(follow) }
        text("Last build 121 · 1h ago, nothing waiting").assertDoesNotExist()
        assertTrue(text("Following another copy").getBoundsInRoot().top < text("Not on main yet").getBoundsInRoot().top)
        picture("idle-then-building")
    }

    /** openspec settle-finished-branches; the board is builds-reasons in pi-studio-extensions. */
    private val reasons = listOf(
        UnfinishedWork("Undo under a changed card", 3, 0, BuildChat("c-u", "/s/2026_c-u.jsonl", "repo:pi-android"), BranchWhy(BranchWhy.Kind.Free, "x", listOf("pse-6bo"))),
        UnfinishedWork("Pinned models are tiles above search", 2, 0, null, BranchWhy(BranchWhy.Kind.None, "", emptyList())),
        UnfinishedWork("Tightened ask_owner proposal", 4, 0, null, BranchWhy(BranchWhy.Kind.Owner, "Should questions that nobody answered for a day be dropped, or asked again when you open the app?", emptyList())),
        UnfinishedWork("Cards readable in the terminal", 1, 0, null, BranchWhy(BranchWhy.Kind.Waits, "the rollout", listOf("pse-a02.4"))),
        UnfinishedWork("Calmer text while an answer streams in very long conversations", 1, 0, null, BranchWhy(BranchWhy.Kind.Unfinished, "the measurement on the A35", emptyList())),
    )

    @Test fun eachBranchSaysWhyItIsNotOnMain() {
        showIdle(dark = false, work = reasons)
        text("2 to settle").assertIsDisplayed(); picture("reasons-folded")
        rule.onNodeWithTag(BuildTags.HEADER).performClick(); rule.waitForIdle()
        for (t in listOf("Can land now · pse-6bo is done", "No reason given · 2 commits", "Waits for pse-a02.4 · the rollout", "Unfinished: the measurement on the A35")) text(t).assertIsDisplayed()
        text("Waits for you: Should questions that nobody answered for a day be dropped, or asked again when you open the app?").assertIsDisplayed()
        picture("reasons-open")
        rule.onAllNodesWithTag(BuildTags.LEFT, useUnmergedTree = true)[0].performClick()
        rule.runOnIdle { assertEquals(listOf("c-u"), opened) }
    }

    @Test fun reasonsInDarkWithLargeText() {
        showIdle(dark = true, width = 340, fontScale = 1.3f, work = reasons)
        val page = rule.onNodeWithTag("page").getBoundsInRoot()
        assertTrue(rule.onNodeWithTag(BuildTags.SETTLE, useUnmergedTree = true).getBoundsInRoot().right < page.right)
        rule.onNodeWithTag(BuildTags.HEADER).performClick(); picture("reasons-narrow")
    }

    @Test fun idleOnANarrowScreenWithLargeText() {
        showIdle(dark = true, width = 340, fontScale = 1.3f)
        text("2 unfinished").assertIsDisplayed()
        val page = rule.onNodeWithTag("page").getBoundsInRoot()
        assertTrue(rule.onNodeWithTag(BuildTags.UNFINISHED, useUnmergedTree = true).getBoundsInRoot().right < page.right)
        picture("idle-narrow")
    }

    /** openspec find-finished-work: nobody could be told to build it, so it has no tick and can't be opened. */
    @Test fun readyWorkWithoutAChatGoesAlong() {
        rule.setContent {
            PiTheme(dark = false) {
                Column(Modifier.width(412.dp).background(MaterialTheme.colorScheme.background).padding(vertical = 12.dp).testTag("page")) {
                    BuildsCard(emptyList(), emptySet(), false, {}, { _, c -> opened += c.id }, {}, listOf(files, ReadyWork("n", "pi-android", "Crash on rotation", 0, null)))
                }
            }
        }
        text("2, in no build yet").assertIsDisplayed()
        rule.onAllNodesWithTag(BuildTags.TICK).assertCountEquals(1)
        text("On main, goes out with the next build").assertIsDisplayed()
        text("Crash on rotation").performClick()
        rule.runOnIdle { assertEquals(emptyList<String>(), opened) }
        picture("ready-no-chat")
    }

    private fun rows() = rule.onAllNodesWithTag(BuildTags.ROW, useUnmergedTree = true)
    private fun text(text: String) = rule.onNodeWithText(text, useUnmergedTree = true)

    @Test fun theFirstOneOutIsOnTopAndTheOthersAreNumbered() {
        show(listOf(follow, select, crew))
        rows().assertCountEquals(3)
        val tops = listOf("Following another copy", "Block select and quotes", "Assistant crew: standing portraits").map { text(it).assertIsDisplayed().getBoundsInRoot().top }
        assertEquals(tops.sorted(), tops)
        text("4 min").assertIsDisplayed()
        text("Building · follow-other-copy").assertIsDisplayed()
        text("Waiting to build · block-select-and-quotes").assertIsDisplayed()
        text("Still being worked on · assistant-crew").assertIsDisplayed()
        text("2").assertIsDisplayed()
        assertTrue(text("Contains the build ahead").getBoundsInRoot().top > tops[1])
        text("Contains both builds ahead").assertIsDisplayed()
        rule.onNodeWithText("Block select and quotes").performClick()
        rule.runOnIdle { assertEquals(listOf("c-2"), opened) }
        picture("light-open")
        // The last one went out: nothing is left of the card.
        rule.runOnIdle { builds = emptyList() }
        rule.onNodeWithTag(BuildTags.CARD).assertDoesNotExist()
    }

    @Test fun whatIsMissingIsNamedAndCanBeAskedFor() {
        val lacking = build("3", BuildState.Ready, "Assistant crew: standing portraits", "assistant-crew", "Following another copy")
        show(listOf(follow, lacking, select))
        text("Lacks Following another copy").assertIsDisplayed()
        rule.onNodeWithTag(BuildTags.WARNING, useUnmergedTree = true).assertDoesNotExist()
        picture("light-missing")
        rule.onNodeWithTag(BuildTags.ASK).assertHasClickAction().performClick()
        rule.runOnIdle { assertEquals(listOf("3"), asked); assertEquals("the row itself was not tapped", emptyList<String>(), opened); asking = setOf("3") }
        text("Asking…").assertIsDisplayed()
        rule.onNodeWithTag(BuildTags.ASK).assertIsNotEnabled()
        rule.runOnIdle { asking = emptySet(); builds = listOf(follow, lacking.copy(asked = true), select) }
        text("Asked").assertIsDisplayed()
        rule.onNodeWithTag(BuildTags.ASK).assertIsNotEnabled()
        rule.onNodeWithTag(BuildTags.HEADER).performClick()
        rule.waitForIdle()
        rows().assertCountEquals(0)
        text("1 lacks a build").assertIsDisplayed()
        rule.onNodeWithTag(BuildTags.MINI, useUnmergedTree = true).assertIsDisplayed()
        val card = rule.onNodeWithTag(BuildTags.CARD, useUnmergedTree = true).getBoundsInRoot()
        assertEquals("only the header is left", 48f, (card.bottom - card.top).value, 0.6f)
        picture("light-folded")
    }

    @Test fun twoProjectsAndOneOutsideAChat() {
        val terminal = build("9", BuildState.Building, "main", "main", project = "VoiceBar", chat = false, minutes = 1)
        show(listOf(follow, select, terminal), dark = true)
        text("pi-android").assertIsDisplayed(); text("VoiceBar").assertIsDisplayed()
        text("Started outside a chat").assertIsDisplayed()
        rows()[2].assertHasNoClickAction()
        text("main").performClick()
        rule.runOnIdle { assertEquals(emptyList<String>(), opened) }
        picture("dark-two")
        rule.onNodeWithTag(BuildTags.HEADER).performClick()
        rule.waitForIdle()
        rule.onAllNodesWithTag(BuildTags.MINI, useUnmergedTree = true).assertCountEquals(2)
        picture("dark-two-folded")
    }

    /** A narrow phone with large text still shows the warning. */
    @Test fun foldedOnANarrowScreenWithLargeText() {
        val lacking = select.copy(lacks = listOf(MissingBuild("Following another copy", false)))
        show(listOf(follow, lacking, crew.copy(lacks = listOf(MissingBuild("Following another copy", true)))), width = 340, fontScale = 1.3f, fold = true)
        text("2 lack a build").assertIsDisplayed()
        val page = rule.onNodeWithTag("page").getBoundsInRoot()
        assertTrue(rule.onNodeWithTag(BuildTags.WARNING, useUnmergedTree = true).getBoundsInRoot().right < page.right)
        picture("narrow-folded")
        rule.onNodeWithTag(BuildTags.HEADER).performClick()
        picture("narrow-open")
    }

    private fun picture(name: String) {
        rule.waitForIdle()
        val dir = java.io.File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "builds").apply { mkdirs() }
        java.io.File(dir, "$name.png").outputStream().use { rule.onNodeWithTag("page").captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
