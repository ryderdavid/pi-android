package app.pi.studio.team

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pi.i18n.tr
import app.pi.remote.StudioHttpException
import app.pi.studio.agent.AgentJson
import app.pi.studio.agent.AgentStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement

@Serializable internal data class TeamNote(val at: String = "", val fact: String = "")
/** One of the team with its words. [base] names the state they are in, and every save says which one it was made from. */
@Serializable internal data class TeamMember(
    val id: String = "", val name: String = "", val role: String = "", val `when`: String = "", val text: String = "", val base: String = "",
    val on: Boolean = true, val model: String? = null, val artwork: String? = null, /** he, she or they. Null: this Mac cannot keep it yet. */ val pronouns: String? = null, val undo: Boolean = false, val notes: List<TeamNote> = emptyList(),
)
@Serializable internal data class TeamLook(val id: String = "", val artwork: String = "")
@Serializable internal data class TeamModel(val id: String = "", val name: String = "", val by: String = "")
@Serializable internal data class TeamChange(val where: String = "", val removed: List<String> = emptyList(), val added: List<String> = emptyList())
/** What his model wrote. It counts only after the owner has agreed. */
@Serializable internal data class TeamWritten(val name: String = "", val role: String = "", val `when`: String = "", val text: String = "", val changes: List<TeamChange> = emptyList())
@Serializable internal data class TeamState(
    val members: List<TeamMember> = emptyList(), val suggest: Boolean = true, val atOnce: Int = 4, val looks: List<TeamLook> = emptyList(), val models: List<TeamModel> = emptyList(),
    /** Why the Mac did not do it. */
    val refused: String? = null, val moved: Boolean = false, val written: TeamWritten? = null, val added: String? = null,
)

/** What his model wrote after the owner's [words]: for [who], or for somebody new with the character [look]. */
internal data class TeamProposal(val who: String?, val look: String?, val words: String, val written: TeamWritten = TeamWritten(), /** The state it was made from. */ val base: String = "")

internal object TeamRules {
    /** A short name for the row: what is said of somebody, or the field where he works himself under his own name. */
    fun short(name: String, role: String, captain: String) = if (name == captain) role else name.substringAfterLast(' ')
    /** The beginning of the instructions without their headings, as it is read in a few lines. */
    fun opening(text: String) = text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.joinToString("\n").replace("`", "").replace("**", "").take(600)
    /** What the Mac will say is shown at once. */
    fun with(state: TeamState, id: String, change: (TeamMember) -> TeamMember) = state.copy(members = state.members.map { if (it.id == id) change(it) else it })
}

/** The team as the owner sets it (openspec assistant-team). The Mac keeps it. Main thread only. */
internal object TeamStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var whom: String? = null
    /** Counts what the owner did, so that an answer from before it does not undo it on screen. */
    private var turn = 0
    var state by mutableStateOf<TeamState?>(null); private set
    var problem by mutableStateOf<String?>(null); private set
    /** His model is writing, which takes up to a minute. */
    var writing by mutableStateOf(false); private set

    /** What was written and waits for the owner. */
    var proposal by mutableStateOf<TeamProposal?>(null); private set

    /** A character that his own list does not know yet. */
    fun look(id: String): String? = state?.let { s -> s.members.firstOrNull { it.id == id }?.artwork ?: s.looks.firstOrNull { it.id == id }?.artwork }

    fun load() {
        if (AgentStore.whom != whom) { whom = AgentStore.whom; state = null; problem = null; writing = false; proposal = null }
        call(null)
    }
    fun forgetProblem() { problem = null }

    fun suggest(on: Boolean) { state = state?.copy(suggest = on); call("settings", "suggest" to JsonPrimitive(on)) }
    fun atOnce(n: Int) { state = state?.copy(atOnce = n); call("settings", "atOnce" to JsonPrimitive(n)) }
    fun on(id: String, on: Boolean) { state = state?.let { s -> TeamRules.with(s, id) { it.copy(on = on) } }; call("set", "id" to JsonPrimitive(id), "on" to JsonPrimitive(on)) }
    fun model(id: String, model: String?) { state = state?.let { s -> TeamRules.with(s, id) { it.copy(model = model) } }; call("set", "id" to JsonPrimitive(id), "model" to (model?.let(::JsonPrimitive) ?: JsonNull)) }
    fun pronouns(id: String, pronouns: String, done: (Boolean) -> Unit) = call("set", "id" to JsonPrimitive(id), "pronouns" to JsonPrimitive(pronouns)) { done(it != null && it.refused == null) }
    /** [done] hears whether it was saved. */
    fun reword(member: TeamMember, name: String = member.name, role: String = member.role, whenTo: String = member.`when`, text: String = member.text, done: (Boolean) -> Unit = {}) = call(
        "reword", "id" to JsonPrimitive(member.id), "base" to JsonPrimitive(member.base), "name" to JsonPrimitive(name.trim()), "role" to JsonPrimitive(role.trim()), "when" to JsonPrimitive(whenTo.trim()), "text" to JsonPrimitive(text.trim()),
    ) { done(it?.refused == null && it != null) }
    fun undo(id: String) = call("undo", "id" to JsonPrimitive(id))
    fun remove(id: String, done: () -> Unit) = call("remove", "id" to JsonPrimitive(id)) { if (it != null && it.refused == null) done() }
    fun forget(id: String, note: TeamNote) { state = state?.let { s -> TeamRules.with(s, id) { it.copy(notes = it.notes - note) } }; call("forget", "id" to JsonPrimitive(id), "at" to JsonPrimitive(note.at), "fact" to JsonPrimitive(note.fact)) }
    fun add(look: String?, w: TeamWritten, /** Null: this Mac cannot keep it yet. */ pronouns: String?, done: (String?) -> Unit) = call(
        "add", *listOfNotNull(pronouns?.let { "pronouns" to JsonPrimitive(it) }).toTypedArray(), "look" to (look?.let(::JsonPrimitive) ?: JsonNull), "name" to JsonPrimitive(w.name.trim()), "role" to JsonPrimitive(w.role.trim()), "when" to JsonPrimitive(w.`when`.trim()), "text" to JsonPrimitive(w.text.trim()),
    ) { done(it?.added) }
    fun change(id: String, words: String) = write(TeamProposal(id, null, words.trim()), "who" to JsonPrimitive(id), "words" to JsonPrimitive(words.trim()))
    fun create(look: String?, name: String, job: String) = write(TeamProposal(null, look, job.trim()), "name" to JsonPrimitive(name.trim()), "job" to JsonPrimitive(job.trim()))
    fun dropProposal() { proposal = null }
    private fun write(asked: TeamProposal, vararg args: Pair<String, JsonElement>) {
        if (writing) return
        writing = true; proposal = null
        val base = state?.members?.firstOrNull { it.id == asked.who }?.base.orEmpty()
        call("write", *args) { answer ->
            writing = false
            val made = answer?.written ?: return@call
            if (asked.who != null && made.changes.isEmpty()) problem = tr("这不会改变任何内容。", "That would change nothing.")
            else proposal = asked.copy(written = made, base = base)
        }
    }

    private fun call(what: String?, vararg args: Pair<String, JsonElement>, then: (TeamState?) -> Unit = {}) {
        val link = AgentStore.artworkSource() ?: return then(null)
        val to = AgentStore.whom
        val reading = what == null || what == "write"
        val mine = if (reading) turn else ++turn
        scope.launch {
            val answer = try {
                val out = withContext(Dispatchers.IO) { link.agentTeam(what, JsonObject(args.toMap()), to) }
                AgentJson.decodeFromJsonElement<TeamState>(out)
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                Log.i("PiStudio", "team ${what ?: "read"} failed: " + e.javaClass.simpleName)
                if (to == AgentStore.whom) {
                    problem = if ((e as? StudioHttpException)?.status == 404) tr("你的 Mac 需要更新，才能在这里调整团队。", "Your Mac needs an update before the team can be changed here.")
                        else tr("没有送达，请重试。", "That didn’t get through. Try again.")
                    // It was shown as done, and it may not be.
                    if (!reading && mine == turn) call(null)
                }
                null
            }
            if (to != AgentStore.whom) return@launch
            if (answer != null) {
                if (answer.refused != null) problem = if (answer.moved) tr("内容已在别处更改，现在显示的是最新的。", "It was changed elsewhere. This is how it is now.") else answer.refused
                else if (what != null) problem = null
                if (mine == turn) state = answer.copy(refused = null, moved = false, written = null, added = null, models = answer.models.ifEmpty { state?.models.orEmpty() })
            }
            then(answer)
        }
    }

    internal fun showForTest(next: TeamState?, says: String? = null) { state = next; problem = says; writing = false; proposal = null; whom = AgentStore.whom }
}
