package app.pi.studio.feed

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.studio.agent.AgentStore
import app.pi.ui.theme.PiTheme
import java.io.File
import java.time.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The feed's page (openspec add-feed). Pictures for the eye go to the app's cache, folder `feed`. */
@RunWith(AndroidJUnit4::class)
class FeedPageTest {
    @get:Rule val rule = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun ago(minutes: Long) = Instant.now().minusSeconds(minutes * 60).toString()
    private val interests = listOf(
        FeedInterest("i1", "Deep-sky astrophotography", "From your notes on imaging gear", true), FeedInterest("i2", "PixInsight", "From your storage map note", true),
        FeedInterest("i3", "Android development", "From your work on pi-android", true), FeedInterest("i4", "Obsidian", "A guess", false),
    )
    private val full = FeedState(
        confirmed = true, brief = "What I’m interested in or working on. Clear and direct, quick to skim, no clickbait.", interests = interests, filled = ago(5), next = Instant.now().plusSeconds(7200).toString(),
        items = listOf(
            FeedItem("n1", "read", "Compose 1.14.0-alpha03 adds blur and backdrop extensions and 2D particles", "The last Compose updates of 2026 also bring Material3 1.6.0-alpha03.", "You draw glass controls in Pi Android", "https://jetc.dev/issues/344", added = ago(5)),
            FeedItem("w1", "idea", "Your telescope has passed about 15% less light since August", "Stars got dimmer in every filter at once, which would fit dust. I can plot it by filter and night. I stop before suggesting any cleaning.", "Found while comparing your images.", added = ago(42)),
            FeedItem("u1", "update", "Build 114: your check is missing", "Still to try: The feed opens; The dot goes away.", "The checklist is in the chat that released it.", key = "signoff:abc", added = ago(180)),
            FeedItem("n2", "read", "PixInsight 1.9.6 build 1727 adds LocalContrastTransformation", "A new local contrast process, and libraries that keep icons, images and documents in one file.", null, "https://pixinsight.net/dev/", state = "saved", added = ago(300), interest = "PixInsight"),
            FeedItem("w2", "idea", "Barnacles could read your city without asking", "He asks every time.", added = ago(1500), state = "doing"),
        ),
    )
    @After fun clean() { context.getSharedPreferences("pi_studio_feed.v1", 0).edit().clear().commit(); FeedStore.showForTest(null); AgentStore.resetForTest(null) }

    private var opened = ""
    private var dark by mutableStateOf(false)
    private var sheet by mutableStateOf(false)
    private fun show(state: FeedState?) {
        FeedStore.showForTest(state)
        rule.setContent {
            PiTheme(dark = dark) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("page")) {
                    FeedPage(24.dp, onOpenAgent = { opened = "agent" }, open = { id -> if (id == "abc") ({ opened = id }) else null }, onScrolled = {}, onTune = { sheet = true })
                }
                if (sheet) FeedFollowsSheet(full) { sheet = false }
            }
        }
    }
    private fun shot(name: String, tag: String = "page") {
        rule.waitForIdle()
        val file = File(context.cacheDir, "feed/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { rule.onNodeWithTag(tag).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun theStreamAndWhatCanBeDone() {
        show(full)
        shot("stream-light")
        rule.onNodeWithTag("feed-list").performScrollToNode(hasTestTag("feed-item-u1"))
        rule.onNodeWithText("Open the chat").performClick()
        assertEquals("abc", opened)
        rule.onNodeWithTag("feed-list").performScrollToNode(hasTestTag("feed-item-w2"))
        shot("stream-light-end")
        rule.onNodeWithTag("feed-list").performScrollToNode(hasTestTag("feed-filter-All"))
        rule.onNodeWithTag("feed-filter-Saved").performClick()
        rule.onNodeWithTag("feed-item-n2").assertIsDisplayed()
        rule.onNodeWithTag("feed-item-n1").assertDoesNotExist()
        rule.onNodeWithTag("feed-filter-ForYou").performClick()
        rule.onNodeWithTag("feed-item-w1").assertIsDisplayed()
        dark = true
        shot("for-you-dark")
        assertTrue("on screen is seen", FeedStore.seen > 0)
    }
    @Test fun dismissedLeavesAndComesBack() {
        show(full.copy(items = full.items.take(1)))
        rule.onNodeWithTag("feed-undo").assertDoesNotExist()
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Not for me")).performClick()
        rule.onNodeWithTag("feed-item-n1").assertDoesNotExist()
        shot("undo")
        rule.onNodeWithText("Undo").performClick()
        rule.onNodeWithTag("feed-item-n1").assertIsDisplayed()
        rule.onNodeWithTag("feed-undo").assertDoesNotExist()
    }
    @Test fun theFirstDayAndWhatItFollows() {
        show(FeedState(working = "propose"))
        rule.onNodeWithTag("feed-fill").assertIsNotEnabled()
        shot("first-looking")
        rule.runOnIdle { FeedStore.showForTest(FeedState(interests = interests)) }
        shot("first")
        rule.runOnIdle { sheet = true }
        rule.waitForIdle()
        Thread.sleep(600)
        shot("follows", "feed-follows")
    }
    @Test fun theDotInTheTopBar() {
        rule.setContent { PiTheme(dark = false) { Box(Modifier.background(MaterialTheme.colorScheme.background).testTag("page")) { app.pi.ui.PiSeg(listOf("Sessions", "Feed", "Tree"), 0, {}, dotIndices = setOf(1)) } } }
        rule.onNode(androidx.compose.ui.test.hasContentDescription("New")).assertIsDisplayed()
        shot("dot")
    }
    @Test fun withoutTheMac() {
        show(null)
        shot("waits")
    }
}
