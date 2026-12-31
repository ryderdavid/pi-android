package app.pi.studio.research

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import app.pi.remote.StudioApi
import app.pi.studio.SCRATCH_WORKSPACE
import app.pi.studio.StudioSettings
import app.pi.session.SessionSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/**
 * What the app knows of Research beside its session (openspec add-research-tab): whether the Mac has it, how hard to think,
 * and what each answer was. State is touched on the main thread only.
 */
internal object ResearchStore {
    private const val PREFS = "pi_research.v1"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var app: Context? = null
    private var api by mutableStateOf<StudioApi?>(null)
    private var asking: Job? = null

    /** The paired Mac has it. Kept, so that the tab does not come late. */
    var offered by mutableStateOf(false); private set
    var services by mutableStateOf<List<ResearchService>>(emptyList()); private set
    var choice by mutableStateOf<ResearchChoice?>(null); private set
    /** What the last answer of each chat says, by chat. */
    var conclusions by mutableStateOf<Map<String, String>>(emptyMap()); private set
    /** The chat of Research he is looking at, or null. */
    var looking by mutableStateOf<String?>(null)
    /** A chat of Research that something elsewhere leads to, such as a notice or a card. */
    var opening by mutableStateOf<SessionSummary?>(null)
    /** A question that goes on in a project: the workspace, and the copy of the chat there. */
    var continued by mutableStateOf<Pair<String, String>?>(null)

    /** Whether a chat of this workspace is Research's. Without Research, Scratch is Coding's as before. */
    fun owns(workspace: String?) = offered && workspace == SCRATCH_WORKSPACE

    fun start(context: Context) {
        app = context.applicationContext
        val p = prefs(context)
        offered = StudioSettings(context).macKnowsResearch
        choice = ResearchChoice(p.getString("service", null) ?: "claude", p.getString("level", null) ?: "standard")
        services = p.getString("services", null)?.let(::read).orEmpty()
    }

    fun connect(context: Context, next: StudioApi?) {
        app = context.applicationContext
        val other = next?.host != api?.host
        api = next
        if (next == null) return
        if (other) conclusions = emptyMap()
        asking?.cancel()
        asking = scope.launch {
            // Out of reach says nothing: what was known stays.
            val knows = runCatching { withContext(Dispatchers.IO) { knowsResearch(next.health()) } }.getOrNull() ?: return@launch
            if (api !== next || knows == offered) return@launch
            StudioSettings(context).macKnowsResearch = knows
            offered = knows
        }
    }

    /** Reads what the levels are now. The Mac takes it as a sign that a question may come, and has a session ready. */
    suspend fun readLevels(session: String) {
        val mac = api ?: return
        val answer = runCatching { withContext(Dispatchers.IO) { mac.levels(session) } }.getOrNull() ?: return
        val now = parseServices(answer)
        if (now.isEmpty()) return
        services = now
        app?.let { prefs(it).edit { putString("services", answer.toString()) } }
    }

    fun choose(service: ResearchService, level: ResearchLevel) {
        choice = ResearchChoice(service.id, level.id)
        app?.let { prefs(it).edit { putString("service", service.id); putString("level", level.id) } }
    }

    suspend fun readConclusions(chats: List<String>) {
        val mac = api ?: return
        if (chats.isEmpty()) return
        val said = runCatching { withContext(Dispatchers.IO) { mac.conclusions(chats) } }.getOrNull() ?: return
        if (api === mac) conclusions = conclusions + said
    }

    internal fun showForTest(services: List<ResearchService>, choice: ResearchChoice?, conclusions: Map<String, String>, offered: Boolean = true) { this.offered = offered; this.services = services; this.choice = choice; this.conclusions = conclusions }

    private fun read(text: String) = runCatching { parseServices(Json.parseToJsonElement(text).jsonObject) }.getOrNull()
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
