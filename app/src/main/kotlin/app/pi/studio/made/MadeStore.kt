package app.pi.studio.made

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import app.pi.host.HostException
import app.pi.studio.agent.AgentJson
import app.pi.studio.agent.AgentStore
import app.pi.ui.a2ui.A2uiLink
import app.pi.ui.a2ui.A2uiSessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement

/** The gallery's list, as the Mac has it (openspec made-things-gallery). Main thread only. */
internal object MadeStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var whom: String? = null
    private var job: Job? = null
    private var search: Job? = null
    /** Counts what the owner did, so that an older list does not undo it on screen. */
    private var turn = 0

    /** Null until it was read once. */
    var items by mutableStateOf<List<MadeThing>?>(null); private set
    /** The last look at the Mac failed. */
    var failed by mutableStateOf(false); private set
    /** The keys that have the words the owner looks for; null while he doesn't search or the Mac has not answered. */
    var found by mutableStateOf<Set<String>?>(null); private set

    /** Only the assistant on the Mac, and only a Mac that lists them. */
    val offered: Boolean get() = AgentStore.view?.let { it.onPi && it.made } == true

    internal fun showForTest(next: List<MadeThing>?) { items = next; failed = false; found = null }
    fun load() {
        val him = AgentStore.view?.id ?: return
        if (him != whom) { whom = him; items = null; found = null }
        if (job?.isActive == true) return
        job = scope.launch {
            while (true) {
                val before = turn
                val next = ask { it.agentMade() }?.let(::read)
                failed = next == null
                if (next == null || before == turn) { if (next != null) items = next; break }
            }
        }
    }

    fun find(words: String) {
        search?.cancel(); found = null
        if (words.isBlank()) return
        search = scope.launch {
            delay(250)
            // What has the words in its name is there at once; the Mac looks inside.
            found = ask { it.agentMade(words.trim()) }?.let(::read)?.map { it.key }?.toSet() ?: items.orEmpty().filter { t -> words.trim().split(' ').all { t.title.contains(it, true) || t.name.contains(it, true) } }.map { it.key }.toSet()
        }
    }

    suspend fun text(thing: MadeThing): String? = ask { it.agentMadeText(thing.key) }?.let { (it["text"] as? JsonPrimitive)?.contentOrNull }

    fun pin(thing: MadeThing, on: Boolean) = mark(thing, thing.copy(pinned = on), "pinned" to JsonPrimitive(on))
    fun archive(thing: MadeThing, on: Boolean) = mark(thing, thing.copy(archived = on), "archived" to JsonPrimitive(on))
    /** An empty name is the one it had by itself. */
    fun rename(thing: MadeThing, name: String) = mark(thing, if (name.isBlank()) thing else thing.copy(name = name.trim()), "name" to JsonPrimitive(name.trim().take(40)))

    /** Shown at once. If the Mac doesn't take it, the list is read again. */
    private fun mark(old: MadeThing, new: MadeThing, change: Pair<String, JsonPrimitive>) {
        turn++; put(new)
        scope.launch {
            val item = ask { it.agentMadeMark(JsonObject(mapOf("key" to JsonPrimitive(old.key), change)), whom) }?.get("item")
            val now = item?.let { runCatching { AgentJson.decodeFromJsonElement<MadeThing>(it) }.getOrNull() }
            turn++
            if (now != null) put(now) else { put(old); failed = true; load() }
        }
    }
    private fun put(thing: MadeThing) { items = items?.map { if (it.key == thing.key) thing else it } }

    private fun read(o: JsonObject): List<MadeThing> = (o["items"] as? JsonArray).orEmpty().mapNotNull { runCatching { AgentJson.decodeFromJsonElement<MadeThing>(it) }.getOrNull() }
        .filter { it.key.isNotEmpty() && it.type in MadeRules.TYPES }
    private suspend fun ask(work: (app.pi.remote.StudioApi) -> JsonObject): JsonObject? {
        val to = AgentStore.artworkSource() ?: return null
        return try { withContext(Dispatchers.IO) { work(to) } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    }

    // ------------------------------------------------------------------ cards that are only looked at (D6)

    val reader: A2uiSessionStore by lazy { A2uiSessionStore(scope, flowOf(emptyList()), flowOf(true), { onlyLoads(AgentStore::ask) }, repairs = false, waiting = null) }

    // ------------------------------------------------------------------ how he looks at them

    private const val PREFS = "made-things"
    fun look(context: Context): MadeLook = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).let { p ->
        MadeLook(sort = MadeSort.entries.firstOrNull { it.name == p.getString("sort", null) } ?: MadeSort.Changed, group = MadeGroup.entries.firstOrNull { it.name == p.getString("group", null) } ?: MadeGroup.Date)
    }
    fun keep(context: Context, look: MadeLook) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString("sort", look.sort.name); putString("group", look.group.name) }
}

private val LOADS = setOf("routineLoad", "spaceLoad", "spacePicture")
/** Gives a card what it loads by itself, and refuses everything else it might ask for. */
internal fun onlyLoads(ask: suspend (String, JsonObject) -> JsonElement) = A2uiLink { command, args, _ ->
    val name = (args["name"] as? JsonPrimitive)?.contentOrNull
    if (command != "a2ui.call" || name !in LOADS) throw HostException("rejected", "only shown")
    JsonObject(mapOf("agentFunctionResponse" to JsonObject(mapOf("value" to ask(name!!, args["args"] as JsonObject)))))
}
