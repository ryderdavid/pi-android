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

/** Finished work that is in no build yet. [commits]: how many of its commits main lacks. */
internal data class ReadyWork(val id: String, val project: String, val name: String, val commits: Int, val chat: BuildChat)

/** Work with more to do than its release (openspec find-finished-work). [left]: its open steps, null without a plan. */
internal data class MakingWork(val id: String, val project: String, val name: String, val commits: Int, val left: Int?, val chat: BuildChat?)

/** The last build of a project that went out. [at] is on this phone's clock. */
internal data class LastBuild(val project: String, val number: Int?, val name: String, val at: Long)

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
            commits = (o["commits"] as? JsonPrimitive)?.longOrNull?.toInt() ?: 0, chat = o.chat() ?: return@mapNotNull null,
        )
    }

    fun parseMaking(list: JsonObject): List<MakingWork> = (list["making"] as? JsonArray).orEmpty().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        MakingWork(
            id = o.text("id") ?: return@mapNotNull null, project = o.text("project") ?: return@mapNotNull null, name = o.name(),
            commits = o.number("commits") ?: 0, left = o.number("left"), chat = o.chat(),
        )
    }

    /** The build that went out last, of any project. */
    fun parseLast(list: JsonObject, macAhead: Long): LastBuild? = (list["last"] as? JsonArray).orEmpty().firstNotNullOfOrNull { e ->
        val o = e as? JsonObject ?: return@firstNotNullOfOrNull null
        val at = (o["at"] as? JsonPrimitive)?.longOrNull ?: return@firstNotNullOfOrNull null
        LastBuild(o.text("project") ?: return@firstNotNullOfOrNull null, o.number("number"), o.name(), at - macAhead)
    }

    private fun JsonObject.number(key: String) = (this[key] as? JsonPrimitive)?.longOrNull?.toInt()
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
    var making by mutableStateOf<List<MakingWork>>(emptyList())
        private set
    var last by mutableStateOf<LastBuild?>(null)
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
        if (next == null || api?.host != next.host) { line = emptyList(); ready = emptyList(); ticked = emptySet(); making = emptyList(); last = null }
        api = next
    }

    fun take(list: JsonObject, macAhead: Long) {
        val next = BuildRules.parse(list, macAhead)
        // The clocks are compared anew with every message, so the start moves by milliseconds.
        if (next.map { it.copy(startedAt = null) } != line.map { it.copy(startedAt = null) }) line = next
        ready = BuildRules.parseReady(list)
        making = BuildRules.parseMaking(list)
        val out = BuildRules.parseLast(list, macAhead)
        if (out?.copy(at = 0) != last?.copy(at = 0)) last = out
        ticked = ticked intersect ready.mapTo(HashSet()) { it.id }
    }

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
