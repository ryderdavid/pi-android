package app.pi.goldens

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.view.accessibility.AccessibilityWindowInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.currentComposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.tooling.CompositionData
import androidx.compose.runtime.tooling.CompositionGroup
import androidx.compose.runtime.tooling.LocalInspectionTables
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.studio.OwnersTheme
import app.pi.ui.PiSessionViewModel
import app.pi.ui.theme.applyPiSystemBars
import java.io.File
import java.util.Collections
import java.util.WeakHashMap

/**
 * One screen of the app with practice data (openspec golden-screens). [before] gives the stores their data, [content] draws the screen as the
 * app does, and [then] goes on from there, as to a sheet that only opens from its page. [pages]: what is longer than the phone is taken to its end.
 */
internal class Golden(val id: String, val title: String, val pages: Boolean = true, val before: Stage.() -> Unit = {}, val then: Stage.() -> Unit = {}, val content: @Composable Stage.() -> Unit) {
    /** It never comes to rest, such as text that is being written. */
    var moves = false; private set
    fun moving() = apply { moves = true }
}

/** The phone while goldens are taken: one screen after the other in the same window. */
internal class Stage(val rule: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>) {
    private class Shown(val golden: Golden, val dark: Boolean, val turn: Int)
    val on = InstrumentationRegistry.getInstrumentation()!!
    val context get() = on.targetContext!!
    val folder = File(context.filesDir, "goldens").apply { mkdirs() }
    private val density get() = context.resources.displayMetrics.density
    private var shown by mutableStateOf<Shown?>(null)
    private var turn = 0
    /** The colour space of the phone's pictures. tools/goldens.mjs turns them into sRGB. */
    private var space = ""
    /** What Compose has composed for the screen that is shown, also in its lists, menus and sheets. */
    private val composed: MutableSet<CompositionData> = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

    fun begin() = rule.setContent {
        // Compose keeps the names of the source files only for who asks before something is composed. Lists and sheets inherit it.
        currentComposer.collectParameterInformation(); composed += currentComposer.compositionData
        val now = shown ?: return@setContent
        CompositionLocalProvider(LocalInspectionTables provides composed) {
            key(now.turn) { OwnersTheme(now.dark) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Box(Modifier.fillMaxSize()) { now.golden.content(this@Stage) } } } }
        }
    }

    /** The chat of the screens that need one. Each of them starts with a new one. */
    lateinit var vm: PiSessionViewModel; private set
    fun newChat() { vm = PiSessionViewModel(rule.activity.application) }
    fun newResearch() { vm = PiSessionViewModel(rule.activity.application, app.pi.di.SessionPlace.Research) }

    fun onMain(work: () -> Unit) = on.runOnMainSync(work)
    fun settle(ms: Long = 350) {
        // A screen that never rests is caught at a moment: its clock goes on only here.
        if (!rule.mainClock.autoAdvance) { repeat((ms / 16).toInt()) { rule.mainClock.advanceTimeByFrame(); Thread.sleep(2) }; return }
        // What was read in the background reaches the screen only when the test's clock goes on.
        val end = System.currentTimeMillis() + ms
        do { rule.waitForIdle(); rule.mainClock.advanceTimeByFrame(); Thread.sleep(40) } while (System.currentTimeMillis() < end)
        rule.waitForIdle()
    }

    private fun first(vararg found: () -> androidx.compose.ui.test.SemanticsNodeInteractionCollection): SemanticsNodeInteraction {
        val until = System.currentTimeMillis() + 5_000
        while (true) {
            for (f in found) { val all = f(); val n = all.fetchSemanticsNodes(false); val i = n.indexOfFirst { SemanticsActions.OnClick in it.config }; if (i >= 0) return all[i] }
            check(System.currentTimeMillis() < until) { "nothing to press" }
            Thread.sleep(60); rule.waitForIdle()
        }
    }
    /** Presses what has this tag, these words or this description. */
    fun press(what: String) {
        first({ rule.onAllNodesWithTag(what) }, { rule.onAllNodesWithText(what) }, { rule.onAllNodesWithContentDescription(what) }, { rule.onAllNodesWithTag(what, useUnmergedTree = true) }).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    /** Touches the part with this [tag], for one that tells only what it is and not that it can be pressed. */
    fun touch(tag: String) { rule.onAllNodesWithTag(tag, useUnmergedTree = true)[0].performTouchInput { click() }; settle() }

    /** Waits for these [words]: what is read from the phone comes when it comes. */
    fun until(words: String) {
        val end = System.currentTimeMillis() + 10_000
        while (rule.onAllNodesWithText(words, substring = true, useUnmergedTree = true).fetchSemanticsNodes(false).isEmpty()) { check(System.currentTimeMillis() < end) { "$words did not come" }; settle(80) }
        settle()
    }

    /** Holds what has these words. */
    fun hold(words: String) {
        val all = rule.onAllNodesWithText(words, substring = true, useUnmergedTree = false); val i = all.fetchSemanticsNodes(false).indexOfFirst { SemanticsActions.OnLongClick in it.config }
        check(i >= 0) { "nothing to hold" }; all[i].performSemanticsAction(SemanticsActions.OnLongClick); settle()
    }
    /** Holds the [at]th place where holding means [label]. */
    fun holdLabel(label: String, at: Int = 0) {
        val all = rule.onAllNodes(SemanticsMatcher("held for $label") { it.config.getOrNull(SemanticsActions.OnLongClick)?.label == label }); check(all.fetchSemanticsNodes(false).size > at) { "nothing to hold" }
        all[at].performSemanticsAction(SemanticsActions.OnLongClick); settle()
    }
    /** Types into the only field. */
    fun type(words: String) { rule.onAllNodes(hasSetTextAction())[0].performTextInput(words); on.uiAutomation.executeShellCommand("cmd input_method hide").close(); settle(700) }

    /** Takes [golden] in light and dark. */
    fun take(golden: Golden) = listOf(false, true).forEach { dark ->
        val name = golden.id + if (dark) ".dark" else ".light"
        // Ten o'clock again for each one: greetings and dates never turn over while the goldens are taken.
        clock?.let { ms -> on.uiAutomation.executeShellCommand("cmd alarm set-time $ms").let { p -> ParcelFileDescriptor.AutoCloseInputStream(p).use { it.readBytes() } } }
        onMain { applyPiSystemBars(rule.activity.window, dark); rule.activity.window.decorView.setBackgroundColor(if (dark) 0xFF002B36.toInt() else 0xFFFDF6E3.toInt()) }
        // What was copied last shows in the sheet of attachments.
        onMain { context.getSystemService(ClipboardManager::class.java).clearPrimaryClip() }
        onMain { PracticeMac.leave(context); newest(context) }
        // Research is there only where a screen is about it: what is kept of it would stay for the next one.
        onMain { app.pi.studio.research.ResearchStore.showForTest(emptyList(), null, emptyMap(), offered = false); ResearchPractice.clear(context) }
        golden.before(this)
        rule.mainClock.autoAdvance = !golden.moves
        rule.runOnIdle { shown = Shown(golden, dark, ++turn) }
        settle(700)
        golden.then(this)
        settle(700)
        // The keyboard is the phone's, not the app's. Back closes it first, also over a dialog.
        on.uiAutomation.run { serviceInfo = serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS } }
        if (on.uiAutomation.windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }) { on.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK); settle(800) }
        check(roots().sumOf(::size) > 2) { "the screen is empty" }
        val draws = HashSet<String>(); val files = sources(draws).toMutableSet()
        val pages = ArrayList<String>()
        pages += page(name, 1)
        if (golden.pages) for (n in 2..MOST) { if (!down()) break; pages += page(name, n); files += sources(draws) }
        val bars = ViewCompat.getRootWindowInsets(rule.activity.window.decorView)!!.getInsets(WindowInsetsCompat.Type.systemBars())
        val metrics = context.resources.displayMetrics
        File(folder, "$name.json").writeText("""{"id":"${golden.id}","title":"${golden.title}","dark":$dark,"space":"$space","density":$density,"font":${context.resources.configuration.fontScale},"top":${bars.top / density},"bottom":${bars.bottom / density},"width":${metrics.widthPixels / density},"height":${rule.activity.window.decorView.height / density},"draws":[${draws.sorted().joinToString(",") { "\"$it\"" }}],"files":[${files.sorted().joinToString(",") { "\"$it\"" }}],"pages":[${pages.joinToString(",")}]}""")
        rule.runOnIdle { shown = null }; rule.mainClock.autoAdvance = true; rule.waitForIdle()
    }

    private fun size(node: SemanticsNode): Int = 1 + node.children.sumOf(::size)
    private fun roots() = rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes(false)
    private fun page(name: String, n: Int): String {
        val shot = on.uiAutomation.takeScreenshot()
        space = shot.colorSpace?.name.orEmpty()
        File(folder, "$name.$n.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val parts = ArrayList<String>()
        fun walk(node: SemanticsNode) {
            val tag = node.config.getOrNull(SemanticsProperties.TestTag); val at = node.positionOnScreen
            if (tag != null && node.size.height > 0) parts += """["${tag.replace("\\", "").replace("\"", "")}",${"%.1f,%.1f,%.1f,%.1f".format(at.x / density, at.y / density, node.size.width / density, node.size.height / density)}]"""
            node.children.forEach(::walk)
        }
        roots().forEach(::walk)
        return parts.joinToString(",", "[", "]")
    }

    /** Scrolls what is on top by most of a page. False at its end, or when nothing scrolls. */
    private fun down(): Boolean {
        val all = ArrayList<SemanticsNode>()
        fun walk(node: SemanticsNode) { val axis = node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange); if (axis != null && axis.maxValue() > 0f && SemanticsActions.ScrollBy in node.config) all += node; node.children.forEach(::walk) }
        // The last root is the window on top.
        for (root in roots().asReversed()) { walk(root); if (all.isNotEmpty() || roots().size > 1) break }
        val node = all.maxByOrNull { it.size.width.toLong() * it.size.height } ?: return false
        if (node.size.height < 200 * density) return false
        val axis = node.config[SemanticsProperties.VerticalScrollAxisRange]; val was = axis.value()
        if (axis.maxValue() - was < 2f && !axis.reverseScrolling) return false
        val by = node.size.height * STEP * if (axis.reverseScrolling) -1 else 1
        rule.runOnUiThread { node.config[SemanticsActions.ScrollBy].action?.invoke(0f, by) }
        settle(600)
        return kotlin.math.abs(axis.value() - was) > 1f
    }

    /** The source files of everything that is composed, as Compose names them: the file, and a hash of its package. */
    private fun sources(draws: MutableSet<String>): Set<String> {
        val found = HashSet<String>()
        fun walk(groups: Iterable<CompositionGroup>) { for (g in groups) { g.sourceInfo?.let { FILE.find(it)?.let { m -> found += m.groupValues[1] + "#" + m.groupValues[2] }; SCREEN.find(it)?.let { m -> draws += m.groupValues[1] } }; walk(g.compositionGroups) } }
        rule.runOnIdle { synchronized(composed) { composed.toList() }.forEach { walk(it.compositionGroups) } }
        return found
    }

    private val clock = InstrumentationRegistry.getArguments().getString("clock")
    private companion object { const val MOST = 9; const val STEP = 0.62f; val FILE = Regex(""":([\w.]+\.kt)#(\w+)"""); val SCREEN = Regex("""^C[CR]?\(([A-Z]\w*(?:Screen|Sheet|Dialog|Pane|Viewer))\)""") }
}

/** A sheet that its file keeps to itself: drawn by the app's own function, with all its [with]. */
@Composable internal fun Hidden(file: String, name: String, vararg with: Any?) {
    val draw = remember(file, name) { Class.forName(file).declaredMethods.single { (it.name == name || it.name.startsWith("$name-")) && it.parameterCount > with.size }.apply { isAccessible = true } }
    draw.invoke(null, *with, currentComposer, *Array(draw.parameterCount - with.size - 1) { 0 })
}
