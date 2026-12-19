package app.pi.ui.a2ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.ui.theme.PiTheme
import org.json.JSONArray
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Renders every A2UI golden-gallery surface (openspec add-a2ui-chat-surfaces task 5.3) in light and
 * dark at the window's width, and saves PNGs to the app's external files for review. Run with the
 * display width set to 412 dp and again at 840 dp; `-e gallery yes` opts in.
 */
@RunWith(AndroidJUnit4::class)
class A2uiGalleryScreenshotTest {
    @get:Rule val rule = createComposeRule()

    @Test fun renderGallery() {
        val args = InstrumentationRegistry.getArguments()
        org.junit.Assume.assumeTrue(args.getString("gallery") == "yes")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val gallery = JSONArray(instrumentation.context.assets.open("a2ui-golden/gallery.json").bufferedReader().readText())
        val width = instrumentation.targetContext.resources.configuration.screenWidthDp
        val out = File(instrumentation.targetContext.getExternalFilesDir(null), "a2ui-gallery/$width").apply { mkdirs() }
        val current = mutableStateOf<Pair<String, Boolean>?>(null)
        rule.setContent {
            val (fence, dark) = current.value ?: return@setContent
            PiTheme(dark = dark) {
                Box(Modifier.fillMaxWidth().wrapContentHeight().background(MaterialTheme.colorScheme.background).padding(16.dp).testTag("surface")) {
                    A2uiStandaloneFence(body = fence, closed = true, modifier = Modifier, interactive = true)
                }
            }
        }
        val failures = mutableListOf<String>()
        for (i in 0 until gallery.length()) {
            val entry = gallery.getJSONObject(i)
            for (dark in listOf(false, true)) {
                current.value = entry.getString("fence") to dark
                rule.waitForIdle()
                Thread.sleep(150)
                rule.waitForIdle()
                runCatching {
                    val image = rule.onNodeWithTag("surface").captureToImage().asAndroidBitmap()
                    val name = "%02d-%s-%s.png".format(i + 1, entry.getString("name"), if (dark) "dark" else "light")
                    File(out, name).outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }.onFailure { failures += entry.getString("name") + ": " + it.message }
            }
        }
        check(failures.isEmpty()) { failures.joinToString("\n") }
    }
}
