package app.pi.studio.jobs

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.theme.PiTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The states of the board `background-jobs`, drawn by the app (openspec jobs-card). */
@RunWith(AndroidJUnit4::class)
class JobsViewsTest {
    @get:Rule val rule = createComposeRule()
    private var dark by mutableStateOf(false); private var scale by mutableStateOf(1f)
    private fun show(content: @Composable ColumnScope.() -> Unit) {
        // A spinner never rests, and the test would wait for it.
        rule.mainClock.autoAdvance = false
        rule.setContent { CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) { PiTheme(dark = dark) {
            Column(Modifier.testTag("all").background(MaterialTheme.colorScheme.background).width(420.dp).padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) { content() }
        } } }
        rule.mainClock.advanceTimeBy(500)
    }
    private fun shoot(name: String) { for ((d, s) in listOf(false to 1f, true to 1f, false to 1.5f)) {
        dark = d; scale = s; rule.mainClock.advanceTimeBy(500)
        File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "jobs-$name-${if (d) "dark" else "light"}-$s.png").outputStream().use { rule.onNodeWithTag("all").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    } }
    private fun read(vararg l: String) = JobsRules.read(l.toList())!!

    @Test fun theLineInEveryState() {
        val opened = ArrayList<JobsPlace>()
        show {
            JobsCard(read("▸ Testing the offline list · 2:20", "   2/4 building the test app"), { opened += it })
            JobsCard(read("▸ Installing build 145 · 0:18", "   Performing Streamed Install", "✗ Merging the photo fix · failed (exit 1), 0:52", "✓ Reading the log · is done, 0:07"), { opened += it })
            JobsCard(read("✗ Preparing · failed (exit 1), 0:42"), { }); JobsCard(read("✓ Tests on both displays · is done, 3:07"), { })
        }
        shoot("line"); rule.onNodeWithText("Testing the offline list").performClick(); rule.mainClock.advanceTimeBy(100); assertEquals("Testing the offline list", (opened.single() as JobsPlace.One).title)
        // Only one of three has a line, and the others are behind the number.
        rule.onNodeWithText("Merging the photo fix").assertDoesNotExist(); rule.onNodeWithText("+2").performClick(); rule.mainClock.advanceTimeBy(100); assertEquals(JobsPlace.Recent, opened.last())
    }
    @Test fun theRecentOnesAndBack() {
        var place by mutableStateOf<JobsPlace?>(JobsPlace.Recent); val asked = ArrayList<String>()
        val jobs = listOf(JobInfo("j-1", "Merging", 0, 1, end = JobEnd(1, 52_000, "failed (exit 1)"), output = listOf("exit 1")), JobInfo("j-2", "Installing", 60_000, 700_000))
        show { JobsSheet(place, emptyList(), { name, id -> asked += "$name $id"; JobsAnswer(90_000, if (id == null) jobs else jobs.filter { it.id == id }) }) { place = null } }
        rule.mainClock.advanceTimeBy(1000); rule.onNodeWithText("Failed after 0:52").assertExists()
        rule.onNodeWithTag("recent-1", useUnmergedTree = true).performClick(); rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithTag("job-output").assertExists(); assertEquals(true, "jobsSeen j-1" in asked)
        rule.onNodeWithContentDescription("Back").performClick(); rule.mainClock.advanceTimeBy(1000); rule.onNodeWithTag("recent-0", useUnmergedTree = true).assertExists()
    }
    @Test fun theStepsTheOutputAndStop() {
        val steps = listOf(JobStep(1, 4, "Tests on the Mac", 0), JobStep(2, 4, "building the test app", 41_000)); var stopped = ""
        val job = JobInfo("j-1", "Testing the offline list", 0, 1_200_000, steps, (1..12).map { "line $it of what the job wrote" })
        show { JobPage(job.title, job, 140_000, null, { }) { stopped = it } }
        shoot("page"); rule.onNodeWithText("2 more steps").assertExists(); rule.onNodeWithText("0:41").assertExists(); rule.onNodeWithTag("job-stop").performClick(); rule.mainClock.advanceTimeBy(100); assertEquals("j-1", stopped)
    }
    @Test fun howItEnded() {
        val steps = listOf(JobStep(1, 4, "Tests on the Mac", 0), JobStep(2, 4, "building the test app", 41_000))
        show { JobPage("Testing", JobInfo("j-1", "Testing", 0, 1_200_000, steps, listOf("error: type mismatch"), JobEnd(1, 83_000, "failed (exit 1)")), 140_000, null, { }) { } }
        shoot("failed"); rule.onNodeWithText("Failed after 1:23").assertExists(); rule.onNodeWithTag("job-stop").assertDoesNotExist()
    }
}
