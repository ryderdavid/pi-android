package app.pi.goldens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.Base64
import androidx.compose.runtime.Composable
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.host.ExtPanel
import app.pi.host.ExtStatus
import app.pi.protocol.PiImage
import app.pi.protocol.transport.WorkspaceFileProvider
import app.pi.remote.Workspace
import app.pi.runtime.WorkspaceStore
import app.pi.studio.StudioTargetDialog
import app.pi.studio.agent.AgentStore
import app.pi.studio.board.BoardDrafts
import app.pi.studio.board.BoardFiles
import app.pi.studio.board.BoardImages
import app.pi.studio.board.BoardViewerDialog
import app.pi.studio.board.BoardViewerState
import app.pi.studio.chat.ContinueRequest
import app.pi.studio.chat.StudioContinueSheet
import app.pi.studio.chat.StudioExpandedSheet
import app.pi.studio.chat.StudioHandoffSheet
import app.pi.studio.chat.StudioHandoffState
import app.pi.studio.chat.StudioMoveSheet
import app.pi.studio.chat.StudioMoveTargets
import app.pi.studio.team.ChangeSheet
import app.pi.studio.team.TeamChange
import app.pi.studio.team.TeamMember
import app.pi.studio.team.TeamProposal
import app.pi.studio.team.TeamWritten
import app.pi.ui.a2ui.A2uiDateTimeDialog
import app.pi.ui.a2ui.ElementAbout
import app.pi.ui.a2ui.ElementBook
import app.pi.ui.a2ui.ElementCard
import app.pi.ui.a2ui.ElementSheet
import app.pi.ui.blocks.PiImageViewer
import app.pi.ui.blocks.PiMediaPlayerDialog
import app.pi.ui.components.EffectiveKind
import app.pi.ui.extension.ExtensionHubShortcut
import app.pi.ui.extension.ExtensionWidgetsSheet
import app.pi.ui.genui.GenBlock
import app.pi.ui.navigation.AppTab
import app.pi.ui.navigation.AppTabs
import app.pi.ui.screens.NewFolderDialog
import app.pi.ui.screens.ProjectFile
import app.pi.ui.screens.ProjectFileAction
import app.pi.ui.screens.SessionChangesSheet
import app.pi.ui.screens.WorkspaceEntryKind
import app.pi.ui.screens.WorkspaceInputDialog
import app.pi.ui.screens.WorkspaceInputKind
import app.pi.ui.screens.WorkspaceLocationSheet
import app.pi.ui.screens.WorkspaceMenuSheet
import app.pi.ui.screens.WorkspaceMenuTarget
import app.pi.ui.screens.WorkspaceNameDialog
import app.pi.ui.screens.WorkspaceRootSheet
import app.pi.ui.screens.WorkspaceRowMenuSheet
import app.pi.ui.settings.PiCompactionOverridesSheet
import app.pi.ui.settings.PiEffectiveDialog
import app.pi.ui.settings.PiListEditorSheet
import app.pi.ui.settings.PiNumberEditorSheet
import app.pi.ui.settings.PiOption
import app.pi.ui.settings.PiOptionPickerSheet
import app.pi.ui.settings.PiSettingsCatalog
import app.pi.ui.settings.PiTextEditorSheet
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Sheets and dialogs that lie over another screen: here each lies alone, on the ground of the theme. */
private fun alone(id: String, title: String, pages: Boolean = false, before: Stage.() -> Unit = {}, then: Stage.() -> Unit = {}, content: @Composable Stage.() -> Unit) = Golden(id, title, pages, before, then, content)

private fun picture(): PiImage {
    val b = Bitmap.createBitmap(900, 600, Bitmap.Config.ARGB_8888)
    Canvas(b).drawRect(0f, 0f, 900f, 600f, Paint().apply { shader = LinearGradient(0f, 0f, 0f, 600f, Color.rgb(24, 38, 66), Color.rgb(236, 168, 108), Shader.TileMode.CLAMP) })
    return PiImage(Base64.encodeToString(ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray(), Base64.NO_WRAP), "image/png")
}
/** The board that the protocol's own tests use. */
private val DRAWINGS = object : WorkspaceFileProvider {
    override suspend fun listFiles(path: String) = error("practice")
    override suspend fun changes() = error("practice")
    override suspend fun readFile(path: String, offset: Long, length: Int): ByteArray {
        val all = InstrumentationRegistry.getInstrumentation().context.assets.open("design-board/" + path.substringAfter(".renders/")).use { it.readBytes() }
        return all.copyOfRange(offset.toInt().coerceAtMost(all.size), (offset.toInt() + length).coerceAtMost(all.size))
    }
}

/** Two seconds of a tone. */
private fun tone(context: Context) = File(context.filesDir, "tone.wav").apply {
    val n = 16_000 * 2; val b = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN)
    b.put("RIFF".toByteArray()).putInt(36 + n * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(16_000).putInt(32_000).putShort(2).putShort(16).put("data".toByteArray()).putInt(n * 2)
    repeat(n) { b.putShort((2_000 * kotlin.math.sin(it * 0.17)).toInt().toShort()) }; writeBytes(b.array())
}
private val READER = WorkspaceStore.Entry("reader", "Reader", File("/x/reader"), "/root/reader", true)
private val NOTES = WorkspaceStore.Entry("notes", "Notes", File("/x/notes"), "/root/notes", false)
private fun setting(key: String) = PiSettingsCatalog.settings.first { it.key == key }

internal fun fileSheets() = listOf(
    alone("files/projects", "Projects on the phone") { WorkspaceRootSheet(listOf(READER, NOTES), mapOf("reader" to true), {}, {}, {}, {}, {}) },
    alone("files/project-menu", "What can be done with a project") { WorkspaceRowMenuSheet(NOTES, {}, {}, {}) },
    alone("files/file-menu", "What can be done with a file", pages = true) { WorkspaceMenuSheet(WorkspaceMenuTarget("notes/plan.md", File("/x/plan.md"), false, WorkspaceEntryKind.Text, false, 2_400, now() - 3 * HOUR), {}, {}, {}, {}, {}, {}, {}, {}, {}, null, {}, {}, null, {}, {}, {}, {}, {}) },
    alone("files/rename", "Rename a file") { WorkspaceNameDialog(WorkspaceInputDialog(WorkspaceInputKind.Rename, "Rename", "notes", null, File("/x"), "plan.md"), {}, {}, {}) },
    alone("files/location", "Where a file is", pages = true) { WorkspaceLocationSheet("/root/reader/notes", "/root/reader", true, false, listOf("reader", "notes"), emptyList(), false, {}, {}, {}, {}, {}, {}) },
    alone("files/session-changes", "What a session has changed") { SessionChangesSheet(null, listOf(ProjectFile("app/SearchIndex.kt", ProjectFileAction.Edited, now() - 4 * MINUTE, 12, 3), ProjectFile("notes/plan.md", ProjectFileAction.Read, now() - 9 * MINUTE, 0, 0)), emptyList(), "/root/reader", {}, {}, {}) },
    alone("coding/new-folder", "A new folder on the Mac") { NewFolderDialog("~/Code", {}, {}) },
)

internal fun editors() = listOf(
    alone("settings/edit-choice", "Setting: choose one") { PiOptionPickerSheet("Steering mode", "How messages reach Pi while it works.", listOf(PiOption("one-at-a-time", "One at a time", "The next one waits for its answer."), PiOption("all", "All at once", "Everything that waits is sent together.")), "one-at-a-time", false, {}, {}) },
    alone("settings/edit-number", "Setting: a number") { PiNumberEditorSheet(setting("retry.maxRetries"), 3, {}, {}) },
    alone("settings/edit-text", "Setting: words") { PiTextEditorSheet(setting("httpProxy"), "http://proxy.example:8080", {}, {}) },
    alone("settings/edit-list", "Setting: a list") { PiListEditorSheet(setting("npmCommand"), listOf("npm", "--silent"), {}, {}) },
    alone("settings/when-it-counts", "Setting: when a change counts") { PiEffectiveDialog(EffectiveKind.RestartEngine, "Proxy", {}, {}) },
    alone("settings/compaction-overrides", "Compaction for one model") { PiCompactionOverridesSheet("Per model", "Room to keep free for a model.", listOf("studio/orion-large=32000"), Engine.models, {}, {}, {}) },
)

private val MAC = listOf(Workspace("repo:reader", "reader", "/Users/you/Code/reader"), Workspace("repo:notes", "notes", "/Users/you/Code/notes"), Workspace("repo:observatory", "observatory", "/Users/you/Code/observatory"))
private val BRIEF = GenBlock.Brief("Search without a connection", "reader", "offline-search", "Articles, highlights and notes are found on the phone.", listOf("The index is on the phone", "Highlights are added when they are saved"), listOf("Build the index", "Add highlights", "Test without a connection"), emptyList(), "practice")
private fun overChat(id: String, title: String, pages: Boolean = false, before: Stage.() -> Unit = {}, content: @Composable Stage.() -> Unit) = alone("chat/$id", title, pages, { onMain { AgentStore.resetForTest(context); assistant(); AppTabs.place = AppTab.Coding; newChat(); PracticeMac.connect(context) }; before() }, {}, content)

internal fun chatExtras() = listOf(
    overChat("start-build", "Build from a brief", pages = true) {
        StudioHandoffSheet(vm, androidx.compose.runtime.remember { StudioHandoffState(BRIEF).also { s -> poke(s, "repos", MAC); poke(s, "supported", true); poke(s, "selected", "reader"); poke(s, "loaded", s.reload) } }) {}
    },
    overChat("continue", "Go on with a change: which project") { StudioContinueSheet(vm, ContinueRequest()) {} },
    overChat("continue-change", "Go on with a change: which one") { StudioContinueSheet(vm, ContinueRequest("repo:reader")) {} },
    overChat("move", "Move a chat to a project") { StudioMoveSheet(vm, StudioMoveTargets(MAC)) {} },
    overChat("expanded", "A block in full", pages = true) { StudioExpandedSheet(GenBlock.Comparison("Where the index lives", listOf("On the phone", "On the Mac"), listOf(GenBlock.Comparison.Row("Without a connection", listOf("yes", "no")), GenBlock.Comparison.Row("Size", listOf("6 MB", "None")), GenBlock.Comparison.Row("Speed", listOf("3/3", "2/3"))), 0, null, emptyList())) {} },
    overChat("extension-panels", "What extensions show", pages = true) { ExtensionWidgetsSheet(null, null, listOf(ExtStatus("tests", "12 passed")), listOf(ExtPanel("plan", listOf("Plan", "1. Index", "2. Highlights"))), false, {}, {}, listOf(ExtensionHubShortcut("ctrl+t", "Run the tests", "The tests of what changed"))) },
    alone("chat/picture", "A picture in full") { PiImageViewer(androidx.compose.runtime.remember { picture() }, {}, {}) },
    alone("chat/drawings", "A design board", before = { context.getSharedPreferences("design-board-feedback", 0).edit().clear().commit(); BoardImages.clear() }, then = { settle(2_500) }) {
        val files = androidx.compose.runtime.remember { BoardFiles(DRAWINGS, "repo:test", "design/boards/tide-app") }
        BoardViewerDialog(androidx.compose.runtime.remember { BoardViewerState(files, BoardDrafts(context, files.key)) }, files, true, {}, {})
    },
    overChat("connect-mac", "Connect a Mac") { StudioTargetDialog {} },
    alone("chat/media", "A recording, played", then = { settle(1_500) }) { PiMediaPlayerDialog(androidx.compose.runtime.remember { tone(context) }) {} },
    alone("agents/report", "Say what is wrong with a card") { Hidden("app.pi.studio.agent.AgentCardMenuKt", "ReportSheet", {}, { _: String -> }) },
    alone("agents/clear", "Delete the conversation") { Hidden("app.pi.studio.agent.AgentPagePanelKt", "ClearDialog", "Cpt. Barnacles", true, {}, {}) },
    alone("agents/member-change", "Team: a change to agree to") {
        ChangeSheet(TeamProposal("pavo", null, "Ask before dinner plans", TeamWritten("Pavo", "Family and outings", "School, camps, days out and restaurants.", "Gentle and careful. Asks before he plans a dinner.", listOf(TeamChange("text", listOf("Plans dinners for two on his own."), listOf("Asks before he plans a dinner for two."))))), TeamMember("pavo", "Pavo", "Family and outings", "School, camps, days out and restaurants.", "Gentle and careful.", "b"), "Pavo")
    },
    alone("cards/pick-time", "Card: day and time") { A2uiDateTimeDialog("2027-01-02T18:30", true, true, {}, {}) },
    alone("agents/element", "A card the assistant made itself", pages = true) {
        ElementSheet(androidx.compose.runtime.remember { ElementCard(ElementBook { _, _ -> error("practice") }.apply {
            known["WeekAgenda"] = ElementAbout("WeekAgenda", "A week at a glance, with what still needs a decision.", 3, listOf(ElementAbout.Version(3, 2, "Show the weather too", null), ElementAbout.Version(2, 1, null, "Long names were cut"), ElementAbout.Version(1, 0, null, null)), 2, true, listOf(ElementAbout.Line("l1", "Large numbers, few words", "I read this while walking")))
        }, "WeekAgenda", 3, null) }, true) {}
    },
)
