package app.pi.ui.screens

import app.pi.studio.StudioWorkspaceIndex
import org.junit.Assert.assertEquals
import org.junit.Test

/** One project for Sessions, which knows its folder, and Changes, which knows its name (openspec coding-floating-pill D2). */
class ProjectChoicesTest {
    private fun group(cwd: String, label: String) = SessionGroup(cwd, label, emptyList(), current = false)
    private fun workspace(name: String, path: String) = app.pi.remote.Workspace(id = "repo:$name", name = name, path = path)
    private val index = StudioWorkspaceIndex(listOf(workspace("reader", "/Code/reader"), workspace("notes", "/Code/notes")))

    @Test fun aProjectOfBothIsThereOnceWithTheNameOfTheMac() {
        val all = projectChoices(listOf(group("/Code/reader", "My reader")), listOf("notes", "reader"), index)
        assertEquals(listOf(ProjectChoice("/Code/reader", "My reader", "reader"), ProjectChoice("/Code/notes", "notes", "notes")), all)
    }
    @Test fun aWorktreeBelongsToItsProject() =
        assertEquals(listOf("/Code/reader" to "reader"), projectChoices(listOf(group("/Code/reader/.worktrees/x", "reader")), listOf("reader"), index).map { it.key to it.name })
    @Test fun withoutTheMacTheLabelIsTheName() =
        assertEquals(listOf(ProjectChoice("/Code/a", "a", "a"), ProjectChoice("repo:b", "b", "b")), projectChoices(listOf(group("/Code/a", "a")), listOf("b"), null))
}
