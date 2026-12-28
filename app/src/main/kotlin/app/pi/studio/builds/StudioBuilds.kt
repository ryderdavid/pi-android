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
    /** Its chat asked for the owner's yes. */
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
) {
    val askable: Boolean get() = state != BuildState.Building && lacks.isNotEmpty() && chat?.workspaceId != null

    /** A drawer row for its chat, which may be archived or not read yet. */
    fun row(chat: BuildChat, file: File) = SessionSummary(
        file = file, id = chat.id, cwd = "", cwdShort = "", pathShort = chat.sessionFile, startedAt = 0, lastActivityAt = 0,
        name = null, firstMessage = name, messageCount = 0, parentSession = null,
    )
}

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
            chat = (o["chat"] as? JsonObject)?.let { c ->
                BuildChat(c.text("id") ?: return@let null, c.text("sessionFile") ?: return@let null, c.text("workspaceId"))
            },
            startedAt = (o["startedAt"] as? JsonPrimitive)?.longOrNull?.minus(macAhead),
            lacks = (o["lacks"] as? JsonArray).orEmpty().mapNotNull { l -> (l as? JsonObject)?.let { MissingBuild(it.name(), it.flag("shipped")) } },
            asked = o.flag("asked"),
        )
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
    /** Builds whose chat is being asked right now. */
    var asking by mutableStateOf<Set<String>>(emptySet())
        private set

    fun connect(next: StudioApi?) {
        if (next == null || api?.host != next.host) line = emptyList()
        api = next
    }

    fun take(list: JsonObject, macAhead: Long) {
        val next = BuildRules.parse(list, macAhead)
        // The clocks are compared anew with every message, so the start moves by milliseconds.
        if (next.map { it.copy(startedAt = null) } != line.map { it.copy(startedAt = null) }) line = next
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
