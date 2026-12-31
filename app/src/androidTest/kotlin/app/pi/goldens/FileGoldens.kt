package app.pi.goldens

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.systemBars
import app.pi.engine.PiEngineSession
import app.pi.runtime.PtyLauncher
import app.pi.ui.screens.ProjectScreen
import app.pi.ui.screens.WorkspaceNewSheet
import java.io.File

/** The files of a project on the phone, in a folder with practice files. */
private fun Stage.project() {
    val at = PtyLauncher.workspaceHost(context); at.deleteRecursively()
    fun put(name: String, text: String) = File(at, name).run { parentFile!!.mkdirs(); writeText(text); setLastModified(now() - 3 * HOUR) }
    put("README.md", "# Reader\n\nAn offline reader for long articles.\n"); put("app/SearchIndex.kt", "class SearchIndex\n"); put("app/Main.kt", "fun main() = println(\"reader\")\n"); put("notes/plan.md", "- [x] Index\n- [ ] Pictures\n"); put("data.json", "{\"articles\": 1204}\n")
    at.walkBottomUp().filter { it.isDirectory }.forEach { it.setLastModified(now() - 3 * HOUR) }
    onMain { newChat(); vm._state.value = vm._state.value.copy(engine = PiEngineSession.EngineState.Ready) }
}
private fun files(id: String, title: String, then: Stage.() -> Unit = {}) = Golden("files/$id", title, false, { project() }, { settle(900); then() }) { ProjectScreen(WindowInsets.systemBars.asPaddingValues(), vm) {} }

internal fun files() = listOf(
    files("project", "Files of a project"),
    files("folder", "A folder") { press("app") },
    files("properties", "What is known of a file") { press("app"); press("More actions"); press("Properties & details"); until("Host path") },
    files("text", "A file: text") { press("app"); press("SearchIndex.kt") },
    files("markdown", "A file: Markdown") { press("README.md") },
    Golden("files/new", "A new file or folder", false) { WorkspaceNewSheet("reader", {}, {}, {}, {}) },
)
