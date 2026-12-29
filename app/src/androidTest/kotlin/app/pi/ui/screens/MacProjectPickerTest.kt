package app.pi.ui.screens

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.remote.StudioApi
import app.pi.remote.Workspace
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.PiThemeStudio
import app.pi.ui.theme.PiTypographyProfile
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MacProjectPickerTest {
    @get:Rule val rule = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val root = "/Users/ryder/Code"
    private val src = "pi-android/app/src"
    private val folders = mutableMapOf(
        "" to listOf("pi-android"), "pi-android" to listOf("app"), "pi-android/app" to listOf("src"),
        src to listOf("androidTest", "main", "test"), "$src/main" to listOf("kotlin", "res"),
    )
    @Volatile private var picked: Workspace? = null
    @Volatile private var dismissed = false

    private fun show() {
        rule.setContent {
            val palette = PiThemeStudio.synthesize(PiThemeStudio.allLightCanvases.first { it.id == "solarized-light" }, 230.0)
            PiTheme(false, palette, PiTypographyProfile.Default.copy(proseFont = "system", codeFont = "geist_mono")) {
                MacProjectPicker(read = { expected, path, name ->
                    check(expected == root || (expected == null && path.isEmpty()))
                    val target = if (name == null) path else {
                        folders[path] = folders[path].orEmpty() + name
                        listOf(path, name).filter(String::isNotEmpty).joinToString("/")
                    }
                    StudioApi.FolderLevel(root, target, true, folders[target].orEmpty().map { child ->
                        StudioApi.MacFolder(child, folders["$target/$child".trimStart('/')].orEmpty().size)
                    })
                }, select = { expected, path ->
                    check(expected == root)
                    val project = Workspace("repo:$path", path, "$root/$path")
                    StudioApi.FolderSelection(project, listOf(project))
                }, onDismiss = { dismissed = true }) { selected, entries ->
                    check(selected in entries)
                    picked = selected
                }
            }
        }
        waitFor("folder-row:pi-android")
        rule.onNodeWithTag("folder-use").assertIsNotEnabled()
    }

    private fun waitFor(tag: String) = rule.waitUntil(5000) {
        rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
    private fun enter(name: String) {
        waitFor("folder-row:$name")
        rule.onNodeWithTag("folder-row:$name").performClick()
        waitFor("folder-crumb:$name")
        assertNull(picked)
    }
    private fun openSrc() { show(); enter("pi-android"); enter("app"); enter("src") }
    private fun back() {
        rule.waitForIdle()
        instrumentation.uiAutomation.executeShellCommand("input keyevent BACK").close()
    }
    private fun shot(name: String) {
        // The window manager composites dialogs and the keyboard after Compose is idle.
        rule.waitForIdle()
        instrumentation.uiAutomation.waitForIdle(250, 3000)
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        File(instrumentation.targetContext.filesDir, "picker-$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun useTheExactFolderAfterBackAndBreadcrumb() {
        openSrc()
        shot("src")
        enter("main")
        back()
        waitFor("folder-row:main")
        assertFalse(dismissed)
        rule.onNodeWithTag("folder-crumb:app").performClick()
        enter("src")
        rule.onNodeWithTag("folder-use").performClick()
        rule.waitUntil(5000) { picked != null }
        assertEquals("repo:$src", picked?.id)
    }

    @Test fun creatingOpensTheChildButOnlyUseSelectsIt() {
        openSrc()
        rule.onNodeWithTag("folder-new").performClick()
        rule.onNode(hasSetTextAction()).performTextInput("../escape")
        rule.onNodeWithTag("folder-create").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextReplacement("main")
        rule.onNodeWithTag("folder-create").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextReplacement("demo")
        shot("create")
        rule.onNodeWithTag("folder-create").performClick()
        waitFor("folder-crumb:demo")
        assertNull(picked)
        shot("empty")
        rule.onNodeWithTag("folder-use").performClick()
        rule.waitUntil(5000) { picked != null }
        assertEquals("$root/$src/demo", picked?.path)
    }

    @Test fun returnToCodeAndCancelWithoutChoosing() {
        openSrc()
        rule.onNodeWithTag("folder-crumb:Code").performClick()
        waitFor("folder-row:pi-android")
        back()
        rule.waitUntil(5000) { dismissed }
        assertNull(picked)
    }
}
