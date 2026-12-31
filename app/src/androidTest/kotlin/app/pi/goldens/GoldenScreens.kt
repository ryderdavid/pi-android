package app.pi.goldens

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.theme.PiUiScale
import java.io.File
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** The names in the book, for `tools/goldens.mjs`. */
@RunWith(AndroidJUnit4::class)
class GoldenNames {
    @Test fun names() = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "goldens.txt").writeText(book().joinToString("\n") { it.id })
}

/**
 * Takes the goldens (openspec golden-screens). Not one of the usual tests: `tools/goldens.mjs` starts it with `-e goldens <ids or areas>`.
 * Each golden has a window of its own: one that breaks does not hold up the others.
 */
@RunWith(Parameterized::class)
class GoldenScreens(private val id: String) {
    // What is read in the background comes back in turn on the main thread, as in the app. Otherwise it can arrive in the middle of drawing and is lost.
    @OptIn(ExperimentalTestApi::class) @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(StandardTestDispatcher())
    private val on = InstrumentationRegistry.getInstrumentation()
    private var scale = 100

    @Before fun ready() {
        scale = PiUiScale.scalePercent
        on.runOnMainSync { PiUiScale.setScalePercent(on.targetContext, PiUiScale.NATIVE_PERCENT) }
        // The figures of the crew are private, and this repository is not (D6).
        for (art in listOf("agent", "agent-crew")) File(on.targetContext.cacheDir, art).deleteRecursively()
        rule.runOnUiThread { @Suppress("DEPRECATION") rule.activity.window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE) }
    }
    @After fun back() = on.runOnMainSync { PracticeMac.leave(on.targetContext); PiUiScale.setScalePercent(on.targetContext, scale) }

    @Test fun take() {
        val golden = book().firstOrNull { it.id == id } ?: return
        val stage = Stage(rule); val told = File(stage.folder, "$id.failed").apply { parentFile!!.mkdirs(); delete() }
        try { stage.begin(); stage.take(golden) } catch (e: Throwable) {
            told.writeText("${e.javaClass.simpleName}: ${e.message?.lineSequence()?.firstOrNull()} at ${generateSequence(e) { it.cause }.last().stackTrace.firstOrNull { s -> s.className.startsWith("app.pi") }}")
            runCatching { on.uiAutomation.takeScreenshot().let { shot -> File(stage.folder, "$id.failed.png").outputStream().use { shot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } } }
            // What the app is busy with, for a screen that waits for something.
            File(stage.folder, "$id.threads.txt").writeText(Thread.getAllStackTraces().filter { (_, at) -> at.any { it.className.startsWith("app.pi") } }.entries.joinToString("\n\n") { (t, at) -> t.name + "\n  " + at.take(30).joinToString("\n  ") })
            throw e
        }
    }

    companion object {
        @JvmStatic @Parameterized.Parameters(name = "{0}") fun all(): List<String> {
            val wanted = InstrumentationRegistry.getArguments().getString("goldens")?.split(',').orEmpty()
            return book().map { it.id }.filter { id -> wanted.any { it == id || it == "all" || id.startsWith("$it/") } }.ifEmpty { listOf("none") }
        }
    }
}
