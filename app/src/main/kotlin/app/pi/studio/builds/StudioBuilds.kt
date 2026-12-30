package app.pi.studio.builds

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pi.remote.StudioApi
import app.pi.session.SessionSummary
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

internal enum class BuildState(val wire: String) {
    Building("building"),
    /** Its chat is idle: the owner has said yes, and it waits for its turn. */
    Ready("ready"),
    /** Its chat has a turn going. */
    Working("working"),
}

/** The chat a build came from. [workspaceId] is null when its folder is no longer there. */
internal data class BuildChat(val id: String, val sessionFile: String, val workspaceId: String?)

/** A build that another one should contain and does not. */
internal data class MissingBuild(val name: String, /** It went out already, so it is not in line any more. */ val shipped: Boolean)

/** One build in line (openspec show-builds-in-line). */
internal data class Build(
    val id: String,
    val project: String,
    val branch: String?,
    val state: BuildState,
    /** Its chat's name, else its branch, else its commit. */
    val name: String,
    /** Null: started outside a chat. */
    val chat: BuildChat?,
    /** On this phone's clock. */
    val startedAt: Long?,
    val lacks: List<MissingBuild>,
    /** Its chat was asked to add exactly that. */
    val asked: Boolean,
    /** The owner sent it and its chat is taking in what it lacks (openspec send-ready-builds D7). */
    val merging: Boolean = false,
) {
    val askable: Boolean get() = state != BuildState.Building && lacks.isNotEmpty() && chat?.workspaceId != null

}

/** Finished work that is in no build yet. [commits]: how many of its commits main lacks. [chat]: null when nobody could be told to build it. */
internal data class ReadyWork(val id: String, val project: String, val name: String, val commits: Int, val chat: BuildChat?)

/** Work in a worktree that is not on main (openspec keep-builds-card). [files]: how many are not committed. */
internal data class UnfinishedWork(val name: String, val commits: Int, val files: Int, /** Null: no chat was held there. */ val chat: BuildChat?, /** Null: nothing to explain, or an older Mac. */ val why: BranchWhy? = null)

/** Why a branch is not on main (openspec settle-finished-branches D8). [text] in the words of its chat. */
internal data class BranchWhy(val kind: Kind, val text: String, val issues: List<String>) {
    /** [Free]: what it waited for is done. [None]: nobody gave a reason. */
    enum class Kind(val wire: String) { Free("free"), None("none"), Owner("owner"), Waits("waits"), Unfinished("unfinished") }
    /** Somebody has to do something about it. */
    val open: Boolean get() = kind == Kind.Free || kind == Kind.None
}

/** A project whose builds the Mac knows. [last] is the number of its last build, else its commit; [at] on this phone's clock. */
internal data class BuildProject(val project: String, val last: String, val at: Long, val unfinished: List<UnfinishedWork>)

/** A drawer row for this chat, which may be archived or not read yet. */
internal fun BuildChat.row(name: String, file: File) = SessionSummary(
    file = file, id = id, cwd = "", cwdShort = "", pathShort = sessionFile, startedAt = 0, lastActivityAt = 0,
    name = null, firstMessage = name, messageCount = 0, parentSession = null,
)

internal object BuildRules {
    /** The Mac's `builds`, first out on top within each project. [macAhead]: how far its clock is ahead. */
    fun parse(list: JsonObject, macAhead: Long): List<Build> = (list["builds"] as? JsonArray).orEmpty().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        Build(
            id = o.text("id") ?: return@mapNotNull null,
            project = o.text("project") ?: return@mapNotNull null,
            branch = o.text("branch"),
            // A state from a newer Mac is skipped rather than guessed at.
            state = BuildState.entries.firstOrNull { it.wire == o.text("state") } ?: return@mapNotNull null,
            name = o.name(),
            chat = o.chat(),
            startedAt = (o["startedAt"] as? JsonPrimitive)?.longOrNull?.minus(macAhead),
            lacks = (o["lacks"] as? JsonArray).orEmpty().mapNotNull { l -> (l as? JsonObject)?.let { MissingBuild(it.name(), it.flag("shipped")) } },
            asked = o.flag("asked"),
            merging = o.flag("merging"),
        )
    }

    fun parseReady(list: JsonObject): List<ReadyWork> = (list["ready"] as? JsonArray).orEmpty().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        ReadyWork(
            id = o.text("id") ?: return@mapNotNull null, project = o.text("project") ?: return@mapNotNull null, name = o.name(),
            commits = (o["commits"] as? JsonPrimitive)?.longOrNull?.toInt() ?: 0, chat = o.chat(),
        )
    }

    fun parseProjects(list: JsonObject, macAhead: Long): List<BuildProject> = (list["projects"] as? JsonArray).orEmpty().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val last = o["last"] as? JsonObject ?: return@mapNotNull null
        BuildProject(
            project = o.text("project") ?: return@mapNotNull null, last = last.text("label") ?: return@mapNotNull null,
            at = (last["at"] as? JsonPrimitive)?.longOrNull?.minus(macAhead) ?: return@mapNotNull null,
            unfinished = (o["unfinished"] as? JsonArray).orEmpty().mapNotNull { u ->
                (u as? JsonObject)?.let { UnfinishedWork(it.name(), it.number("commits"), it.number("files"), it.chat(), it.why()) }
            },
        )
    }

    private fun JsonObject.why() = (this["why"] as? JsonObject)?.let { w ->
        // A kind from a newer Mac is left out rather than guessed at.
        val kind = BranchWhy.Kind.entries.firstOrNull { it.wire == w.text("kind") } ?: return@let null
        BranchWhy(kind, w.text("text").orEmpty(), (w["issues"] as? JsonArray).orEmpty().mapNotNull { i -> (i as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull })
    }
    private fun JsonObject.number(key: String) = (this[key] as? JsonPrimitive)?.longOrNull?.toInt() ?: 0
    private fun JsonObject.chat() = (this["chat"] as? JsonObject)?.let { c ->
        BuildChat(c.text("id") ?: return@let null, c.text("sessionFile") ?: return@let null, c.text("workspaceId"))
    }

    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject.flag(key: String) = (this[key] as? JsonPrimitive)?.booleanOrNull == true
    private fun JsonObject.name() = text("title") ?: text("branch") ?: text("commit").orEmpty().take(8)
}

/** The builds in line on the Mac. They come with the attention list. State is touched on the main thread only. */
internal object StudioBuilds {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var api: StudioApi? = null

    var line by mutableStateOf<List<Build>>(emptyList())
        private set
    var ready by mutableStateOf<List<ReadyWork>>(emptyList())
        private set
    /** Empty with a Mac from before keep-builds-card. */
    var projects by mutableStateOf<List<BuildProject>>(emptyList())
        private set
    /** Ready work the owner has ticked and not sent yet. */
    var ticked by mutableStateOf<Set<String>>(emptySet())
        private set
    /** What is being sent right now. */
    var sending by mutableStateOf<Set<String>>(emptySet())
        private set
    /** Builds whose chat is being asked right now. */
    var asking by mutableStateOf<Set<String>>(emptySet())
        private set

    fun connect(next: StudioApi?) {
        if (next == null || api?.host != next.host) { line = emptyList(); ready = emptyList(); projects = emptyList(); ticked = emptySet() }
        api = next
    }

    fun take(list: JsonObject, macAhead: Long) {
        val next = BuildRules.parse(list, macAhead)
        // The clocks are compared anew with every message, so the start moves by milliseconds.
        if (next.map { it.copy(startedAt = null) } != line.map { it.copy(startedAt = null) }) line = next
        ready = BuildRules.parseReady(list)
        val known = BuildRules.parseProjects(list, macAhead)
        if (known.map { it.copy(at = 0) } != projects.map { it.copy(at = 0) }) projects = known
        ticked = ticked intersect ready.mapTo(HashSet()) { it.id }
    }

    @androidx.annotation.VisibleForTesting fun showForTest(work: List<ReadyWork>) { ready = work; ticked = work.map { it.id }.toSet() }
    fun tick(id: String) { ticked = if (id in ticked) ticked - id else ticked + id }

    fun send(ids: List<String>, onFailed: () -> Unit) {
        val link = api ?: return onFailed()
        if (ids.isEmpty() || ids.any { it in sending }) return
        sending = sending + ids
        scope.launch(Dispatchers.IO) {
            val done = runCatching { link.sendBuilds(ids) }
            done.exceptionOrNull()?.let { Log.i("PiStudio", "sending builds failed: " + it.javaClass.simpleName) }
            launch(Dispatchers.Main.immediate) {
                sending = sending - ids.toSet()
                if (done.isFailure) onFailed()
            }
        }
    }

    fun ask(id: String, onFailed: () -> Unit) {
        val link = api ?: return onFailed()
        if (id in asking) return
        asking = asking + id
        scope.launch(Dispatchers.IO) {
            val done = runCatching { link.askBuild(id) }
            done.exceptionOrNull()?.let { Log.i("PiStudio", "asking a build's chat failed: " + it.javaClass.simpleName) }
            launch(Dispatchers.Main.immediate) {
                asking = asking - id
                if (done.isFailure) onFailed()
            }
        }
    }
}
